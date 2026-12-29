package com.hyper.enhanced.reminder.hook

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.text.format.DateFormat
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.PathInterpolator
import android.widget.CompoundButton
import android.widget.LinearLayout
import android.widget.RelativeLayout
import android.widget.Switch
import android.widget.TextView
import com.hyper.enhanced.hookkit.SafeHookGuard
import io.github.libxposed.api.XposedModule
import java.lang.ref.WeakReference
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.util.Calendar
import java.util.Collections
import java.util.Locale
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

internal data class ManagedAlarmSummaryItem(
    val id: Int,
    val externalId: Int,
    val hour: Int,
    val minutes: Int,
    val enabled: Boolean,
    val label: String
)

internal enum class ManagedBannerBadgeKind {
    ALL_ENABLED,
    PARTIAL,
    ALL_DISABLED
}

internal data class ManagedBannerState(
    val badgeText: String,
    val badgeKind: ManagedBannerBadgeKind,
    val summaryText: String
)

internal object DeskClockManagedAlarmHook {

    const val EXTERNAL_ID_MORNING = 910401
    const val EXTERNAL_ID_NOON = 910402
    val MANAGED_EXTERNAL_IDS: Set<Int> = setOf(EXTERNAL_ID_MORNING, EXTERNAL_ID_NOON)

    private const val ALARM_URI_STRING = "content://com.android.deskclock/alarm"
    private const val ALARM_FRAGMENT_CLASS = "com.android.deskclock.alarm.AlarmClockFragment"
    private const val ALARM_ADAPTER_CLASS = "com.android.deskclock.alarm.AlarmAdapter"
    private const val ALARM_HELPER_CLASS = "com.android.deskclock.util.AlarmHelper"
    private const val TAG_BANNER = "he_managed_alarm_banner"
    private const val TAG = "HyperEnhancedDeskClock"
    private const val GUARD_UNIT_ID = DeskClockHookPlugin.UNIT_ID

    private const val TYPE_TITLE = 1
    private const val TYPE_NORMAL_ALARM = 3
    private const val ID_NORMAL_ALARM_TITLE = -2

    private data class FragmentState(
        var expanded: Boolean = false,
        var rawBeans: List<Any> = emptyList(),
        var rawAlarmsById: Map<Int, Any> = emptyMap(),
        var managedItems: List<ManagedAlarmSummaryItem> = emptyList(),
        var cardView: LinearLayout? = null,
        var badgeView: TextView? = null,
        var summaryView: TextView? = null,
        var arrowView: TextView? = null,
        var expandedContainer: LinearLayout? = null,
        var rowsContainer: LinearLayout? = null,
        var expandAnimator: ValueAnimator? = null
    )

    private data class AdapterState(
        var fragmentRef: WeakReference<Any> = WeakReference(null)
    )

    private class MethodSlot(val method: Method?)
    private class FieldSlot(val field: Field?)

    private const val REFRESH_THROTTLE_MS = 1_500L

    private val fragmentStates = Collections.synchronizedMap(WeakHashMap<Any, FragmentState>())
    private val adapterStates = Collections.synchronizedMap(WeakHashMap<Any, AdapterState>())
    private val managedExternalIdSnapshot = AtomicReference<Map<Int, Int>>(emptyMap())
    private val lastRefreshAtMs = AtomicLong(0L)
    private val refreshInFlight = AtomicBoolean(false)
    private val fieldCache = ConcurrentHashMap<String, FieldSlot>()
    private val methodCache = ConcurrentHashMap<String, MethodSlot>()
    private val resIdCache = ConcurrentHashMap<String, Int>()
    private val reentrantGuard = ThreadLocal.withInitial { false }

    @Volatile
    private var cached24HourMethodResolved = false

    @Volatile
    private var cached24HourMethod: Method? = null

    private val probeExecutor by lazy {
        Executors.newSingleThreadExecutor { r ->
            Thread(r, "he-deskclock-alarm-probe").apply {
                isDaemon = true
                priority = Thread.MIN_PRIORITY
            }
        }
    }

    internal fun shouldSkipThrottledRefresh(
        lastRefreshMs: Long,
        nowMs: Long,
        throttleMs: Long = REFRESH_THROTTLE_MS,
        force: Boolean = false
    ): Boolean {
        if (force) return false
        return lastRefreshMs > 0L && (nowMs - lastRefreshMs) < throttleMs
    }

    internal fun hasManagedIdsChanged(
        previous: Map<Int, Int>,
        next: Map<Int, Int>
    ): Boolean = previous != next

    internal fun <T> runWithReentrancyGuard(
        fallback: () -> T,
        block: () -> T
    ): T {
        if (reentrantGuard.get() == true) {
            return fallback()
        }
        reentrantGuard.set(true)
        return try {
            block()
        } finally {
            reentrantGuard.remove()
        }
    }

    internal fun sortManagedAlarmItems(items: List<ManagedAlarmSummaryItem>): List<ManagedAlarmSummaryItem> {
        return items.sortedWith(
            compareBy<ManagedAlarmSummaryItem>(
                {
                    when (it.externalId) {
                        EXTERNAL_ID_MORNING -> 0
                        EXTERNAL_ID_NOON -> 1
                        else -> 2
                    }
                },
                { it.hour },
                { it.minutes },
                { it.id }
            )
        )
    }

    internal fun formatManagedBannerState(items: List<ManagedAlarmSummaryItem>): ManagedBannerState {
        if (items.isEmpty()) {
            return ManagedBannerState(
                badgeText = "",
                badgeKind = ManagedBannerBadgeKind.ALL_DISABLED,
                summaryText = ""
            )
        }
        val sorted = sortManagedAlarmItems(items)
        val enabledCount = sorted.count { it.enabled }
        val badgeKind = when {
            enabledCount == 0 -> ManagedBannerBadgeKind.ALL_DISABLED
            enabledCount == sorted.size -> ManagedBannerBadgeKind.ALL_ENABLED
            else -> ManagedBannerBadgeKind.PARTIAL
        }
        val summaryText = sorted.joinToString(" · ") { item ->
            val slotName = slotDisplayName(item)
            val timeText = formatTime24(item.hour, item.minutes)
            "$slotName $timeText"
        }
        return ManagedBannerState(
            badgeText = "$enabledCount/${sorted.size}",
            badgeKind = badgeKind,
            summaryText = summaryText
        )
    }

    internal fun <T> filterManagedAlarmItems(
        items: List<T>,
        typeOf: (T) -> Int,
        idOf: (T) -> Int,
        isManaged: (T) -> Boolean
    ): List<T> {
        val hasManaged = items.any { typeOf(it) == TYPE_NORMAL_ALARM && isManaged(it) }
        if (!hasManaged) return items
        val hasRegularNormal = items.any { typeOf(it) == TYPE_NORMAL_ALARM && !isManaged(it) }
        return items.filter { item ->
            val type = typeOf(item)
            when {
                type == TYPE_NORMAL_ALARM && isManaged(item) -> false
                type == TYPE_TITLE && idOf(item) == ID_NORMAL_ALARM_TITLE && !hasRegularNormal -> false
                else -> true
            }
        }
    }

