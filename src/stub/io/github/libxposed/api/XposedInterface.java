package io.github.libxposed.api;

import android.content.SharedPreferences;
import java.lang.reflect.Executable;
import java.util.List;

public interface XposedInterface {
    int API = 101;

    @FunctionalInterface
    interface Hooker {
        Object intercept(Chain chain) throws Throwable;
    }

    interface Chain {
        Executable getExecutable();
        Object getThisObject();
        List<Object> getArgs();
        Object getArg(int index);
        Object proceed() throws Throwable;
        Object proceed(Object[] args) throws Throwable;
        Object proceedWith(Object thisObject) throws Throwable;
        Object proceedWith(Object thisObject, Object[] args) throws Throwable;
    }

    interface HookHandle {
        Executable getExecutable();
        void unhook();
    }

    interface HookBuilder {
        HookBuilder setPriority(int priority);
        HookHandle intercept(Hooker hooker);
    }

    int getApiVersion();
    String getFrameworkName();
    String getFrameworkVersion();
    long getFrameworkVersionCode();

    HookBuilder hook(Executable origin);
    void log(int priority, String tag, String msg);
    void log(int priority, String tag, String msg, Throwable tr);
    SharedPreferences getRemotePreferences(String group);
}
