package com.circular.evox.family;

import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;

import com.circular.evox.HookBridge;
import com.circular.evox.core.CapsuleViewManager;
import com.circular.evox.core.ViewMountHelper;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * 通用 View 体系派系引擎（所有基于 AOSP / 厂商 View 状态栏的派系均可继承）。
 *
 * 将 Hook 拆分为 7 个可独立覆写的 protected 阶段：
 * 1. hookSignalAndStatusIcons   信号 / Wi-Fi / 槽位图标隐藏
 * 2. hookBatteryHiding          全局 setVisibility 拦截 + 原生电池构造 + 充电气泡屏蔽
 * 3. hookExtraOverlay           派系专属扩展（如 Android 17 Compose 桥接）
 * 4. hookDarkColor              状态栏反色同步
 * 5. hookKeyguardState          锁屏状态追踪
 * 6. hookQsTiles                快捷磁贴捕获
 * 7. hookStatusBarContainers    主状态栏 / 锁屏容器挂载
 * 8. applyPatches               执行当前派系注册的自探测 RomPatch 小补丁
 */
public abstract class BaseViewFamily implements RomFamily {

    @Override
    public void installHooks(ClassLoader cl, HookContext ctx) {
        runStage("signal", () -> hookSignalAndStatusIcons(cl, ctx));
        runStage("battery", () -> hookBatteryHiding(cl, ctx));
        runStage("extra", () -> hookExtraOverlay(cl, ctx));
        runStage("darkTint", () -> hookDarkColor(cl, ctx));
        runStage("keyguardState", () -> hookKeyguardState(cl, ctx));
        runStage("qsTiles", () -> hookQsTiles(cl, ctx));
        runStage("containers", () -> hookStatusBarContainers(cl, ctx));
        runStage("patches", () -> applyPatches(cl, ctx));
    }

    private void runStage(String stageName, Runnable action) {
        try {
            action.run();
        } catch (Throwable t) {
            HookBridge.log("CapsuleBar [" + getId() + "] 阶段 " + stageName + " 异常: " + t);
        }
    }

    /** 子类可覆写以注册魔改小补丁（RomPatch） */
    protected List<RomPatch> getPatches() {
        return Collections.emptyList();
    }

    /** 子类可覆写以注入派系专属逻辑（例如 AospComposeFamily 的 Compose 桥接） */
    protected void hookExtraOverlay(ClassLoader cl, HookContext ctx) {
    }

