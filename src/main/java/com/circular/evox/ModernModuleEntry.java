package com.circular.evox;

import io.github.libxposed.api.XposedModule;

/**
 * Modern Xposed API 101+ 入口类（无参构造，框架自动 attachFramework 后回调 onModuleLoaded / onPackageReady）。
 */
public class ModernModuleEntry extends XposedModule {

    private final MainHook mainHook = new MainHook();

    public ModernModuleEntry() {
        super();
    }

    @Override
    public void onModuleLoaded(ModuleLoadedParam param) {
        HookBridge.init(this);
    }

    @Override
    public void onPackageReady(PackageReadyParam param) {
        if (!param.isFirstPackage()) return;
        if (!"com.android.systemui".equals(param.getPackageName())) return;
        mainHook.onSystemUiLoaded(param.getClassLoader());
    }
}
