/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * This file is part of XiaomiHelper project
 * Copyright (C) 2025 HowieHChen, howie.dev@outlook.com
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */
package dev.lackluster.mihelper.hook.rules.systemui.statusbar

import android.content.Context
import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.LinearLayout.LayoutParams
import com.hyper.enhanced.systemuiicons.SystemUiIconsConfig
import com.hyper.enhanced.systemuiicons.SystemUiIconsConstants
import com.hyper.enhanced.systemuiicons.SystemUiIconsConstants.IconSlots
import dev.lackluster.mihelper.hook.rules.systemui.compat.CommonClassUtils
import dev.lackluster.mihelper.hook.rules.systemui.compat.FlowCompat
import dev.lackluster.mihelper.hook.rules.systemui.compat.MutableStateFlowCompat
import dev.lackluster.mihelper.hook.rules.systemui.compat.ReflectCompat
import dev.lackluster.mihelper.hook.rules.systemui.compat.SystemUiResources
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Modifier
import java.util.WeakHashMap

/**
 * Port of upstream `LeftContainer.kt`.
 * Hosts selected status bar icons on the left side of the status bar (and optionally lockscreen)
 * with Dynamic Island collision avoidance.
 */
internal class LeftContainerHook(
    private val module: XposedModule,
    private val classLoader: ClassLoader,
    private val classes: CommonClassUtils,
    private val flowCompat: FlowCompat,
    private val configProvider: () -> SystemUiIconsConfig
) {
    private data class StatusBarLeftSnapshot(
        val leftContainer: ViewGroup,
        val islandColliding: Boolean,
        var proxyFlow: MutableStateFlowCompat<List<String>>? = null
    )

    private val leftContainerExtra = ReflectCompat.ExtraStore<ViewGroup>()
    private val leftManagerExtra = ReflectCompat.ExtraStore<Any>()
    private val leftHostExtra = ReflectCompat.ExtraStore<LinearLayout>()
    private val initializedExtra = ReflectCompat.ExtraStore<Boolean>()
    private val islandRectExtra = ReflectCompat.ExtraStore<Rect>()
    private val islandShowingExtra = ReflectCompat.ExtraStore<Boolean>()
    private val needUpdateExtra = ReflectCompat.ExtraStore<Boolean>()
    private val flagLeftExtra = ReflectCompat.ExtraStore<Boolean>()

    private val statusBarLeftMap = WeakHashMap<ViewGroup, StatusBarLeftSnapshot>()
    private val keyguardLeftContainers = WeakHashMap<ViewGroup, Any?>()
    private val leftIconBlockList by lazy { MutableStateFlowCompat<List<String>>(classes, computeLeftBlockList(configProvider())) }

    private val clzMiuiStatusIconContainer by lazy {
        ReflectCompat.loadClassOrNull(classLoader, "com.android.systemui.statusbar.views.MiuiStatusIconContainer")
    }
    private val ctorContainer by lazy {
        ReflectCompat.findFirstConstructor(clzMiuiStatusIconContainer) {
            it.parameterCount == 1 && it.parameterTypes[0] == Context::class.java
        }
    }
    private val metSetIgnoredSlots by lazy {
        ReflectCompat.findFirstMethod(clzMiuiStatusIconContainer) { it.name == "setIgnoredSlots" }
    }

    fun install(): Boolean {
        val initial = configProvider()
        if (!initial.isLeftContainerActive) return false

        var installedAny = false
        val metUpdateLayoutFrom = ReflectCompat.findFirstMethod(clzMiuiStatusIconContainer) { it.name == "updateLayoutFrom" }
        val metSetNeedLimitIcon = ReflectCompat.findFirstMethod(clzMiuiStatusIconContainer) { it.name == "setNeedLimitIcon" }
        val metGetIslandMonitor = ReflectCompat.findFirstMethod(clzMiuiStatusIconContainer) { it.name == "getIslandMonitor" }
        val metSetIslandController = ReflectCompat.findFirstMethod(clzMiuiStatusIconContainer) { it.name == "setIslandController" }
        val metSetAnimatable = ReflectCompat.findFirstMethod(clzMiuiStatusIconContainer) { it.name == "setAnimatable" }
        val metSetAnimatorController = ReflectCompat.findFirstMethod(clzMiuiStatusIconContainer) { it.name == "setAnimatorController" }
        val fldAnimatable = ReflectCompat.findField(clzMiuiStatusIconContainer, "animatable")
        val fldAnimatorController = ReflectCompat.findField(clzMiuiStatusIconContainer, "animatorController")
        val metInitIsland = ReflectCompat.findFirstMethod(
            ReflectCompat.loadClassOrNull(classLoader, "com.android.systemui.statusbar.IslandMonitor")
        ) { it.name == "init" }

        val enumValueOf = ReflectCompat.findFirstMethod(
            ReflectCompat.loadClassOrNull(classLoader, "com.android.systemui.statusbar.phone.StatusBarLocation")
        ) { it.name == "valueOf" && it.parameterCount == 1 && Modifier.isStatic(it.modifiers) }
        val locHome = runCatching { enumValueOf?.invoke(null, "HOME") }.getOrNull()
        val locKeyguard = runCatching { enumValueOf?.invoke(null, "KEYGUARD") }.getOrNull()

        val clzPhoneSb = ReflectCompat.loadClassOrNull(classLoader, "com.android.systemui.statusbar.phone.MiuiPhoneStatusBarView")
        val fldSbIcons = ReflectCompat.findField(clzPhoneSb, "mStatusBarStatusIcons")
        val fldNotifInner = ReflectCompat.findField(clzPhoneSb, "mNotificationIconAreaInner")
        val metBindBlockList = ReflectCompat.findFirstMethod(
            ReflectCompat.loadClassOrNull(
                classLoader,
                "com.android.systemui.statusbar.pipeline.shared.ui.binder.HomeStatusBarIconBlockListBinder"
            )
        ) { it.name == "bind" && it.parameterCount == 4 && Modifier.isStatic(it.modifiers) }

        ReflectCompat.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.pipeline.shared.ui.composable.StatusBarRootKt\$\$ExternalSyntheticLambda3"
        )?.let { cls ->
            val fldDarkDispatcher = ReflectCompat.findFieldByTypeName(cls, "com.android.systemui.plugins.DarkIconDispatcher")
            val fldDarkFactory = ReflectCompat.findFieldByType(cls, {
                it.name.startsWith("com.android.systemui.dagger.DaggerReferenceGlobalRootComponent\$ReferenceSysUIDisplaySubcomponentImpl\$SwitchingProvider")
            })
            val fldSbController = ReflectCompat.findFieldByTypeName(cls, "com.android.systemui.statusbar.phone.ui.StatusBarIconController")
            ReflectCompat.findFirstMethod(cls) { it.name == "invoke" }?.let { method ->
                ReflectCompat.hookMethod(module, method, "systemui-icons:left:root-attach") { chain ->
                    val ori = chain.proceed()
                    val statusBar = ori as? ViewGroup ?: return@hookMethod ori
                    if (!configProvider().isLeftContainerActive) return@hookMethod ori
                    SystemUiResources.ensureInitialized(statusBar.context)
                    val leftIcons = getOrCreateContainer(statusBar, statusBar.context, remember = true) ?: return@hookMethod ori
                    val notifContainer = if (SystemUiResources.notification_icon_area != 0) {
                        statusBar.findViewById<ViewGroup>(SystemUiResources.notification_icon_area)
                    } else null
                    val parent = notifContainer?.parent as? ViewGroup
                    if (notifContainer != null && parent != null && leftIcons.parent !== parent) {
                        parent.addView(
                            leftIcons,
                            parent.indexOfChild(notifContainer),
                            LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT)
                        )
                    }
                    val darkDispatcher = runCatching { fldDarkDispatcher?.get(chain.thisObject) }.getOrNull()
                    val darkFactory = runCatching { fldDarkFactory?.get(chain.thisObject) }.getOrNull()
                    val darkManager = darkFactory?.let { f ->
                        ReflectCompat.findFirstMethod(f.javaClass) { it.name == "create" && it.parameterCount == 3 }
                            ?.let { m -> runCatching { m.invoke(f, leftIcons, locHome, darkDispatcher) }.getOrNull() }
                    }
                    val blockList = computeLeftBlockList(configProvider())
                    leftIconBlockList.setValue(blockList)
                    runCatching { metSetIgnoredSlots?.invoke(leftIcons, blockList) }
                    val sbController = runCatching { fldSbController?.get(chain.thisObject) }.getOrNull()
                    if (sbController != null && darkManager != null && metBindBlockList != null) {
                        val proxyFlow = MutableStateFlowCompat(classes, blockList)
                        runCatching { metBindBlockList.invoke(null, leftIcons, darkManager, proxyFlow.real, sbController) }
                        synchronized(this@LeftContainerHook) {
                            statusBarLeftMap[statusBar]?.proxyFlow = proxyFlow
                        }
                    }
                    runCatching { fldSbIcons?.get(statusBar) }.getOrNull()?.let { container ->
                        runCatching { fldAnimatable?.get(container) }.getOrNull()?.let {
                            runCatching { metSetAnimatable?.invoke(leftIcons, it) }
                        }
                        runCatching { fldAnimatorController?.get(container) }.getOrNull()?.let {
                            runCatching { metSetAnimatorController?.invoke(leftIcons, it) }
                        }
                    }
                    runCatching { (fldNotifInner?.get(statusBar) as? View)?.visibility }.getOrNull()?.let {
                        leftIcons.visibility = it
                    }
                    ori
                }
                installedAny = true
            }
        }

        ReflectCompat.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.pipeline.shared.ui.composable.StatusBarRootKt\$\$ExternalSyntheticLambda4"
        )?.let { cls ->
            ReflectCompat.findFirstMethod(cls) { it.name == "invoke" }?.let { method ->
                ReflectCompat.hookMethod(module, method, "systemui-icons:left:root-detach") { chain ->
                    val ori = chain.proceed()
                    (chain.args.getOrNull(0) as? ViewGroup)?.let { sb ->
                        synchronized(this@LeftContainerHook) { statusBarLeftMap.remove(sb) }
                        leftContainerExtra.set(sb, null)
                    }
                    ori
                }
                installedAny = true
            }
        }

        ReflectCompat.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.pipeline.shared.ui.binder.HomeStatusBarViewBinderInjector"
        )?.let { cls ->
            val fldSb = ReflectCompat.findField(cls, "mStatusBar")
            val metShow = ReflectCompat.findMethod(cls, "animateShow", View::class.java, Boolean::class.javaPrimitiveType!!)
            val metHide = ReflectCompat.findMethod(cls, "animateHide", View::class.java, Boolean::class.javaPrimitiveType!!)
            val metCancel = ReflectCompat.findMethod(cls, "cancelAnimate", View::class.java)
            listOf("showNotificationIconArea" to metShow, "hideNotificationIconArea" to metHide).forEach { (name, target) ->
                ReflectCompat.findFirstMethod(cls) { it.name == name }?.let { method ->
                    ReflectCompat.hookMethod(module, method, "systemui-icons:left:$name") { chain ->
                        val ori = chain.proceed()
                        val sb = runCatching { fldSb?.get(chain.thisObject) as? ViewGroup }.getOrNull()
                        val container = sb?.let { leftContainerExtra.get(it) }
                        if (container != null && target != null) {
                            runCatching { target.invoke(chain.thisObject, container, chain.args.getOrNull(0)) }
                        }
                        ori
                    }
                    installedAny = true
                }
            }
            ReflectCompat.findFirstMethod(cls) { it.name == "onUnbind" }?.let { method ->
                ReflectCompat.hookMethod(module, method, "systemui-icons:left:unbind") { chain ->
                    val ori = chain.proceed()
                    val sb = runCatching { fldSb?.get(chain.thisObject) as? ViewGroup }.getOrNull()
                    val container = sb?.let { leftContainerExtra.get(it) }
                    if (container != null && metCancel != null) {
                        runCatching { metCancel.invoke(chain.thisObject, container) }
                    }
                    ori
                }
                installedAny = true
            }
        }

        clzPhoneSb?.let { cls ->
            ReflectCompat.findFirstMethod(cls) { it.name == "onAttachedToWindow" }?.let { method ->
                ReflectCompat.hookMethod(module, method, "systemui-icons:left:phone-sb-attach") { chain ->
                    val ori = chain.proceed()
                    val view = chain.thisObject as? ViewGroup
                    val left = view?.let { leftContainerExtra.get(it) }
                    if (left != null) {
                        runCatching { metUpdateLayoutFrom?.invoke(left, 0) }
                        runCatching { metSetNeedLimitIcon?.invoke(left, true) }
                    }
                    ori
                }
                installedAny = true
            }
        }

        // Dynamic Island collision avoidance
        ReflectCompat.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.StatusBarIslandControllerImpl\$IslandStateHandler"
        )?.let { cls ->
            val fldRect = ReflectCompat.findField(cls, "islandRect")
            val fldShowing = ReflectCompat.findField(cls, "islandShowing")
            ReflectCompat.findFirstMethod(cls) { it.name == "islandUpdate" }?.let { method ->
                ReflectCompat.hookMethod(module, method, "systemui-icons:left:island-update") { chain ->
                    val ori = chain.proceed()
                    val rect = runCatching { fldRect?.get(chain.thisObject) as? Rect }.getOrNull()
                    val showing = runCatching { fldShowing?.get(chain.thisObject) as? Boolean }.getOrNull() ?: false
                    if (rect != null) {
                        synchronized(this@LeftContainerHook) {
                            statusBarLeftMap.values.forEach { snap ->
                                if (snap.islandColliding && snap.leftContainer.isAttachedToWindow) {
                                    islandRectExtra.set(snap.leftContainer, rect)
                                    islandShowingExtra.set(snap.leftContainer, showing)
                                    snap.leftContainer.requestLayout()
                                }
                            }
                        }
                    }
                    ori
                }
                installedAny = true
            }
        }

        clzMiuiStatusIconContainer?.let { cls ->
            val clzDisplayable = ReflectCompat.loadClassOrNull(classLoader, "com.android.systemui.statusbar.StatusIconDisplayable")
            val metIsIconVisible = ReflectCompat.findFirstMethod(clzDisplayable) { it.name == "isIconVisible" }
            val metGetRemoveFlag = ReflectCompat.findFirstMethod(clzDisplayable) { it.name == "getRemoveFlag" }
            val clzState = ReflectCompat.loadClassOrNull(classLoader, "com.android.systemui.statusbar.views.NewStatusIconState")
            val fldLayoutTx = ReflectCompat.findField(clzState, "layoutTranslationX")
            val fldVisibleState = ReflectCompat.findField(clzState, "visibleState")
            val fldInIslandState = ReflectCompat.findField(clzState, "inIslandState")
            val fldBeforeInIsland = ReflectCompat.findField(clzState, "beforeInIslandState")
            val fldIslandChanged = ReflectCompat.findField(clzState, "islandChanged")

            ReflectCompat.findFirstMethod(cls) { it.name.startsWith("enableAnimation") }?.let { method ->
                ReflectCompat.hookMethod(module, method, "systemui-icons:left:container-anim") { chain ->
                    val ori = chain.proceed()
                    val container = chain.thisObject as? ViewGroup ?: return@hookMethod ori
                    if (flagLeftExtra.get(container) == true && needUpdateExtra.get(container) == true) {
                        needUpdateExtra.set(container, false)
                        val rect = islandRectExtra.get(container) ?: return@hookMethod ori
                        val showing = islandShowingExtra.get(container) == true
                        val tagId = SystemUiResources.status_bar_view_state_tag
                        if (tagId == 0) return@hookMethod ori
                        val loc = IntArray(2)
                        container.getLocationOnScreen(loc)
                        val padding = ReflectCompat.dpToPx(2f, container.context)
                        for (i in (container.childCount - 1) downTo 0) {
                            val iconView = container.getChildAt(i)
                            val viewState = iconView.getTag(tagId) ?: continue
                            val isVisible = runCatching { metIsIconVisible?.invoke(iconView) as? Boolean }.getOrNull() ?: false
                            val removed = runCatching { metGetRemoveFlag?.invoke(iconView) as? Boolean }.getOrNull() ?: false
                            if (iconView.visibility == View.GONE || !isVisible || removed) continue
                            val tx = runCatching { fldLayoutTx?.get(viewState) as? Float }.getOrNull() ?: 0f
                            val leftAbs = loc[0] + tx
                            val rightAbs = leftAbs + iconView.width
                            val colliding = showing && !rect.isEmpty &&
                                rightAbs > (rect.left - padding) &&
                                leftAbs < (rect.right + padding)
                            val wasVisible = (runCatching { fldVisibleState?.get(viewState) as? Int }.getOrNull() ?: 2) != 2
                            val wasOccluded = runCatching { fldBeforeInIsland?.get(viewState) as? Int }.getOrNull() == 10
                            val occluded = wasVisible && colliding
                            if (occluded) {
                                runCatching { fldVisibleState?.set(viewState, 2) }
                                runCatching { fldInIslandState?.set(viewState, 10) }
                            }
                            if (wasVisible && wasOccluded != occluded) {
                                runCatching { fldIslandChanged?.set(viewState, true) }
                            }
                        }
                    }
                    ori
                }
                installedAny = true
            }

            ReflectCompat.findFirstMethod(cls) { it.name == "onLayout" }?.let { method ->
                ReflectCompat.hookMethod(module, method, "systemui-icons:left:container-layout") { chain ->
                    val container = chain.thisObject as? ViewGroup
                    try {
                        if (container != null && flagLeftExtra.get(container) == true) {
                            needUpdateExtra.set(container, true)
                        }
                        chain.proceed()
                    } finally {
                        if (container != null && flagLeftExtra.get(container) == true) {
                            needUpdateExtra.set(container, false)
                        }
                    }
                }
                installedAny = true
            }
        }

        // Keyguard left container (mode == 2)
        if (initial.leftContainerMode == 2) {
            if (installKeyguardLeftContainer(locKeyguard, metUpdateLayoutFrom, metSetNeedLimitIcon, metGetIslandMonitor, metSetIslandController, metInitIsland, metSetAnimatable, metSetAnimatorController, fldAnimatable, fldAnimatorController)) {
                installedAny = true
            }
        }
        return installedAny
    }

    private fun installKeyguardLeftContainer(
        locKeyguard: Any?,
        metUpdateLayoutFrom: java.lang.reflect.Method?,
        metSetNeedLimitIcon: java.lang.reflect.Method?,
        metGetIslandMonitor: java.lang.reflect.Method?,
        metSetIslandController: java.lang.reflect.Method?,
        metInitIsland: java.lang.reflect.Method?,
        metSetAnimatable: java.lang.reflect.Method?,
        metSetAnimatorController: java.lang.reflect.Method?,
        fldAnimatable: java.lang.reflect.Field?,
        fldAnimatorController: java.lang.reflect.Field?
    ): Boolean {
        var installedAny = false
        val clzKeyguardView = classes.clzMiuiKeyguardStatusBarView ?: return false
        val fldLeftFrame = ReflectCompat.findField(clzKeyguardView, "mLeftFrame")
        val fldLightWallpaper = ReflectCompat.findField(clzKeyguardView, "mLightLockScreenWallpaper")
        val fldDep = ReflectCompat.findField(clzKeyguardView, "mDep")
        val fldIconMgrFactory = ReflectCompat.findField(clzKeyguardView, "mIconManagerFactory")
        val fldIconCtrl = ReflectCompat.findField(clzKeyguardView, "mIconController")
        val clzInject = ReflectCompat.loadClassOrNull(classLoader, "com.android.systemui.statusbar.phone.KeyguardStatusBarViewControllerInject")
        val fldIconDispatcher = ReflectCompat.findField(clzInject, "iconDispatcher")
        val fldIslandCtrl = ReflectCompat.findField(clzInject, "islandController")
        val metGetLightColor = ReflectCompat.findFirstMethod(
            ReflectCompat.loadClassOrNull(classLoader, "com.android.systemui.plugins.DarkIconDispatcher")
        ) { it.name == "getLightModeIconColorSingleTone" }
        val metCreateMiuiIconMgr = ReflectCompat.findFirstMethod(
            ReflectCompat.loadClassOrNull(classLoader, "com.android.systemui.statusbar.phone.ui.TintedIconManager\$Factory")
        ) { it.name == "createMiuiIconManager" && it.parameterCount == 4 }
        val metAddIconGroup = ReflectCompat.findFirstMethod(classes.clzStatusBarIconControllerImpl) {
            it.name == "addIconGroup" && it.parameterCount == 1
        }

        ReflectCompat.loadClassOrNull(classLoader, "com.android.systemui.statusbar.phone.KeyguardStatusBarViewController")?.let { cls ->
            val fldView = ReflectCompat.findField(cls, "mView", searchSuper = true)
            val fldDispatcher = ReflectCompat.findField(cls, "mCoroutineDispatcher")
            ReflectCompat.findFirstMethod(cls) { it.name == "onViewAttached" }?.let { method ->
                ReflectCompat.hookMethod(module, method, "systemui-icons:left:kg-attach") { chain ->
                    val ori = chain.proceed()
                    if (configProvider().leftContainerMode != 2 || !configProvider().isGateOpen) return@hookMethod ori
                    val kgView = runCatching { fldView?.get(chain.thisObject) as? ViewGroup }.getOrNull() ?: return@hookMethod ori
                    SystemUiResources.ensureInitialized(kgView.context)
                    synchronized(this@LeftContainerHook) {
                        if (keyguardLeftContainers.containsKey(kgView)) return@hookMethod ori
                    }
                    val leftIcons = getOrCreateContainer(kgView, kgView.context, remember = false) ?: return@hookMethod ori
                    val leftFrame = runCatching { fldLeftFrame?.get(kgView) as? View }.getOrNull()
                    val parent = leftFrame?.parent as? ViewGroup
                    val host = leftHostExtra.get(kgView) ?: LinearLayout(kgView.context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        layoutDirection = View.LAYOUT_DIRECTION_INHERIT
                        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    }.also { leftHostExtra.set(kgView, it) }
                    if (parent != null && leftFrame != null && parent !== host) {
                        val lp = ViewGroup.MarginLayoutParams(
                            ViewGroup.MarginLayoutParams.WRAP_CONTENT,
                            ViewGroup.MarginLayoutParams.WRAP_CONTENT
                        ).apply {
                            marginStart = SystemUiResources.status_bar_clock_margin_new.takeIf { it > 0 }?.let {
                                runCatching { parent.resources.getDimensionPixelSize(it) }.getOrNull()
                            } ?: ReflectCompat.dpToPx(3f, parent.context)
                        }
                        parent.removeView(leftFrame)
                        host.addView(leftFrame)
                        host.addView(leftIcons, lp)
                        parent.addView(host, 0)
                    }
                    host.visibility = View.VISIBLE
                    val lightWallpaper = runCatching { fldLightWallpaper?.get(kgView) as? Boolean }.getOrNull() ?: false
                    val dep = runCatching { fldDep?.get(kgView) }.getOrNull()
                    val lightColor = runCatching { fldIconDispatcher?.get(dep)?.let { metGetLightColor?.invoke(it) } }.getOrNull()
                    val iconMgr = runCatching {
                        fldIconMgrFactory?.get(kgView)?.let {
                            metCreateMiuiIconMgr?.invoke(it, leftIcons, locKeyguard, lightWallpaper, lightColor)
                        }
                    }.getOrNull()
                    val iconCtrl = runCatching { fldIconCtrl?.get(kgView) }.getOrNull()
                    if (iconMgr == null || iconCtrl == null) return@hookMethod ori

                    val blockList = computeLeftBlockList(configProvider())
                    leftIconBlockList.setValue(blockList)
                    runCatching { metSetIgnoredSlots?.invoke(leftIcons, blockList) }
                    runCatching { metAddIconGroup?.invoke(iconCtrl, iconMgr) }
                    leftManagerExtra.set(kgView, iconMgr)
                    val dispatcher = runCatching { fldDispatcher?.get(chain.thisObject) }.getOrNull()
                    val handle = flowCompat.viewCollectFlow(leftIcons, dispatcher, leftIconBlockList) { list ->
                        runCatching { metSetIgnoredSlots?.invoke(leftIcons, list) }
                    }
                    synchronized(this@LeftContainerHook) {
                        keyguardLeftContainers[kgView] = handle
                    }
                    runCatching { metUpdateLayoutFrom?.invoke(leftIcons, 1) }
                    val islandCtrl = runCatching { dep?.let { fldIslandCtrl?.get(it) } }.getOrNull()
                    val monitor = runCatching { metGetIslandMonitor?.invoke(leftIcons) }.getOrNull()
                    if (monitor != null) {
                        runCatching { metInitIsland?.invoke(monitor) }
                    } else {
                        runCatching { metSetIslandController?.invoke(leftIcons, islandCtrl, 1) }
                    }
                    ori
                }
                installedAny = true
            }
        }

        val fldInit = ReflectCompat.findField(clzKeyguardView, "mInit")
        val fldStatusIconContainer = ReflectCompat.findField(clzKeyguardView, "mStatusIconContainer", searchSuper = true)
        ReflectCompat.findFirstMethod(clzKeyguardView) { it.name == "initCallback" }?.let { method ->
            ReflectCompat.hookMethod(module, method, "systemui-icons:left:kg-init") { chain ->
                val ori = chain.proceed()
                val view = chain.thisObject as? ViewGroup
                if (view != null && initializedExtra.get(view) != true && runCatching { fldInit?.get(view) as? Boolean }.getOrNull() == true) {
                    val left = leftContainerExtra.get(view) ?: return@hookMethod ori
                    runCatching { metSetNeedLimitIcon?.invoke(left, true) }
                    runCatching { fldStatusIconContainer?.get(view) }.getOrNull()?.let { container ->
                        runCatching { fldAnimatable?.get(container) }.getOrNull()?.let {
                            runCatching { metSetAnimatable?.invoke(left, it) }
                        }
                        runCatching { fldAnimatorController?.get(container) }.getOrNull()?.let {
                            runCatching { metSetAnimatorController?.invoke(left, it) }
                        }
                    }
                    initializedExtra.set(view, true)
                }
                ori
            }
            installedAny = true
        }

        val fldTintedIconMgr = ReflectCompat.findField(clzKeyguardView, "mTintedIconManager", searchSuper = true)
        val clzLightDark = ReflectCompat.loadClassOrNull(classLoader, "com.android.systemui.statusbar.phone.MiuiLightDarkIconManager")
        val metSetLight = ReflectCompat.findMethod(
            clzLightDark,
            "setLight",
            Int::class.javaPrimitiveType!!,
            Boolean::class.javaPrimitiveType!!,
            Boolean::class.javaPrimitiveType!!
        )
        val fldColor = ReflectCompat.findField(clzLightDark, "mColor")
        val fldLight = ReflectCompat.findField(clzLightDark, "mLight")
        ReflectCompat.findFirstMethod(clzKeyguardView) { it.name == "updateIconsAndTextColors" }?.let { method ->
            ReflectCompat.hookMethod(module, method, "systemui-icons:left:kg-colors") { chain ->
                val ori = chain.proceed()
                val view = chain.thisObject as? View
                val leftMgr = view?.let { leftManagerExtra.get(it) }
                val tintedMgr = runCatching { fldTintedIconMgr?.get(chain.thisObject) }.getOrNull()
                val color = runCatching { tintedMgr?.let { fldColor?.get(it) as? Int } }.getOrNull()
                val light = runCatching { tintedMgr?.let { fldLight?.get(it) as? Boolean } }.getOrNull()
                if (leftMgr != null && color != null && light != null && metSetLight != null) {
                    runCatching { metSetLight.invoke(leftMgr, color, light, false) }
                }
                ori
            }
            installedAny = true
        }
        return installedAny
    }

    private fun getOrCreateContainer(host: ViewGroup, context: Context, remember: Boolean): ViewGroup? {
        leftContainerExtra.get(host)?.let { return it }
        val container = runCatching { ctorContainer?.newInstance(context) as? LinearLayout }.getOrNull() ?: return null
        flagLeftExtra.set(container, true)
        leftContainerExtra.set(host, container)
        if (remember) {
            synchronized(this) {
                statusBarLeftMap[host] = StatusBarLeftSnapshot(container, islandColliding = true)
            }
        }
        return container
    }

    internal companion object {
        fun computeLeftBlockList(config: SystemUiIconsConfig): List<String> {
            val base = when (config.iconPositionMode) {
                1 -> SystemUiIconsConstants.STATUS_BAR_ICONS_SWAP
                2 -> config.iconPositionCustom.mapNotNull { entry ->
                    val parts = entry.split(':')
                    if (parts.size == 2) parts[0].trim().toIntOrNull()?.let { it to parts[1].trim() } else null
                }.sortedBy { it.first }.map { it.second }.takeIf { it.isNotEmpty() }
                    ?: SystemUiIconsConstants.STATUS_BAR_ICONS_DEFAULT
                else -> SystemUiIconsConstants.STATUS_BAR_ICONS_DEFAULT
            }
            val list = base.toMutableList()
            if (IconSlots.COMPOUND_ICON_STUB !in list) {
                list.add(list.indexOf(IconSlots.ZEN).coerceAtLeast(0), IconSlots.COMPOUND_ICON_STUB)
            }
            if (IconSlots.STACKED_MOBILE_ICON !in list) {
                list.addAll(
                    list.indexOf(IconSlots.MOBILE).coerceAtLeast(0),
                    listOf(
                        IconSlots.STACKED_MOBILE_TYPE,
                        IconSlots.STACKED_MOBILE_ICON,
                        IconSlots.SINGLE_MOBILE_SIM1,
                        IconSlots.SINGLE_MOBILE_SIM2,
                    )
                )
            }
            if (IconSlots.CUSTOM_WIFI_SIGNAL !in list) {
                val wifiIndex = list.indexOf(IconSlots.WIFI)
                if (wifiIndex >= 0) list.add(wifiIndex + 1, IconSlots.CUSTOM_WIFI_SIGNAL)
            }
            val stubIdx = list.indexOf(IconSlots.COMPOUND_ICON_STUB)
            if (stubIdx >= 0) {
                list.addAll(stubIdx, SystemUiIconsConstants.COMPOUND_ICON_REAL_SLOTS)
                list.removeAt(stubIdx + SystemUiIconsConstants.COMPOUND_ICON_REAL_SLOTS.size)
            }
            if (config.leftCompoundIcon) list.removeAll(SystemUiIconsConstants.COMPOUND_ICON_REAL_SLOTS)
            if (config.leftLocation) list.remove(IconSlots.LOCATION)
            if (config.leftAlarmClock) list.remove(IconSlots.ALARM_CLOCK)
            if (config.leftZen) list.remove(IconSlots.ZEN)
            if (config.leftVolume) list.remove(IconSlots.VOLUME)
            if (config.leftHotspot) list.remove(IconSlots.HOTSPOT)
            if (config.leftNetSpeed) list.remove(IconSlots.NETWORK_SPEED)
            config.leftExtBlockList.split(',', ' ', '，').map { it.trim() }.filter { it.isNotEmpty() }.forEach { slot ->
                if (slot !in list) list.add(slot)
            }
            return list
        }
    }
}