    protected void hookSignalAndStatusIcons(ClassLoader cl, HookContext ctx) {
        HookDescriptor desc = ctx.descriptor;
        ViewMountHelper mount = ctx.mountHelper;

        for (String clsName : desc.signalWifiClasses) {
            Class<?> c = HookBridge.findClassIfExists(clsName, cl);
            if (c == null) continue;
            ctx.recordHit("signal");
            hookHierarchyVisibility(c, ctx);
            HookBridge.hookAllConstructors(c, new HookBridge.HookCallback() {
                @Override
                protected void after(HookBridge.HookParam cb) {
                    if (cb.thisObject instanceof View) {
                        final View v = (View) cb.thisObject;
                        v.post(() -> mount.deferredGoneIfNotExempt(v, 0));
                    }
                }
            });
        }

        for (String icName : desc.statusIconClasses) {
            Class<?> ic = HookBridge.findClassIfExists(icName, cl);
            if (ic == null) continue;
            ctx.recordHit("statusIcon");
            hookSlotVisibilityClass(ic, ctx);
        }

        // Android 15–17 SingleBindableStatusBarIconView（双卡合并/5G 图标槽位）
        Class<?> singleBindable = HookBridge.findClassIfExists(
                "com.android.systemui.statusbar.pipeline.shared.ui.view.SingleBindableStatusBarIconView", cl);
        if (singleBindable != null) {
            ctx.recordHit("statusIcon");
            hookSlotVisibilityClass(singleBindable, ctx);
            HookBridge.hookAllMethods(singleBindable, "initView", new HookBridge.HookCallback() {
                @Override
                protected void after(HookBridge.HookParam cb) {
                    if (cb.thisObject instanceof View) {
                        final View v = (View) cb.thisObject;
                        Object[] args = cb.args;
                        final String slot = (args != null && args.length > 0 && args[0] instanceof String)
                                ? (String) args[0] : mount.readStatIconSlot(v);
                        if (mount.isTargetHiddenSlot(slot)) {
                            v.post(() -> {
                                if (!mount.isExemptArea(v)) {
                                    mount.killSlotIcon(v, slot);
                                }
                            });
                        }
                    }
                }
            });
        }

        for (String containerClsName : desc.iconContainerClasses) {
            Class<?> iconContainerClass = HookBridge.findClassIfExists(containerClsName, cl);
            if (iconContainerClass == null) continue;
            ctx.recordHit("iconContainer");
            HookBridge.hookAllMethods(iconContainerClass, "onViewAdded", new HookBridge.HookCallback() {
                @Override
                protected void after(HookBridge.HookParam cb) {
                    Object[] args = cb.args;
                    if (args != null && args.length > 0 && args[0] instanceof View) {
                        View child = (View) args[0];
                        if (!CapsuleViewManager.isOurCapsuleView(child) && !mount.isExemptArea(child)) {
                            if (mount.isSlotIconClass(child)) {
                                String slot = mount.readStatIconSlot(child);
                                if (mount.isTargetHiddenSlot(slot)) {
                                    mount.killSlotIcon(child, slot);
                                }
                                child.postDelayed(() -> {
                                    try {
                                        String s2 = mount.readStatIconSlot(child);
                                        if (mount.isTargetHiddenSlot(s2) && !mount.isExemptArea(child)) {
                                            mount.killSlotIcon(child, s2);
                                        }
                                    } catch (Throwable ignored) {}
                                }, 600);
                            }
                        }
                        if (mount.isSignalOrWifiView(child)) {
                            child.setVisibility(View.GONE);
                        }
                    }
                }
            });
        }

        // AOSP 12–17 TintedIconManager / StatusBarIconControllerImpl 槽位黑名单拦截
        hookIconManagerBlockList(cl, ctx);
    }

    protected void hookIconManagerBlockList(ClassLoader cl, HookContext ctx) {
        Class<?> iconMgr = HookBridge.findClassIfExists(
                "com.android.systemui.statusbar.phone.ui.IconManager", cl);
        if (iconMgr == null) {
            Class<?> tintedMgr = HookBridge.findClassIfExists(
                    "com.android.systemui.statusbar.phone.ui.TintedIconManager", cl);
            iconMgr = (tintedMgr != null && hasDeclaredMethod(tintedMgr, "setBlockList"))
                    ? tintedMgr : (tintedMgr != null ? tintedMgr.getSuperclass() : null);
        }
        if (iconMgr != null && iconMgr != Object.class) {
            ctx.recordHit("blockList");
            HookBridge.hookAllMethods(iconMgr, "setBlockList", new HookBridge.HookCallback() {
                @Override
                protected void before(HookBridge.HookParam cb) {
                    if (!shouldBlockIconManagerLocation(cb.thisObject, ctx)) return;
                    if (cb.args == null || cb.args.length == 0) return;
                    ArrayList<String> list = new ArrayList<>();
                    if (cb.args[0] instanceof Collection<?>) {
                        for (Object o : (Collection<?>) cb.args[0]) {
                            if (o instanceof String) list.add((String) o);
                        }
                    }
                    if (!list.contains("wifi")) list.add("wifi");
                    if (!list.contains("mobile")) list.add("mobile");
                    if (!list.contains("vpn")) list.add("vpn");
                    cb.setArg(0, list);
                }
            });
        }

        Class<?> iconCtrl = HookBridge.findClassIfExists(
                "com.android.systemui.statusbar.phone.ui.StatusBarIconControllerImpl", cl);
        if (iconCtrl != null) {
            ctx.recordHit("blockList");
            HookBridge.hookAllMethods(iconCtrl, "addIconGroup", new HookBridge.HookCallback() {
                @Override
                protected void before(HookBridge.HookParam cb) {
                    if (cb.args == null || cb.args.length == 0) return;
                    Object group = cb.args[0];
                    if (!shouldBlockIconManagerLocation(group, ctx)) return;
                    Object bl = HookBridge.getObjectField(group, "mBlockList");
                    if (bl instanceof List<?>) {
                        @SuppressWarnings("unchecked")
                        List<String> list = (List<String>) bl;
                        try {
                            if (!list.contains("wifi")) list.add("wifi");
                            if (!list.contains("mobile")) list.add("mobile");
                            if (!list.contains("vpn")) list.add("vpn");
                        } catch (Throwable ignored) {}
                    }
                }
            });
        }
    }

