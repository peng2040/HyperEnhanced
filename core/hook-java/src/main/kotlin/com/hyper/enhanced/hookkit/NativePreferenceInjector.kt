package com.hyper.enhanced.hookkit

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.AttributeSet
import com.hyper.enhanced.contract.BridgeRoute
import com.hyper.enhanced.logging.HyperLog
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.lang.reflect.Proxy
import java.util.IdentityHashMap

/**
 * Descriptor for a native host Preference item injected into MIUIX / AndroidX settings screens.
 */
data class NativePrefItem(
    val key: String,
    val title: String,
    val summary: String,
    val bridgeMode: String,
    val order: Int
)

/**
 * Reusable R8-resilient injector for adding a HyperEnhanced preference category
 * to host PreferenceScreen activities (e.g., Calendar, DeskClock).
 */
object NativePreferenceInjector {
    private const val TAG = "NativePrefInjector"

    fun injectNativePreferenceCategory(
        classLoader: ClassLoader,
        activity: Activity,
        categoryKey: String,
        categoryTitle: String,
        items: List<NativePrefItem>,
        onItemClick: (Activity, NativePrefItem) -> Unit = { act, item ->
            launchBridgeActivity(act, item.bridgeMode)
        }
    ): Boolean {
        val prefClass = classLoader.loadClass("androidx.preference.Preference")
        val prefGroupClass = classLoader.loadClass("androidx.preference.PreferenceGroup")
        val prefScreenClass = classLoader.loadClass("androidx.preference.PreferenceScreen")
        val prefCategoryClass = runCatching {
            classLoader.loadClass("miuix.preference.PreferenceCategory")
        }.getOrElse {
            classLoader.loadClass("androidx.preference.PreferenceCategory")
        }
        val itemPrefClass = runCatching {
            classLoader.loadClass("miuix.preference.TextPreference")
        }.getOrElse {
            prefClass
        }

        val screen = findPreferenceScreenInActivity(activity, prefScreenClass) ?: return false

        // Resolve PreferenceGroup methods: prefer standard names first, then R8-proof signature/invariant probing.
        val findPrefMethod = prefGroupClass.declaredMethods.firstOrNull { m ->
            m.name == "findPreference" &&
                m.parameterTypes.size == 1 &&
                m.parameterTypes[0] == CharSequence::class.java &&
                m.returnType == prefClass
        } ?: prefGroupClass.declaredMethods.firstOrNull { m ->
            m.parameterTypes.size == 1 &&
                m.parameterTypes[0] == CharSequence::class.java &&
                m.returnType == prefClass
        }
        if (findPrefMethod != null) {
            findPrefMethod.isAccessible = true
            if (findPrefMethod.invoke(screen, categoryKey) != null) return false
        }

        val prefContext = findContextOnPreference(screen, prefClass) ?: activity
        val probeCat = instantiatePreference(prefCategoryClass, prefContext) ?: return false
        val probeItem = instantiatePreference(itemPrefClass, prefContext) ?: return false

        val listFieldOnGroup = prefGroupClass.declaredFields.firstOrNull { f ->
            List::class.java.isAssignableFrom(f.type)
        }?.apply { isAccessible = true }

        val publicPrefBoolMethods = prefGroupClass.declaredMethods.filter { m ->
            Modifier.isPublic(m.modifiers) &&
                m.parameterTypes.size == 1 &&
                m.parameterTypes[0] == prefClass &&
                m.returnType == Boolean::class.javaPrimitiveType
        }
        var addPrefMethod: Method? = publicPrefBoolMethods.firstOrNull { it.name == "addPreference" }
        if (addPrefMethod == null) {
            val baseCatClass = classLoader.loadClass("androidx.preference.PreferenceCategory")
            for (m in publicPrefBoolMethods) {
                m.isAccessible = true
                val testCat = instantiatePreference(baseCatClass, prefContext) ?: probeCat
                val testPref = instantiatePreference(prefClass, prefContext) ?: probeItem
                val before = (listFieldOnGroup?.get(testCat) as? List<*>)?.size ?: -1
                val res = runCatching { m.invoke(testCat, testPref) as? Boolean ?: false }
                val after = (listFieldOnGroup?.get(testCat) as? List<*>)?.size ?: -1
                val added = if (listFieldOnGroup != null) after > before else res.getOrNull() == true
                if (added) {
                    addPrefMethod = m
                    break
                }
            }
        }
        if (addPrefMethod == null) return false
        addPrefMethod.isAccessible = true

        val setKeyMethod = resolveSetKeyMethod(
            classLoader = classLoader,
            prefClass = prefClass,
            prefContext = prefContext,
            findPrefMethod = findPrefMethod,
            addPrefMethod = addPrefMethod
        )

        val charSeqFields = prefClass.declaredFields.filter { it.type == CharSequence::class.java }
            .onEach { it.isAccessible = true }
        val charSeqSetters = prefClass.declaredMethods.filter { m ->
            m.parameterTypes.size == 1 &&
                m.parameterTypes[0] == CharSequence::class.java &&
                m.returnType == Void.TYPE
        }.onEach { it.isAccessible = true }

        var setTitleMethod: Method? = charSeqSetters.firstOrNull { it.name == "setTitle" }
        var setSummaryMethod: Method? = charSeqSetters.firstOrNull { it.name == "setSummary" }
        if ((setTitleMethod == null || setSummaryMethod == null) && charSeqFields.size >= 2) {
            val titleField = charSeqFields[0]
            val summaryField = charSeqFields[1]
            for (setter in charSeqSetters) {
                val p = instantiatePreference(prefClass, prefContext) ?: continue
                try {
                    setter.invoke(p, "__he_probe__")
                } catch (_: Throwable) {
                }
                if (setTitleMethod == null && titleField.get(p) == "__he_probe__") setTitleMethod = setter
                if (setSummaryMethod == null && summaryField.get(p) == "__he_probe__") setSummaryMethod = setter
            }
        }
        if (setTitleMethod == null) setTitleMethod = charSeqSetters.lastOrNull()
        if (setSummaryMethod == null) setSummaryMethod = charSeqSetters.firstOrNull()

        val setOrderMethod = resolveSetOrderMethod(prefClass, prefContext, probeItem)
        val (onClickInterface, setOnClickMethod) = resolveOnClickListener(prefClass)

        val category = instantiatePreference(prefCategoryClass, prefContext)
            ?: instantiatePreference(classLoader.loadClass("androidx.preference.PreferenceCategory"), prefContext)
            ?: return false
        setKeyMethod?.invoke(category, categoryKey)
        setTitleMethod?.invoke(category, categoryTitle)
        setOrderMethod?.invoke(category, -100)
        addPrefMethod.invoke(screen, category)

        for (item in items) {
            val pref = instantiatePreference(itemPrefClass, prefContext)
                ?: instantiatePreference(prefClass, prefContext)
                ?: continue
            setKeyMethod?.invoke(pref, item.key)
            setTitleMethod?.invoke(pref, item.title)
            setSummaryMethod?.invoke(pref, item.summary)
            setOrderMethod?.invoke(pref, item.order)
            if (onClickInterface != null && setOnClickMethod != null) {
                val clickMethodName = onClickInterface.declaredMethods[0].name
                val listener = Proxy.newProxyInstance(
                    classLoader,
                    arrayOf(onClickInterface)
                ) { proxy, method, args ->
                    when (method.name) {
                        "toString" -> "HyperEnhancedClickProxy(${item.key})"
                        "hashCode" -> System.identityHashCode(proxy)
                        "equals" -> proxy === args?.firstOrNull()
                        clickMethodName -> {
                            onItemClick(activity, item)
                            true
                        }
                        else -> false
                    }
                }
                setOnClickMethod.invoke(pref, listener)
            }
            addPrefMethod.invoke(category, pref)
        }
        HyperLog.i(TAG, "Injected HyperEnhanced preferences into ${activity.javaClass.name}")
        return true
    }

