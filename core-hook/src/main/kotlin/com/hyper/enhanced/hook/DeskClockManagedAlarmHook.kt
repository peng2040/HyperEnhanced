package com.hyper.enhanced.hook

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.RelativeLayout
import android.widget.TextView
import io.github.libxposed.api.XposedModule
import java.lang.ref.WeakReference
import java.lang.reflect.Field
import java.util.Collections
import java.util.Locale
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap

internal data class ManagedAlarmSummaryItem(
    val id: Int,
    val externalId: Int,
    val hour: Int,
    val minutes: Int,
    val enabled: Boolean,
    val label: String
)

internal object DeskClockManagedAlarmHook {

    const val EXTERNAL_ID_MORNING = 910401
    const val EXTERNAL_ID_NOON = 910402
    val MANAGED_EXTERNAL_IDS: Set<Int> = setOf(EXTERNAL_ID_MORNING, EXTERNAL_ID_NOON)

    private const val ALARM_URI_STRING = "content://com.android.deskclock/alarm"
    private const val ALARM_FRAGMENT_CLASS = "com.android.deskclock.alarm.AlarmClockFragment"
    private const val ALARM_ADAPTER_CLASS = "com.android.deskclock.alarm.AlarmAdapter"
    private const val TAG_BANNER = "he_managed_alarm_banner"
    private const val TAG_BADGE = "he_managed_badge"

    private const val TYPE_TITLE = 1
    private const val TYPE_NORMAL_ALARM = 3
    private const val ID_NORMAL_ALARM_TITLE = -2

    private data class FragmentState(
        var expanded: Boolean = false,
        var rawBeans: List<Any> = emptyList(),
        var managedItems: List<ManagedAlarmSummaryItem> = emptyList(),
        var bannerView: View? = null,
        var badgeView: TextView? = null,
        var summaryView: TextView? = null,
        var toggleView: TextView? = null
    )

    private data class AdapterState(
        var fragmentRef: WeakReference<Any> = WeakReference(null),
        var isInternalRefresh: Boolean = false
    )

    private val fragmentStates = Collections.synchronizedMap(WeakHashMap<Any, FragmentState>())
    private val adapterStates = Collections.synchronizedMap(WeakHashMap<Any, AdapterState>())
    private val managedExternalIdByAlarmId = ConcurrentHashMap<Int, Int>()
    private val fieldCache = ConcurrentHashMap<String, Field>()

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

    internal fun formatManagedBannerSummary(
        items: List<ManagedAlarmSummaryItem>,
        @Suppress("UNUSED_PARAMETER") expanded: Boolean
    ): Pair<String, String> {
        if (items.isEmpty()) return "" to ""
        val sorted = sortManagedAlarmItems(items)
        val enabledCount = sorted.count { it.enabled }
        val badgeText = if (enabledCount > 0) {
            "$enabledCount/${sorted.size} 已开启"
        } else {
            "${sorted.size} 个未开启"
        }
        val mixed = enabledCount in 1 until sorted.size
        val parts = sorted.map { item ->
            val slotName = when (item.externalId) {
                EXTERNAL_ID_MORNING -> "早课"
                EXTERNAL_ID_NOON -> "午休"
                else -> item.label.trim().ifBlank { "闹钟" }
            }
            val timeText = String.format(Locale.US, "%02d:%02d", item.hour, item.minutes)
            if (mixed) {
                val stateLabel = if (item.enabled) "已开" else "未开"
                "$slotName $timeText($stateLabel)"
            } else {
                "$slotName $timeText"
            }
        }
        val summaryText = if (enabledCount == 0) {
            "${parts.joinToString(" · ")} · 当前未开启"
        } else {
            parts.joinToString(" · ")
        }
        return badgeText to summaryText
    }