    protected boolean shouldBlockIconManagerLocation(Object iconManager, HookContext ctx) {
        if (iconManager == null) return true;
        Object loc = HookBridge.getObjectField(iconManager, "mLocation");
        if (loc == null) return true;
        String ls = String.valueOf(loc).toUpperCase(Locale.US);
        if (ls.contains("KEYGUARD")) return ctx.viewManager.getConfig().showOnLockscreen;
        if (ls.contains("QS") || ls.contains("SHADE")) return ctx.viewManager.getConfig().showOnQsHeader;
        return true;
    }

    protected void hookHierarchyVisibility(Class<?> startClass, HookContext ctx) {
        ViewMountHelper mount = ctx.mountHelper;
        Class<?> curr = startClass;
        while (curr != null && curr != android.view.ViewGroup.class && curr != View.class && curr != Object.class) {
            if (ctx.hookedClasses.add(curr)) {
                HookBridge.hookAllMethods(curr, "isIconVisible", new HookBridge.HookCallback() {
                    @Override
                    protected void before(HookBridge.HookParam cb) {
                        if (mount.isSignalOrWifiView(cb.thisObject)) {
                            cb.returnAndSkip(false);
                        }
                    }
                });
                HookBridge.hookAllMethods(curr, "getVisibleState", new HookBridge.HookCallback() {
                    @Override
                    protected void before(HookBridge.HookParam cb) {
                        if (mount.isSignalOrWifiView(cb.thisObject)) {
                            cb.returnAndSkip(2);
                        }
                    }
                });
                HookBridge.hookAllMethods(curr, "setVisibleState", new HookBridge.HookCallback() {
                    @Override
                    protected void before(HookBridge.HookParam cb) {
                        Object[] args = cb.args;
                        if (mount.isSignalOrWifiView(cb.thisObject) && args != null && args.length > 0) {
                            cb.setArg(0, 2);
                        }
                    }
                });
            }
            curr = curr.getSuperclass();
        }
    }

    protected void hookSlotVisibilityClass(Class<?> ic, HookContext ctx) {
        if (ic == null) return;
        ViewMountHelper mount = ctx.mountHelper;
        HookBridge.hookAllMethods(ic, "isIconVisible", new HookBridge.HookCallback() {
            @Override
            protected void before(HookBridge.HookParam cb) {
                if (cb.thisObject instanceof View && mount.isHiddenSlotIcon((View) cb.thisObject)) {
                    cb.returnAndSkip(false);
                }
            }
        });
        HookBridge.hookAllMethods(ic, "getVisibleState", new HookBridge.HookCallback() {
            @Override
            protected void before(HookBridge.HookParam cb) {
                if (cb.thisObject instanceof View && mount.isHiddenSlotIcon((View) cb.thisObject)) {
                    cb.returnAndSkip(2);
                }
            }
        });
        HookBridge.hookAllMethods(ic, "setVisibleState", new HookBridge.HookCallback() {
            @Override
            protected void before(HookBridge.HookParam cb) {
                Object[] args = cb.args;
                if (cb.thisObject instanceof View && mount.isHiddenSlotIcon((View) cb.thisObject)
                        && args != null && args.length > 0) {
                    cb.setArg(0, 2);
                }
            }
        });
    }

