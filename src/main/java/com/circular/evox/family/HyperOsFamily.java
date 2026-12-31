package com.circular.evox.family;

import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;

import com.circular.evox.CircularStatusView;
import com.circular.evox.HookBridge;
import com.circular.evox.core.CapsuleViewManager;
import com.circular.evox.core.ViewMountHelper;

import java.util.Collections;
import java.util.List;

/**
 * 澎湃派系：HyperOS 3 / 4（以 MiuiStatusBatteryContainer 为核心特征，与 MIUI 13/14 彻底解耦）。
 * - 桌面主状态栏、锁屏、下拉通知与控制中心均优先直接接管 MiuiStatusBatteryContainer.mBattery 槽位，
 *   不再与 MIUI 13/14 的 MiuiNotificationHeaderView / QSControlCenterHeaderView 补丁互相冲突。
 * - 拦截 HyperOS 4 MiuiBatteryMeterView.showView / animateShowView 的 Folme 显隐恢复方法。
 */
public final class HyperOsFamily extends BaseViewFamily {

    private static final String BAT_CONTAINER =
            "com.android.systemui.statusbar.views.MiuiStatusBatteryContainer";

    @Override
    public String getId() {
        return "HyperOsFamily";
    }

    @Override
    public String getDisplayName() {
        return "HyperOS 3 / 4";
    }

    @Override
    public int getPriority() {
        return 15;
    }

    @Override
    public boolean matches(ClassLoader cl) {
        return HookBridge.findClassIfExists(BAT_CONTAINER, cl) != null;
    }

    @Override
    public HookDescriptor buildDescriptor() {
        return HyperOsPluginHeaderAdapter.augmentDescriptor(HookDescriptor.createAospBaseline()
                .addIconContainerClasses(
                        "com.android.systemui.statusbar.views.MiuiStatusIconContainer",
                        BAT_CONTAINER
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
                        "ControlCenter",
                        "CcFakeStatusBar"
                )
                .addCandidateContainerIds(
                        "system_icon_area"
                )
                .addQsHeaderIdKeywords(
                        "control_center",
                        "notification_header",
                        "miui_header"
                ));
    }

    @Override
    protected List<RomPatch> getPatches() {
        return Collections.singletonList(new HyperOsBatteryContainerPatch());
    }