    internal fun <T> partitionAlarmItems(
        items: List<T>,
        expanded: Boolean,
        typeOf: (T) -> Int,
        idOf: (T) -> Int,
        isManaged: (T) -> Boolean
    ): List<T> {
        val managedNormal = items.filter { typeOf(it) == TYPE_NORMAL_ALARM && isManaged(it) }
        if (managedNormal.isEmpty()) return items
        if (!expanded) {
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
        val result = ArrayList<T>(items.size)
        var insertedManaged = false
        for (item in items) {
            val type = typeOf(item)
            if (type == TYPE_NORMAL_ALARM && isManaged(item)) continue
            if (type == TYPE_NORMAL_ALARM && !insertedManaged) {
                result.addAll(managedNormal)
                insertedManaged = true
            }
            result.add(item)
        }
        if (!insertedManaged) {
            result.addAll(managedNormal)
        }
        return result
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
        runCatching {
            val fragmentClass = classLoader.loadClass(ALARM_FRAGMENT_CLASS)
            val adapterClass = classLoader.loadClass(ALARM_ADAPTER_CLASS)

            // Hook AlarmClockFragment.updateLayout(View) to link fragment <-> adapter early
            runCatching {
                val updateLayoutMethod = fragmentClass.getDeclaredMethod("updateLayout", View::class.java)
                module.hook(updateLayoutMethod).intercept { chain ->
                    val res = chain.proceed()
                    val fragment = chain.thisObject
                    if (fragment != null) {
                        linkFragmentAndAdapter(fragment)
                    }
                    res
                }
                hookedCount++
                logInfo("Hooked $ALARM_FRAGMENT_CLASS.updateLayout")
            }.onFailure { t ->
                logError("Failed to hook $ALARM_FRAGMENT_CLASS.updateLayout: ${t.message}", t)
            }

            // Hook AlarmClockFragment.onAlarmLoaded(List)
            val onAlarmLoadedMethod = fragmentClass.getDeclaredMethod("onAlarmLoaded", List::class.java)
            module.hook(onAlarmLoadedMethod).intercept { chain ->
                val fragment = chain.thisObject
                if (fragment != null) {
                    linkFragmentAndAdapter(fragment)
                    if (isFeatureEnabled()) {
                        extractFragmentContext(fragment)?.let(::refreshManagedAlarmIds)
                    }
                }
                val res = chain.proceed()
                if (fragment != null) {
                    runCatching {
                        updateFragmentBanner(
                            fragment = fragment,
                            enabled = isFeatureEnabled(),
                            onOpenAlarmControl = onOpenAlarmControl,
                            logError = logError
                        )
                    }.onFailure { t ->
                        logError("DeskClock banner update after onAlarmLoaded failed: ${t.message}", t)
                    }
                }
                res
            }
            hookedCount++
            logInfo("Hooked $ALARM_FRAGMENT_CLASS.onAlarmLoaded")

            // Hook AlarmClockFragment.onAlarmChanged(Boolean)
            val onAlarmChangedMethod = fragmentClass.getDeclaredMethod(
                "onAlarmChanged",
                java.lang.Boolean::class.java
            )
            module.hook(onAlarmChangedMethod).intercept { chain ->
                val fragment = chain.thisObject
                if (fragment != null) {
                    linkFragmentAndAdapter(fragment)
                    if (isFeatureEnabled()) {
                        extractFragmentContext(fragment)?.let(::refreshManagedAlarmIds)
                    }
                }
                val res = chain.proceed()
                if (fragment != null) {
                    runCatching {
                        updateFragmentBanner(
                            fragment = fragment,
                            enabled = isFeatureEnabled(),
                            onOpenAlarmControl = onOpenAlarmControl,
                            logError = logError
                        )
                    }.onFailure { t ->
                        logError("DeskClock banner update after onAlarmChanged failed: ${t.message}", t)
                    }
                }
                res
            }
            hookedCount++
            logInfo("Hooked $ALARM_FRAGMENT_CLASS.onAlarmChanged")

            // Hook AlarmClockFragment.updateBlankPage()
            val updateBlankPageMethod = fragmentClass.getDeclaredMethod("updateBlankPage")
            module.hook(updateBlankPageMethod).intercept { chain ->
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
            hookedCount++
            logInfo("Hooked $ALARM_FRAGMENT_CLASS.updateBlankPage")

            // Hook AlarmAdapter.initData(List)
            val initDataMethod = adapterClass.getDeclaredMethod("initData", List::class.java)
            module.hook(initDataMethod).intercept { chain ->
                val adapter = chain.thisObject
                val rawArg = chain.args.firstOrNull() as? List<*>
                if (adapter == null || rawArg == null || !isFeatureEnabled()) {
                    return@intercept chain.proceed()
                }
                val rawBeans = rawArg.filterNotNull()
                val adapterState = synchronized(adapterStates) {
                    adapterStates.getOrPut(adapter) { AdapterState() }
                }
                val fragment = adapterState.fragmentRef.get()
                val context = readFieldValue(adapter, "mContext") as? Context
                    ?: fragment?.let(::extractFragmentContext)
                if (context != null) {
                    refreshManagedAlarmIds(context)
                }

                val managedItems = extractManagedItems(rawBeans)
                val expanded = if (fragment != null) {
                    val fragState = getFragmentState(fragment)
                    if (!adapterState.isInternalRefresh) {
                        fragState.rawBeans = rawBeans
                    }
                    fragState.managedItems = managedItems
                    fragState.expanded
                } else {
                    false
                }

                val filtered = partitionAlarmItems(
                    items = rawBeans,
                    expanded = expanded,
                    typeOf = { readIntField(it, "type", -999) },
                    idOf = { readIntField(it, "id", 0) },
                    isManaged = { bean ->
                        val alarm = readFieldValue(bean, "alarm") ?: return@partitionAlarmItems false
                        val alarmId = readIntField(alarm, "id", -1)
                        managedExternalIdByAlarmId.containsKey(alarmId)
                    }
                )
                chain.proceed(arrayOf<Any?>(filtered))
            }
            hookedCount++
            logInfo("Hooked $ALARM_ADAPTER_CLASS.initData")

            // Hook AlarmAdapter.onBindViewHolder(RecyclerView.ViewHolder, int) (2-arg overload only)
            val onBindMethod = adapterClass.declaredMethods.firstOrNull { method ->
                method.name == "onBindViewHolder" &&
                    method.parameterCount == 2 &&
                    method.parameterTypes[1] == Int::class.javaPrimitiveType
            } ?: throw NoSuchMethodException("$ALARM_ADAPTER_CLASS.onBindViewHolder(ViewHolder, int)")
            module.hook(onBindMethod).intercept { chain ->
                val res = chain.proceed()
                val adapter = chain.thisObject ?: return@intercept res
                val holder = chain.args.getOrNull(0) ?: return@intercept res
                val position = chain.args.getOrNull(1) as? Int ?: return@intercept res
                if (!holder.javaClass.name.contains("AlarmViewHolder")) return@intercept res
                runCatching {
                    bindManagedBadge(
                        adapter = adapter,
                        holder = holder,
                        position = position,
                        enabled = isFeatureEnabled(),
                        onOpenAlarmControl = onOpenAlarmControl
                    )
                }.onFailure { t ->
                    logError("DeskClock badge bind failed: ${t.message}", t)
                }
                res
            }
            hookedCount++
            logInfo("Hooked $ALARM_ADAPTER_CLASS.onBindViewHolder")
        }.onFailure { t ->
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
        runCatching {
            val getContext = fragment.javaClass.getMethod("getContext")
            val ctx = getContext.invoke(fragment) as? Context
            if (ctx != null) return ctx
        }
        return readFieldValue(fragment, "mActivity") as? Context
    }

    private fun refreshManagedAlarmIds(context: Context) {
        runCatching {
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
            managedExternalIdByAlarmId.clear()
            managedExternalIdByAlarmId.putAll(next)
        }
    }

    private fun extractManagedItems(rawBeans: List<Any>): List<ManagedAlarmSummaryItem> {
        if (managedExternalIdByAlarmId.isEmpty()) return emptyList()
        val items = ArrayList<ManagedAlarmSummaryItem>()
        for (bean in rawBeans) {
            if (readIntField(bean, "type", -999) != TYPE_NORMAL_ALARM) continue
            val alarm = readFieldValue(bean, "alarm") ?: continue
            val alarmId = readIntField(alarm, "id", -1)
            val extId = managedExternalIdByAlarmId[alarmId] ?: continue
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
        }
        return sortManagedAlarmItems(items)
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
        onOpenAlarmControl: (Context) -> Unit,
        logError: (String, Throwable?) -> Unit
    ) {
        val state = getFragmentState(fragment)
        if (!enabled || state.managedItems.isEmpty()) {
            state.bannerView?.visibility = View.GONE
            (state.bannerView?.parent as? View)?.requestLayout()
            return
        }
        val context = extractFragmentContext(fragment) ?: return
        val headerWrapper = findHeaderWrapper(fragment, context) ?: return
        val banner = ensureBannerView(
            fragment = fragment,
            state = state,
            context = context,
            headerWrapper = headerWrapper,
            onOpenAlarmControl = onOpenAlarmControl,
            logError = logError
        )
        syncBannerHorizontalMargins(fragment, banner, context)
        val (badgeText, summaryText) = formatManagedBannerSummary(state.managedItems, state.expanded)
        state.badgeView?.text = badgeText
        state.summaryView?.text = summaryText
        state.toggleView?.text = if (state.expanded) "收起 ▴" else "展开 ▾"
        banner.visibility = View.VISIBLE
        banner.requestLayout()
        headerWrapper.requestLayout()
        requestAdsorberEvaluate(fragment)
    }

    private fun findHeaderWrapper(fragment: Any, context: Context): ViewGroup? {
        val rootView = readFieldValue(fragment, "mRootView") as? View
        if (rootView != null) {
            val wrapperId = context.resources.getIdentifier(
                "alarm_header_wrapper",
                "id",
                context.packageName
            )
            if (wrapperId != 0) {
                val found = rootView.findViewById<View>(wrapperId) as? ViewGroup
                if (found != null) return found
            }
        }
        val scrollView = readFieldValue(fragment, "mAlarmScrollView") as? View
        return scrollView?.parent as? ViewGroup
    }

    private fun ensureBannerView(
        fragment: Any,
        state: FragmentState,
        context: Context,
        headerWrapper: ViewGroup,
        onOpenAlarmControl: (Context) -> Unit,
        logError: (String, Throwable?) -> Unit
    ): View {
        val existing = headerWrapper.findViewWithTag<View>(TAG_BANNER)
        if (existing != null && existing === state.bannerView) {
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
        val chipBgColor = Color.argb(
            if (night) 48 else 28,
            Color.red(accentColor),
            Color.green(accentColor),
            Color.blue(accentColor)
        )

        val card = LinearLayout(context).apply {
            tag = TAG_BANNER
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            setPadding(dp(context, 16), dp(context, 12), dp(context, 16), dp(context, 12))
            background = createCardBackground(context, night)
            elevation = 0f
        }

        val leftCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(context, 10)
            }
        }

        val titleRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val titleTv = TextView(context).apply {
            text = "HyperEnhanced 托管闹钟"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setTextColor(primaryTextColor)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
        }

        val badgeTv = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTextColor(accentColor)
            setTypeface(typeface, Typeface.BOLD)
            isSingleLine = true
            setPadding(dp(context, 7), dp(context, 2), dp(context, 7), dp(context, 2))
            background = createRoundedDrawable(chipBgColor, dp(context, 10).toFloat())
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = dp(context, 8)
            }
        }

        titleRow.addView(titleTv)
        titleRow.addView(badgeTv)

        val summaryTv = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(secondaryTextColor)
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(context, 3)
            }
        }

        leftCol.addView(titleRow)
        leftCol.addView(summaryTv)

        val rightRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val manageBtn = TextView(context).apply {
            text = "管理"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(accentColor)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            isSingleLine = true
            isClickable = true
            isFocusable = true
            setPadding(dp(context, 10), dp(context, 5), dp(context, 10), dp(context, 5))
            background = createRoundedDrawable(chipBgColor, dp(context, 12).toFloat())
            setOnClickListener {
                onOpenAlarmControl(it.context)
            }
        }

        val toggleTv = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(secondaryTextColor)
            isSingleLine = true
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = dp(context, 8)
            }
        }

        rightRow.addView(manageBtn)
        rightRow.addView(toggleTv)

        card.addView(leftCol)
        card.addView(rightRow)

        card.setOnClickListener {
            runCatching {
                toggleFragmentExpanded(fragment)
            }.onFailure { t ->
                logError("DeskClock toggle managed alarms failed: ${t.message}", t)
            }
        }

        val params = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            val hMargin = dp(context, 12)
            marginStart = hMargin
            marginEnd = hMargin
            bottomMargin = dp(context, 10)
        }
        headerWrapper.addView(card, params)
        state.bannerView = card
        state.badgeView = badgeTv
        state.summaryView = summaryTv
        state.toggleView = toggleTv
        return card
    }

    private fun syncBannerHorizontalMargins(fragment: Any, banner: View, context: Context) {
        val lp = banner.layoutParams as? ViewGroup.MarginLayoutParams ?: return
        val listView = readFieldValue(fragment, "mAlarmLv") as? View
        val defaultMargin = dp(context, 12)
        val start = listView?.paddingStart?.takeIf { it > 0 } ?: defaultMargin
        val end = listView?.paddingEnd?.takeIf { it > 0 } ?: defaultMargin
        if (lp.marginStart != start || lp.marginEnd != end) {
            lp.marginStart = start
            lp.marginEnd = end
            banner.layoutParams = lp
        }
    }

    private fun toggleFragmentExpanded(fragment: Any) {
        val state = getFragmentState(fragment)
        state.expanded = !state.expanded
        val adapter = readFieldValue(fragment, "mAlarmAdapter")
        if (adapter != null && state.rawBeans.isNotEmpty()) {
            val adapterState = synchronized(adapterStates) {
                adapterStates.getOrPut(adapter) { AdapterState(WeakReference(fragment)) }
            }
            adapterState.isInternalRefresh = true
            try {
                val initData = adapter.javaClass.getMethod("initData", List::class.java)
                initData.invoke(adapter, state.rawBeans)
            } finally {
                adapterState.isInternalRefresh = false
            }
            val notify = adapter.javaClass.getMethod("notifyDataSetChanged")
            notify.invoke(adapter)
        }
        val (badgeText, summaryText) = formatManagedBannerSummary(state.managedItems, state.expanded)
        state.badgeView?.text = badgeText
        state.summaryView?.text = summaryText
        state.toggleView?.text = if (state.expanded) "收起 ▴" else "展开 ▾"
        runCatching {
            val updateBlank = fragment.javaClass.getDeclaredMethod("updateBlankPage")
            updateBlank.isAccessible = true
            updateBlank.invoke(fragment)
        }
        if (state.managedItems.isNotEmpty()) {
            forceHideBlankPage(fragment)
        }
        requestAdsorberEvaluate(fragment)
    }

    private fun requestAdsorberEvaluate(fragment: Any) {
        val adsorber = readFieldValue(fragment, "mAdsorber") ?: return
        runCatching {
            adsorber.javaClass.getMethod("requestEvaluate").invoke(adsorber)
        }
    }

    private fun bindManagedBadge(
        adapter: Any,
        holder: Any,
        position: Int,
        enabled: Boolean,
        onOpenAlarmControl: (Context) -> Unit
    ) {
        val itemView = readFieldValue(holder, "itemView") as? RelativeLayout ?: return
        val existingBadge = itemView.findViewWithTag<TextView>(TAG_BADGE)
        if (!enabled) {
            existingBadge?.visibility = View.GONE
            return
        }
        val bean = runCatching {
            adapter.javaClass.getMethod("getBean", Int::class.javaPrimitiveType).invoke(adapter, position)
        }.getOrNull()
        val alarm = bean?.let { readFieldValue(it, "alarm") }
        val alarmId = alarm?.let { readIntField(it, "id", -1) } ?: -1
        val isManaged = alarmId >= 0 && managedExternalIdByAlarmId.containsKey(alarmId)
        if (!isManaged) {
            existingBadge?.visibility = View.GONE
            return
        }

        val context = itemView.context
        val badge = existingBadge ?: createItemBadge(context, itemView, onOpenAlarmControl)
        badge.visibility = View.VISIBLE
    }

    private fun createItemBadge(
        context: Context,
        container: RelativeLayout,
        onOpenAlarmControl: (Context) -> Unit
    ): TextView {
        val night = isNightMode(context)
        val accentColor = resolveColor(
            context,
            if (night) "miuix_default_color_primary_dark" else "miuix_default_color_primary_light",
            if (night) Color.parseColor("#FF3482FF") else Color.parseColor("#FF0D84FF")
        )
        val bgColor = Color.argb(
            if (night) 48 else 28,
            Color.red(accentColor),
            Color.green(accentColor),
            Color.blue(accentColor)
        )
        val timeDisplayId = context.resources.getIdentifier("time_display", "id", context.packageName)
        val switchId = context.resources.getIdentifier("clock_onoff", "id", context.packageName)

        val badge = TextView(context).apply {
            tag = TAG_BADGE
            text = "HyperEnhanced 托管"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTextColor(accentColor)
            setTypeface(typeface, Typeface.BOLD)
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
            setPadding(dp(context, 7), dp(context, 2), dp(context, 7), dp(context, 2))
            background = createRoundedDrawable(bgColor, dp(context, 10).toFloat())
            isClickable = true
            isFocusable = true
            setOnClickListener {
                onOpenAlarmControl(it.context)
            }
        }
        val params = RelativeLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            if (timeDisplayId != 0) {
                addRule(RelativeLayout.END_OF, timeDisplayId)
                addRule(RelativeLayout.ALIGN_BASELINE, timeDisplayId)
            }
            if (switchId != 0) {
                addRule(RelativeLayout.START_OF, switchId)
            }
            marginStart = dp(context, 8)
            marginEnd = dp(context, 8)
        }
        container.addView(badge, params)
        return badge
    }

    private fun createCardBackground(context: Context, night: Boolean): android.graphics.drawable.Drawable {
        val bgId = context.resources.getIdentifier("alarm_item_background", "drawable", context.packageName)
        if (bgId != 0) {
            runCatching {
                val drawable = context.getDrawable(bgId)
                if (drawable != null) return drawable.mutate()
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
        val id = context.resources.getIdentifier(name, "color", context.packageName)
        if (id == 0) return fallback
        return runCatching { context.getColor(id) }.getOrDefault(fallback)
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

    private fun findField(clazz: Class<*>, name: String): Field? {
        val key = "${clazz.name}#$name"
        fieldCache[key]?.let { return it }
        var cur: Class<*>? = clazz
        while (cur != null && cur != Any::class.java) {
            try {
                val field = cur.getDeclaredField(name)
                field.isAccessible = true
                fieldCache[key] = field
                return field
            } catch (_: NoSuchFieldException) {
                cur = cur.superclass
            }
        }
        return null
    }

    private fun readFieldValue(target: Any, name: String): Any? {
        return findField(target.javaClass, name)?.let { field ->
            runCatching { field.get(target) }.getOrNull()
        }
    }

    private fun readIntField(target: Any, name: String, fallback: Int): Int {
        return findField(target.javaClass, name)?.let { field ->
            runCatching { field.getInt(target) }.getOrDefault(fallback)
        } ?: fallback
    }

    private fun readBooleanField(target: Any, name: String, fallback: Boolean): Boolean {
        return findField(target.javaClass, name)?.let { field ->
            runCatching { field.getBoolean(target) }.getOrDefault(fallback)
        } ?: fallback
    }
}