    protected void hookBatteryHiding(ClassLoader cl, HookContext ctx) {
        ViewMountHelper mount = ctx.mountHelper;

        HookBridge.findAndHookMethod(View.class, "setVisibility", new Class<?>[]{int.class}, new HookBridge.HookCallback() {
            @Override
            protected void before(HookBridge.HookParam cb) {
                Object[] args = cb.args;
                if (args == null || args.length == 0 || ((int) args[0]) == View.GONE) return;
                if (!(cb.thisObject instanceof View)) return;
                View v = (View) cb.thisObject;
                int action = mount.fastCheckVisibilityInterception(v);
                if (action == 1) {
                    cb.setArg(0, View.GONE);
                } else if (action == 2) {
                    cb.setArg(0, View.GONE);
                    if (v instanceof ImageView) {
                        try { ((ImageView) v).setImageDrawable(null); }
                        catch (Throwable ignored) {}
                    }
                }
            }
        });

        HookBridge.findAndHookMethod(View.class, "setAlpha", new Class<?>[]{float.class}, new HookBridge.HookCallback() {
            @Override
            protected void before(HookBridge.HookParam cb) {
                Object[] args = cb.args;
                if (args != null && args.length > 0 && ((float) args[0]) > 0f
                        && cb.thisObject instanceof View
                        && CapsuleViewManager.HIDDEN_BATTERY_TAG.equals(((View) cb.thisObject).getTag())) {
                    cb.setArg(0, 0f);
                }
            }
        });

        for (String clsName : ctx.descriptor.batteryClasses) {
            Class<?> c = HookBridge.findClassIfExists(clsName, cl);
            if (c == null) continue;
            ctx.recordHit("battery");
            HookBridge.hookAllConstructors(c, new HookBridge.HookCallback() {
                @Override
                protected void after(HookBridge.HookParam cb) {
                    if (cb.thisObject instanceof View) {
                        final View v = (View) cb.thisObject;
                        v.post(() -> mount.deferredGoneIfNotExempt(v, 0));
                    }
                }
            });
        }

        // AOSP 16+ UnifiedBatteryViewBinder.bind
        Class<?> unifiedBatBinder = HookBridge.findClassIfExists(
                "com.android.systemui.statusbar.pipeline.battery.ui.binder.UnifiedBatteryViewBinder", cl);
        if (unifiedBatBinder != null) {
            ctx.recordHit("battery");
            HookBridge.hookAllMethods(unifiedBatBinder, "bind", new HookBridge.HookCallback() {
                @Override
                protected void after(HookBridge.HookParam cb) {
                    Object[] args = cb.args;
                    if (args != null && args.length > 0 && args[0] instanceof View) {
                        final View bv = (View) args[0];
                        ctx.viewManager.trackBoundBatteryView(bv);
                        Runnable hideRun = () -> mount.enforceHiddenBatteryView(bv);
                        bv.post(hideRun);
                        bv.postDelayed(hideRun, 400);
                        bv.postDelayed(hideRun, 1200);
                    }
                }
            });
        }

        // 全系统屏蔽插电时弹出的原生充电电池气泡，保留隐私指示器
        Class<?> animScheduler = HookBridge.findClassIfExists(
                "com.android.systemui.statusbar.events.SystemStatusAnimationSchedulerImpl", cl);
        if (animScheduler != null) {
            ctx.recordHit("chargeChip");
            HookBridge.hookAllMethods(animScheduler, "onStatusEvent", new HookBridge.HookCallback() {
                @Override
                protected void before(HookBridge.HookParam cb) {
                    if (cb.args != null) {
                        for (Object a : cb.args) {
                            if (a != null && a.getClass().getName().contains("BatteryEvent")) {
                                cb.returnAndSkip(null);
                                return;
                            }
                        }
                    }
                }
            });
        }

        Class<?> batChipKt = HookBridge.findClassIfExists(
                "com.android.systemui.statusbar.events.ui.view.BatteryStatusEventComposeChipKt", cl);
        if (batChipKt != null) {
            ctx.recordHit("chargeChip");
            HookBridge.hookAllMethods(batChipKt, "UnifiedBatteryChip", new HookBridge.HookCallback() {
                @Override
                protected void before(HookBridge.HookParam cb) {
                    cb.returnAndSkip(null);
                }
            });
        }
    }