    private fun slotDisplayName(item: ManagedAlarmSummaryItem): String {
        return when (item.externalId) {
            EXTERNAL_ID_MORNING -> "早课"
            EXTERNAL_ID_NOON -> "午休"
            else -> item.label.trim().ifBlank { "闹钟" }
        }
    }

    private fun formatTime24(hour: Int, minutes: Int): String {
        return String.format(Locale.US, "%02d:%02d", hour, minutes)
    }

    fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        isFeatureEnabled: () -> Boolean,
        onOpenAlarmControl: (Context) -> Unit,
        logInfo: (String) -> Unit,
        logError: (String, Throwable?) -> Unit
    ): Boolean {
        var hookedCount = 0
        try {
            val fragmentClass = classLoader.loadClass(ALARM_FRAGMENT_CLASS)
            val adapterClass = classLoader.loadClass(ALARM_ADAPTER_CLASS)

            // Hook AlarmClockFragment.updateLayout(View) to link fragment <-> adapter early
            try {
                val updateLayoutMethod = fragmentClass.getDeclaredMethod("updateLayout", View::class.java)
                module.hook(updateLayoutMethod).intercept { chain ->
                    SafeHookGuard.guardCall(
                        unitId = GUARD_UNIT_ID,
                        tag = TAG,
                        actionName = "DeskClock.updateLayout",
                        bypass = { chain.proceed() }
                    ) {
                        val res = chain.proceed()
                        val fragment = chain.thisObject
                        if (fragment != null) {
                            linkFragmentAndAdapter(fragment)
                            if (isFeatureEnabled()) {
                                extractFragmentContext(fragment)?.let { ctx ->
                                    scheduleManagedAlarmIdsRefresh(
                                        context = ctx,
                                        fragmentRef = WeakReference(fragment),
                                        isFeatureEnabled = isFeatureEnabled,
                                        classLoader = classLoader,
                                        onOpenAlarmControl = onOpenAlarmControl,
                                        logError = logError
                                    )
                                }
                            }
                        }
                        res
                    }
                }
                hookedCount++
                logInfo("Hooked $ALARM_FRAGMENT_CLASS.updateLayout")
            } catch (t: Throwable) {
                logError("Failed to hook $ALARM_FRAGMENT_CLASS.updateLayout: ${t.message}", t)
            }

            // Hook AlarmClockFragment.onAlarmLoaded(List)
            val onAlarmLoadedMethod = fragmentClass.getDeclaredMethod("onAlarmLoaded", List::class.java)
            module.hook(onAlarmLoadedMethod).intercept { chain ->
                SafeHookGuard.guardCall(
                    unitId = GUARD_UNIT_ID,
                    tag = TAG,
                    actionName = "DeskClock.onAlarmLoaded",
                    bypass = { chain.proceed() }
                ) {
                    val fragment = chain.thisObject
                    if (fragment != null) {
                        linkFragmentAndAdapter(fragment)
                        if (isFeatureEnabled()) {
                            extractFragmentContext(fragment)?.let { ctx ->
                                scheduleManagedAlarmIdsRefresh(
                                    context = ctx,
                                    fragmentRef = WeakReference(fragment),
                                    isFeatureEnabled = isFeatureEnabled,
                                    classLoader = classLoader,
                                    onOpenAlarmControl = onOpenAlarmControl,
                                    logError = logError
                                )
                            }
                        }
                    }
                    val res = chain.proceed()
                    if (fragment != null) {
                        try {
                            updateFragmentBanner(
                                fragment = fragment,
                                enabled = isFeatureEnabled(),
                                classLoader = classLoader,
                                onOpenAlarmControl = onOpenAlarmControl,
                                logError = logError
                            )
                        } catch (t: Throwable) {
                            logError("DeskClock banner update after onAlarmLoaded failed: ${t.message}", t)
                        }
                    }
                    res
                }
            }
            hookedCount++
            logInfo("Hooked $ALARM_FRAGMENT_CLASS.onAlarmLoaded")

            // Hook AlarmClockFragment.onAlarmChanged(Boolean)
            val onAlarmChangedMethod = fragmentClass.getDeclaredMethod(
                "onAlarmChanged",
                Boolean::class.javaObjectType
            )
            module.hook(onAlarmChangedMethod).intercept { chain ->
                SafeHookGuard.guardCall(
                    unitId = GUARD_UNIT_ID,
                    tag = TAG,
                    actionName = "DeskClock.onAlarmChanged",
                    bypass = { chain.proceed() }
                ) {
                    val fragment = chain.thisObject
                    if (fragment != null) {
                        linkFragmentAndAdapter(fragment)
                        if (isFeatureEnabled()) {
                            extractFragmentContext(fragment)?.let { ctx ->
                                scheduleManagedAlarmIdsRefresh(
                                    context = ctx,
                                    fragmentRef = WeakReference(fragment),
                                    force = true,
                                    isFeatureEnabled = isFeatureEnabled,
                                    classLoader = classLoader,
                                    onOpenAlarmControl = onOpenAlarmControl,
                                    logError = logError
                                )
                            }
                        }
                    }
                    val res = chain.proceed()
                    if (fragment != null) {
                        try {
                            updateFragmentBanner(
                                fragment = fragment,
                                enabled = isFeatureEnabled(),
                                classLoader = classLoader,
                                onOpenAlarmControl = onOpenAlarmControl,
                                logError = logError
                            )
                        } catch (t: Throwable) {
                            logError("DeskClock banner update after onAlarmChanged failed: ${t.message}", t)
                        }
                    }
                    res
                }
            }
            hookedCount++
            logInfo("Hooked $ALARM_FRAGMENT_CLASS.onAlarmChanged")

            // Hook AlarmClockFragment.updateBlankPage()
            val updateBlankPageMethod = fragmentClass.getDeclaredMethod("updateBlankPage")
            module.hook(updateBlankPageMethod).intercept { chain ->
                SafeHookGuard.guardCall(
                    unitId = GUARD_UNIT_ID,
                    tag = TAG,
                    actionName = "DeskClock.updateBlankPage",
                    bypass = { chain.proceed() }
                ) {
                    val res = chain.proceed()
                    val fragment = chain.thisObject
                    if (fragment != null && isFeatureEnabled()) {
                        val state = fragmentStates[fragment]
                        if (state != null && state.managedItems.isNotEmpty()) {
                            forceHideBlankPage(fragment)
                        }
                    }
                    res
                }
            }
            hookedCount++
            logInfo("Hooked $ALARM_FRAGMENT_CLASS.updateBlankPage")

            // Hook AlarmAdapter.initData(List)
            val initDataMethod = adapterClass.getDeclaredMethod("initData", List::class.java)
            module.hook(initDataMethod).intercept { chain ->
                SafeHookGuard.guardCall(
                    unitId = GUARD_UNIT_ID,
                    tag = TAG,
                    actionName = "DeskClock.initData",
                    bypass = { chain.proceed() }
                ) {
                    val adapter = chain.thisObject
                    val rawArg = chain.args.firstOrNull() as? List<*>
                    if (adapter == null || rawArg == null || !isFeatureEnabled()) {
                        return@guardCall chain.proceed()
                    }
                    val rawBeans = rawArg.filterNotNull()
                    val adapterState = synchronized(adapterStates) {
                        adapterStates.getOrPut(adapter) { AdapterState() }
                    }
                    val fragment = adapterState.fragmentRef.get()
                    val context = readFieldValue(adapter, "mContext") as? Context
                        ?: fragment?.let(::extractFragmentContext)
                    if (context != null) {
                        scheduleManagedAlarmIdsRefresh(
                            context = context,
                            fragmentRef = if (fragment != null) WeakReference(fragment) else null,
                            isFeatureEnabled = isFeatureEnabled,
                            classLoader = classLoader,
                            onOpenAlarmControl = onOpenAlarmControl,
                            logError = logError
                        )
                    }

                    val snapshotIds = managedExternalIdSnapshot.get()
                    val (managedItems, rawAlarmsById) = extractManagedItemsAndRawAlarms(rawBeans, snapshotIds)
                    if (fragment != null) {
                        val fragState = getFragmentState(fragment)
                        fragState.rawBeans = rawBeans
                        fragState.managedItems = managedItems
                        fragState.rawAlarmsById = rawAlarmsById
                    }

                    val filtered = filterManagedAlarmItems(
                        items = rawBeans,
                        typeOf = { readIntField(it, "type", -999) },
                        idOf = { readIntField(it, "id", 0) },
                        isManaged = { bean ->
                            val alarm = readFieldValue(bean, "alarm") ?: return@filterManagedAlarmItems false
                            val alarmId = readIntField(alarm, "id", -1)
                            snapshotIds.containsKey(alarmId)
                        }
                    )
                    chain.proceed(arrayOf<Any?>(filtered))
                }
            }
            hookedCount++
            logInfo("Hooked $ALARM_ADAPTER_CLASS.initData")
        } catch (t: Throwable) {
            logError("DeskClock managed alarm hook installation failed: ${t.message}", t)
        }
        return hookedCount > 0
    }

    private fun getFragmentState(fragment: Any): FragmentState {
        return synchronized(fragmentStates) {
            fragmentStates.getOrPut(fragment) { FragmentState() }
        }
    }

    private fun linkFragmentAndAdapter(fragment: Any) {
        val adapter = readFieldValue(fragment, "mAlarmAdapter") ?: return
        synchronized(adapterStates) {
            val state = adapterStates.getOrPut(adapter) { AdapterState() }
            if (state.fragmentRef.get() !== fragment) {
                state.fragmentRef = WeakReference(fragment)
            }
        }
    }

    private fun extractFragmentContext(fragment: Any): Context? {
        val getContext = findMethod(fragment.javaClass, "getContext")
        if (getContext != null) {
            val ctx = runCatching { getContext.invoke(fragment) as? Context }.getOrNull()
            if (ctx != null) return ctx
        }
        return readFieldValue(fragment, "mActivity") as? Context
    }

    private fun scheduleManagedAlarmIdsRefresh(
        context: Context,
        fragmentRef: WeakReference<Any>?,
        force: Boolean = false,
        isFeatureEnabled: () -> Boolean,
        classLoader: ClassLoader,
        onOpenAlarmControl: (Context) -> Unit,
        logError: (String, Throwable?) -> Unit
    ) {
        val now = System.currentTimeMillis()
        if (shouldSkipThrottledRefresh(lastRefreshAtMs.get(), now, REFRESH_THROTTLE_MS, force)) {
            return
        }
        if (!refreshInFlight.compareAndSet(false, true)) return
        val appCtx = context.applicationContext ?: context
        runCatching {
            probeExecutor.execute {
                try {
                    val next = queryManagedAlarmIds(appCtx)
                    lastRefreshAtMs.set(System.currentTimeMillis())
                    if (next != null) {
                        val prev = managedExternalIdSnapshot.getAndSet(next)
                        if (hasManagedIdsChanged(prev, next)) {
                            val targetFragment = fragmentRef?.get()
                            if (targetFragment != null) {
                                Handler(Looper.getMainLooper()).post {
                                    reapplyAfterAsyncRefresh(
                                        fragment = targetFragment,
                                        isFeatureEnabled = isFeatureEnabled,
                                        classLoader = classLoader,
                                        onOpenAlarmControl = onOpenAlarmControl,
                                        logError = logError
                                    )
                                }
                            }
                        }
                    }
                } catch (_: Throwable) {
                    // Fail-Open: keep existing snapshot on transient provider error
                } finally {
                    refreshInFlight.set(false)
                }
            }
        }.onFailure {
            refreshInFlight.set(false)
        }
    }

    private fun reapplyAfterAsyncRefresh(
        fragment: Any,
        isFeatureEnabled: () -> Boolean,
        classLoader: ClassLoader,
        onOpenAlarmControl: (Context) -> Unit,
        logError: (String, Throwable?) -> Unit
    ) {
        runWithReentrancyGuard(fallback = { Unit }) {
            runCatching {
                val enabled = isFeatureEnabled()
                val fragState = getFragmentState(fragment)
                val rawBeans = fragState.rawBeans
                if (enabled && rawBeans.isNotEmpty()) {
                    val snapshotIds = managedExternalIdSnapshot.get()
                    val (managedItems, rawAlarmsById) = extractManagedItemsAndRawAlarms(rawBeans, snapshotIds)
                    fragState.managedItems = managedItems
                    fragState.rawAlarmsById = rawAlarmsById
                    val adapter = readFieldValue(fragment, "mAlarmAdapter")
                    if (adapter != null) {
                        val filtered = filterManagedAlarmItems(
                            items = rawBeans,
                            typeOf = { readIntField(it, "type", -999) },
                            idOf = { readIntField(it, "id", 0) },
                            isManaged = { bean ->
                                val alarm = readFieldValue(bean, "alarm") ?: return@filterManagedAlarmItems false
                                val alarmId = readIntField(alarm, "id", -1)
                                snapshotIds.containsKey(alarmId)
                            }
                        )
                        findMethod(adapter.javaClass, "initData", List::class.java)?.invoke(adapter, filtered)
                        findMethod(adapter.javaClass, "notifyDataSetChanged")?.invoke(adapter)
                    }
                    if (managedItems.isNotEmpty()) {
                        forceHideBlankPage(fragment)
                    }
                }
                updateFragmentBanner(
                    fragment = fragment,
                    enabled = enabled,
                    classLoader = classLoader,
                    onOpenAlarmControl = onOpenAlarmControl,
                    logError = logError
                )
            }.onFailure { t ->
                logError("DeskClock async managed alarm reapply failed: ${t.message}", t)
            }
        }
    }

    private fun queryManagedAlarmIds(context: Context): Map<Int, Int>? {
        return try {
            val uri = Uri.parse(ALARM_URI_STRING)
            val projection = arrayOf("_id", "external_id")
            val selection = "external_id IN ($EXTERNAL_ID_MORNING, $EXTERNAL_ID_NOON)"
            val next = HashMap<Int, Int>()
            context.contentResolver.query(uri, projection, selection, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndex("_id")
                val extIdx = cursor.getColumnIndex("external_id")
                if (idIdx >= 0 && extIdx >= 0) {
                    while (cursor.moveToNext()) {
                        if (cursor.isNull(extIdx)) continue
                        val alarmId = cursor.getInt(idIdx)
                        val extId = cursor.getInt(extIdx)
                        if (extId in MANAGED_EXTERNAL_IDS) {
                            next[alarmId] = extId
                        }
                    }
                }
            }
            next
        } catch (_: Throwable) {
            null
        }
    }

    private fun extractManagedItemsAndRawAlarms(
        rawBeans: List<Any>,
        managedIds: Map<Int, Int>
    ): Pair<List<ManagedAlarmSummaryItem>, Map<Int, Any>> {
        if (managedIds.isEmpty()) return emptyList<ManagedAlarmSummaryItem>() to emptyMap()
        val items = ArrayList<ManagedAlarmSummaryItem>()
        val rawMap = HashMap<Int, Any>()
        for (bean in rawBeans) {
            if (readIntField(bean, "type", -999) != TYPE_NORMAL_ALARM) continue
            val alarm = readFieldValue(bean, "alarm") ?: continue
            val alarmId = readIntField(alarm, "id", -1)
            val extId = managedIds[alarmId] ?: continue
            val hour = readIntField(alarm, "hour", 0)
            val minutes = readIntField(alarm, "minutes", 0)
            val enabled = readBooleanField(alarm, "enabled", false)
            val label = (readFieldValue(alarm, "label") as? String).orEmpty()
            items.add(
                ManagedAlarmSummaryItem(
                    id = alarmId,
                    externalId = extId,
                    hour = hour,
                    minutes = minutes,
                    enabled = enabled,
                    label = label
                )
            )
            rawMap[alarmId] = alarm
        }
        return sortManagedAlarmItems(items) to rawMap
    }

    private fun forceHideBlankPage(fragment: Any) {
        val blankPage = readFieldValue(fragment, "mAlarmBlankPage") as? View
        blankPage?.visibility = View.GONE
        val listView = readFieldValue(fragment, "mAlarmLv") as? View
        listView?.visibility = View.VISIBLE
    }

    private fun updateFragmentBanner(
        fragment: Any,
        enabled: Boolean,
        classLoader: ClassLoader,
        onOpenAlarmControl: (Context) -> Unit,
        logError: (String, Throwable?) -> Unit
    ) {
        val state = getFragmentState(fragment)
        if (!enabled || state.managedItems.isEmpty()) {
            state.cardView?.visibility = View.GONE
            (state.cardView?.parent as? View)?.requestLayout()
            return
        }
        val context = extractFragmentContext(fragment) ?: return
        val headerWrapper = findHeaderWrapper(fragment, context) ?: return
        val card = ensureCardView(
            fragment = fragment,
            state = state,
            context = context,
            headerWrapper = headerWrapper,
            classLoader = classLoader,
            onOpenAlarmControl = onOpenAlarmControl,
            logError = logError
        )
        syncCardHorizontalMargins(fragment, card, context)
        renderCardContent(
            fragment = fragment,
            state = state,
            context = context,
            classLoader = classLoader,
            onOpenAlarmControl = onOpenAlarmControl,
            logError = logError
        )
        card.visibility = View.VISIBLE
        card.requestLayout()
        headerWrapper.requestLayout()
        requestAdsorberEvaluate(fragment)
    }

    private fun findHeaderWrapper(fragment: Any, context: Context): ViewGroup? {
        val rootView = readFieldValue(fragment, "mRootView") as? View
        if (rootView != null) {
            val wrapperId = resolveResId(context, "alarm_header_wrapper", "id")
            if (wrapperId != 0) {
                val found = rootView.findViewById<View>(wrapperId) as? ViewGroup
                if (found != null) return found
            }
        }
        val scrollView = readFieldValue(fragment, "mAlarmScrollView") as? View
        return scrollView?.parent as? ViewGroup
    }

    private fun ensureCardView(
        fragment: Any,
        state: FragmentState,
        context: Context,
        headerWrapper: ViewGroup,
        classLoader: ClassLoader,
        onOpenAlarmControl: (Context) -> Unit,
        logError: (String, Throwable?) -> Unit
    ): LinearLayout {
        val existing = headerWrapper.findViewWithTag<LinearLayout>(TAG_BANNER)
        if (existing != null && existing === state.cardView) {
            return existing
        }
        val night = isNightMode(context)
        val primaryTextColor = resolveColor(
            context,
            "alarm_item_time_display_color_enable",
            if (night) Color.WHITE else Color.parseColor("#FF1A1A1A")
        )
        val secondaryTextColor = resolveColor(
            context,
            "alarm_item_info_enable",
            if (night) Color.parseColor("#99FFFFFF") else Color.parseColor("#80000000")
        )
        val accentColor = resolveColor(
            context,
            if (night) "miuix_default_color_primary_dark" else "miuix_default_color_primary_light",
            if (night) Color.parseColor("#FF3482FF") else Color.parseColor("#FF0D84FF")
        )
        val dividerColor = if (night) {
            Color.argb(20, 255, 255, 255)
        } else {
            Color.argb(15, 0, 0, 0)
        }

        val card = LinearLayout(context).apply {
            tag = TAG_BANNER
            orientation = LinearLayout.VERTICAL
            background = createCardBackground(context, night)
            elevation = 0f
            clipToOutline = true
        }

        // Compact header area with generous breathing room
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            isClickable = true
            isFocusable = true
            setPadding(dp(context, 18), dp(context, 14), dp(context, 18), dp(context, 14))
        }

        val topRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        val titleTv = TextView(context).apply {
            text = "HyperEnhanced"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setTextColor(primaryTextColor)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        val badgeTv = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            gravity = Gravity.CENTER
            minWidth = dp(context, 42)
            isSingleLine = true
            setPadding(dp(context, 8), dp(context, 3), dp(context, 8), dp(context, 3))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        val arrowTv = TextView(context).apply {
            text = "▾"
            rotation = 0f
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTextColor(secondaryTextColor)
            isSingleLine = true
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = dp(context, 10)
            }
        }

        topRow.addView(titleTv)
        topRow.addView(badgeTv)
        topRow.addView(arrowTv)

        val summaryTv = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTextColor(secondaryTextColor)
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(context, 6)
            }
        }

        header.addView(topRow)
        header.addView(summaryTv)

        // Inline expandable body (directly below HyperEnhanced header)
        val expandedContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            clipToPadding = false
            clipChildren = true
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        val rowsContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        val manageDivider = View(context).apply {
            setBackgroundColor(dividerColor)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                1
            ).apply {
                marginStart = dp(context, 18)
                marginEnd = dp(context, 18)
            }
        }

        val manageRow = TextView(context).apply {
            text = "前往管理  ›"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTextColor(accentColor)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            setPadding(dp(context, 18), dp(context, 12), dp(context, 18), dp(context, 13))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            setOnClickListener {
                onOpenAlarmControl(it.context)
            }
        }

        expandedContainer.addView(rowsContainer)
        expandedContainer.addView(manageDivider)
        expandedContainer.addView(manageRow)

        header.setOnClickListener {
            try {
                animateToggleExpanded(
                    fragment = fragment,
                    state = state,
                    context = context,
                    headerWrapper = headerWrapper,
                    classLoader = classLoader,
                    onOpenAlarmControl = onOpenAlarmControl,
                    logError = logError
                )
            } catch (t: Throwable) {
                logError("DeskClock toggle inline managed alarms failed: ${t.message}", t)
            }
        }

        card.addView(header)
        card.addView(expandedContainer)

        val params = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            val hMargin = dp(context, 12)
            marginStart = hMargin
            marginEnd = hMargin
            bottomMargin = dp(context, 12)
        }
        headerWrapper.addView(card, params)

        state.cardView = card
        state.badgeView = badgeTv
        state.summaryView = summaryTv
        state.arrowView = arrowTv
        state.expandedContainer = expandedContainer
        state.rowsContainer = rowsContainer
        return card
    }

    private fun animateToggleExpanded(
        fragment: Any,
        state: FragmentState,
        context: Context,
        headerWrapper: ViewGroup,
        classLoader: ClassLoader,
        onOpenAlarmControl: (Context) -> Unit,
        logError: (String, Throwable?) -> Unit
    ) {
        val card = state.cardView ?: return
        val expandedContainer = state.expandedContainer ?: return
        val summaryView = state.summaryView ?: return
        val arrowView = state.arrowView
        val interpolator = PathInterpolator(0.2f, 0f, 0f, 1f)
        val baseSummaryMargin = dp(context, 6)

        state.expandAnimator?.cancel()
        val expanding = !state.expanded
        state.expanded = expanding

        arrowView?.let { arrow ->
            arrow.animate().cancel()
            arrow.animate()
                .rotation(if (expanding) 180f else 0f)
                .setDuration(if (expanding) 280L else 240L)
                .setInterpolator(interpolator)
                .start()
        }

        val wasExpandedVisible = expandedContainer.visibility == View.VISIBLE
        val startExpandedHeight = if (wasExpandedVisible) expandedContainer.height.coerceAtLeast(0) else 0
        val startExpandedAlpha = if (wasExpandedVisible) expandedContainer.alpha else 0f

        val wasSummaryVisible = summaryView.visibility == View.VISIBLE
        val summaryLp = summaryView.layoutParams as? LinearLayout.LayoutParams
        val startSummaryHeight = if (wasSummaryVisible) summaryView.height.coerceAtLeast(0) else 0
        val startSummaryMargin = if (wasSummaryVisible) summaryLp?.topMargin ?: baseSummaryMargin else 0
        val startSummaryAlpha = if (wasSummaryVisible) summaryView.alpha else 0f

        if (expanding) {
            populateExpandedRows(
                fragment = fragment,
                state = state,
                context = context,
                classLoader = classLoader,
                onOpenAlarmControl = onOpenAlarmControl,
                logError = logError
            )
            expandedContainer.visibility = View.VISIBLE
            val measureWidth = card.width.takeIf { it > 0 }
                ?: (headerWrapper.width - dp(context, 24)).coerceAtLeast(0)
            val widthSpec = View.MeasureSpec.makeMeasureSpec(measureWidth, View.MeasureSpec.EXACTLY)
            val heightSpec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
            expandedContainer.measure(widthSpec, heightSpec)
            val targetExpandedHeight = expandedContainer.measuredHeight.coerceAtLeast(0)

            val expandedLp = expandedContainer.layoutParams
            expandedLp.height = startExpandedHeight
            expandedContainer.layoutParams = expandedLp
            expandedContainer.alpha = startExpandedAlpha

            val animator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 300L
                this.interpolator = interpolator
                addUpdateListener { va ->
                    val f = va.animatedValue as Float
                    val lp = expandedContainer.layoutParams
                    lp.height = (startExpandedHeight + (targetExpandedHeight - startExpandedHeight) * f).toInt()
                    expandedContainer.layoutParams = lp
                    expandedContainer.alpha = ((f - 0.12f) / 0.88f).coerceIn(0f, 1f)
                    if (wasSummaryVisible && summaryLp != null) {
                        summaryLp.height = (startSummaryHeight * (1f - f)).toInt()
                        summaryLp.topMargin = (startSummaryMargin * (1f - f)).toInt()
                        summaryView.layoutParams = summaryLp
                        summaryView.alpha = (startSummaryAlpha * (1f - f * 1.4f)).coerceIn(0f, 1f)
                    }
                    headerWrapper.requestLayout()
                }
                addListener(object : AnimatorListenerAdapter() {
                    private var cancelled = false

                    override fun onAnimationCancel(animation: Animator) {
                        cancelled = true
                    }

                    override fun onAnimationEnd(animation: Animator) {
                        if (cancelled) return
                        expandedContainer.layoutParams = expandedContainer.layoutParams.apply {
                            height = ViewGroup.LayoutParams.WRAP_CONTENT
                        }
                        expandedContainer.alpha = 1f
                        summaryView.visibility = View.GONE
                        if (summaryLp != null) {
                            summaryLp.height = ViewGroup.LayoutParams.WRAP_CONTENT
                            summaryLp.topMargin = baseSummaryMargin
                            summaryView.layoutParams = summaryLp
                        }
                        summaryView.alpha = 1f
                        state.expandAnimator = null
                        headerWrapper.requestLayout()
                        requestAdsorberEvaluate(fragment)
                    }
                })
            }
            state.expandAnimator = animator
            animator.start()
        } else {
            summaryView.visibility = View.VISIBLE
            val headerWidth = (summaryView.parent as? View)?.let { parent ->
                (parent.width - parent.paddingLeft - parent.paddingRight).takeIf { it > 0 }
            } ?: card.width.takeIf { it > 0 } ?: headerWrapper.width
            val sWidthSpec = View.MeasureSpec.makeMeasureSpec(headerWidth, View.MeasureSpec.EXACTLY)
            val sHeightSpec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
            summaryView.measure(sWidthSpec, sHeightSpec)
            val targetSummaryHeight = summaryView.measuredHeight.coerceAtLeast(0)

            if (summaryLp != null) {
                summaryLp.height = startSummaryHeight
                summaryLp.topMargin = startSummaryMargin
                summaryView.layoutParams = summaryLp
            }
            summaryView.alpha = startSummaryAlpha

            val animator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 260L
                this.interpolator = interpolator
                addUpdateListener { va ->
                    val f = va.animatedValue as Float
                    val lp = expandedContainer.layoutParams
                    lp.height = (startExpandedHeight * (1f - f)).toInt()
                    expandedContainer.layoutParams = lp
                    expandedContainer.alpha = (startExpandedAlpha * (1f - f * 1.3f)).coerceIn(0f, 1f)
                    if (summaryLp != null) {
                        summaryLp.height = (startSummaryHeight + (targetSummaryHeight - startSummaryHeight) * f).toInt()
                        summaryLp.topMargin = (startSummaryMargin + (baseSummaryMargin - startSummaryMargin) * f).toInt()
                        summaryView.layoutParams = summaryLp
                    }
                    summaryView.alpha = (startSummaryAlpha + (1f - startSummaryAlpha) * ((f - 0.15f) / 0.85f).coerceIn(0f, 1f)).coerceIn(0f, 1f)
                    headerWrapper.requestLayout()
                }
                addListener(object : AnimatorListenerAdapter() {
                    private var cancelled = false

                    override fun onAnimationCancel(animation: Animator) {
                        cancelled = true
                    }

                    override fun onAnimationEnd(animation: Animator) {
                        if (cancelled) return
                        expandedContainer.visibility = View.GONE
                        expandedContainer.layoutParams = expandedContainer.layoutParams.apply {
                            height = ViewGroup.LayoutParams.WRAP_CONTENT
                        }
                        expandedContainer.alpha = 1f
                        if (summaryLp != null) {
                            summaryLp.height = ViewGroup.LayoutParams.WRAP_CONTENT
                            summaryLp.topMargin = baseSummaryMargin
                            summaryView.layoutParams = summaryLp
                        }
                        summaryView.alpha = 1f
                        state.expandAnimator = null
                        headerWrapper.requestLayout()
                        requestAdsorberEvaluate(fragment)
                    }
                })
            }
            state.expandAnimator = animator
            animator.start()
        }
    }

    private fun renderCardContent(
        fragment: Any,
        state: FragmentState,
        context: Context,
        classLoader: ClassLoader,
        onOpenAlarmControl: (Context) -> Unit,
        logError: (String, Throwable?) -> Unit
    ) {
        val night = isNightMode(context)
        val bannerState = formatManagedBannerState(state.managedItems)
        val (badgeBg, badgeFg) = resolveBadgeColors(bannerState.badgeKind, night)

        state.badgeView?.apply {
            text = bannerState.badgeText
            setTextColor(badgeFg)
            background = createRoundedDrawable(badgeBg, dp(context, 10).toFloat())
        }
        state.summaryView?.text = bannerState.summaryText

        if (state.expandAnimator?.isRunning == true) {
            if (state.expanded) {
                populateExpandedRows(
                    fragment = fragment,
                    state = state,
                    context = context,
                    classLoader = classLoader,
                    onOpenAlarmControl = onOpenAlarmControl,
                    logError = logError
                )
            }
            return
        }

        state.arrowView?.apply {
            animate().cancel()
            rotation = if (state.expanded) 180f else 0f
        }
        val baseSummaryMargin = dp(context, 6)
        state.summaryView?.apply {
            val lp = layoutParams as? LinearLayout.LayoutParams
            if (lp != null) {
                lp.height = ViewGroup.LayoutParams.WRAP_CONTENT
                lp.topMargin = baseSummaryMargin
                layoutParams = lp
            }
            alpha = 1f
            visibility = if (state.expanded) View.GONE else View.VISIBLE
        }

        val expandedContainer = state.expandedContainer ?: return
        expandedContainer.layoutParams = expandedContainer.layoutParams.apply {
            height = ViewGroup.LayoutParams.WRAP_CONTENT
        }
        expandedContainer.alpha = 1f
        if (!state.expanded) {
            expandedContainer.visibility = View.GONE
            return
        }
        expandedContainer.visibility = View.VISIBLE
        populateExpandedRows(
            fragment = fragment,
            state = state,
            context = context,
            classLoader = classLoader,
            onOpenAlarmControl = onOpenAlarmControl,
            logError = logError
        )
    }

    private fun populateExpandedRows(
        fragment: Any,
        state: FragmentState,
        context: Context,
        classLoader: ClassLoader,
        onOpenAlarmControl: (Context) -> Unit,
        logError: (String, Throwable?) -> Unit
    ) {
        val rowsContainer = state.rowsContainer ?: return
        val night = isNightMode(context)
        rowsContainer.removeAllViews()
        val dividerColor = if (night) {
            Color.argb(20, 255, 255, 255)
        } else {
            Color.argb(15, 0, 0, 0)
        }
        val is24Hour = queryIs24HourMode(context, classLoader)
        for (item in sortManagedAlarmItems(state.managedItems)) {
            val divider = View(context).apply {
                setBackgroundColor(dividerColor)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    1
                ).apply {
                    marginStart = dp(context, 18)
                    marginEnd = dp(context, 18)
                }
            }
            rowsContainer.addView(divider)
            val row = createAlarmRowView(
                fragment = fragment,
                state = state,
                item = item,
                context = context,
                night = night,
                is24Hour = is24Hour,
                onOpenAlarmControl = onOpenAlarmControl,
                logError = logError
            )
            rowsContainer.addView(row)
        }
    }

    private fun createAlarmRowView(
        fragment: Any,
        state: FragmentState,
        item: ManagedAlarmSummaryItem,
        context: Context,
        night: Boolean,
        is24Hour: Boolean,
        onOpenAlarmControl: (Context) -> Unit,
        logError: (String, Throwable?) -> Unit
    ): View {
        val (timeText, amPmText) = formatDisplayTime(item.hour, item.minutes, is24Hour)
        val noteText = item.label.trim().ifBlank { slotDisplayName(item) }
        val timeColor = resolveColor(
            context,
            if (item.enabled) "alarm_item_time_display_color_enable" else "alarm_item_time_display_color_disable",
            if (night) {
                if (item.enabled) Color.WHITE else Color.argb(77, 255, 255, 255)
            } else {
                if (item.enabled) Color.parseColor("#FF1A1A1A") else Color.argb(77, 0, 0, 0)
            }
        )
        val infoColor = resolveColor(
            context,
            if (item.enabled) "alarm_item_info_enable" else "alarm_item_info_disable",
            if (night) {
                if (item.enabled) Color.argb(153, 255, 255, 255) else Color.argb(77, 255, 255, 255)
            } else {
                if (item.enabled) Color.argb(128, 0, 0, 0) else Color.argb(77, 0, 0, 0)
            }
        )

        val inflated = inflateNativeAlarmRow(
            context = context,
            parent = state.rowsContainer,
            timeText = timeText,
            amPmText = amPmText,
            noteText = noteText,
            enabled = item.enabled,
            is24Hour = is24Hour,
            timeColor = timeColor,
            infoColor = infoColor,
            onToggle = { checked ->
                handleAlarmToggle(
                    fragment = fragment,
                    state = state,
                    item = item,
                    checked = checked,
                    logError = logError
                )
            },
            onRowClick = { onOpenAlarmControl(context) }
        )
        if (inflated != null) return inflated

        return buildFallbackAlarmRow(
            context = context,
            timeText = timeText,
            amPmText = amPmText,
            noteText = noteText,
            enabled = item.enabled,
            is24Hour = is24Hour,
            timeColor = timeColor,
            infoColor = infoColor,
            onToggle = { checked ->
                handleAlarmToggle(
                    fragment = fragment,
                    state = state,
                    item = item,
                    checked = checked,
                    logError = logError
                )
            },
            onRowClick = { onOpenAlarmControl(context) }
        )
    }

    private fun inflateNativeAlarmRow(
        context: Context,
        parent: ViewGroup?,
        timeText: String,
        amPmText: String,
        noteText: String,
        enabled: Boolean,
        is24Hour: Boolean,
        timeColor: Int,
        infoColor: Int,
        onToggle: (Boolean) -> Unit,
        onRowClick: () -> Unit
    ): View? {
        return try {
            val layoutId = resolveResId(context, "alarm_time", "layout")
            if (layoutId == 0) return null
            val row = LayoutInflater.from(context).inflate(layoutId, parent, false)
            row.background = null
            row.minimumHeight = 0
            row.setPadding(dp(context, 18), dp(context, 12), dp(context, 18), dp(context, 12))
            row.layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            row.isClickable = true
            row.isFocusable = true
            row.setOnClickListener { onRowClick() }

            val timeId = resolveResId(context, "time_display", "id")
            val amPmId = resolveResId(context, "am_pm", "id")
            val daysId = resolveResId(context, "days_of_week", "id")
            val lineId = resolveResId(context, "days_of_week_right_line", "id")
            val labelId = resolveResId(context, "label", "id")
            val futureId = resolveResId(context, "alarm_in_future", "id")
            val switchId = resolveResId(context, "clock_onoff", "id")

            val timeTv = if (timeId != 0) row.findViewById<TextView>(timeId) else null
            val amPmTv = if (amPmId != 0) row.findViewById<TextView>(amPmId) else null
            val daysTv = if (daysId != 0) row.findViewById<TextView>(daysId) else null
            val switchView = if (switchId != 0) row.findViewById<CompoundButton>(switchId) else null
            if (timeTv == null || switchView == null) return null

            if (lineId != 0) row.findViewById<View>(lineId)?.visibility = View.GONE
            if (labelId != 0) row.findViewById<View>(labelId)?.visibility = View.GONE
            if (futureId != 0) row.findViewById<View>(futureId)?.visibility = View.GONE
            row.findViewById<View>(android.R.id.checkbox)?.visibility = View.GONE

            val timeLp = timeTv.layoutParams as? RelativeLayout.LayoutParams
            val amPmLp = amPmTv?.layoutParams as? RelativeLayout.LayoutParams
            timeLp?.removeRule(RelativeLayout.END_OF)
            amPmLp?.removeRule(RelativeLayout.END_OF)
            if (is24Hour || amPmTv == null) {
                amPmTv?.visibility = View.GONE
            } else {
                amPmTv.text = amPmText
                amPmTv.setTextColor(timeColor)
                amPmTv.visibility = View.VISIBLE
                timeLp?.addRule(RelativeLayout.END_OF, amPmTv.id)
            }
            if (timeLp != null) timeTv.layoutParams = timeLp
            if (amPmTv != null && amPmLp != null) amPmTv.layoutParams = amPmLp

            timeTv.text = timeText
            timeTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
            timeTv.setTextColor(timeColor)

            if (daysTv != null) {
                daysTv.text = noteText
                daysTv.maxWidth = Int.MAX_VALUE
                daysTv.setTextColor(infoColor)
                daysTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                daysTv.visibility = View.VISIBLE
            }

            bindSwitchToggle(switchView, enabled, onToggle)
            row
        } catch (_: Throwable) {
            null
        }
    }

    private fun buildFallbackAlarmRow(
        context: Context,
        timeText: String,
        amPmText: String,
        noteText: String,
        enabled: Boolean,
        is24Hour: Boolean,
        timeColor: Int,
        infoColor: Int,
        onToggle: (Boolean) -> Unit,
        onRowClick: () -> Unit
    ): View {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            setPadding(dp(context, 18), dp(context, 12), dp(context, 18), dp(context, 12))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            setOnClickListener { onRowClick() }
        }
        val textCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(context, 12)
            }
        }
        val timeLine = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.BOTTOM
        }
        if (!is24Hour && amPmText.isNotEmpty()) {
            timeLine.addView(TextView(context).apply {
                text = amPmText
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTextColor(timeColor)
                setPadding(0, 0, dp(context, 4), dp(context, 3))
            })
        }
        timeLine.addView(TextView(context).apply {
            text = timeText
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
            setTextColor(timeColor)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        })
        val noteTv = TextView(context).apply {
            text = noteText
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(infoColor)
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(context, 2)
            }
        }
        textCol.addView(timeLine)
        textCol.addView(noteTv)

        val toggle = Switch(context)
        bindSwitchToggle(toggle, enabled, onToggle)

        row.addView(textCol)
        row.addView(toggle)
        return row
    }

    private fun bindSwitchToggle(
        switchView: CompoundButton,
        enabled: Boolean,
        onToggle: (Boolean) -> Unit
    ) {
        switchView.setOnCheckedChangeListener(null)
        val performMethod = findMethod(
            switchView.javaClass,
            "setOnPerformCheckedChangeListener",
            CompoundButton.OnCheckedChangeListener::class.java
        )
        try {
            performMethod?.invoke(switchView, null)
        } catch (_: Throwable) {
            // Ignore
        }
        switchView.isChecked = enabled
        val listener = CompoundButton.OnCheckedChangeListener { _, isChecked ->
            onToggle(isChecked)
        }
        if (performMethod != null) {
            try {
                performMethod.invoke(switchView, listener)
                return
            } catch (_: Throwable) {
                // Fall back to standard listener
            }
        }
        switchView.setOnCheckedChangeListener(listener)
    }

    private fun handleAlarmToggle(
        fragment: Any,
        state: FragmentState,
        item: ManagedAlarmSummaryItem,
        checked: Boolean,
        logError: (String, Throwable?) -> Unit
    ) {
        val rawAlarm = state.rawAlarmsById[item.id] ?: return
        try {
            val updateMethod = findMethod(
                fragment.javaClass,
                "updateAlarm",
                Boolean::class.javaPrimitiveType!!,
                rawAlarm.javaClass
            ) ?: fragment.javaClass.declaredMethods.firstOrNull { m ->
                m.name == "updateAlarm" &&
                    m.parameterCount == 2 &&
                    m.parameterTypes[0] == Boolean::class.javaPrimitiveType
            }?.also { it.isAccessible = true } ?: return
            updateMethod.invoke(fragment, checked, rawAlarm)

            try {
                findMethod(fragment.javaClass, "setNextAlertTime")?.invoke(fragment)
            } catch (_: Throwable) {
                // Non-fatal
            }

            state.managedItems = state.managedItems.map { existing ->
                if (existing.id == item.id) existing.copy(enabled = checked) else existing
            }
            val bannerState = formatManagedBannerState(state.managedItems)
            val context = extractFragmentContext(fragment)
            if (context != null) {
                val (badgeBg, badgeFg) = resolveBadgeColors(bannerState.badgeKind, isNightMode(context))
                state.badgeView?.apply {
                    text = bannerState.badgeText
                    setTextColor(badgeFg)
                    background = createRoundedDrawable(badgeBg, dp(context, 10).toFloat())
                }
            }
        } catch (t: Throwable) {
            logError("DeskClock inline alarm toggle failed: ${t.message}", t)
        }
    }

    private fun formatDisplayTime(hour: Int, minutes: Int, is24Hour: Boolean): Pair<String, String> {
        if (is24Hour) return formatTime24(hour, minutes) to ""
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minutes)
        }
        val formatted = DateFormat.format("hh:mm", cal).toString()
        val amPm = if (cal.get(Calendar.AM_PM) == Calendar.AM) "上午" else "下午"
        return formatted to amPm
    }

    private fun queryIs24HourMode(context: Context, classLoader: ClassLoader): Boolean {
        if (!cached24HourMethodResolved) {
            cached24HourMethod = runCatching {
                classLoader.loadClass(ALARM_HELPER_CLASS).getMethod("get24HourMode")
            }.getOrNull()
            cached24HourMethodResolved = true
        }
        val method = cached24HourMethod
        if (method != null) {
            val result = runCatching { method.invoke(null) as? Boolean }.getOrNull()
            if (result != null) return result
        }
        return DateFormat.is24HourFormat(context)
    }

    private fun syncCardHorizontalMargins(fragment: Any, card: View, context: Context) {
        val lp = card.layoutParams as? ViewGroup.MarginLayoutParams ?: return
        val listView = readFieldValue(fragment, "mAlarmLv") as? View
        val defaultMargin = dp(context, 12)
        val start = listView?.paddingStart?.takeIf { it > 0 } ?: defaultMargin
        val end = listView?.paddingEnd?.takeIf { it > 0 } ?: defaultMargin
        if (lp.marginStart != start || lp.marginEnd != end) {
            lp.marginStart = start
            lp.marginEnd = end
            card.layoutParams = lp
        }
    }

    private fun requestAdsorberEvaluate(fragment: Any) {
        val adsorber = readFieldValue(fragment, "mAdsorber") ?: return
        try {
            findMethod(adsorber.javaClass, "requestEvaluate")?.invoke(adsorber)
        } catch (_: Throwable) {
            // Non-fatal
        }
    }

    private fun resolveBadgeColors(kind: ManagedBannerBadgeKind, night: Boolean): Pair<Int, Int> {
        return when (kind) {
            ManagedBannerBadgeKind.ALL_ENABLED -> if (night) {
                Color.parseColor("#FF1D3D27") to Color.parseColor("#FF4ADE80")
            } else {
                Color.parseColor("#FFE6F4EA") to Color.parseColor("#FF1E7E34")
            }
            ManagedBannerBadgeKind.PARTIAL -> if (night) {
                Color.parseColor("#FF362814") to Color.parseColor("#FFF5B94C")
            } else {
                Color.parseColor("#FFFFF4E2") to Color.parseColor("#FFB45309")
            }
            ManagedBannerBadgeKind.ALL_DISABLED -> if (night) {
                Color.argb(26, 255, 255, 255) to Color.argb(153, 255, 255, 255)
            } else {
                Color.argb(15, 0, 0, 0) to Color.parseColor("#FF6B7280")
            }
        }
    }

    private fun createCardBackground(context: Context, night: Boolean): Drawable {
        val bgId = resolveResId(context, "alarm_item_background", "drawable")
        if (bgId != 0) {
            try {
                val drawable = context.getDrawable(bgId)
                if (drawable != null) return drawable.mutate()
            } catch (_: Throwable) {
                // Fall back to generated rounded background
            }
        }
        return createRoundedDrawable(
            if (night) Color.parseColor("#FF242424") else Color.WHITE,
            dp(context, 18).toFloat()
        )
    }

    private fun createRoundedDrawable(color: Int, radiusPx: Float): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(color)
        }
    }

    private fun resolveColor(context: Context, name: String, fallback: Int): Int {
        val id = resolveResId(context, name, "color")
        if (id == 0) return fallback
        return try {
            context.getColor(id)
        } catch (_: Throwable) {
            fallback
        }
    }

    private fun resolveResId(context: Context, name: String, defType: String): Int {
        val key = "${context.packageName}:$defType:$name"
        return resIdCache.computeIfAbsent(key) {
            runCatching {
                context.resources.getIdentifier(name, defType, context.packageName)
            }.getOrDefault(0)
        }
    }

    private fun isNightMode(context: Context): Boolean {
        return (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
    }

    private fun dp(context: Context, value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            context.resources.displayMetrics
        ).toInt()
    }

    private fun findMethod(
        clazz: Class<*>,
        name: String,
        vararg paramTypes: Class<*>
    ): Method? {
        val key = buildString(64) {
            append(clazz.name).append('#').append(name)
            for (pt in paramTypes) {
                append(':').append(pt.name)
            }
        }
        methodCache[key]?.let { return it.method }
        val resolved = runCatching {
            clazz.getMethod(name, *paramTypes).apply { isAccessible = true }
        }.getOrNull() ?: run {
            var cur: Class<*>? = clazz
            var found: Method? = null
            while (cur != null && cur != Any::class.java) {
                val m = runCatching {
                    cur.getDeclaredMethod(name, *paramTypes).apply { isAccessible = true }
                }.getOrNull()
                if (m != null) {
                    found = m
                    break
                }
                cur = cur.superclass
            }
            found
        }
        methodCache[key] = MethodSlot(resolved)
        return resolved
    }

    private fun findField(clazz: Class<*>, name: String): Field? {
        val key = "${clazz.name}#$name"
        fieldCache[key]?.let { return it.field }
        var cur: Class<*>? = clazz
        while (cur != null && cur != Any::class.java) {
            try {
                val field = cur.getDeclaredField(name)
                field.isAccessible = true
                fieldCache[key] = FieldSlot(field)
                return field
            } catch (_: NoSuchFieldException) {
                cur = cur.superclass
            }
        }
        fieldCache[key] = FieldSlot(null)
        return null
    }

    private fun readFieldValue(target: Any, name: String): Any? {
        val field = findField(target.javaClass, name) ?: return null
        return try {
            field.get(target)
        } catch (_: Throwable) {
            null
        }
    }

    private fun readIntField(target: Any, name: String, fallback: Int): Int {
        val field = findField(target.javaClass, name) ?: return fallback
        return try {
            field.getInt(target)
        } catch (_: Throwable) {
            fallback
        }
    }

    private fun readBooleanField(target: Any, name: String, fallback: Boolean): Boolean {
        val field = findField(target.javaClass, name) ?: return fallback
        return try {
            field.getBoolean(target)
        } catch (_: Throwable) {
            fallback
        }
    }
}
