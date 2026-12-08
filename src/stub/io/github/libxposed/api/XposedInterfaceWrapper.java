package io.github.libxposed.api;

import android.content.SharedPreferences;
import java.lang.reflect.Executable;

public class XposedInterfaceWrapper implements XposedInterface {
    @Override public int getApiVersion() { return 101; }
    @Override public String getFrameworkName() { return null; }
    @Override public String getFrameworkVersion() { return null; }
    @Override public long getFrameworkVersionCode() { return 0; }
    @Override public HookBuilder hook(Executable origin) { return null; }
    @Override public void log(int priority, String tag, String msg) {}
    @Override public void log(int priority, String tag, String msg, Throwable tr) {}
    @Override public SharedPreferences getRemotePreferences(String group) { return null; }
}