    fun launchBridgeActivity(
        context: Context,
        mode: String,
        onError: ((Throwable) -> Unit)? = null
    ) {
        runCatching {
            val pm = context.packageManager
            val targetPackage = BridgeRoute.ALL_MODULE_PACKAGES.firstOrNull { pkg ->
                val probe = Intent().setComponent(ComponentName(pkg, BridgeRoute.ACTIVITY_CLASS))
                pm.resolveActivity(probe, 0) != null
            } ?: BridgeRoute.MODULE_PACKAGE
            val intent = Intent().apply {
                component = ComponentName(targetPackage, BridgeRoute.ACTIVITY_CLASS)
                putExtra(BridgeRoute.EXTRA_MODE, mode)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure { tr ->
            HyperLog.e(TAG, "Failed to launch bridge activity ($mode): ${tr.message}", tr)
            try {
                onError?.invoke(tr)
            } catch (_: Throwable) {
            }
        }
    }

    private fun resolveSetKeyMethod(
        classLoader: ClassLoader,
        prefClass: Class<*>,
        prefContext: Context,
        findPrefMethod: Method?,
        addPrefMethod: Method
    ): Method? {
        prefClass.declaredMethods.firstOrNull { m ->
            m.name == "setKey" &&
                m.parameterTypes.size == 1 &&
                m.parameterTypes[0] == String::class.java &&
                m.returnType == Void.TYPE
        }?.let { return it.apply { isAccessible = true } }

        val baseCatClass = classLoader.loadClass("androidx.preference.PreferenceCategory")
        val candidates = prefClass.declaredMethods.filter { m ->
            Modifier.isPublic(m.modifiers) &&
                m.parameterTypes.size == 1 &&
                m.parameterTypes[0] == String::class.java &&
                m.returnType == Void.TYPE &&
                m.name != "setDependency" &&
                m.name != "setFragment"
        }
        var found: Method? = null
        if (findPrefMethod != null) {
            for (m in candidates) {
                m.isAccessible = true
                val testCat = instantiatePreference(baseCatClass, prefContext) ?: continue
                val p = instantiatePreference(prefClass, prefContext) ?: continue
                val probeKey = "__he_key_probe__"
                try {
                    m.invoke(p, probeKey)
                } catch (_: Throwable) {
                }
                try {
                    addPrefMethod.invoke(testCat, p)
                } catch (_: Throwable) {
                }
                val hit = runCatching { findPrefMethod.invoke(testCat, probeKey) }.getOrNull()
                if (hit === p) {
                    found = m
                    break
                }
            }
        }
        if (found == null) {
            val keyField = prefClass.declaredFields.firstOrNull { it.name == "mKey" }
                ?.apply { isAccessible = true }
            if (keyField != null) {
                found = candidates.firstOrNull { m ->
                    m.isAccessible = true
                    val p = instantiatePreference(prefClass, prefContext) ?: return@firstOrNull false
                    try {
                        m.invoke(p, "__he_key_probe__")
                    } catch (_: Throwable) {
                    }
                    runCatching { keyField.get(p) == "__he_key_probe__" }.getOrDefault(false)
                }
            }
        }
        return found
    }

    private fun resolveSetOrderMethod(
        prefClass: Class<*>,
        prefContext: Context,
        probeItem: Any
    ): Method? {
        prefClass.declaredMethods.firstOrNull { m ->
            m.name == "setOrder" &&
                m.parameterTypes.size == 1 &&
                m.parameterTypes[0] == Int::class.javaPrimitiveType &&
                m.returnType == Void.TYPE
        }?.let { return it.apply { isAccessible = true } }

        val orderField = prefClass.declaredFields.firstOrNull { f ->
            if (f.type != Int::class.javaPrimitiveType) return@firstOrNull false
            f.isAccessible = true
            runCatching { f.getInt(probeItem) == Int.MAX_VALUE }.getOrDefault(false)
        } ?: return null

        return prefClass.declaredMethods.firstOrNull { m ->
            if (m.parameterTypes.size != 1 ||
                m.parameterTypes[0] != Int::class.javaPrimitiveType ||
                m.returnType != Void.TYPE
            ) {
                return@firstOrNull false
            }
            m.isAccessible = true
            val p = instantiatePreference(prefClass, prefContext) ?: return@firstOrNull false
            try {
                m.invoke(p, 7)
            } catch (_: Throwable) {
            }
            runCatching { orderField.getInt(p) == 7 }.getOrDefault(false)
        }
    }

    private fun resolveOnClickListener(prefClass: Class<*>): Pair<Class<*>?, Method?> {
        prefClass.declaredMethods.firstOrNull { m ->
            m.name == "setOnPreferenceClickListener" &&
                m.parameterTypes.size == 1 &&
                m.returnType == Void.TYPE &&
                m.parameterTypes[0].isInterface
        }?.let {
            it.isAccessible = true
            return it.parameterTypes[0] to it
        }

        for (m in prefClass.declaredMethods) {
            if (m.parameterTypes.size == 1 && m.returnType == Void.TYPE && m.parameterTypes[0].isInterface) {
                val iface = m.parameterTypes[0]
                val ifaceMethods = iface.declaredMethods
                if (ifaceMethods.size == 1 &&
                    ifaceMethods[0].parameterTypes.size == 1 &&
                    ifaceMethods[0].parameterTypes[0] == prefClass &&
                    ifaceMethods[0].returnType == Boolean::class.javaPrimitiveType
                ) {
                    return iface to m.apply { isAccessible = true }
                }
            }
        }
        return null to null
    }

    private fun instantiatePreference(clazz: Class<*>, ctx: Context): Any? {
        try {
            return clazz.getConstructor(Context::class.java).newInstance(ctx)
        } catch (_: Throwable) {
        }
        try {
            return clazz.getConstructor(Context::class.java, AttributeSet::class.java).newInstance(ctx, null)
        } catch (_: Throwable) {
        }
        return null
    }

    private fun findContextOnPreference(pref: Any, prefClass: Class<*>): Context? {
        for (m in prefClass.declaredMethods) {
            if (m.parameterTypes.isEmpty() && m.returnType == Context::class.java) {
                m.isAccessible = true
                val ctx = runCatching { m.invoke(pref) as? Context }.getOrNull()
                if (ctx != null) return ctx
            }
        }
        return null
    }

    private fun findPreferenceScreenInActivity(
        activity: Activity,
        prefScreenClass: Class<*>
    ): Any? {
        val visited = IdentityHashMap<Any, Boolean>()
        val queue = ArrayDeque<Pair<Any, Int>>()
        queue.add(activity to 0)
        var scanned = 0

        while (queue.isNotEmpty() && scanned < 900) {
            val (obj, depth) = queue.removeFirst()
            if (visited.put(obj, true) != null) continue
            scanned++
            if (prefScreenClass.isInstance(obj)) return obj
            if (depth >= 9) continue

            if (obj is Collection<*>) {
                for (el in obj) {
                    if (el != null) {
                        if (prefScreenClass.isInstance(el)) return el
                        queue.add(el to (depth + 1))
                    }
                }
                continue
            }
            if (obj is Map<*, *>) {
                for (el in obj.values) {
                    if (el != null) {
                        if (prefScreenClass.isInstance(el)) return el
                        queue.add(el to (depth + 1))
                    }
                }
                continue
            }

            var cls: Class<*>? = obj.javaClass
            while (cls != null && cls != Any::class.java) {
                val cName = cls.name
                if (cName.startsWith("java.") ||
                    cName.startsWith("android.app.") ||
                    cName.startsWith("android.content.") ||
                    cName.startsWith("android.os.")
                ) {
                    break
                }
                for (f in cls.declaredFields) {
                    if (Modifier.isStatic(f.modifiers)) continue
                    if (f.type.isPrimitive || f.type == String::class.java) continue
                    val tName = f.type.name
                    if (tName.startsWith("android.view.") ||
                        tName.startsWith("android.widget.") ||
                        tName.startsWith("android.graphics.") ||
                        tName.startsWith("android.os.") ||
                        tName.startsWith("android.content.")
                    ) {
                        continue
                    }
                    f.isAccessible = true
                    val v = runCatching { f.get(obj) }.getOrNull() ?: continue
                    if (prefScreenClass.isInstance(v)) return v
                    val vName = v.javaClass.name
                    if (vName.startsWith("android.view.") ||
                        vName.startsWith("android.widget.") ||
                        vName.startsWith("android.graphics.") ||
                        vName.startsWith("android.content.") ||
                        vName.startsWith("android.os.") ||
                        vName.startsWith("java.lang.")
                    ) {
                        continue
                    }
                    queue.add(v to (depth + 1))
                }
                cls = cls.superclass
            }
        }
        return null
    }
}
