package com.circular.evox;

import android.content.SharedPreferences;
import android.util.Log;
import io.github.libxposed.api.XposedInterface;

import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.List;

/**
 * Modern Xposed API 101+ (libxposed 拦截器链模型) 封装桥接层。
 */
public final class HookBridge {

    private static volatile XposedInterface sModule;

    public static final class HookParam {
        public final Executable executable;
        public final Object thisObject;
        public final Object[] args;
        public Object result;
        boolean skip = false;
        boolean argsModified = false;

        HookParam(XposedInterface.Chain chain) {
            this.executable = chain.getExecutable();
            this.thisObject = chain.getThisObject();
            List<Object> argList = chain.getArgs();
            this.args = (argList != null) ? argList.toArray() : new Object[0];
        }

        public void setArg(int index, Object value) {
            if (args != null && index >= 0 && index < args.length) {
                args[index] = value;
                argsModified = true;
            }
        }

        public void returnAndSkip(Object value) {
            this.result = value;
            this.skip = true;
        }
    }

    public static abstract class HookCallback {
        protected void before(HookParam param) throws Throwable {}
        protected void after(HookParam param) throws Throwable {}
    }

    public static void init(XposedInterface module) {
        sModule = module;
    }

    public static void log(String msg) {
        XposedInterface m = sModule;
        if (m != null) {
            try {
                m.log(Log.INFO, "CapsuleBar", msg);
            } catch (Throwable ignored) {}
        }
    }

    public static SharedPreferences getRemotePreferences(String group) {
        XposedInterface m = sModule;
        if (m == null) return null;
        try {
            return m.getRemotePreferences(group);
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static Class<?> findClassIfExists(String className, ClassLoader cl) {
        if (className == null || cl == null) return null;
        try {
            return Class.forName(className, false, cl);
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static Object getObjectField(Object obj, String fieldName) {
        if (obj == null || fieldName == null) return null;
        Class<?> c = obj.getClass();
        while (c != null && c != Object.class) {
            try {
                Field f = c.getDeclaredField(fieldName);
                f.setAccessible(true);
                return f.get(obj);
            } catch (NoSuchFieldException ignored) {
                c = c.getSuperclass();
            } catch (Throwable t) {
                return null;
            }
        }
        return null;
    }

    public static void hookExecutable(Executable origin, HookCallback cb) {
        XposedInterface mod = sModule;
        if (mod == null || origin == null || cb == null) return;
        if (Modifier.isAbstract(origin.getModifiers())) return;
        try {
            mod.hook(origin).intercept(chain -> {
                HookParam hp = new HookParam(chain);
                try {
                    cb.before(hp);
                } catch (Throwable t) {
                    log("beforeHook err " + origin.getName() + ": " + t);
                }
                if (hp.skip) {
                    return hp.result;
                }
                Object res = hp.argsModified ? chain.proceed(hp.args) : chain.proceed();
                hp.result = res;
                try {
                    cb.after(hp);
                } catch (Throwable t) {
                    log("afterHook err " + origin.getName() + ": " + t);
                }
                return hp.result;
            });
        } catch (Throwable t) {
            log("hookExecutable fail " + origin + ": " + t);
        }
    }

    public static void hookAllMethods(Class<?> cls, String methodName, HookCallback cb) {
        if (cls == null || methodName == null || cb == null) return;
        for (Method m : cls.getDeclaredMethods()) {
            if (methodName.equals(m.getName()) && !Modifier.isAbstract(m.getModifiers())) {
                hookExecutable(m, cb);
            }
        }
    }

    public static void hookAllConstructors(Class<?> cls, HookCallback cb) {
        if (cls == null || cb == null) return;
        for (Constructor<?> c : cls.getDeclaredConstructors()) {
            hookExecutable(c, cb);
        }
    }

    public static void findAndHookMethod(Class<?> cls, String methodName, Class<?>[] paramTypes, HookCallback cb) {
        if (cls == null || methodName == null || cb == null) return;
        Class<?> curr = cls;
        while (curr != null) {
            try {
                Method m = curr.getDeclaredMethod(methodName, paramTypes);
                hookExecutable(m, cb);
                return;
            } catch (NoSuchMethodException ignored) {
                curr = curr.getSuperclass();
            } catch (Throwable t) {
                return;
            }
        }
    }
}
