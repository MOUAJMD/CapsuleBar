package com.circular.evox.family;

import android.view.View;

import com.circular.evox.HookBridge;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 通用类原生 View 派系（兜底派系）：
 * 已结合真机 DEX 实测校验 Evolution X 与 LineageOS，覆盖 AOSP 12–17 View + Modern Pipeline 体系。
 *
 * 魔改类原生适配指南：
 * 1. 若仅改了类名（机制不变）→ 直接在 buildDescriptor() 中追加一行类名即可。
 * 2. 若改了局部结构/方法签名 → 实现一个 RomPatch 并在 getPatches() 中注册，按特征类自探测，零误伤。
 */
public final class AospViewFamily extends BaseViewFamily {

    @Override
    public String getId() {
        return "AospViewFamily";
    }

    @Override
    public String getDisplayName() {
        return "AOSP / EvoX / LineageOS (View)";
    }

    @Override
    public int getPriority() {
        return 100;
    }

    @Override
    public boolean matches(ClassLoader cl) {
        return true;
    }

    @Override
    public HookDescriptor buildDescriptor() {
        return HookDescriptor.createAospBaseline();
    }

    @Override
    protected List<RomPatch> getPatches() {
        List<RomPatch> patches = new ArrayList<>();
        // LineageOS / AOSP 16+：KeyguardStatusBarViewBinder.bind 锁屏绑定补丁
        patches.add(new KeyguardBinderPatch());
        // EvoX / LineageOS：StackedMobileIconBinder.bind 双卡合并信号隐藏补丁
        patches.add(new StackedMobileBinderPatch());
        // EvoX / AOSP 15–17：ShadeHeaderController 下拉顶栏电池隐藏与反色同步补丁
        patches.add(new ShadeHeaderPatch());
        // PixelOS 17 / AOSP 17 混合状态栏：主界面 Compose UnifiedBattery 原生电池隐藏补丁
        patches.add(new Android17HomeBatteryPatch());
        return patches;
    }

    /**
     * LineageOS 等新版 AOSP 锁屏改由 KeyguardStatusBarViewBinder.bind 绑定视图时，补一次挂载与原生电池清理。
     */
    private static final class KeyguardBinderPatch implements RomPatch {
        private static final String CLS = "com.android.systemui.statusbar.ui.binder.KeyguardStatusBarViewBinder";

        @Override
        public String getName() {
            return "KeyguardStatusBarViewBinder";
        }

        @Override
        public boolean matches(ClassLoader cl) {
            return HookBridge.findClassIfExists(CLS, cl) != null;
        }

        @Override
        public void apply(ClassLoader cl, HookContext ctx) {
            Class<?> binderCls = HookBridge.findClassIfExists(CLS, cl);
            if (binderCls == null) return;
            HookBridge.hookAllMethods(binderCls, "bind", new HookBridge.HookCallback() {
                @Override
                protected void after(HookBridge.HookParam cb) {
                    if (cb.args == null) return;
                    for (Object arg : cb.args) {
                        if (arg instanceof View && arg.getClass().getName().contains("KeyguardStatusBarView")) {
                            final View kgView = (View) arg;
                            ctx.viewManager.loadSysuiCacheIfNeeded(kgView.getContext());
                            if (ctx.viewManager.getConfig().showOnLockscreen) {
                                kgView.post(() -> {
                                    ctx.mountHelper.hideKeyguardNativeBattery(kgView);
                                    ctx.mountHelper.tryAttachToRoot(kgView, false);
                                });
                            }
                            break;
                        }
                    }
                }
            });
        }
    }

    /**
     * EvoX / LineageOS 双卡合并信号（StackedMobileIconBinder.bind）隐藏补丁。
     */
    private static final class StackedMobileBinderPatch implements RomPatch {
        private static final String CLS = "com.android.systemui.statusbar.pipeline.mobile.ui.binder.StackedMobileIconBinder";

        @Override
        public String getName() {
            return "StackedMobileIconBinder";
        }

        @Override
        public boolean matches(ClassLoader cl) {
            return HookBridge.findClassIfExists(CLS, cl) != null;
        }

        @Override
        public void apply(ClassLoader cl, HookContext ctx) {
            Class<?> binderCls = HookBridge.findClassIfExists(CLS, cl);
            if (binderCls == null) return;
            HookBridge.hookAllMethods(binderCls, "bind", new HookBridge.HookCallback() {
                @Override
                protected void after(HookBridge.HookParam cb) {
                    if (cb.args == null) return;
                    for (Object arg : cb.args) {
                        if (arg instanceof View) {
                            final View v = (View) arg;
                            v.post(() -> ctx.mountHelper.deferredGoneIfNotExempt(v, 0));
                            break;
                        }
                    }
                }
            });
        }
    }

    /**
     * EvoX / AOSP 15–17 下拉状态栏（ShadeHeaderController / MotionLayout）补丁：
     * 1. 防止 MotionLayout 切换过渡时恢复原生 UnifiedBattery / BatteryMeterView 显示；
     * 2. 从 TintedIconManager.mColor 同步下拉状态栏胶囊反色。
     */
    private static final class ShadeHeaderPatch implements RomPatch {
        private static final String CLS = "com.android.systemui.shade.ShadeHeaderController";

        @Override
        public String getName() {
            return "ShadeHeaderController";
        }

        @Override
        public boolean matches(ClassLoader cl) {
            return HookBridge.findClassIfExists(CLS, cl) != null;
        }

