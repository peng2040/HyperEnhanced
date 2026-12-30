package com.hyper.enhanced.intentresolver.hook

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ResolveInfo
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.hyper.enhanced.contract.HookHealthState
import com.hyper.enhanced.hookkit.HostConfigStore
import com.hyper.enhanced.hookkit.HostStatusWriter
import com.hyper.enhanced.hookkit.SafeHookGuard
import com.hyper.enhanced.logging.HyperLog
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.ref.WeakReference
import java.lang.reflect.Field
import java.lang.reflect.Method

/**
 * Optional panel UI hooks targeting HyperOS 4 `com.android.intentresolver` (`:chooser` & `:resolver`).
 * Zero hooks are installed unless at least one UI option is enabled by the user.
 */
internal class IntentResolverUiHook(
    private val module: XposedModule,
    private val configStore: HostConfigStore = HostConfigStore(),
    private val statusWriter: HostStatusWriter = HostStatusWriter()
) {

    @Volatile
    private var lastConfig: IntentResolverHookConfig = IntentResolverHookConfig()

    @Volatile
    private var lastConfigReadMs: Long = 0L

    private fun readConfig(forceRefresh: Boolean = false): IntentResolverHookConfig {
        val now = System.currentTimeMillis()
        if (!forceRefresh && now - lastConfigReadMs < CONFIG_CACHE_MS) {
            return lastConfig
        }
        val parsed = runCatching {
            val json = configStore.getHostConfigSnapshot(PKG_INTENT_RESOLVER, includeDeviceProtected = true)
            IntentResolverHookConfig.fromJsonObject(json)
        }.getOrDefault(IntentResolverHookConfig())
        lastConfig = parsed
        lastConfigReadMs = now
        return parsed
    }

    fun onPackageReady(classLoader: ClassLoader) {
        SafeHookGuard.bindUnitStatus(
            unitId = UNIT_UI,
            packageName = PKG_INTENT_RESOLVER,
            statusWriter = statusWriter,
            deviceProtected = true
        )
        val initial = readConfig(forceRefresh = true)
        if (!initial.isUiEffective) {
            writeStatus(HookHealthState.OK, null)
            return
        }

        val errors = ArrayList<String>()
        var installedGroups = 0

        fun register(label: String, action: () -> Boolean) {
            if (runCatching(action).onFailure {
                    HyperLog.w(TAG, "$label install failed: ${it.message}")
                }.getOrDefault(false)
            ) {
                installedGroups++
            } else {
                errors += "$label hook failed"
            }
        }

        register("ApplicationStubImpl") { hookApplicationStubImpl(classLoader) }
        register("ChooserActivityStubImpl") { hookChooserActivityStubImpl(classLoader) }
        register("MiShareManager") { hookMiShareManager(classLoader) }
        register("MiuiChooserGridAdapter") { hookMiuiChooserGridAdapter(classLoader) }
        register("DirectShareRowAdapter") { hookDirectShareRowAdapter(classLoader) }
        register("GroupTargetAdapter") { hookGroupTargetAdapter(classLoader) }
        register("ResolverActivityStubImpl") { hookResolverActivityStubImpl(classLoader) }
        register("MiuiResolverAdapterImpl") { hookMiuiResolverAdapterImpl(classLoader) }
        register("AppResolveRowAdapter") { hookAppResolveRowAdapter(classLoader) }

        when {
            installedGroups == 0 -> writeStatus(
                HookHealthState.FAILED,
                errors.joinToString("; ").ifBlank { "No IntentResolver UI hooks installed" }
            )
            errors.isNotEmpty() -> writeStatus(HookHealthState.PARTIAL, errors.joinToString("; "))
            else -> writeStatus(HookHealthState.OK, null)
        }
    }

    private fun hookApplicationStubImpl(cl: ClassLoader): Boolean {
        val clazz = cl.loadClass("com.android.intentresolver.ApplicationStubImpl")
        var count = 0

        clazz.findMethodOrNull("useAospVersion")?.let { method ->
            hookWithId(method, "intentresolver_ui:aosp_style") { chain ->
                val cfg = readConfig()
                if (cfg.globalEnabled && cfg.masterEnabled && cfg.uiUseAospStyle) {
                    true
                } else {
                    chain.proceed()
                }
            }
            count++
        }

        clazz.findMethodOrNull("compare", ResolveInfo::class.java, ResolveInfo::class.java)?.let { method ->
            hookWithId(method, "intentresolver_ui:compare_pinned") { chain ->
                val cfg = readConfig()
                if (cfg.globalEnabled && cfg.masterEnabled && cfg.uiPinnedPackages.isNotEmpty()) {
                    val pkgA = (chain.getArg(0) as? ResolveInfo)?.activityInfo?.packageName
                    val pkgB = (chain.getArg(1) as? ResolveInfo)?.activityInfo?.packageName
                    val cmp = IntentResolverUiLogic.compareByPinnedPackages(pkgA, pkgB, cfg.uiPinnedPackages)
                    if (cmp != null) return@hookWithId cmp
                }
                chain.proceed()
            }
            count++
        }

        return count > 0
    }

    private fun hookChooserActivityStubImpl(cl: ClassLoader): Boolean {
        val clazz = cl.loadClass("com.android.intentresolver.ChooserActivityStubImpl")
        var count = 0

        clazz.findMethodOrNull("afterConfigureContentView")?.let { method ->
            hookWithId(method, "intentresolver_ui:chooser_after_configure") { chain ->
                val result = chain.proceed()
                runCatching {
                    val cfg = readConfig()
                    if (!cfg.isUiEffective) return@runCatching
                    val stub = chain.thisObject ?: return@runCatching
                    val activity = readField(stub, "mChooserActivity") as? Activity
                    val contentView = readField(stub, "mContentView") as? View ?: return@runCatching

                    if (cfg.uiHideMiShare && activity != null) {
                        val miShareId = activity.resources.getIdentifier("mishare_view", "id", activity.packageName)
                        if (miShareId != 0) {
                            contentView.findViewById<View>(miShareId)?.visibility = View.GONE
                        }
                    }

                    if (cfg.uiShowIntentDebugBanner && activity != null && contentView is ViewGroup) {
                        val request = readField(activity, "mRequest")
                        val targetIntent = request?.let { readField(it, "targetIntent") as? Intent }
                            ?: activity.intent
                        val caller = request?.let { readField(it, "launchedFromPackage") as? String }
                            ?: activity.callingPackage
                        injectDebugBanner(contentView, activity, targetIntent, caller)
                    }
                }.onFailure { HyperLog.w(TAG, "chooser afterConfigureContentView error: ${it.message}") }
                result
            }
            count++
        }

        clazz.declaredMethods.firstOrNull { it.name == "setTapSharePreviewUi" }?.let { method ->
            hookWithId(method, "intentresolver_ui:hide_tap_share") { chain ->
                val cfg = readConfig()
                if (cfg.globalEnabled && cfg.masterEnabled && cfg.uiHideTapShare) {
                    null
                } else {
                    chain.proceed()
                }
            }
            count++
        }

        clazz.findMethodOrNull("supportCollapsedState")?.let { method ->
            hookWithId(method, "intentresolver_ui:chooser_no_collapse") { chain ->
                val cfg = readConfig()
                if (cfg.globalEnabled && cfg.masterEnabled && cfg.uiExpandAllApps) {
                    false
                } else {
                    chain.proceed()
                }
            }
            count++
        }

        return count > 0
    }

    private fun hookMiShareManager(cl: ClassLoader): Boolean {
        val clazz = cl.loadClass("com.android.intentresolver.core.MiShareManager")
        val method = clazz.findMethodOrNull("getFilesToShare", Context::class.java, Intent::class.java)
            ?: return false
        hookWithId(method, "intentresolver_ui:hide_mishare_files") { chain ->
            val cfg = readConfig()
            if (cfg.globalEnabled && cfg.masterEnabled && cfg.uiHideMiShare) {
                null
            } else {
                chain.proceed()
            }
        }
        return true
    }

    private fun hookMiuiChooserGridAdapter(cl: ClassLoader): Boolean {
        val clazz = cl.loadClass("com.android.intentresolver.adapter.MiuiChooserGridAdapter")
        var count = 0

        clazz.findMethodOrNull("getDirectShareRowCount")?.let { method ->
            hookWithId(method, "intentresolver_ui:hide_direct_share_row") { chain ->
                val cfg = readConfig()
                if (cfg.globalEnabled && cfg.masterEnabled && cfg.uiHideDirectShare) {
                    0
                } else {
                    chain.proceed()
                }
            }
            count++
        }

        val taskClass = runCatching {
            cl.loadClass("com.android.intentresolver.adapter.MiuiChooserGridAdapter\$UpdateListTask")
        }.getOrNull()
        taskClass?.findMethodOrNull("onPostExecute", Any::class.java)?.let { method ->
            hookWithId(method, "intentresolver_ui:chooser_pinned_order") { chain ->
                val result = chain.proceed()
                runCatching {
                    val cfg = readConfig()
                    if (!cfg.globalEnabled || !cfg.masterEnabled || cfg.uiPinnedPackages.isEmpty()) return@runCatching
                    val task = chain.thisObject ?: return@runCatching
                    val groupedRef = readField(task, "mGroupedTargets") as? WeakReference<*>
                    @Suppress("UNCHECKED_CAST")
                    val groupedList = groupedRef?.get() as? MutableList<Any> ?: return@runCatching
                    if (groupedList.size <= 1) return@runCatching

                    val reordered = IntentResolverUiLogic.reorderByPinnedPackages(
                        items = groupedList.toList(),
                        pinned = cfg.uiPinnedPackages,
                        packageExtractor = ::extractTargetPackage
                    )
                    if (reordered != groupedList) {
                        groupedList.clear()
                        groupedList.addAll(reordered)
                        val gridRef = readField(task, "mChooserGridAdapter") as? WeakReference<*>
                        val gridAdapter = gridRef?.get()
                        if (gridAdapter != null) {
                            invokeNoArg(gridAdapter, "notifyDataSetChangedSafely")
                        }
                    }
                }.onFailure { HyperLog.w(TAG, "UpdateListTask onPostExecute reorder error: ${it.message}") }
                result
            }
            count++
        }

        return count > 0
    }

    private fun hookDirectShareRowAdapter(cl: ClassLoader): Boolean {
        val clazz = cl.loadClass("com.android.intentresolver.adapter.DirectShareRowAdapter")
        val method = clazz.findMethodOrNull("getItemCount") ?: return false
        hookWithId(method, "intentresolver_ui:hide_direct_share_items") { chain ->
            val cfg = readConfig()
            if (cfg.globalEnabled && cfg.masterEnabled && cfg.uiHideDirectShare) {
                0
            } else {
                chain.proceed()
            }
        }
        return true
    }

    private fun hookGroupTargetAdapter(cl: ClassLoader): Boolean {
        val clazz = cl.loadClass("com.android.intentresolver.adapter.GroupTargetAdapter")
        var count = 0

        clazz.findMethodOrNull("isCollapsedWithOverflow")?.let { method ->
            hookWithId(method, "intentresolver_ui:group_no_collapse") { chain ->
                val cfg = readConfig()
                if (cfg.globalEnabled && cfg.masterEnabled && cfg.uiExpandAllApps) {
                    false
                } else {
                    chain.proceed()
                }
            }
            count++
        }

        clazz.declaredMethods.firstOrNull {
            it.name == "onBindGroupTargetItem" && it.parameterTypes.size == 2
        }?.let { method ->
            hookWithId(method, "intentresolver_ui:group_target_debug_label") { chain ->
                val result = chain.proceed()
                runCatching {
                    val cfg = readConfig()
                    val holder = chain.getArg(0) ?: return@runCatching
                    val textView = readField(holder, "text") as? TextView ?: return@runCatching
                    val itemView = (readField(holder, "itemView") as? View)
                        ?: (readField(holder, "itemview") as? View)
                    val isAllButton = (readField(holder, "mIsAllButton") as? Boolean) == true
                    if (!cfg.globalEnabled || !cfg.masterEnabled || !cfg.uiShowTargetPackageInfo || isAllButton) {
                        clearDebugLongClick(itemView)
                        return@runCatching
                    }
                    val targetInfo = readField(holder, "mBoundInfo") ?: return@runCatching
                    applyTargetDebugInfo(textView, itemView, targetInfo)
                }.onFailure { HyperLog.w(TAG, "onBindGroupTargetItem error: ${it.message}") }
                result
            }
            count++
        }

        return count > 0
    }

    private fun hookResolverActivityStubImpl(cl: ClassLoader): Boolean {
        val clazz = cl.loadClass("com.android.intentresolver.ResolverActivityStubImpl")
        var count = 0

        clazz.findMethodOrNull("canInterceptByMiAppStore", Activity::class.java, Intent::class.java)?.let { method ->
            hookWithId(method, "intentresolver_ui:disable_market_intercept") { chain ->
                val cfg = readConfig()
                if (cfg.globalEnabled && cfg.masterEnabled && cfg.uiDisableMiAppStoreIntercept) {
                    false
                } else {
                    chain.proceed()
                }
            }
            count++
        }

        clazz.findMethodOrNull("maybeAutolaunchActivity")?.let { method ->
            hookWithId(method, "intentresolver_ui:disable_auto_launch") { chain ->
                val cfg = readConfig()
                if (cfg.globalEnabled && cfg.masterEnabled && cfg.uiDisableAutoLaunchSingle) {
                    false
                } else {
                    chain.proceed()
                }
            }
            count++
        }

        clazz.findMethodOrNull("configureContentView")?.let { method ->
            hookWithId(method, "intentresolver_ui:resolver_debug_banner") { chain ->
                val result = chain.proceed()
                runCatching {
                    val cfg = readConfig()
                    if (!cfg.globalEnabled || !cfg.masterEnabled || !cfg.uiShowIntentDebugBanner) return@runCatching
                    val stub = chain.thisObject ?: return@runCatching
                    val activity = readField(stub, "mResolverActivity") as? Activity ?: return@runCatching
                    val contentView = readField(stub, "mContentView") as? ViewGroup ?: return@runCatching
                    val request = readField(activity, "mRequest")
                    val intent = request?.let { readField(it, "intent") as? Intent } ?: activity.intent
                    val caller = activity.callingPackage
                    injectDebugBanner(contentView, activity, intent, caller)
                }.onFailure { HyperLog.w(TAG, "resolver configureContentView error: ${it.message}") }
                result
            }
            count++
        }

        return count > 0
    }

    private fun hookMiuiResolverAdapterImpl(cl: ClassLoader): Boolean {
        val clazz = cl.loadClass("com.android.intentresolver.adapter.MiuiResolverAdapterImpl")
        val method = clazz.declaredMethods.firstOrNull {
            it.name == "onListRebuilt" && it.parameterTypes.size == 1
        } ?: return false
        hookWithId(method, "intentresolver_ui:resolver_on_list_rebuilt") { chain ->
            val result = chain.proceed()
            runCatching {
                val cfg = readConfig()
                if (!cfg.isUiEffective) return@runCatching
                val adapterImpl = chain.thisObject ?: return@runCatching
                val listAdapter = chain.getArg(0)
                @Suppress("UNCHECKED_CAST")
                val displayList = listAdapter?.let { readField(it, "mDisplayList") as? MutableList<Any> }
                var changed = false

                // 1. Hide recommend card while restoring its target back into display list so user never loses an app
                if (cfg.uiHideResolverRecommend) {
                    val recommendView = readField(adapterImpl, "mRecommendView")
                    if (recommendView != null) {
                        val recommendTarget = readField(recommendView, "recommendTarget")
                        if (recommendTarget != null && displayList != null) {
                            val targetPkg = extractTargetPackage(recommendTarget)
                            val alreadyPresent = targetPkg != null && displayList.any {
                                extractTargetPackage(it) == targetPkg
                            }
                            if (!alreadyPresent) {
                                displayList.add(0, recommendTarget)
                                changed = true
                            }
                        }
                        writeField(recommendView, "recommendTarget", null)
                        (readField(recommendView, "recommend") as? View)?.visibility = View.GONE
                    }
                }

                // 2. Always expand collapsed resolver list (international ROM)
                if (cfg.uiExpandAllApps) {
                    val collapsed = readField(adapterImpl, "mCollapsedList")
                    if (collapsed != null) {
                        writeField(adapterImpl, "mMoreButtonClicked", true)
                        writeField(adapterImpl, "mCollapsedList", null)
                        writeField(adapterImpl, "mMoreButtonTarget", null)
                        changed = true
                    }
                }

                // 3. Apply user pinned ordering to displayList (and collapsedList if still active)
                if (cfg.uiPinnedPackages.isNotEmpty()) {
                    if (displayList != null && displayList.size > 1) {
                        val reordered = IntentResolverUiLogic.reorderByPinnedPackages(
                            items = displayList.toList(),
                            pinned = cfg.uiPinnedPackages,
                            packageExtractor = ::extractTargetPackage
                        )
                        if (reordered != displayList) {
                            displayList.clear()
                            displayList.addAll(reordered)
                            changed = true
                        }
                    }
                    @Suppress("UNCHECKED_CAST")
                    val collapsedList = readField(adapterImpl, "mCollapsedList") as? MutableList<Any>
                    val moreTarget = readField(adapterImpl, "mMoreButtonTarget")
                    if (collapsedList != null && collapsedList.size > 1) {
                        val hasMoreAtEnd = moreTarget != null && collapsedList.lastOrNull() === moreTarget
                        val sortable = if (hasMoreAtEnd) collapsedList.dropLast(1) else collapsedList.toList()
                        val reordered = IntentResolverUiLogic.reorderByPinnedPackages(
                            items = sortable,
                            pinned = cfg.uiPinnedPackages,
                            packageExtractor = ::extractTargetPackage
                        )
                        if (reordered != sortable) {
                            collapsedList.clear()
                            collapsedList.addAll(reordered)
                            if (hasMoreAtEnd && moreTarget != null) {
                                collapsedList.add(moreTarget)
                            }
                            changed = true
                        }
                    }
                }

                if (changed) {
                    val rowAdapter = readField(adapterImpl, "mAppResolveRowAdapter")
                    if (rowAdapter != null) {
                        invokeNoArg(rowAdapter, "notifyDataSetChanged")
                    }
                }
            }.onFailure { HyperLog.w(TAG, "onListRebuilt error: ${it.message}") }
            result
        }
        return true
    }

    private fun hookAppResolveRowAdapter(cl: ClassLoader): Boolean {
        val clazz = cl.loadClass("com.android.intentresolver.adapter.AppResolveRowAdapter")
        val method = clazz.declaredMethods.firstOrNull {
            it.name == "onBindViewHolder" && it.parameterTypes.size == 2
        } ?: return false
        hookWithId(method, "intentresolver_ui:resolver_target_debug_label") { chain ->
            val result = chain.proceed()
            runCatching {
                val cfg = readConfig()
                val adapter = chain.thisObject ?: return@runCatching
                val holder = chain.getArg(0) ?: return@runCatching
                val pos = (chain.getArg(1) as? Int) ?: return@runCatching
                val textView = readField(holder, "text") as? TextView ?: return@runCatching
                val itemView = (readField(holder, "itemview") as? View)
                    ?: (readField(holder, "itemView") as? View)
                if (!cfg.globalEnabled || !cfg.masterEnabled || !cfg.uiShowTargetPackageInfo) {
                    clearDebugLongClick(itemView)
                    return@runCatching
                }
                val impl = readField(adapter, "mMiuiResolverAdapterImpl") ?: return@runCatching
                val list = (readField(impl, "mCollapsedList") as? List<*>)
                    ?: (readField(impl, "mResolverListAdapter")?.let { readField(it, "mDisplayList") as? List<*> })
                    ?: return@runCatching
                if (pos < 0 || pos >= list.size) return@runCatching
                val targetInfo = list[pos] ?: return@runCatching
                applyTargetDebugInfo(textView, itemView, targetInfo)
            }.onFailure { HyperLog.w(TAG, "AppResolveRowAdapter onBindViewHolder error: ${it.message}") }
            result
        }
        return true
    }

    private fun applyTargetDebugInfo(textView: TextView, itemView: View?, targetInfo: Any) {
        val resolveInfo = extractResolveInfo(targetInfo) ?: return
        val pkg = resolveInfo.activityInfo?.packageName
        val activityName = resolveInfo.activityInfo?.name
        if (pkg.isNullOrBlank()) return
        val original = textView.text?.toString().orEmpty()
        val formatted = IntentResolverUiLogic.formatTargetDebugLabel(original, pkg, activityName)
        textView.maxLines = 3
        textView.ellipsize = TextUtils.TruncateAt.MIDDLE
        textView.text = formatted
        if (itemView != null) {
            val copyValue = if (!activityName.isNullOrBlank()) "$pkg/$activityName" else pkg
            itemView.setTag(TAG_DEBUG_LONG_CLICK_KEY, true)
            itemView.setOnLongClickListener { view ->
                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                copyToClipboard(view.context, "Target Component", copyValue)
                Toast.makeText(view.context, "已复制: $copyValue", Toast.LENGTH_SHORT).show()
                true
            }
        }
    }

    private fun clearDebugLongClick(itemView: View?) {
        if (itemView != null && itemView.getTag(TAG_DEBUG_LONG_CLICK_KEY) == true) {
            itemView.setOnLongClickListener(null)
            itemView.isLongClickable = false
            itemView.setTag(TAG_DEBUG_LONG_CLICK_KEY, false)
        }
    }

    private fun injectDebugBanner(
        container: ViewGroup,
        context: Context,
        intent: Intent?,
        callerPackage: String?
    ) {
        val existing = container.findViewWithTag<View>(DEBUG_BANNER_TAG)
        val summary = IntentResolverUiLogic.formatIntentDebugSummary(
            action = intent?.action,
            scheme = intent?.scheme,
            dataUri = intent?.dataString,
            mimeType = intent?.type,
            callerPackage = callerPackage,
            flags = intent?.flags ?: 0
        )
        val banner = (existing as? TextView) ?: TextView(context).apply {
            tag = DEBUG_BANNER_TAG
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTextColor(Color.parseColor("#E6EAF2"))
            maxLines = 5
            ellipsize = TextUtils.TruncateAt.END
            val padH = dp(context, 12)
            val padV = dp(context, 8)
            setPadding(padH, padV, padH, padV)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(context, 10).toFloat()
                setColor(Color.parseColor("#D920252E"))
                setStroke(1, Color.parseColor("#33FFFFFF"))
            }
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                val m = dp(context, 10)
                setMargins(m, dp(context, 6), m, dp(context, 4))
            }
            layoutParams = lp
        }
        banner.text = "$summary\n(点击复制完整信息)"
        banner.setOnClickListener {
            copyToClipboard(context, "Intent Debug Info", summary)
            Toast.makeText(context, "已复制 Intent 调试信息", Toast.LENGTH_SHORT).show()
        }
        if (existing == null) {
            if (container is LinearLayout) {
                container.addView(banner, 0)
            } else {
                container.addView(banner)
            }
        }
    }

    private fun copyToClipboard(context: Context, label: String, text: String) {
        runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText(label, text))
        }
    }

    private fun extractResolveInfo(targetInfo: Any): ResolveInfo? {
        (readField(targetInfo, "mResolveInfo") as? ResolveInfo)?.let { return it }
        val method = targetInfo.javaClass.findMethodOrNull("getResolveInfo") ?: return null
        return runCatching { method.invoke(targetInfo) as? ResolveInfo }.getOrNull()
    }

    private fun extractTargetPackage(targetInfo: Any): String? {
        return extractResolveInfo(targetInfo)?.activityInfo?.packageName
    }

    private fun hookWithId(
        method: Method,
        id: String,
        interceptor: (XposedInterface.Chain) -> Any?
    ) {
        val builder = module.hook(method)
        if (module.apiVersion >= 102) builder.setId(id)
        builder.intercept(interceptor)
    }

    private fun readField(target: Any, name: String): Any? {
        val field = findField(target.javaClass, name) ?: return null
        return runCatching { field.get(target) }.getOrNull()
    }

    private fun writeField(target: Any, name: String, value: Any?) {
        val field = findField(target.javaClass, name) ?: return
        runCatching { field.set(target, value) }
    }

    private fun findField(clazz: Class<*>, name: String): Field? {
        var cur: Class<*>? = clazz
        while (cur != null && cur != Any::class.java) {
            runCatching {
                return cur.getDeclaredField(name).apply { isAccessible = true }
            }
            cur = cur.superclass
        }
        return null
    }

    private fun Class<*>.findMethodOrNull(name: String, vararg params: Class<*>): Method? {
        return runCatching { getDeclaredMethod(name, *params) }.getOrNull()
    }

    private fun invokeNoArg(target: Any, methodName: String) {
        val method = target.javaClass.findMethodOrNull(methodName) ?: return
        runCatching { method.invoke(target) }
    }

    private fun dp(context: Context, value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            context.resources.displayMetrics
        ).toInt()
    }

    private fun writeStatus(state: HookHealthState, error: String?) {
        runCatching {
            statusWriter.writeUnitStatus(
                packageName = PKG_INTENT_RESOLVER,
                unitId = UNIT_UI,
                state = state,
                error = error
            )
        }
    }

    companion object {
        const val TAG = "IntentResolver"
        const val PKG_INTENT_RESOLVER = "com.android.intentresolver"
        const val UNIT_UI = "intentresolver_ui"
        private const val DEBUG_BANNER_TAG = "hyper_enhanced_intent_debug_banner"
        private const val TAG_DEBUG_LONG_CLICK_KEY = 0x5f484549 // "HEI"
        private const val CONFIG_CACHE_MS = 1_500L
    }
}