    protected void hookDarkColor(ClassLoader cl, HookContext ctx) {
        for (String clsName : ctx.descriptor.darkDispatcherClasses) {
            Class<?> darkImpl = HookBridge.findClassIfExists(clsName, cl);
            if (darkImpl == null) continue;
            ctx.recordHit("darkTint");
            for (String m : ctx.descriptor.darkTintMethodNames) {
                HookBridge.hookAllMethods(darkImpl, m, new HookBridge.HookCallback() {
                    @Override
                    protected void after(HookBridge.HookParam cb) {
                        try {
                            Object tintObj = HookBridge.getObjectField(cb.thisObject, "mIconTint");
                            if (!(tintObj instanceof Integer)) return;
                            ctx.viewManager.updateHomeTint((Integer) tintObj);
                        } catch (Throwable ignored) {}
                    }
                });
            }
        }
    }

    protected void hookKeyguardState(ClassLoader cl, HookContext ctx) {
        Class<?> kgStateCtrl = HookBridge.findClassIfExists(
                "com.android.systemui.statusbar.policy.KeyguardStateControllerImpl", cl);
        if (kgStateCtrl != null) {
            ctx.recordHit("kgState");
            HookBridge.hookAllMethods(kgStateCtrl, "notifyKeyguardState", new HookBridge.HookCallback() {
                @Override
                protected void after(HookBridge.HookParam cb) {
                    Object[] args = cb.args;
                    if (args != null && args.length > 0 && args[0] instanceof Boolean) {
                        ctx.viewManager.setKeyguardShowing((Boolean) args[0]);
                    }
                }
            });
        }
    }

    protected void hookQsTiles(ClassLoader cl, HookContext ctx) {
        int hits = ctx.tileBridge.hookTilesAndHosts(
                cl, ctx.descriptor.qsTileClasses, ctx.descriptor.qsHostClasses);
        ctx.recordHits("qs", hits);
    }

