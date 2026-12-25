package com.silospace.engine.fake.hook;

import android.text.TextUtils;
import android.util.Log;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import com.silospace.engine.utils.MethodParameterUtils;


public abstract class ClassInvocationStub implements InvocationHandler, IInjectHook {
    public static final String TAG = ClassInvocationStub.class.getSimpleName();

    private final Map<String, MethodHook> mMethodHookMap = new HashMap<>();
    private Object mBase;
    private Object mProxyInvocation;
    private boolean onlyProxy;

    protected abstract Object getWho();

    protected abstract void inject(Object baseInvocation, Object proxyInvocation);

    protected void onBindMethod() {

    }

    protected Object getProxyInvocation() {
        return mProxyInvocation;
    }

    protected Object getBase() {
        return mBase;
    }

    protected void onlyProxy(boolean o) {
        onlyProxy = o;
    }

    @Override
    public void injectHook() {
        mBase = getWho();
        
        if (mBase == null) {
            return;
        }
        mProxyInvocation = Proxy.newProxyInstance(mBase.getClass().getClassLoader(), MethodParameterUtils.getAllInterface(mBase.getClass()), this);
        if (!onlyProxy) {
            inject(mBase, mProxyInvocation);
        }

        onBindMethod();
        Class<?>[] declaredClasses = this.getClass().getDeclaredClasses();
        for (Class<?> declaredClass : declaredClasses) {
            initAnnotation(declaredClass);
        }
        ScanClass scanClass = this.getClass().getAnnotation(ScanClass.class);
        if (scanClass != null) {
            for (Class<?> aClass : scanClass.value()) {
                for (Class<?> declaredClass : aClass.getDeclaredClasses()) {
                    initAnnotation(declaredClass);
                }
            }
        }
    }

    protected void initAnnotation(Class<?> clazz) {
        ProxyMethod proxyMethod = clazz.getAnnotation(ProxyMethod.class);
        if (proxyMethod != null) {
            final String name = proxyMethod.value();
            if (!TextUtils.isEmpty(name)) {
                try {
                    addMethodHook(name, (MethodHook) clazz.newInstance());
                } catch (Throwable t) {
                    t.printStackTrace();
                }
            }
        }
        ProxyMethods proxyMethods = clazz.getAnnotation(ProxyMethods.class);
        if (proxyMethods != null) {
            String[] value = proxyMethods.value();
            for (String name : value) {
                try {
                    addMethodHook(name, (MethodHook) clazz.newInstance());
                } catch (Throwable t) {
                    t.printStackTrace();
                }
            }
        }
    }

    protected void addMethodHook(MethodHook methodHook) {
        mMethodHookMap.put(methodHook.getMethodName(), methodHook);
    }

    protected void addMethodHook(String name, MethodHook methodHook) {
        mMethodHookMap.put(name, methodHook);
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        try {
            MethodHook methodHook = mMethodHookMap.get(method.getName());
            if (methodHook == null || !methodHook.isEnable()) {
                return guardReturn(method, invokeBaseRaw(method, args),
                        getClass().getSimpleName() + ".invokeBaseRaw");
            }

            Object result = methodHook.beforeHook(mBase, method, args);
            if (result != null) {
                return guardReturn(method, result,
                        getClass().getSimpleName() + ".beforeHook");
            }
            result = methodHook.hook(mBase, method, args);
            result = methodHook.afterHook(result);
            return guardReturn(method, result,
                    getClass().getSimpleName() + ".hook");
        } catch (Throwable t) {
            Throwable cause = t;
            while (cause instanceof java.lang.reflect.InvocationTargetException
                    && cause.getCause() != null) {
                cause = cause.getCause();
            }
            if (cause instanceof SecurityException || isVirtualIdentityMismatch(cause)) {
                breadcrumbGuard(getClass().getSimpleName() + ".failSoft",
                        method, cause.getClass().getSimpleName()
                                + ": " + cause.getMessage());
                Class<?> rt = method.getReturnType();
                Object fallback = (rt == int.class || rt == long.class
                        || rt == short.class || rt == byte.class)
                        ? -1 : null;
                return guardReturn(method, fallback,
                        getClass().getSimpleName() + ".failSoft");
            }
            throw cause;
        }
    }

    private static boolean isVirtualIdentityMismatch(Throwable cause) {
        if (!(cause instanceof IllegalArgumentException)) {
            return false;
        }
        String msg = cause.getMessage();
        if (msg == null || msg.isEmpty()) {
            return false;
        }
        return msg.contains("does not belong to")
                || msg.contains("Unknown package")
                || msg.contains("Invalid package")
                || msg.contains("Calling uid")
                || msg.contains("calling uid")
                || msg.contains("AttributionSource")
                || msg.contains("not owned by")
                || msg.contains("belongs to");
    }

    // One breadcrumb per (source, method) per process: enough to name
    // the culprit in the next self-check without flooding the session
    // when a guest retries the same call in a loop (GMS did x12).
    private static final Set<String> sGuardedMethods =
            ConcurrentHashMap.newKeySet();

