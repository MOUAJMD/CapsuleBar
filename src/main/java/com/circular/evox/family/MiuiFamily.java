package com.circular.evox.family;

import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.Space;

import com.circular.evox.CircularStatusView;
import com.circular.evox.HookBridge;
import com.circular.evox.core.CapsuleViewManager;
import com.circular.evox.core.ViewMountHelper;

import java.util.Collections;
import java.util.List;

/**
 * 小米派系：MIUI 14 / HyperOS 3 & 4（已结合 MIUI 14.0.2 & HyperOS 3/4 真机 DEX 校验）。
 * 继承 BaseViewFamily，增量叠加小米专属状态栏、锁屏、下拉通知栏与控制中心顶栏容器，
 * 并拦截 HyperOS 4 MiuiBatteryMeterView 的 Folme 显隐恢复方法。
 */
public final class MiuiFamily extends BaseViewFamily {

    private static final String[] PROBE_CLASSES = new String[]{
            "com.android.systemui.statusbar.phone.MiuiPhoneStatusBarView",
            "com.android.systemui.statusbar.phone.MiuiCollapsedStatusBarFragment",
            "com.android.systemui.statusbar.phone.MiuiKeyguardStatusBarView",
            "com.android.systemui.statusbar.views.MiuiBatteryMeterView",
            "com.android.systemui.statusbar.views.MiuiStatusBatteryContainer"
    };

    @Override
    public String getId() {
        return "MiuiFamily";
    }

    @Override
    public String getDisplayName() {
        return "MIUI / HyperOS";
    }

    @Override
    public int getPriority() {
        return 20;
    }

    @Override
    public boolean matches(ClassLoader cl) {
        for (String cls : PROBE_CLASSES) {
            if (HookBridge.findClassIfExists(cls, cl) != null) return true;
        }
        return false;
    }

    @Override
    public HookDescriptor buildDescriptor() {
        return HookDescriptor.createAospBaseline()
                .addIconContainerClasses(
                        "com.android.systemui.statusbar.views.MiuiStatusIconContainer",
                        "com.android.systemui.statusbar.views.MiuiStatusBatteryContainer"
                )
                .addExcludedLinearLayoutKeywords(
                        "MiuiStatusIconContainer",
                        "MiuiDripLeftStatusIconContainer",
                        "MiuiStatusBatteryContainer",
                        "MiuiNotificationHeaderView",
                        "MiuiHeaderView",
                        "QSControlCenterHeaderView"
                )
                .addBatteryClassExclusions(
                        "statusbatterycontainer"
                )
                .addBatteryClasses(
                        "com.android.systemui.statusbar.views.MiuiBatteryMeterView",
                        "com.android.systemui.statusbar.views.MiuiBatteryMeterIconView",
                        "com.android.systemui.statusbar.views.MiuiHollowBatteryMeterIconView"
                )
                .addStatusBarViewClasses(
                        "com.android.systemui.statusbar.phone.MiuiPhoneStatusBarView"
                )
                .addStatusBarFragmentClasses(
                        "com.android.systemui.statusbar.phone.MiuiCollapsedStatusBarFragment"
                )
                .addKeyguardViewClasses(
                        "com.android.systemui.statusbar.phone.MiuiKeyguardStatusBarView"
                )
                .addQsHeaderClassKeywords(
                        "MiuiNotificationHeaderView",
                        "MiuiHeaderView",
                        "ControlCenterStatusBar",
                        "QSControlCenterHeaderView",
                        "ControlCenter"
                )
                .addCandidateContainerIds(
                        "system_icon_area"
                )
                .addQsHeaderIdKeywords(
                        "control_center",
                        "notification_header",
                        "miui_header"
                );
    }

    @Override
    protected List<RomPatch> getPatches() {
        return Collections.singletonList(new MiuiHeaderAndControlCenterPatch());
    }

    @Override
    protected void hookExtraOverlay(ClassLoader cl, HookContext ctx) {
        // HyperOS 4 中 MiuiBatteryMeterView 新增 showView / animateShowView（Folme 动画恢复显示），
        // 拦截并保持非豁免区域电池隐藏
        Class<?> miuiBat = HookBridge.findClassIfExists(
                "com.android.systemui.statusbar.views.MiuiBatteryMeterView", cl);
        if (miuiBat != null) {
            for (String mName : new String[]{"showView", "animateShowView"}) {
                if (!hasDeclaredMethod(miuiBat, mName)) continue;
                ctx.recordHit("miuiBatteryGuard");
                HookBridge.hookAllMethods(miuiBat, mName, new HookBridge.HookCallback() {
                    @Override
                    protected void before(HookBridge.HookParam cb) {
                        if (cb.thisObject instanceof View) {
                            View bv = (View) cb.thisObject;
                            if (!ctx.mountHelper.isExemptArea(bv)) {
                                ctx.mountHelper.enforceHiddenBatteryView(bv);
                                cb.returnAndSkip(null);
                            }
                        }
                    }
                });
            }
        }
    }