    protected void hookStatusBarContainers(ClassLoader cl, HookContext ctx) {
        ViewMountHelper mount = ctx.mountHelper;
        CapsuleViewManager vm = ctx.viewManager;

        // 1. 主状态栏 View
        for (String clsName : ctx.descriptor.statusBarViewClasses) {
            Class<?> sbClass = HookBridge.findClassIfExists(clsName, cl);
            if (sbClass == null || !hasDeclaredMethod(sbClass, "onFinishInflate")) continue;
            ctx.recordHit("container");
            HookBridge.findAndHookMethod(sbClass, "onFinishInflate", new Class<?>[0], new HookBridge.HookCallback() {
                @Override
                protected void after(HookBridge.HookParam cb) {
                    if (cb.thisObject instanceof View) {
                        if (vm.isComposeHomeSlotMounted()) return;
                        final View v = (View) cb.thisObject;
                        if (clsName.contains("Miui")) {
                            v.post(() -> mount.tryAttachToRoot(v, false));
                        } else {
                            mount.tryAttachToRoot(v, false);
                        }
                    }
                }
            });
        }

        // 1.5 主状态栏 Controller（兼容 LineageOS 等移除 CollapsedStatusBarFragment 的新版 AOSP）
        for (String clsName : ctx.descriptor.statusBarControllerClasses) {
            Class<?> ctrlClass = HookBridge.findClassIfExists(clsName, cl);
            if (ctrlClass == null) continue;
            ctx.recordHit("container");
            HookBridge.hookAllMethods(ctrlClass, "onViewAttached", new HookBridge.HookCallback() {
                @Override
                protected void after(HookBridge.HookParam cb) {
                    if (vm.isComposeHomeSlotMounted()) return;
                    Object mv = HookBridge.getObjectField(cb.thisObject, "mView");
                    if (mv instanceof View) {
                        final View v = (View) mv;
                        v.post(() -> mount.tryAttachToRoot(v, false));
                    }
                }
            });
        }

        // 2. 主状态栏 Fragment
        for (String clsName : ctx.descriptor.statusBarFragmentClasses) {
            Class<?> fragClass = HookBridge.findClassIfExists(clsName, cl);
            if (fragClass == null) continue;
            ctx.recordHit("container");
            HookBridge.findAndHookMethod(fragClass, "onViewCreated", new Class<?>[]{View.class, Bundle.class}, new HookBridge.HookCallback() {
                @Override
                protected void after(HookBridge.HookParam cb) {
                    Object[] args = cb.args;
                    if (args != null && args.length > 0 && args[0] instanceof View) {
                        if (vm.isComposeHomeSlotMounted()) return;
                        final View v = (View) args[0];
                        if (clsName.contains("Miui")) {
                            v.post(() -> mount.tryAttachToRoot(v, false));
                        } else {
                            mount.tryAttachToRoot(v, false);
                        }
                    }
                }
            });
        }

        // 3. 锁屏状态栏 View
        for (String clsName : ctx.descriptor.keyguardViewClasses) {
            Class<?> kgSbClass = HookBridge.findClassIfExists(clsName, cl);
            if (kgSbClass == null) continue;
            ctx.recordHit("keyguard");
            if (hasDeclaredMethod(kgSbClass, "onFinishInflate")) {
                HookBridge.findAndHookMethod(kgSbClass, "onFinishInflate", new Class<?>[0], new HookBridge.HookCallback() {
                    @Override
                    protected void after(HookBridge.HookParam cb) {
                        if (cb.thisObject instanceof View) {
                            final View kgView = (View) cb.thisObject;
                            vm.loadSysuiCacheIfNeeded(kgView.getContext());
                            if (vm.getConfig().showOnLockscreen) {
                                kgView.post(() -> {
                                    mount.hideKeyguardNativeBattery(kgView);
                                    mount.tryAttachToRoot(kgView, false);
                                });
                                kgView.postDelayed(() -> {
                                    if (vm.getConfig().showOnLockscreen) {
                                        mount.hideKeyguardNativeBattery(kgView);
                                        mount.tryAttachToRoot(kgView, false);
                                    }
                                }, 500);
                            }
                        }
                    }
                });
            }
            HookBridge.hookAllMethods(kgSbClass, "updateVisibilities", new HookBridge.HookCallback() {
                @Override
                protected void after(HookBridge.HookParam cb) {
                    if (cb.thisObject instanceof View && vm.getConfig().showOnLockscreen) {
                        mount.hideKeyguardNativeBattery((View) cb.thisObject);
                    }
                }
            });
        }

        // 4. 锁屏状态栏 Controller
        for (String clsName : ctx.descriptor.keyguardControllerClasses) {
            Class<?> kgCtrlClass = HookBridge.findClassIfExists(clsName, cl);
            if (kgCtrlClass == null) continue;
            ctx.recordHit("keyguard");
            HookBridge.hookAllMethods(kgCtrlClass, "onViewAttached", new HookBridge.HookCallback() {
                @Override
                protected void after(HookBridge.HookParam cb) {
                    Object mv = HookBridge.getObjectField(cb.thisObject, "mView");
                    Object batComposeObj = HookBridge.getObjectField(cb.thisObject, "mBatteryComposeView");
                    if (mv instanceof View) {
                        final View kgView = (View) mv;
                        final View batCompose = (batComposeObj instanceof View) ? (View) batComposeObj : null;
                        vm.loadSysuiCacheIfNeeded(kgView.getContext());
                        if (vm.getConfig().showOnLockscreen) {
                            kgView.post(() -> {
                                if (batCompose != null) mount.enforceHiddenBatteryView(batCompose);
                                mount.hideKeyguardNativeBattery(kgView);
                                mount.tryAttachToRoot(kgView, false);
                            });
                            kgView.postDelayed(() -> {
                                if (vm.getConfig().showOnLockscreen) {
                                    mount.hideKeyguardNativeBattery(kgView);
                                    mount.tryAttachToRoot(kgView, false);
                                }
                            }, 350);
                        }
                    }
                }
            });
        }
    }

    protected void applyPatches(ClassLoader cl, HookContext ctx) {
        for (RomPatch patch : getPatches()) {
            try {
                if (patch.matches(cl)) {
                    patch.apply(cl, ctx);
                    ctx.recordHit("patch:" + patch.getName());
                    HookBridge.log("CapsuleBar [" + getId() + "] PATCH applied: " + patch.getName());
                }
            } catch (Throwable t) {
                HookBridge.log("CapsuleBar [" + getId() + "] PATCH fail " + patch.getName() + ": " + t);
            }
        }
    }

    protected static boolean hasDeclaredMethod(Class<?> cls, String name) {
        for (Method m : cls.getDeclaredMethods()) {
            if (name.equals(m.getName())) return true;
        }
        return false;
    }
}
