package com.circular.evox.family;

import android.os.Bundle;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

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
                            mount.collapseHiddenView(child);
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
        if (!ctx.viewManager.isSysuiCacheLoaded()) {
            android.content.Context c = null;
            Object ctxObj = HookBridge.getObjectField(iconManager, "mContext");
            if (ctxObj instanceof android.content.Context) {
                c = (android.content.Context) ctxObj;
            } else {
                Object grp = HookBridge.getObjectField(iconManager, "mGroup");
                if (grp instanceof View) c = ((View) grp).getContext();
            }
            if (c != null) ctx.viewManager.loadSysuiCacheIfNeeded(c);
        }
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

        // AOSP 16+ UnifiedBatteryViewBinder.bind（Android 17 Compose 派系直接跳过，避免误伤 Compose 宿主）
        Class<?> unifiedBatBinder = AospComposeFamily.isActive ? null : HookBridge.findClassIfExists(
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
                            Object useTint = HookBridge.getObjectField(cb.thisObject, "mUseTint");
                            if (Boolean.FALSE.equals(useTint)) {
                                Object intensity = HookBridge.getObjectField(cb.thisObject, "mDarkIntensity");
                                if (intensity instanceof Float) {
                                    int tint = ((Float) intensity) > 0.35f ? 0xCC000000 : android.graphics.Color.WHITE;
                                    ctx.viewManager.updateHomeTint(tint);
                                    return;
                                }
                            }
                            Object tintObj = HookBridge.getObjectField(cb.thisObject, "mIconTint");
                            if (tintObj instanceof Integer) {
                                ctx.viewManager.updateHomeTint((Integer) tintObj);
                                return;
                            }
                            Object intensity = HookBridge.getObjectField(cb.thisObject, "mDarkIntensity");
                            if (intensity instanceof Float) {
                                int tint = ((Float) intensity) > 0.35f ? 0xCC000000 : android.graphics.Color.WHITE;
                                ctx.viewManager.updateHomeTint(tint);
                            }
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
            if (hasDeclaredMethod(kgStateCtrl, "notifyKeyguardGoingAway")) {
                HookBridge.hookAllMethods(kgStateCtrl, "notifyKeyguardGoingAway", new HookBridge.HookCallback() {
                    @Override
                    protected void after(HookBridge.HookParam cb) {
                        Object[] args = cb.args;
                        if (args != null && args.length > 0 && Boolean.TRUE.equals(args[0])) {
                            ctx.viewManager.setKeyguardShowing(false);
                        }
                    }
                });
            }
        }
        // 同步监听 StatusBarStateControllerImpl.setState：STATE_SHADE(0) 立即恢复非锁屏态，防止 Android 16/17 仅走状态机解锁时漏触
        Class<?> sbStateCtrl = HookBridge.findClassIfExists(
                "com.android.systemui.statusbar.StatusBarStateControllerImpl", cl);
        if (sbStateCtrl != null && hasDeclaredMethod(sbStateCtrl, "setState")) {
            ctx.recordHit("kgState");
            HookBridge.hookAllMethods(sbStateCtrl, "setState", new HookBridge.HookCallback() {
                @Override
                protected void after(HookBridge.HookParam cb) {
                    Object[] args = cb.args;
                    if (args != null && args.length > 0 && args[0] instanceof Integer) {
                        int st = (Integer) args[0];
                        if (st == 0) {
                            ctx.viewManager.setKeyguardShowing(false);
                        } else if (st == 1) {
                            ctx.viewManager.setKeyguardShowing(true);
                        }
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
                                    if (ViewMountHelper.findExistingCapsuleView(kgView) == null) {
                                        mount.tryAttachToRoot(kgView, false);
                                    }
                                    syncKeyguardTintFromView(kgView, null, vm);
                                });
                                kgView.postDelayed(() -> {
                                    if (vm.getConfig().showOnLockscreen) {
                                        mount.hideKeyguardNativeBattery(kgView);
                                        if (ViewMountHelper.findExistingCapsuleView(kgView) == null) {
                                            mount.tryAttachToRoot(kgView, false);
                                        }
                                    }
                                }, 500);
                                kgView.postDelayed(() -> {
                                    if (vm.getConfig().showOnLockscreen
                                            && ViewMountHelper.findExistingCapsuleView(kgView) == null) {
                                        mount.hideKeyguardNativeBattery(kgView);
                                        mount.tryAttachToRoot(kgView, false);
                                    }
                                }, 1400);
                            }
                            kgView.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                                @Override
                                public void onViewAttachedToWindow(View v) {
                                    vm.loadSysuiCacheIfNeeded(v.getContext());
                                    if (vm.getConfig().showOnLockscreen) {
                                        v.post(() -> {
                                            mount.hideKeyguardNativeBattery(v);
                                            if (ViewMountHelper.findExistingCapsuleView(v) == null) {
                                                mount.tryAttachToRoot(v, false);
                                            }
                                            syncKeyguardTintFromView(v, null, vm);
                                        });
                                    }
                                }

                                @Override
                                public void onViewDetachedFromWindow(View v) {}
                            });
                        }
                    }
                });
            }
            HookBridge.hookAllMethods(kgSbClass, "updateVisibilities", new HookBridge.HookCallback() {
                @Override
                protected void after(HookBridge.HookParam cb) {
                    if (cb.thisObject instanceof View) {
                        View kgView = (View) cb.thisObject;
                        vm.loadSysuiCacheIfNeeded(kgView.getContext());
                        if (vm.getConfig().showOnLockscreen) {
                            mount.hideKeyguardNativeBattery(kgView);
                            if (ViewMountHelper.findExistingCapsuleView(kgView) == null) {
                                mount.tryAttachToRoot(kgView, false);
                            }
                            syncKeyguardTintFromView(kgView, null, vm);
                        }
                    }
                }
            });
            for (String tintMethod : new String[]{"onThemeChanged", "updateIconsAndTextColors", "onOverlayChanged", "onDarkChanged", "applyIconDarkness", "setIconTint"}) {
                if (hasDeclaredMethod(kgSbClass, tintMethod)) {
                    HookBridge.hookAllMethods(kgSbClass, tintMethod, new HookBridge.HookCallback() {
                        @Override
                        protected void after(HookBridge.HookParam cb) {
                            if (cb.thisObject instanceof View) {
                                Object mgr = (cb.args != null && cb.args.length > 0) ? cb.args[0] : null;
                                syncKeyguardTintFromView((View) cb.thisObject, mgr, vm);
                            }
                        }
                    });
                }
            }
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
                                Object mgr = HookBridge.getObjectField(cb.thisObject, "mTintedIconManager");
                                syncKeyguardTintFromView(kgView, mgr, vm);
                            });
                            kgView.postDelayed(() -> {
                                if (vm.getConfig().showOnLockscreen) {
                                    mount.hideKeyguardNativeBattery(kgView);
                                    mount.tryAttachToRoot(kgView, false);
                                    Object mgr = HookBridge.getObjectField(cb.thisObject, "mTintedIconManager");
                                    syncKeyguardTintFromView(kgView, mgr, vm);
                                }
                            }, 350);
                        }
                    }
                }
            });
            for (String ctrlMethod : new String[]{"onThemeChanged", "updateViewState"}) {
                if (hasDeclaredMethod(kgCtrlClass, ctrlMethod)) {
                    HookBridge.hookAllMethods(kgCtrlClass, ctrlMethod, new HookBridge.HookCallback() {
                        @Override
                        protected void after(HookBridge.HookParam cb) {
                            Object mv = HookBridge.getObjectField(cb.thisObject, "mView");
                            Object mgr = HookBridge.getObjectField(cb.thisObject, "mTintedIconManager");
                            if (mv instanceof View) {
                                syncKeyguardTintFromView((View) mv, mgr, vm);
                            }
                        }
                    });
                }
            }
        }
    }

    /**
     * 从 KeyguardStatusBarView / TintedIconManager 同步锁屏顶栏真实反色到锁屏胶囊，
     * 解决浅色锁屏壁纸或壁纸明暗切换时锁屏胶囊偶发停留在默认白色不反色的问题。
     */
    protected void syncKeyguardTintFromView(View kgView, Object tintedMgr, CapsuleViewManager vm) {
        if (kgView == null || vm == null) return;
        try {
            Integer color = extractTintFromIconManager(tintedMgr);
            if (color == null) {
                Object viewMgr = HookBridge.getObjectField(kgView, "mTintedIconManager");
                color = extractTintFromIconManager(viewMgr);
            }
            if (color == null) {
                for (String field : new String[]{"mIconTint", "mCurrentIconTint", "mTextColor"}) {
                    Object obj = HookBridge.getObjectField(kgView, field);
                    if (obj instanceof Integer && Color.alpha((Integer) obj) >= 0x40) {
                        color = (Integer) obj;
                        break;
                    }
                }
            }
            if (color == null) {
                Object carrier = HookBridge.getObjectField(kgView, "mCarrierLabel");
                if (carrier instanceof TextView) {
                    int tc = ((TextView) carrier).getCurrentTextColor();
                    if (Color.alpha(tc) >= 0x40) {
                        color = tc;
                    }
                }
            }
            if (color == null) {
                for (String field : new String[]{"mDarkIntensity", "mIconDarkIntensity"}) {
                    Object di = HookBridge.getObjectField(kgView, field);
                    if (di instanceof Float) {
                        color = ((Float) di) > 0.35f ? 0xCC000000 : android.graphics.Color.WHITE;
                        break;
                    }
                }
            }
            if (color == null) {
                color = sampleVisibleTintFromSubtree(kgView, 0);
            }
            if (color != null) {
                vm.updateKeyguardTint(color);
            }
        } catch (Throwable ignored) {}
    }

    private static Integer extractTintFromIconManager(Object mgr) {
        if (mgr == null) return null;
        for (String field : new String[]{"mColor", "mForegroundColor", "mIconTint"}) {
            try {
                Object obj = HookBridge.getObjectField(mgr, field);
                if (obj instanceof Integer && Color.alpha((Integer) obj) >= 0x40) {
                    return (Integer) obj;
                }
            } catch (Throwable ignored) {}
        }
        return null;
    }

    private static Integer sampleVisibleTintFromSubtree(View view, int depth) {
        if (view == null || depth > 5) return null;
        if (view.getVisibility() != View.VISIBLE) return null;
        String cls = view.getClass().getName();
        if (cls.contains("CircularStatusView")) return null;
        if (view instanceof TextView) {
            CharSequence text = ((TextView) view).getText();
            if (text != null && text.length() > 0) {
                int tc = ((TextView) view).getCurrentTextColor();
                if (Color.alpha(tc) >= 0x40) return tc;
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) view;
            for (int i = 0; i < vg.getChildCount(); i++) {
                Integer found = sampleVisibleTintFromSubtree(vg.getChildAt(i), depth + 1);
                if (found != null) return found;
            }
        }
        if (view instanceof ImageView) {
            ColorStateList csl = ((ImageView) view).getImageTintList();
            if (csl != null) {
                int ic = csl.getDefaultColor();
                if (Color.alpha(ic) >= 0x40) return ic;
            }
        }
        return null;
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