    /**
     * MIUI 14 / HyperOS 下拉通知栏 (MiuiNotificationHeaderView) 与控制中心顶栏
     * (ControlCenterStatusBar / QSControlCenterHeaderView) 精准挂载与右对齐补丁，
     * 并兼容 MIUI 14 DarkIconDispatcherImpl 在 mUseTint=false 时的深浅反色同步。
     */
    private static final class MiuiHeaderAndControlCenterPatch implements RomPatch {

        private static final String PHONE_SB_VIEW =
                "com.android.systemui.statusbar.phone.MiuiPhoneStatusBarView";
        private static final String NOTIF_HEADER =
                "com.android.systemui.qs.MiuiNotificationHeaderView";
        private static final String CC_STATUS_BAR =
                "com.android.systemui.controlcenter.phone.widget.ControlCenterStatusBar";
        private static final String CC_HEADER =
                "com.android.systemui.controlcenter.phone.widget.QSControlCenterHeaderView";

        @Override
        public String getName() {
            return "MiuiHeaderAndControlCenterPatch";
        }

        @Override
        public boolean matches(ClassLoader cl) {
            return HookBridge.findClassIfExists(PHONE_SB_VIEW, cl) != null
                    || HookBridge.findClassIfExists(NOTIF_HEADER, cl) != null
                    || HookBridge.findClassIfExists(CC_STATUS_BAR, cl) != null
                    || HookBridge.findClassIfExists(CC_HEADER, cl) != null;
        }

        @Override
        public void apply(ClassLoader cl, HookContext ctx) {
            // 强制将主状态栏胶囊挂载在 MiuiPhoneStatusBarView.mSystemIconArea 内部：
            // 1) 对齐小米曲面屏右侧原生内边距，主界面不再偏右；
            // 2) MIUI 锁屏/下拉通知/控制中心由 MiuiCollapsedStatusBarFragment.hideSystemIconArea() 隐藏该容器，
            //    挂载在其内部可随系统原生同步隐藏，彻底消灭锁屏/通知栏/控制中心双胶囊重叠。
            Class<?> phoneSb = HookBridge.findClassIfExists(PHONE_SB_VIEW, cl);
            if (phoneSb != null) {
                HookBridge.HookCallback sbCb = new HookBridge.HookCallback() {
                    @Override
                    protected void after(HookBridge.HookParam cb) {
                        if (cb.thisObject instanceof ViewGroup) {
                            final ViewGroup sbView = (ViewGroup) cb.thisObject;
                            sbView.post(() -> ensureHomeCapsuleInsideSystemIconArea(sbView, ctx));
                            sbView.postDelayed(() -> ensureHomeCapsuleInsideSystemIconArea(sbView, ctx), 450);
                        }
                    }
                };
                HookBridge.hookAllMethods(phoneSb, "onFinishInflate", sbCb);
                HookBridge.hookAllMethods(phoneSb, "onAttachedToWindow", sbCb);
            }

            hookHeaderClass(cl, ctx, NOTIF_HEADER, "mBattery", "mSystemIconContainer");
            hookHeaderClass(cl, ctx, CC_HEADER, "mBattery", "mSystemIconContainer");
            hookHeaderClass(cl, ctx, CC_STATUS_BAR, "battery", "statusBarInner");

            // MIUI 14 DarkIconDispatcherImpl 在部分浅色主题下可能 mUseTint=false，兜底按 mDarkIntensity 同步反色
            Class<?> darkImpl = HookBridge.findClassIfExists(
                    "com.android.systemui.statusbar.phone.DarkIconDispatcherImpl", cl);
            if (darkImpl != null) {
                HookBridge.hookAllMethods(darkImpl, "applyDarkIntensity", new HookBridge.HookCallback() {
                    @Override
                    protected void after(HookBridge.HookParam cb) {
                        try {
                            Object useTint = HookBridge.getObjectField(cb.thisObject, "mUseTint");
                            if (Boolean.FALSE.equals(useTint)) {
                                Object intensity = HookBridge.getObjectField(cb.thisObject, "mDarkIntensity");
                                if (intensity instanceof Float) {
                                    int tint = ((Float) intensity) > 0.5f ? 0xCC000000 : Color.WHITE;
                                    ctx.viewManager.updateHomeTint(tint);
                                }
                            }
                        } catch (Throwable ignored) {}
                    }
                });
            }
        }