    @Override
    protected void hookExtraOverlay(ClassLoader cl, HookContext ctx) {
        HyperOsPluginHeaderAdapter.install(cl, ctx);
        Class<?> miuiBat = HookBridge.findClassIfExists(
                "com.android.systemui.statusbar.views.MiuiBatteryMeterView", cl);
        if (miuiBat != null) {
            for (String mName : new String[]{"showView", "animateShowView"}) {
                if (!hasDeclaredMethod(miuiBat, mName)) continue;
                ctx.recordHit("hyperBatteryGuard");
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

    private static final class HyperOsBatteryContainerPatch implements RomPatch {

        private static final String PHONE_SB_VIEW =
                "com.android.systemui.statusbar.phone.MiuiPhoneStatusBarView";

        @Override
        public String getName() {
            return "HyperOsBatteryContainerPatch";
        }

        @Override
        public boolean matches(ClassLoader cl) {
            return HookBridge.findClassIfExists(BAT_CONTAINER, cl) != null;
        }

        @Override
        public void apply(ClassLoader cl, HookContext ctx) {
            // 1. 直接接管 MiuiStatusBatteryContainer（桌面、锁屏、下拉通知与控制中心统一走原生 mBattery 槽位）
            Class<?> batContCls = HookBridge.findClassIfExists(BAT_CONTAINER, cl);
            if (batContCls != null) {
                HookBridge.HookCallback batContCb = new HookBridge.HookCallback() {
                    @Override
                    protected void after(HookBridge.HookParam cb) {
                        if (batContCls.isInstance(cb.thisObject) && cb.thisObject instanceof ViewGroup) {
                            final ViewGroup container = (ViewGroup) cb.thisObject;
                            container.post(() -> attachIntoStatusBatteryContainer(container, null, ctx));
                            container.postDelayed(() -> attachIntoStatusBatteryContainer(container, null, ctx), 450);
                            container.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                                @Override
                                public void onViewAttachedToWindow(View v) {
                                    container.post(() -> attachIntoStatusBatteryContainer(container, null, ctx));
                                    container.postDelayed(() -> attachIntoStatusBatteryContainer(container, null, ctx), 300);
                                }

                                @Override
                                public void onViewDetachedFromWindow(View v) {
                                }
                            });
                        }
                    }
                };
                HookBridge.hookAllMethods(batContCls, "onFinishInflate", batContCb);
                if (hasDeclaredMethod(batContCls, "setIsHideBattery")) {
                    HookBridge.hookAllMethods(batContCls, "setIsHideBattery", new HookBridge.HookCallback() {
                        @Override
                        protected void before(HookBridge.HookParam cb) {
                            if (cb.thisObject instanceof ViewGroup
                                    && ViewMountHelper.findExistingCapsuleView((ViewGroup) cb.thisObject) != null
                                    && cb.args != null && cb.args.length > 0 && Boolean.TRUE.equals(cb.args[0])) {
                                cb.setArg(0, Boolean.FALSE);
                            }
                        }
                    });
                }
            }

            // 2. 桌面主状态栏挂载兜底（MiuiPhoneStatusBarView / HyperOS 3 Fragment / HyperOS 4 HomeStatusBarViewBinderImpl）
            Class<?> phoneSb = HookBridge.findClassIfExists(PHONE_SB_VIEW, cl);
            if (phoneSb != null) {
                HookBridge.HookCallback sbCb = new HookBridge.HookCallback() {
                    @Override
                    protected void after(HookBridge.HookParam cb) {
                        if (phoneSb.isInstance(cb.thisObject) && cb.thisObject instanceof ViewGroup) {
                            final ViewGroup sbView = (ViewGroup) cb.thisObject;
                            sbView.post(() -> ensureHomeCapsuleInsideSystemIconArea(sbView, ctx));
                            sbView.postDelayed(() -> ensureHomeCapsuleInsideSystemIconArea(sbView, ctx), 450);
                        }
                    }
                };
                hookMethodOrSuper(phoneSb, "onFinishInflate", sbCb);
                hookMethodOrSuper(phoneSb, "onAttachedToWindow", sbCb);
            }

            Class<?> miuiFrag = HookBridge.findClassIfExists(
                    "com.android.systemui.statusbar.phone.MiuiCollapsedStatusBarFragment", cl);
            if (miuiFrag != null) {
                HookBridge.hookAllMethods(miuiFrag, "onViewCreated", new HookBridge.HookCallback() {
                    @Override
                    protected void after(HookBridge.HookParam cb) {
                        if (cb.args != null && cb.args.length > 0 && cb.args[0] instanceof ViewGroup) {
                            final ViewGroup root = (ViewGroup) cb.args[0];
                            root.post(() -> ensureHomeCapsuleInsideSystemIconArea(root, ctx));
                            root.postDelayed(() -> ensureHomeCapsuleInsideSystemIconArea(root, ctx), 600);
                        }
                    }
                });
            }

            Class<?> homeBinder = HookBridge.findClassIfExists(
                    "com.android.systemui.statusbar.pipeline.shared.ui.binder.HomeStatusBarViewBinderImpl", cl);
            if (homeBinder != null) {
                HookBridge.hookAllMethods(homeBinder, "bind", new HookBridge.HookCallback() {
                    @Override
                    protected void after(HookBridge.HookParam cb) {
                        if (cb.args != null && cb.args.length > 0 && cb.args[0] instanceof ViewGroup) {
                            final ViewGroup sb = (ViewGroup) cb.args[0];
                            sb.post(() -> ensureHomeCapsuleInsideSystemIconArea(sb, ctx));
                            sb.postDelayed(() -> ensureHomeCapsuleInsideSystemIconArea(sb, ctx), 500);
                        }
                    }
                });
            }

            // 3. DarkIconDispatcherImpl 反色同步兜底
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
                                    int tint = ((Float) intensity) > 0.35f ? 0xCC000000 : Color.WHITE;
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
                                int tint = ((Float) intensity) > 0.35f ? 0xCC000000 : Color.WHITE;
                                ctx.viewManager.updateHomeTint(tint);
                            }
                        } catch (Throwable ignored) {}
                    }
                });
            }
        }

        private static boolean attachIntoStatusBatteryContainer(ViewGroup batContainer, ViewGroup sbRoot, HookContext ctx) {
            try {
                if (batContainer == null) return false;
                if (!batContainer.getClass().getName().contains("MiuiStatusBatteryContainer")) return false;
                if (sbRoot == null && batContainer.getParent() == null) return false;

                ctx.viewManager.loadSysuiCacheIfNeeded(batContainer.getContext());
                boolean inKeyguard = ctx.mountHelper.isInsideKeyguardHeader(batContainer);
                boolean inQs = !inKeyguard && ctx.mountHelper.isInsideQuickStatusBar(batContainer);
                boolean isHome = !inKeyguard && !inQs;

                if (inKeyguard && !ctx.viewManager.getConfig().showOnLockscreen) return false;
                if (inQs && !ctx.viewManager.getConfig().showOnQsHeader) return false;
                if (isHome && ctx.viewManager.isComposeHomeSlotMounted()) return false;

                String viewTag = inKeyguard ? CapsuleViewManager.KG_VIEW_TAG
                        : (inQs ? CapsuleViewManager.SHADE_VIEW_TAG : CapsuleViewManager.HOME_VIEW_TAG);

                Object origBatObj = HookBridge.getObjectField(batContainer, "mBattery");
                if (origBatObj instanceof View && !(origBatObj instanceof CircularStatusView)) {
                    ctx.mountHelper.enforceHiddenBatteryView((View) origBatObj);
                }
                Object statusIconObj = HookBridge.getObjectField(batContainer, "mStatusIcon");
                if (statusIconObj instanceof ViewGroup) {
                    ViewGroup siVg = (ViewGroup) statusIconObj;
                    ctx.mountHelper.purgeNativeChildrenRecursive(siVg);
                    siVg.requestLayout();
                }
                if (inKeyguard && batContainer.getParent() instanceof ViewGroup) {
                    ViewGroup kgParent = (ViewGroup) batContainer.getParent();
                    ctx.mountHelper.purgeNativeChildrenRecursive(kgParent);
                    kgParent.requestLayout();
                }

                View existing = ViewMountHelper.findExistingCapsuleView(batContainer);
                if (existing instanceof CircularStatusView) {
                    CircularStatusView cv = (CircularStatusView) existing;
                    if (!viewTag.equals(cv.getTag())) {
                        cv.setTag(viewTag);
                        cv.tintColor = ctx.viewManager.resolveTintForTag(viewTag);
                        cv.postInvalidate();
                    }
                    if (origBatObj != cv) {
                        setField(batContainer, "mBattery", cv);
                    }
                    setField(batContainer, "mIsHideBattery", Boolean.FALSE);
                    if (isHome) {
                        if (batContainer.getVisibility() != View.VISIBLE) {
                            batContainer.setVisibility(View.VISIBLE);
                        }
                        if (batContainer.getAlpha() < 0.99f) {
                            batContainer.setAlpha(1f);
                        }
                        if (cv.getVisibility() != View.VISIBLE) {
                            cv.setVisibility(View.VISIBLE);
                        }
                        if (cv.getAlpha() < 0.99f) {
                            cv.setAlpha(1f);
                        }
                    }
                    if (isHome) {
                        if (sbRoot != null) {
                            removeStrayCapsulesOutside(sbRoot, batContainer);
                        }
                        ctx.viewManager.setPrimaryView(cv);
                    } else if (inKeyguard) {
                        ctx.viewManager.enforceSingleKeyguardCapsule(cv);
                    }
                    batContainer.requestLayout();
                    return true;
                }

                if (isHome) {
                    if (sbRoot != null) {
                        removeStrayCapsulesOutside(sbRoot, batContainer);
                    }
                    CircularStatusView oldPrimary = ctx.viewManager.getPrimaryView();
                    if (oldPrimary != null
                            && CapsuleViewManager.HOME_VIEW_TAG.equals(oldPrimary.getTag())
                            && !isDescendantOf(oldPrimary, batContainer)
                            && oldPrimary.getParent() instanceof ViewGroup) {
                        try { ((ViewGroup) oldPrimary.getParent()).removeView(oldPrimary); } catch (Throwable ignored) {}
                    }
                }

                batContainer.setClipChildren(false);
                batContainer.setClipToPadding(false);
                ViewParent bp = batContainer.getParent();
                for (int i = 0; i < 2 && bp instanceof ViewGroup; i++) {
                    ((ViewGroup) bp).setClipChildren(false);
                    ((ViewGroup) bp).setClipToPadding(false);
                    bp = bp.getParent();
                }

                ctx.viewManager.ensureControlReceiver(batContainer.getContext());
                CircularStatusView cv = ctx.viewManager.createConfiguredView(
                        batContainer.getContext(), viewTag);
                float density = batContainer.getResources().getDisplayMetrics().density;
                ViewGroup.MarginLayoutParams mlp = new ViewGroup.MarginLayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                );
                mlp.setMarginStart(Math.round(4f * density));
                mlp.setMarginEnd(0);

                batContainer.addView(cv, mlp);
                boolean swapped = setField(batContainer, "mBattery", cv);
                setField(batContainer, "mIsHideBattery", Boolean.FALSE);
                if (isHome) {
                    if (batContainer.getVisibility() != View.VISIBLE) {
                        batContainer.setVisibility(View.VISIBLE);
                    }
                    if (batContainer.getAlpha() < 0.99f) {
                        batContainer.setAlpha(1f);
                    }
                    if (cv.getAlpha() < 0.99f) {
                        cv.setAlpha(1f);
                    }
                }
                batContainer.requestLayout();

                HookBridge.log("CapsuleBar HYPER4-BATTERY-SLOT attached tag=" + viewTag
                        + " swapped=" + swapped
                        + " w=" + batContainer.getWidth() + " h=" + batContainer.getHeight());
                if (isHome) {
                    ctx.viewManager.setPrimaryView(cv);
                }
                ctx.viewManager.registerAndBindView(batContainer.getContext(), cv);
                return swapped;
            } catch (Throwable t) {
                HookBridge.log("CapsuleBar HYPER4-BATTERY-SLOT err: " + t);
                return false;
            }
        }

        private static void ensureHomeCapsuleInsideSystemIconArea(ViewGroup sbView, HookContext ctx) {
            try {
                if (sbView == null || ctx.viewManager.isComposeHomeSlotMounted()) return;
                Object batContDirect = HookBridge.getObjectField(sbView, "mStatusBatteryContainer");
                if (!(batContDirect instanceof ViewGroup)) {
                    View foundBatCont = ViewMountHelper.findViewByClassName(sbView, BAT_CONTAINER);
                    if (foundBatCont instanceof ViewGroup) batContDirect = foundBatCont;
                }
                if (batContDirect instanceof ViewGroup) {
                    if (attachIntoStatusBatteryContainer((ViewGroup) batContDirect, sbView, ctx)) {
                        return;
                    }
                }
                ViewGroup systemIconArea = resolveSystemIconArea(sbView);
                if (systemIconArea == null) return;

                ctx.viewManager.loadSysuiCacheIfNeeded(sbView.getContext());
                ctx.mountHelper.purgeNativeChildrenRecursive(systemIconArea);
                removeStrayCapsulesOutside(sbView, systemIconArea);

                ViewGroup target = null;
                View insertAfterAnchor = null;
                Object batContObj = HookBridge.getObjectField(sbView, "mStatusBatteryContainer");
                if (ctx.mountHelper.isSafeHorizontalLinearLayout(systemIconArea)
                        && !ctx.mountHelper.isPrivacyContainer(systemIconArea)
                        && systemIconArea.getVisibility() != View.GONE) {
                    target = systemIconArea;
                    if (batContObj instanceof View && ((View) batContObj).getParent() == systemIconArea) {
                        insertAfterAnchor = (View) batContObj;
                    }
                }
                if (target == null && batContObj instanceof View) {
                    ViewParent bp = ((View) batContObj).getParent();
                    if (bp instanceof ViewGroup && ctx.mountHelper.isSafeHorizontalLinearLayout((View) bp)
                            && !ctx.mountHelper.isPrivacyContainer((View) bp)
                            && ((View) bp).getVisibility() != View.GONE) {
                        target = (ViewGroup) bp;
                        insertAfterAnchor = (View) batContObj;
                    }
                }
                if (target == null) {
                    LinearLayout safe = ctx.mountHelper.findSafeHorizontalLinearLayout(systemIconArea);
                    if (safe != null) target = safe;
                }
                if (target == null && !ctx.mountHelper.isExcludedContainer(systemIconArea)
                        && systemIconArea.getVisibility() != View.GONE) {
                    target = systemIconArea;
                }
                if (target == null) return;

                ViewGroup keepArea = isDescendantOf(target, systemIconArea) ? systemIconArea : target;
                removeStrayCapsulesOutside(sbView, keepArea);

                View existingInArea = ViewMountHelper.findExistingCapsuleView(keepArea);
                if (existingInArea instanceof CircularStatusView) {
                    CircularStatusView existingCv = (CircularStatusView) existingInArea;
                    if (existingCv.getVisibility() != View.VISIBLE && !ctx.viewManager.isKeyguardShowing()) {
                        existingCv.setVisibility(View.VISIBLE);
                    }
                    ctx.viewManager.setPrimaryView(existingCv);
                    return;
                }

                CircularStatusView oldPrimary = ctx.viewManager.getPrimaryView();
                if (oldPrimary != null && !isDescendantOf(oldPrimary, keepArea)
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

                if (target instanceof LinearLayout) {
                    LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                    );
                    llp.gravity = Gravity.CENTER_VERTICAL;
                    llp.setMarginStart((int) (2 * density));
                    llp.setMarginEnd((int) (2 * density));
                    int anchorIdx = (insertAfterAnchor != null) ? target.indexOfChild(insertAfterAnchor) : -1;
                    if (anchorIdx >= 0 && anchorIdx < target.getChildCount()) {
                        target.addView(cv, anchorIdx + 1, llp);
                    } else {
                        target.addView(cv, llp);
                    }
                    cv.syncOffsetXLayout();
                } else if (target instanceof FrameLayout) {
                    FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                    );
                    flp.gravity = Gravity.END | Gravity.CENTER_VERTICAL;
                    target.addView(cv, flp);
                } else if (target instanceof RelativeLayout) {
                    RelativeLayout.LayoutParams rlp = new RelativeLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                    );
                    rlp.addRule(RelativeLayout.ALIGN_PARENT_END);
                    rlp.addRule(RelativeLayout.CENTER_VERTICAL);
                    rlp.setMarginEnd((int) (6 * density));
                    target.addView(cv, rlp);
                } else if (target.getClass().getName().contains("ConstraintLayout")) {
                    ViewGroup.LayoutParams clp = buildConstraintEndLayoutParams(target, density, 6);
                    if (clp != null) {
                        target.addView(cv, clp);
                    } else {
                        target.addView(cv, new ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT
                        ));
                    }
                } else {
                    target.addView(cv, new ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                    ));
                }

                ctx.viewManager.setPrimaryView(cv);
                ctx.viewManager.registerAndBindView(target.getContext(), cv);
            } catch (Throwable t) {
                HookBridge.log("CapsuleBar HyperHomeArea err: " + t);
            }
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

        private static void hookMethodOrSuper(Class<?> startClass, String methodName, HookBridge.HookCallback cb) {
            Class<?> c = startClass;
            int depth = 0;
            while (c != null && c != Object.class && depth < 5) {
                String cn = c.getName();
                if (cn.startsWith("android.") || cn.startsWith("java.") || cn.startsWith("androidx.")) {
                    return;
                }
                if (hasDeclaredMethod(c, methodName)) {
                    HookBridge.hookAllMethods(c, methodName, cb);
                    return;
                }
                c = c.getSuperclass();
                depth++;
            }
        }

        private static ViewGroup resolveSystemIconArea(ViewGroup sbView) {
            Object areaObj = HookBridge.getObjectField(sbView, "mSystemIconArea");
            if (areaObj instanceof ViewGroup) return (ViewGroup) areaObj;
            android.content.res.Resources res = sbView.getResources();
            for (String idName : new String[]{"system_icon_area", "system_icons", "status_bar_end_side_content"}) {
                int id = res.getIdentifier(idName, "id", "com.android.systemui");
                if (id != 0) {
                    View found = sbView.findViewById(id);
                    if (found instanceof ViewGroup) return (ViewGroup) found;
                }
            }
            Object batCont = HookBridge.getObjectField(sbView, "mStatusBatteryContainer");
            if (batCont instanceof View && ((View) batCont).getParent() instanceof ViewGroup) {
                ViewGroup p = (ViewGroup) ((View) batCont).getParent();
                if (p != sbView) return p;
            }
            return null;
        }

        private static ViewGroup.LayoutParams buildConstraintEndLayoutParams(ViewGroup parent, float density, int marginEndDp) {
            try {
                Class<?> clpClass = Class.forName("androidx.constraintlayout.widget.ConstraintLayout$LayoutParams",
                        false, parent.getClass().getClassLoader());
                Object lp = clpClass.getConstructor(int.class, int.class)
                        .newInstance(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                clpClass.getField("endToEnd").setInt(lp, 0);
                clpClass.getField("topToTop").setInt(lp, 0);
                clpClass.getField("bottomToBottom").setInt(lp, 0);
                if (lp instanceof ViewGroup.MarginLayoutParams) {
                    ((ViewGroup.MarginLayoutParams) lp).setMarginEnd(Math.round(marginEndDp * density));
                }
                return (ViewGroup.LayoutParams) lp;
            } catch (Throwable ignored) {
                return null;
            }
        }

        private static boolean setField(Object target, String fieldName, Object value) {
            if (target == null || fieldName == null) return false;
            Class<?> c = target.getClass();
            int depth = 0;
            while (c != null && c != Object.class && depth < 6) {
                try {
                    java.lang.reflect.Field f = c.getDeclaredField(fieldName);
                    f.setAccessible(true);
                    f.set(target, value);
                    return true;
                } catch (Throwable ignored) {}
                c = c.getSuperclass();
                depth++;
            }
            return false;
        }
    }
}