        @Override
        public void apply(ClassLoader cl, HookContext ctx) {
            Class<?> ctrlCls = HookBridge.findClassIfExists(CLS, cl);
            if (ctrlCls == null) return;

            HookBridge.HookCallback enforceShadeBattery = new HookBridge.HookCallback() {
                @Override
                protected void after(HookBridge.HookParam cb) {
                    Object headerObj = HookBridge.getObjectField(cb.thisObject, "header");
                    if (!(headerObj instanceof android.view.ViewGroup)) return;
                    final android.view.ViewGroup header = (android.view.ViewGroup) headerObj;
                    header.post(() -> {
                        if (ctx.mountHelper.isExemptArea(header)) return;
                        hideShadeBatteriesRecursive(header, ctx);
                    });
                }
            };

            for (String m : new String[]{"onViewAttached", "updateBatteryMode", "updateVisibility$2"}) {
                if (hasDeclaredMethod(ctrlCls, m)) {
                    HookBridge.hookAllMethods(ctrlCls, m, enforceShadeBattery);
                }
            }

            HookBridge.HookCallback syncShadeTint = new HookBridge.HookCallback() {
                @Override
                protected void after(HookBridge.HookParam cb) {
                    try {
                        Object iconMgr = HookBridge.getObjectField(cb.thisObject, "iconManager");
                        if (iconMgr == null) return;
                        Object colorObj = HookBridge.getObjectField(iconMgr, "mColor");
                        if (colorObj instanceof Integer) {
                            ctx.viewManager.updateShadeTint((Integer) colorObj);
                        }
                    } catch (Throwable ignored) {}
                }
            };
            if (hasDeclaredMethod(ctrlCls, "updateColors")) {
                HookBridge.hookAllMethods(ctrlCls, "updateColors", syncShadeTint);
            }
            if (hasDeclaredMethod(ctrlCls, "onViewAttached")) {
                HookBridge.hookAllMethods(ctrlCls, "onViewAttached", syncShadeTint);
            }
        }

        private static void hideShadeBatteriesRecursive(android.view.ViewGroup vg, HookContext ctx) {
            for (int i = 0; i < vg.getChildCount(); i++) {
                View child = vg.getChildAt(i);
                if (com.circular.evox.core.CapsuleViewManager.isOurCapsuleView(child)) continue;
                if (ctx.mountHelper.isBatteryRelatedView(child)) {
                    ctx.mountHelper.enforceHiddenBatteryView(child);
                } else if (child instanceof android.view.ViewGroup) {
                    hideShadeBatteriesRecursive((android.view.ViewGroup) child, ctx);
                }
            }
        }

        private static boolean hasDeclaredMethod(Class<?> cls, String name) {
            try {
                for (java.lang.reflect.Method m : cls.getDeclaredMethods()) {
                    if (m.getName().equals(name)) return true;
                }
            } catch (Throwable ignored) {}
            return false;
        }
    }

    /**
     * PixelOS 17 / AOSP 17 混合状态栏补丁：
     * 当 StatusBarRootKt 不含 SystemStatusIconsContainer 而回退至 AospViewFamily 时，
     * 主界面原生电池仍走 Compose UnifiedBatteryKt.UnifiedBattery，按参数来源与 BatteryViewModel 弱引用精确拦截。
     */
    private static final class Android17HomeBatteryPatch implements RomPatch {
        private static final String UNIFIED_BATTERY_CLS =
                "com.android.systemui.statusbar.pipeline.battery.ui.composable.UnifiedBatteryKt";
        private static final String STATUS_BAR_ROOT_CLS =
                "com.android.systemui.statusbar.pipeline.shared.ui.composable.StatusBarRootKt";

        private final Set<Object> homeBatteryVms =
                Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));
        private final AtomicBoolean firstHitLogged = new AtomicBoolean(false);

        @Override
        public String getName() {
            return "Android17HomeBattery";
        }

        @Override
        public boolean matches(ClassLoader cl) {
            return HookBridge.findClassIfExists(UNIFIED_BATTERY_CLS, cl) != null
                    && HookBridge.findClassIfExists(STATUS_BAR_ROOT_CLS, cl) != null;
        }

        @Override
        public void apply(ClassLoader cl, HookContext ctx) {
            Class<?> unifiedBatKt = HookBridge.findClassIfExists(UNIFIED_BATTERY_CLS, cl);
            if (unifiedBatKt == null) return;

            HookBridge.hookAllMethods(unifiedBatKt, "UnifiedBattery", new HookBridge.HookCallback() {
                @Override
                protected void before(HookBridge.HookParam cb) {
                    Object[] args = cb.args;
                    if (args == null || args.length == 0) return;

                    boolean fromHomeRoot = false;
                    boolean matchedCachedVm = false;
                    for (Object arg : args) {
                        if (arg == null) continue;
                        String cn = arg.getClass().getName();
                        if (cn.startsWith(STATUS_BAR_ROOT_CLS)) {
                            fromHomeRoot = true;
                        }
                        if (!matchedCachedVm && cn.contains("BatteryViewModel") && homeBatteryVms.contains(arg)) {
                            matchedCachedVm = true;
                        }
                    }

                    if (fromHomeRoot) {
                        for (Object arg : args) {
                            if (arg != null && arg.getClass().getName().contains("BatteryViewModel")) {
                                homeBatteryVms.add(arg);
                            }
                        }
                    }

                    if (fromHomeRoot || matchedCachedVm) {
                        if (firstHitLogged.compareAndSet(false, true)) {
                            ctx.recordHit("a17_home_battery");
                            HookBridge.log("CapsuleBar [AospViewFamily] a17_home_battery: skipped home UnifiedBattery"
                                    + " (fromRoot=" + fromHomeRoot + ", cachedVms=" + homeBatteryVms.size() + ")");
                        }
                        cb.returnAndSkip(null);
                    }
                }
            });
        }
    }
}