        private static void hookHeaderClass(ClassLoader cl, HookContext ctx,
                                            String className, String batField, String containerField) {
            Class<?> cls = HookBridge.findClassIfExists(className, cl);
            if (cls == null) return;
            HookBridge.hookAllMethods(cls, "onFinishInflate", new HookBridge.HookCallback() {
                @Override
                protected void after(HookBridge.HookParam cb) {
                    if (cb.thisObject instanceof View) {
                        final View header = (View) cb.thisObject;
                        header.post(() -> attachShadeCapsuleToMiuiHeader(header, batField, containerField, ctx));
                        header.postDelayed(() -> attachShadeCapsuleToMiuiHeader(header, batField, containerField, ctx), 400);
                    }
                }
            });
        }

        private static void attachShadeCapsuleToMiuiHeader(View header, String batField,
                                                           String containerField, HookContext ctx) {
            try {
                ctx.viewManager.loadSysuiCacheIfNeeded(header.getContext());
                if (!ctx.viewManager.getConfig().showOnQsHeader) return;

                Object batObj = HookBridge.getObjectField(header, batField);
                View bat = (batObj instanceof View) ? (View) batObj : null;
                Object contObj = HookBridge.getObjectField(header, containerField);
                View cont = (contObj instanceof View) ? (View) contObj : null;

                if (bat != null) {
                    bat.setVisibility(View.GONE);
                    bat.setAlpha(0f);
                    ctx.viewManager.trackBoundBatteryView(bat);
                }
                if (header instanceof ViewGroup) {
                    ctx.mountHelper.purgeNativeChildrenRecursive((ViewGroup) header);
                }

                // 优先挂在 mBattery 的水平 LinearLayout 父容器（仅排除 StatusIconContainer），
                // 避免因 Header 自身在排除列表中而退化为 FrameLayout 悬浮覆盖左侧网速图标
                ViewGroup target = null;
                View anchor = null;
                if (bat != null && bat.getParent() instanceof LinearLayout) {
                    LinearLayout bp = (LinearLayout) bat.getParent();
                    String bpName = bp.getClass().getName();
                    boolean isIconContainer = bpName.contains("StatusIconContainer")
                            || bpName.contains("MiuiStatusBatteryContainer");
                    if (!isIconContainer && bp.getOrientation() == LinearLayout.HORIZONTAL) {
                        target = bp;
                        anchor = bat;
                    }
                }
                if (target == null && cont instanceof ViewGroup) {
                    ViewGroup cg = (ViewGroup) cont;
                    if (ctx.mountHelper.isSafeHorizontalLinearLayout(cg)) {
                        target = cg;
                    } else if (cg instanceof FrameLayout) {
                        target = cg;
                    }
                }
                if (target == null && header instanceof FrameLayout) {
                    target = (ViewGroup) header;
                }
                if (target == null) return;

                float density = target.getResources().getDisplayMetrics().density;
                int desiredEndMarginDp = Math.max(10, readViewEndInsetDp(bat, density) + 4);
                View existing = ViewMountHelper.findExistingCapsuleView(header);
                if (existing != null) {
                    if (existing.getParent() == target) {
                        if (existing instanceof CircularStatusView) {
                            CircularStatusView existingCv = (CircularStatusView) existing;
                            if (existingCv.baseEndMarginDp != desiredEndMarginDp) {
                                existingCv.baseEndMarginDp = desiredEndMarginDp;
                                existingCv.syncOffsetXLayout();
                            }
                        }
                        return;
                    }
                    if (existing.getParent() instanceof ViewGroup) {
                        try { ((ViewGroup) existing.getParent()).removeView(existing); } catch (Throwable ignored) {}
                    }
                }

                target.setClipChildren(false);
                target.setClipToPadding(false);
                ViewParent tp = target.getParent();
                for (int i = 0; i < 2 && tp instanceof ViewGroup; i++) {
                    ((ViewGroup) tp).setClipChildren(false);
                    ((ViewGroup) tp).setClipToPadding(false);
                    tp = tp.getParent();
                }

                ctx.viewManager.ensureControlReceiver(target.getContext());
                CircularStatusView cv = ctx.viewManager.createConfiguredView(
                        target.getContext(), CapsuleViewManager.SHADE_VIEW_TAG);
                // MIUI 14 下拉通知/控制中心隐藏原生电池后会丢失其自带右侧留白，补足 10dp 右边距与锁屏对齐
                cv.baseEndMarginDp = desiredEndMarginDp;

                if (target instanceof LinearLayout) {
                    LinearLayout ll = (LinearLayout) target;
                    // 若容器无右对齐且无 weight 占位子视图：不改整个 LinearLayout 的 gravity（否则控制中心左侧设备名会跑去右边），
                    // 而是在胶囊前插入一个 0dp/weight=1 的弹性 Space，既保持左侧设备名靠左，又把胶囊稳定推到最右侧
                    int hGrav = ll.getGravity() & Gravity.HORIZONTAL_GRAVITY_MASK;
                    boolean needRightSpacer = (hGrav == Gravity.NO_GRAVITY
                            || hGrav == Gravity.LEFT
                            || hGrav == Gravity.START);
                    if (needRightSpacer) {
                        boolean hasWeightedChild = false;
                        for (int i = 0; i < ll.getChildCount(); i++) {
                            View c = ll.getChildAt(i);
                            if ("capsulebar_miui_spacer".equals(c.getTag())) {
                                hasWeightedChild = true;
                                break;
                            }
                            ViewGroup.LayoutParams clp = c.getLayoutParams();
                            if (clp instanceof LinearLayout.LayoutParams && ((LinearLayout.LayoutParams) clp).weight > 0f) {
                                hasWeightedChild = true;
                                break;
                            }
                        }
                        if (!hasWeightedChild) {
                            Space spacer = new Space(target.getContext());
                            spacer.setTag("capsulebar_miui_spacer");
                            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, 1, 1f);
                            int sIdx = anchor != null ? ll.indexOfChild(anchor) : -1;
                            if (sIdx >= 0 && sIdx <= ll.getChildCount()) {
                                ll.addView(spacer, sIdx, slp);
                            } else {
                                ll.addView(spacer, slp);
                            }
                        }
                    }
                    LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                    );
                    llp.gravity = Gravity.CENTER_VERTICAL;
                    llp.setMarginStart((int) (2 * density));
                    llp.setMarginEnd((int) (2 * density));
                    int idx = anchor != null ? ll.indexOfChild(anchor) : -1;
                    if (idx >= 0 && idx < ll.getChildCount()) {
                        ll.addView(cv, idx + 1, llp);
                    } else {
                        ll.addView(cv, llp);
                    }
                    cv.syncOffsetXLayout();
                } else if (target instanceof FrameLayout) {
                    FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                    );
                    flp.gravity = Gravity.END | Gravity.CENTER_VERTICAL;
                    flp.setMarginEnd((int) (20 * density));
                    target.addView(cv, flp);
                }