    /**
     * Central unboxing guard for every proxy return path.
     *
     * A dynamic-proxy handler returning null (or the wrong boxed type,
     * e.g. Boolean for an int method, Integer for a short method) for a
     * primitive-returning method crashes the guest at the call site:
     * "Expected to unbox a 'int' primitive type but was returned null"
     * (FATAL x12 in the GMS clone, v0.8.24 self-check). The hook path
     * was guarded first, but invoke() overrides and their catch blocks
     * return null/false/MODE_ALLOWED directly and bypassed it, so all
     * of them funnel through here now.
     *
     * Null primitive -> type default. Wrong boxed type -> converted
     * when the intent is unambiguous (Number to the numeric type,
     * Number to boolean as != 0), otherwise the type default. Either
     * way a deduped breadcrumb records source + method + return type
     * so the next log names exactly which path produced it.
     * Object and void returns pass through (void forced to null).
     */
    public static Object guardReturn(Method method, Object result, String source) {
        Class<?> type = method.getReturnType();
        if (type == void.class) {
            return null;
        }
        if (!type.isPrimitive()) {
            if (result == null || type.isInstance(result)) {
                return result;
            }
            // Object mismatch is the SyncNotedAppOp crash class
            // (v0.8.39): a hook/catch answering Integer/Boolean/List
            // for an object-returning AIDL method ClassCast-crashes
            // the guest at the call site. Convert the unambiguous
            // shapes (List <-> ParceledListSlice, List -> array),
            // otherwise degrade to a type-appropriate empty/null
            // with a breadcrumb naming the producing path.
            breadcrumbGuard(source, method,
                    "returned " + result.getClass().getSimpleName()
                            + " for object type");
            return objectMismatchValue(type, result);
        }
        if (result == null) {
            breadcrumbGuard(source, method, "returned null");
            return primitiveDefault(type);
        }
        if (boxedType(type).isInstance(result)) {
            return result;
        }
        breadcrumbGuard(source, method,
                "returned " + result.getClass().getSimpleName());
        if (result instanceof Number) {
            Number n = (Number) result;
            if (type == boolean.class) return n.longValue() != 0;
            if (type == char.class) return (char) n.intValue();
            if (type == byte.class) return n.byteValue();
            if (type == short.class) return n.shortValue();
            if (type == int.class) return n.intValue();
            if (type == long.class) return n.longValue();
            if (type == float.class) return n.floatValue();
            if (type == double.class) return n.doubleValue();
        }
        if (result instanceof Character && type != boolean.class) {
            return guardReturn(method, (int) (Character) result, source);
        }
        // Boolean for a numeric method (or any other mismatch): the
        // intended value is unknowable, answer the type default rather
        // than crash the guest. Call sites with a meaningful failure
        // value (e.g. ActivityManager start/bind) return it explicitly.
        return primitiveDefault(type);
    }

    private static Object objectMismatchValue(Class<?> type, Object result) {
        try {
            if (type.getName().endsWith("ParceledListSlice")
                    && result instanceof java.util.List) {
                return com.silospace.engine.utils.compat
                        .ParceledListSliceCompat.create((java.util.List<?>) result);
            }
            if (java.util.List.class.isAssignableFrom(type)) {
                if (result.getClass().getName().endsWith("ParceledListSlice")) {
                    Object list = result.getClass()
                            .getMethod("getList").invoke(result);
                    if (list instanceof java.util.List) return list;
                }
                return new java.util.ArrayList<>();
            }
            if (type.isArray()) {
                if (result instanceof java.util.List) {
                    java.util.List<?> list = (java.util.List<?>) result;
                    Object array = java.lang.reflect.Array.newInstance(
                            type.getComponentType(), list.size());
                    for (int i = 0; i < list.size(); i++) {
                        java.lang.reflect.Array.set(array, i, list.get(i));
                    }
                    return array;
                }
                return java.lang.reflect.Array.newInstance(
                        type.getComponentType(), 0);
            }
            if (java.util.Map.class.isAssignableFrom(type)) {
                return new java.util.HashMap<>();
            }
            if (java.util.Set.class.isAssignableFrom(type)) {
                return new java.util.HashSet<>();
            }
        } catch (Throwable ignored) {
            if (type.isArray()) {
                return java.lang.reflect.Array.newInstance(
                        type.getComponentType(), 0);
            }
        }
        return null;
    }

    private static void breadcrumbGuard(String source, Method method, String what) {
        String key = source + "#" + method.getDeclaringClass().getSimpleName()
                + "." + method.getName() + "->" + method.getReturnType().getSimpleName();
        if (sGuardedMethods.size() < 128 && sGuardedMethods.add(key)) {
            try {
                com.silospace.engine.core.log.CloneLog.breadcrumb(
                        "primitive-return guard: " + key + " " + what
                                + ", answered type default");
            } catch (Throwable ignored) {
            }
            Log.w(TAG, "primitive-return guard: " + key + " " + what);
        }
    }

    private static Class<?> boxedType(Class<?> type) {
        if (type == boolean.class) return Boolean.class;
        if (type == char.class) return Character.class;
        if (type == byte.class) return Byte.class;
        if (type == short.class) return Short.class;
        if (type == int.class) return Integer.class;
        if (type == long.class) return Long.class;
        if (type == float.class) return Float.class;
        if (type == double.class) return Double.class;
        return type;
    }

    private static Object primitiveDefault(Class<?> type) {
        if (type == boolean.class) return false;
        if (type == char.class) return (char) 0;
        if (type == byte.class) return (byte) 0;
        if (type == short.class) return (short) 0;
        if (type == int.class) return 0;
        if (type == long.class) return 0L;
        if (type == float.class) return 0f;
        if (type == double.class) return 0d;
        return null;
    }

    /**
     * Delegate straight to the real service, unwrapping reflection.
     * Fail-open path for proxies: any error in our rewrite/proxy layer
     * must degrade to the original call, never break guest startup.
     */
    protected Object invokeBaseRaw(Method method, Object[] args) throws Throwable {
        try {
            return method.invoke(mBase, args);
        } catch (Throwable e) {
            Throwable cause = e.getCause();
            throw cause != null ? cause : e;
        }
    }
}
