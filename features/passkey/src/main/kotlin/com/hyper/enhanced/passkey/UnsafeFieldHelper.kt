/*
 * Adapted from HyperPasskey (https://github.com/Howard20181/HyperPasskey)
 * Copyright (C) Howard20181
 * Modified for HyperEnhanced integration (2026-12-23): pure reflection Unsafe bridge without hiddenapi stubs.
 *
 * Licensed under the GNU General Public License v3.0 (GPL-3.0).
 */
package com.hyper.enhanced.passkey

import android.graphics.Point
import android.os.Build
import android.util.Log
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.lang.reflect.Modifier

internal class UnsafeFieldHelper(private val module: XposedModule) {

    private val unsafeInstance: Any by lazy {
        val unsafeClass = Class.forName("sun.misc.Unsafe")
        val field = unsafeClass.getDeclaredField("theUnsafe")
        field.isAccessible = true
        field.get(null) ?: error("sun.misc.Unsafe.theUnsafe is null")
    }

    private val unsafeClass: Class<*> by lazy { unsafeInstance.javaClass }

    private val mGetInt: Method by lazy {
        unsafeClass.getMethod("getInt", Any::class.java, Long::class.javaPrimitiveType)
    }
    private val mPutInt: Method by lazy {
        unsafeClass.getMethod(
            "putInt",
            Any::class.java,
            Long::class.javaPrimitiveType,
            Int::class.javaPrimitiveType
        )
    }
    private val mGetIntVolatile: Method by lazy {
        unsafeClass.getMethod("getIntVolatile", Any::class.java, Long::class.javaPrimitiveType)
    }
    private val mCompareAndSwapInt: Method by lazy {
        unsafeClass.getMethod(
            "compareAndSwapInt",
            Any::class.java,
            Long::class.javaPrimitiveType,
            Int::class.javaPrimitiveType,
            Int::class.javaPrimitiveType
        )
    }
    private val mPutBoolean: Method by lazy {
        unsafeClass.getMethod(
            "putBoolean",
            Any::class.java,
            Long::class.javaPrimitiveType,
            Boolean::class.javaPrimitiveType
        )
    }
    private val mPutObject: Method by lazy {
        unsafeClass.getMethod("putObject", Any::class.java, Long::class.javaPrimitiveType, Any::class.java)
    }
    private val mPutObjectVolatile: Method by lazy {
        unsafeClass.getMethod("putObjectVolatile", Any::class.java, Long::class.javaPrimitiveType, Any::class.java)
    }
    private val mObjectFieldOffset: Method by lazy {
        unsafeClass.getMethod("objectFieldOffset", Field::class.java)
    }

    // Android 17 (API 37 / CINNAMON_BUN) restricts reflective writes to static final fields
    private val hasStaticFinalRestriction: Boolean =
        Build.VERSION.SDK_INT >= 37 ||
            (Build.VERSION.SDK_INT == 36 && Build.VERSION.PREVIEW_SDK_INT > 0)

    private val fieldOffsetOffset: Long by lazy { resolveFieldOffsetOffset() }

    private fun isRestrictedStaticFinal(field: Field): Boolean {
        val staticFinal = Modifier.STATIC or Modifier.FINAL
        return hasStaticFinalRestriction && (field.modifiers and staticFinal) == staticFinal
    }

    fun setStaticBooleanField(field: Field, value: Boolean) {
        if (isRestrictedStaticFinal(field)) {
            setStaticBooleanUnsafe(field, value)
            return
        }
        try {
            field.isAccessible = true
            field.setBoolean(null, value)
        } catch (e: IllegalAccessException) {
            module.log(Log.WARN, PasskeyConstants.TAG, "setStaticBooleanField fallback to Unsafe", e)
            setStaticBooleanUnsafe(field, value)
        }
    }

    private fun setStaticBooleanUnsafe(field: Field, value: Boolean) {
        try {
            field.isAccessible = true
            field.get(null)
        } catch (_: IllegalAccessException) {
        }
        val offset = getFieldArtOffset(field)
        mPutBoolean.invoke(unsafeInstance, field.declaringClass, offset, value)
    }