                ctx.viewManager.registerAndBindView(target.getContext(), cv);
            } catch (Throwable t) {
                HookBridge.log("CapsuleBar MiuiHeaderPatch err: " + t);
            }
        }
        private static int readViewEndInsetDp(View v, float density) {
            if (v == null || density <= 0f) return 0;
            int px = v.getPaddingEnd();
            ViewGroup.LayoutParams lp = v.getLayoutParams();
            if (lp instanceof ViewGroup.MarginLayoutParams) {
                px += ((ViewGroup.MarginLayoutParams) lp).getMarginEnd();
            }
            return Math.min(16, Math.max(0, Math.round(px / density)));
        }

        private static boolean isDescendantOf(View child, View ancestor) {
            if (child == null || ancestor == null) return false;
            View cur = child;
            while (cur != null) {
                if (cur == ancestor) return true;
                ViewParent p = cur.getParent();
                cur = (p instanceof View) ? (View) p : null;
            }
            return false;
        }

        private static void removeStrayCapsulesOutside(ViewGroup root, View keepArea) {
            for (int i = root.getChildCount() - 1; i >= 0; i--) {
                View c = root.getChildAt(i);
                if (c == keepArea) continue;
                if (CapsuleViewManager.isOurCapsuleView(c)) {
                    try { root.removeViewAt(i); } catch (Throwable ignored) {}
                } else if (c instanceof ViewGroup) {
                    removeStrayCapsulesOutside((ViewGroup) c, keepArea);
                }
            }
        }

        private static void ensureHomeCapsuleInsideSystemIconArea(ViewGroup sbView, HookContext ctx) {
            try {
                if (sbView == null || ctx.viewManager.isComposeHomeSlotMounted()) return;
                Object areaObj = HookBridge.getObjectField(sbView, "mSystemIconArea");
                if (!(areaObj instanceof ViewGroup)) return;
                ViewGroup systemIconArea = (ViewGroup) areaObj;

                ctx.viewManager.loadSysuiCacheIfNeeded(sbView.getContext());
                ctx.mountHelper.purgeNativeChildrenRecursive(systemIconArea);

                // 清理任何误挂在 MiuiPhoneStatusBarView 外层（mSystemIconArea 之外）的残留胶囊
                removeStrayCapsulesOutside(sbView, systemIconArea);

                ViewGroup target = null;
                Object iconsObj = HookBridge.getObjectField(sbView, "mStatusBarStatusIcons");
                if (iconsObj instanceof View && isDescendantOf((View) iconsObj, systemIconArea)
                        && ctx.mountHelper.isSafeHorizontalLinearLayout((View) iconsObj)) {
                    target = (ViewGroup) iconsObj;
                }
                if (target == null && ctx.mountHelper.isSafeHorizontalLinearLayout(systemIconArea)) {
                    target = systemIconArea;
                }
                if (target == null) {
                    LinearLayout safe = ctx.mountHelper.findSafeHorizontalLinearLayout(systemIconArea);
                    if (safe != null) target = safe;
                }
                if (target == null && !ctx.mountHelper.isExcludedContainer(systemIconArea)) {
                    target = systemIconArea;
                }
                if (target == null) return;

                boolean isHyper4 = HookBridge.getObjectField(sbView, "mStatusBatteryContainer") != null;
                View existingInArea = ViewMountHelper.findExistingCapsuleView(systemIconArea);
                if (existingInArea instanceof CircularStatusView) {
                    CircularStatusView existingCv = (CircularStatusView) existingInArea;
                    if (!isHyper4 && existingCv.baseEndMarginDp != 8) {
                        existingCv.baseEndMarginDp = 8;
                        existingCv.syncOffsetXLayout();
                    }
                    ctx.viewManager.setPrimaryView(existingCv);
                    return;
                }

                // 若已有 primaryView 挂在外部非 mSystemIconArea 容器，移除它避免双胶囊
                CircularStatusView oldPrimary = ctx.viewManager.getPrimaryView();
                if (oldPrimary != null && !isDescendantOf(oldPrimary, systemIconArea)
                        && oldPrimary.getParent() instanceof ViewGroup) {
                    try { ((ViewGroup) oldPrimary.getParent()).removeView(oldPrimary); } catch (Throwable ignored) {}
                }

                target.setClipChildren(false);
                target.setClipToPadding(false);
                systemIconArea.setClipChildren(false);
                systemIconArea.setClipToPadding(false);

                ctx.viewManager.ensureControlReceiver(target.getContext());
                CircularStatusView cv = ctx.viewManager.createConfiguredView(
                        target.getContext(), CapsuleViewManager.HOME_VIEW_TAG);
                float density = target.getResources().getDisplayMetrics().density;
                if (!isHyper4) {
                    // MIUI 14 主状态栏 mSystemIconArea 右内边距小于锁屏，补足 8dp 右边距对齐锁屏位置
                    cv.baseEndMarginDp = 8;
                }

                if (target instanceof LinearLayout) {
                    LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                    );
                    llp.gravity = Gravity.CENTER_VERTICAL;
                    llp.setMarginStart((int) (2 * density));
                    llp.setMarginEnd((int) (2 * density));
                    target.addView(cv, llp);
                    cv.syncOffsetXLayout();
                } else if (target instanceof FrameLayout) {
                    FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                    );
                    flp.gravity = Gravity.END | Gravity.CENTER_VERTICAL;
                    if (!isHyper4) flp.setMarginEnd((int) (14 * density));
                    target.addView(cv, flp);
                } else {
                    target.addView(cv, new ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                    ));
                }

                ctx.viewManager.setPrimaryView(cv);
                ctx.viewManager.registerAndBindView(target.getContext(), cv);
            } catch (Throwable t) {
                HookBridge.log("CapsuleBar MiuiHomeArea err: " + t);
            }
        }
    }
}
