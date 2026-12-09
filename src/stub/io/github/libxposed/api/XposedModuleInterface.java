package io.github.libxposed.api;

import android.content.pm.ApplicationInfo;

public interface XposedModuleInterface {
    interface ModuleLoadedParam {
        boolean isSystemServer();
        String getProcessName();
    }

    interface PackageLoadedParam {
        String getPackageName();
        ClassLoader getDefaultClassLoader();
        ApplicationInfo getApplicationInfo();
        boolean isFirstPackage();
    }

    interface PackageReadyParam {
        String getPackageName();
        ClassLoader getClassLoader();
        ApplicationInfo getApplicationInfo();
        boolean isFirstPackage();
    }

    interface SystemServerStartingParam {
        ClassLoader getClassLoader();
    }

    default void onModuleLoaded(ModuleLoadedParam param) {}
    default void onPackageLoaded(PackageLoadedParam param) {}
    default void onPackageReady(PackageReadyParam param) {}
    default void onSystemServerStarting(SystemServerStartingParam param) {}
}