    fun setBooleanField(field: Field, obj: Any, value: Boolean) {
        if (isRestrictedStaticFinal(field)) {
            setBooleanUnsafe(field, obj, value)
            return
        }
        try {
            field.isAccessible = true
            field.setBoolean(obj, value)
        } catch (_: IllegalAccessException) {
            setBooleanUnsafe(field, obj, value)
        }
    }

    fun setObjectField(field: Field, obj: Any, value: Any?) {
        if (isRestrictedStaticFinal(field)) {
            setObjectUnsafe(field, obj, value)
            return
        }
        try {
            field.isAccessible = true
            field.set(obj, value)
        } catch (_: IllegalAccessException) {
            setObjectUnsafe(field, obj, value)
        }
    }

    private fun setBooleanUnsafe(field: Field, obj: Any, value: Boolean) {
        try {
            field.isAccessible = true
            field.getBoolean(obj)
        } catch (_: IllegalAccessException) {
        }
        val modifiers = field.modifiers
        val isVolatile = (modifiers and Modifier.VOLATILE) != 0
        val offset = getFieldArtOffset(field)
        if ((modifiers and Modifier.STATIC) != 0) {
            mPutBoolean.invoke(unsafeInstance, field.declaringClass, offset, value)
        } else if (isVolatile) {
            putInt8Volatile(obj, offset, if (value) 1 else 0)
        } else {
            mPutBoolean.invoke(unsafeInstance, obj, offset, value)
        }
    }

    private fun setObjectUnsafe(field: Field, obj: Any, value: Any?) {
        try {
            field.isAccessible = true
            field.get(obj)
        } catch (_: IllegalAccessException) {
        }
        val modifiers = field.modifiers
        val isVolatile = (modifiers and Modifier.VOLATILE) != 0
        val offset = getFieldArtOffset(field)
        if ((modifiers and Modifier.STATIC) != 0) {
            mPutObject.invoke(unsafeInstance, field.declaringClass, offset, value)
        } else if (isVolatile) {
            mPutObjectVolatile.invoke(unsafeInstance, obj, offset, value)
        } else {
            mPutObject.invoke(unsafeInstance, obj, offset, value)
        }
    }

    private fun putInt8Volatile(base: Any?, offset: Long, unsigned: Int) {
        val alignedOffset = offset and 3L.inv()
        var oldValue: Int
        var newValue: Int
        do {
            oldValue = mGetIntVolatile.invoke(unsafeInstance, base, alignedOffset) as Int
            val bits = (offset - alignedOffset).toInt() * 8
            newValue = (oldValue and (0xFF shl bits).inv()) or (unsigned shl bits)
        } while (!(mCompareAndSwapInt.invoke(unsafeInstance, base, alignedOffset, oldValue, newValue) as Boolean))
    }

    private fun getFieldArtOffset(field: Field): Long {
        return (mGetInt.invoke(unsafeInstance, field, fieldOffsetOffset) as Int).toLong()
    }

    private fun resolveFieldOffsetOffset(): Long {
        var noSuchField: NoSuchFieldException? = null
        try {
            val offsetField = Field::class.java.getDeclaredField("offset")
            offsetField.isAccessible = true
            offsetField.getInt(offsetField)
            return mObjectFieldOffset.invoke(unsafeInstance, offsetField) as Long
        } catch (e: NoSuchFieldException) {
            noSuchField = e
        } catch (_: IllegalAccessException) {
        } catch (_: UnsupportedOperationException) {
        }

        val probeField = Point::class.java.getDeclaredField("x")
        probeField.getInt(Point())
        val fieldOffset = (mObjectFieldOffset.invoke(unsafeInstance, probeField) as Long).toInt()
        for (offset in 8 until 256 step 4) {
            val offsetLong = offset.toLong()
            if ((mGetInt.invoke(unsafeInstance, probeField, offsetLong) as Int) != fieldOffset) continue

            val modifiedOffset = fieldOffset.inv()
            mPutInt.invoke(unsafeInstance, probeField, offsetLong, modifiedOffset)
            val currentOffset = (mObjectFieldOffset.invoke(unsafeInstance, probeField) as Long).toInt()
            mPutInt.invoke(unsafeInstance, probeField, offsetLong, fieldOffset)
            if (currentOffset == modifiedOffset) return offsetLong
        }
        throw noSuchField ?: NoSuchFieldException("Field.offset")
    }
}
