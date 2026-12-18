package com.circular.evox.family;

import android.graphics.Rect;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import com.circular.evox.CircularStatusView;
import com.circular.evox.HookBridge;
import com.circular.evox.core.CapsuleViewManager;
import com.circular.evox.core.ViewMountHelper;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;

/**
 * 欧加派系：ColorOS / OxygenOS / RealmeUI（以 com.oplus.systemui.* 为特征）。
 * 继承 BaseViewFamily，自动保留 AOSP 基础能力并增量叠加欧加专属类、下拉顶栏宽度补丁与兜底容器 ID。
 */
public final class OplusFamily extends BaseViewFamily {

    private static final String[] PROBE_CLASSES = new String[]{
            "com.oplus.systemui.statusbar.phone.signal.widget.OplusModernStatusBarMobileView",
            "com.oplus.systemui.statusbar.phone.signal.widget.OplusModernStatusBarWifiView",
            "com.oplus.systemui.statusbar.pipeline.battery.ui.view.StatBatteryMeterView",
            "com.oplus.systemui.qs.OplusQSTileHost",
            "com.oplus.systemui.qs.OplusQSHostAdapter",
            "com.oplus.systemui.statusbar.util.StatusBarViewUtil",
            "com.oplus.systemui.dagger.OplusKeyguardStatusBarViewComponent"
    };

    @Override
    public String getId() {
        return "OplusFamily";
    }

    @Override
    public String getDisplayName() {
        return "ColorOS / OxygenOS / RealmeUI";
    }

    @Override
    public int getPriority() {
        return 10;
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
                .addSignalWifiClasses(
                        "com.oplus.systemui.statusbar.phone.signal.widget.OplusModernStatusBarWifiView",
                        "com.oplus.systemui.statusbar.phone.signal.widget.OplusModernStatusBarMobileView"
                )
                .addSignalClassKeywords(
                        "OplusModernStatusBarWifiView",
                        "OplusModernStatusBarMobileView"
                )
                .addStatusIconClasses(
                        "com.oplus.systemui.statusbar.widget.StatIconView"
                )
                .addSlotIconClassKeywords("StatIconView")
                .addBatteryClasses(
                        "com.oplus.systemui.statusbar.pipeline.battery.ui.view.StatBatteryMeterView",
                        "com.oplus.systemui.statusbar.pipeline.battery.ui.view.BaseBatteryMeterView"
                )
                .addKeyguardViewClasses(
                        "com.oplus.systemui.statusbar.widget.FixedKeyguardStatusBarView"
                )
                .addKeyguardClassKeywords(
                        "FixedKeyguardStatusBarView"
                )
                .addQsHeaderClassKeywords(
                        "OplusQSSimpleHeader",
                        "OplusQuickStatusBarHeader",
                        "OplusSplitShadeHeader"
                )
                .addQsTileClasses(
                        "com.oplus.systemui.qs.tileimpl.OplusQSTileImpl"
                )
                .addQsHostClasses(
                        "com.oplus.systemui.qs.OplusQSTileHost",
                        "com.oplus.systemui.qs.OplusQSHostAdapter"
                )
                // OOS / ColorOS 部分版本状态栏右侧容器资源 ID 兜底
                .addFallbackContainerResIds(2131365212, 2131365222);
    }

    @Override
    protected List<RomPatch> getPatches() {
        return Arrays.asList(new OplusSplitShadeHeaderPatch(), new OplusCapsuleTouchPatch());
    }

    /** 原生流体云胶囊有活动卡片时会覆盖整条状态栏的触摸区域。 */
    private static final class OplusCapsuleTouchPatch implements RomPatch {
        private static final String NATIVE_OVERLAY =
                "com.oplus.systemui.statusbar.seeding.CapsulePluginContainer";

        @Override
        public String getName() {
            return "OplusCapsuleTouchPatch";
        }

        @Override
        public boolean matches(ClassLoader cl) {
            return HookBridge.findClassIfExists(NATIVE_OVERLAY, cl) != null;
        }

        @Override
        public void apply(ClassLoader cl, HookContext ctx) {
            Class<?> overlayClass = HookBridge.findClassIfExists(NATIVE_OVERLAY, cl);
            if (overlayClass == null) return;

            // 该容器继承 ViewGroup 的事件分发方法，没有自己的 override。
            // 只在它收到新手势且命中同一窗口内的可见桌面胶囊时放行，
            // 让原生 ViewGroup 将事件交给下层正常的状态栏视图。
            HookBridge.hookAllMethods(ViewGroup.class, "dispatchTouchEvent", new HookBridge.HookCallback() {
                private final Rect visibleBounds = new Rect();
                private final int[] rootLocation = new int[2];

                @Override
                protected void before(HookBridge.HookParam cb) {
                    if (!overlayClass.isInstance(cb.thisObject) || cb.args.length != 1
                            || !(cb.args[0] instanceof MotionEvent)) return;
                    MotionEvent event = (MotionEvent) cb.args[0];
                    if (event.getActionMasked() != MotionEvent.ACTION_DOWN) return;
                    View root = ((View) cb.thisObject).getRootView();
                    root.getLocationOnScreen(rootLocation);
                    int x = Math.round(event.getRawX()) - rootLocation[0];
                    int y = Math.round(event.getRawY()) - rootLocation[1];
                    for (CircularStatusView view : ctx.viewManager.getActiveViewsSnapshot()) {
                        if (!CapsuleViewManager.HOME_VIEW_TAG.equals(view.getTag()) || !view.hasGestureActive
                                || !view.isShown() || !view.isEnabled() || view.getAlpha() <= 0f
                                || view.getRootView() != root) continue;
                        if (view.getGlobalVisibleRect(visibleBounds) && visibleBounds.contains(x, y)) {
                            cb.returnAndSkip(false);
                            return;
                        }
                    }
                }
            });
        }
    }

    /**
     * ColorOS 17 分离式控制中心 (OplusSplitShadeHeaderControllerExImpl)
     * 与通知中心 / 合并式下拉顶栏 (OplusQuickStatusBarHeader / OplusQSSimpleHeader) 专属补丁：
     * - 控制中心页：挂载到 iconsStrip，将胶囊宽度纳入 getRightContentNeed()，避免向右溢出。
     * - 通知中心页：mStatusIconsView 为 ConstraintLayout，主动挂载并复用/重定向 mBatteryView 约束，
     *   同时纳入 getRightWidth() 宽度预算并同步深浅反色。
     * - 监听 ShadeExpansionStateManager 互斥切换桌面胶囊与下拉胶囊，消除过渡重叠延迟。
     */
    private static final class OplusSplitShadeHeaderPatch implements RomPatch {

        private static final String SPLIT_CTRL =
                "com.oplus.systemui.qs.impl.OplusSplitShadeHeaderControllerExImpl";
        private static final String QUICK_HEADER =
                "com.oplus.systemui.qs.OplusQuickStatusBarHeader";
        private static final String QUICK_HEADER_CTRL =
                "com.oplus.systemui.qs.OplusQuickStatusBarHeaderController";

        private static final String[] CL_INT_FIELDS = new String[]{
                "endToEnd", "endToStart", "rightToRight", "rightToLeft",
                "startToStart", "startToEnd", "leftToLeft", "leftToRight",
                "topToTop", "topToBottom", "bottomToTop", "bottomToBottom",
                "goneStartMargin", "goneEndMargin", "goneLeftMargin", "goneRightMargin"
        };

        private static final String[] CL_FLOAT_FIELDS = new String[]{
                "horizontalBias", "verticalBias"
        };

        private static final String[] CL_REF_FIELDS = new String[]{
                "endToStart", "rightToLeft", "startToEnd", "leftToRight",
                "startToStart", "endToEnd", "leftToLeft", "rightToRight"
        };

        @Override
        public String getName() {
            return "OplusSplitShadeHeaderPatch";
        }

        @Override
        public boolean matches(ClassLoader cl) {
            return HookBridge.findClassIfExists(SPLIT_CTRL, cl) != null
                    || HookBridge.findClassIfExists(QUICK_HEADER, cl) != null;
        }

        @Override
        public void apply(ClassLoader cl, HookContext ctx) {
            final Class<?> splitCtrl = HookBridge.findClassIfExists(SPLIT_CTRL, cl);
            if (splitCtrl != null) {
                HookBridge.hookAllMethods(splitCtrl, "init", new HookBridge.HookCallback() {
                    @Override
                    protected void after(HookBridge.HookParam cb) {
                        final Object ctrl = cb.thisObject;
                        View anchor = firstView(ctrl, "iconsStrip", "splitHeaderRow", "qsStatusIcon");
                        if (anchor != null) {
                            anchor.post(() -> ensureSplitShadeCapsule(ctrl, ctx));
                            anchor.postDelayed(() -> ensureSplitShadeCapsule(ctrl, ctx), 350);
                        }
                    }
                });

                HookBridge.hookAllMethods(splitCtrl, "getRightContentNeed", new HookBridge.HookCallback() {
                    @Override
                    protected void after(HookBridge.HookParam cb) {
                        if (!(cb.result instanceof Integer)) return;
                        View cap = findShadeCapsuleInController(cb.thisObject);
                        if (cap != null && cap.getVisibility() == View.VISIBLE) {
                            int extra = measureCapsuleWidthWithMargins(cap);
                            if (extra > 0) {
                                cb.result = ((Integer) cb.result) + extra;
                            }
                        }
                    }
                });

                HookBridge.hookAllMethods(splitCtrl, "applyDarkness", new HookBridge.HookCallback() {
                    @Override
                    protected void after(HookBridge.HookParam cb) {
                        syncShadeTintFromIconManager(cb.thisObject, ctx);
                    }
                });
            }

            final Class<?> quickHeader = HookBridge.findClassIfExists(QUICK_HEADER, cl);
            if (quickHeader != null) {
                HookBridge.hookAllMethods(quickHeader, "onFinishInflate", new HookBridge.HookCallback() {
                    @Override
                    protected void after(HookBridge.HookParam cb) {
                        if (!(cb.thisObject instanceof View)) return;
                        final View header = (View) cb.thisObject;
                        header.post(() -> ensureQuickHeaderCapsule(header, ctx));
                        header.postDelayed(() -> ensureQuickHeaderCapsule(header, ctx), 350);
                    }
                });

                HookBridge.hookAllMethods(quickHeader, "onAttach", new HookBridge.HookCallback() {
                    @Override
                    protected void after(HookBridge.HookParam cb) {
                        if (!(cb.thisObject instanceof View)) return;
                        final View header = (View) cb.thisObject;
                        header.post(() -> ensureQuickHeaderCapsule(header, ctx));
                        if (cb.args != null && cb.args.length > 0) {
                            syncShadeTintFromTintedIconManager(cb.args[0], ctx);
                        }
                    }
                });

                HookBridge.hookAllMethods(quickHeader, "applyIconDarkness", new HookBridge.HookCallback() {
                    @Override
                    protected void after(HookBridge.HookParam cb) {
                        if (cb.args != null && cb.args.length > 0) {
                            syncShadeTintFromTintedIconManager(cb.args[0], ctx);
                        }
                    }
                });

                HookBridge.hookAllMethods(quickHeader, "getRightWidth", new HookBridge.HookCallback() {
                    @Override
                    protected void after(HookBridge.HookParam cb) {
                        if (!(cb.result instanceof Integer)) return;
                        if (!(cb.thisObject instanceof View)) return;
                        View cap = ViewMountHelper.findExistingCapsuleView((View) cb.thisObject);
                        if (cap != null && cap.getVisibility() == View.VISIBLE) {
                            int extra = measureCapsuleWidthWithMargins(cap);
                            if (extra > 0) {
                                cb.result = ((Integer) cb.result) + extra;
                            }
                        }
                    }
                });
            }

            final Class<?> quickHeaderCtrl = HookBridge.findClassIfExists(QUICK_HEADER_CTRL, cl);
            if (quickHeaderCtrl != null) {
                HookBridge.hookAllMethods(quickHeaderCtrl, "onViewAttached", new HookBridge.HookCallback() {
                    @Override
                    protected void after(HookBridge.HookParam cb) {
                        View header = firstView(cb.thisObject, "view", "mView");
                        if (header != null) {
                            header.post(() -> ensureQuickHeaderCapsule(header, ctx));
                            header.postDelayed(() -> ensureQuickHeaderCapsule(header, ctx), 350);
                        }
                    }
                });
                HookBridge.hookAllMethods(quickHeaderCtrl, "updateColor", new HookBridge.HookCallback() {
                    @Override
                    protected void after(HookBridge.HookParam cb) {
                        Object im = HookBridge.getObjectField(cb.thisObject, "mIconManager");
                        syncShadeTintFromTintedIconManager(im, ctx);
                    }
                });
            }

            // 按 PanelType 分别跟踪控制中心与通知中心展开进度，仅在面板展开时隐藏桌面胶囊，避免下拉页闪烁
            final Class<?> shadeExpMgr = HookBridge.findClassIfExists(
                    "com.android.systemui.shade.ShadeExpansionStateManager", cl);
            if (shadeExpMgr != null) {
                HookBridge.hookAllMethods(shadeExpMgr, "onPanelExpansionChanged", new HookBridge.HookCallback() {
                    @Override
                    protected void after(HookBridge.HookParam cb) {
                        if (cb.args != null && cb.args.length > 0 && cb.args[0] instanceof Float) {
                            String key = (cb.args.length >= 5 && cb.args[4] != null)
                                    ? cb.args[4].toString() : "DEFAULT";
                            ctx.viewManager.updatePanelExpansion(key, (Float) cb.args[0]);
                        }
                    }
                });
                HookBridge.hookAllMethods(shadeExpMgr, "updateState", new HookBridge.HookCallback() {
                    @Override
                    protected void after(HookBridge.HookParam cb) {
                        if (cb.args != null && cb.args.length >= 2 && cb.args[1] instanceof Integer) {
                            int st = (Integer) cb.args[1];
                            if (st == 0) {
                                String key = cb.args[0] != null ? cb.args[0].toString() : "DEFAULT";
                                ctx.viewManager.updatePanelExpansion(key, 0f);
                            }
                        }
                    }
                });
            }
        }

        private static void ensureSplitShadeCapsule(Object ctrl, HookContext ctx) {
            try {
                View bat = firstView(ctrl, "batteryIcon");
                View iconsStrip = firstView(ctrl, "iconsStrip");
                View splitHeaderRow = firstView(ctrl, "splitHeaderRow");
                View anyView = iconsStrip != null ? iconsStrip : (splitHeaderRow != null ? splitHeaderRow : bat);
                if (anyView == null) return;

                ctx.viewManager.loadSysuiCacheIfNeeded(anyView.getContext());
                if (!ctx.viewManager.getConfig().showOnQsHeader) return;

                if (bat != null) {
                    bat.setVisibility(View.GONE);
                    bat.setAlpha(0f);
                    ctx.viewManager.trackBoundBatteryView(bat);
                }

                LinearLayout target = null;
                if (ctx.mountHelper.isSafeHorizontalLinearLayout(iconsStrip)) {
                    target = (LinearLayout) iconsStrip;
                } else if (bat != null && bat.getParent() instanceof View
                        && ctx.mountHelper.isSafeHorizontalLinearLayout((View) bat.getParent())) {
                    target = (LinearLayout) bat.getParent();
                } else if (ctx.mountHelper.isSafeHorizontalLinearLayout(splitHeaderRow)) {
                    target = (LinearLayout) splitHeaderRow;
                }
                if (target == null) return;

                View existing = findShadeCapsuleInController(ctrl);
                if (existing == null) {
                    disableClippingUpwards(target, 2);

                    ctx.viewManager.ensureControlReceiver(target.getContext());
                    CircularStatusView cv = ctx.viewManager.createConfiguredView(
                            target.getContext(), CapsuleViewManager.SHADE_VIEW_TAG);
                    float density = target.getResources().getDisplayMetrics().density;
                    LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                    );
                    llp.gravity = Gravity.CENTER_VERTICAL;
                    llp.setMarginStart((int) (2 * density));
                    llp.setMarginEnd((int) (2 * density));
                    target.addView(cv, llp);
                    cv.syncOffsetXLayout();
                    ctx.viewManager.registerAndBindView(target.getContext(), cv);
                    syncShadeTintFromIconManager(ctrl, ctx);
                }

                // 立即触发一次 ColorOS 原生宽度重算，让 iconsStrip 扩展容纳完整胶囊
                try {
                    Method m = ctrl.getClass().getDeclaredMethod("applySplitHeaderHorizontalWidths");
                    m.setAccessible(true);
                    m.invoke(ctrl);
                } catch (Throwable ignored) {}
            } catch (Throwable t) {
                HookBridge.log("CapsuleBar OplusSplitShadeHeaderPatch err: " + t);
            }
        }

        /**
         * ColorOS 17 通知中心页顶栏（OplusQuickStatusBarHeader）：
         * mBatteryView 位于 ConstraintLayout (mStatusIconsView) 内，无外层安全 LinearLayout，
         * 因此直接将胶囊挂载进 mBatteryView 所在容器并复用/重定向 ConstraintLayout 约束。
         */
        private static void ensureQuickHeaderCapsule(View header, HookContext ctx) {
            try {
                if (header == null) return;
                ctx.viewManager.loadSysuiCacheIfNeeded(header.getContext());
                if (!ctx.viewManager.getConfig().showOnQsHeader) return;

                View bat = firstView(header, "mBatteryView");
                View statusIconsView = firstView(header, "mStatusIconsView");

                if (bat != null) {
                    bat.setVisibility(View.GONE);
                    bat.setAlpha(0f);
                    ctx.viewManager.trackBoundBatteryView(bat);
                }

                if (ViewMountHelper.findExistingCapsuleView(header) != null) {
                    Object im = HookBridge.getObjectField(header, "mTintedIconManager");
                    syncShadeTintFromTintedIconManager(im, ctx);
                    return;
                }

                ViewGroup batParent = (bat != null && bat.getParent() instanceof ViewGroup)
                        ? (ViewGroup) bat.getParent() : null;

                float density = header.getResources().getDisplayMetrics().density;
                int marginPx = (int) (2 * density);

                ctx.viewManager.ensureControlReceiver(header.getContext());
                CircularStatusView cv = ctx.viewManager.createConfiguredView(
                        header.getContext(), CapsuleViewManager.SHADE_VIEW_TAG);
                cv.setId(View.generateViewId());

                ViewGroup mountedParent = null;

                // 路径 1：mBatteryView 父容器是安全水平 LinearLayout
                if (batParent != null && ctx.mountHelper.isSafeHorizontalLinearLayout(batParent)) {
                    LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                    );
                    llp.gravity = Gravity.CENTER_VERTICAL;
                    llp.setMarginStart(marginPx);
                    llp.setMarginEnd(marginPx);
                    batParent.addView(cv, llp);
                    mountedParent = batParent;
                }
                // 路径 2：mBatteryView 父容器为 ConstraintLayout（ColorOS 17 通知页 mStatusIconsView）
                else if (batParent != null && isConstraintLayout(batParent)) {
                    ViewGroup.LayoutParams clp = cloneConstraintLayoutParams(bat, marginPx);
                    if (clp != null) {
                        batParent.addView(cv, clp);
                        redirectSiblingConstraints(batParent, bat.getId(), cv.getId());
                        mountedParent = batParent;
                    }
                }
                // 路径 3：直接挂到 mStatusIconsView (ConstraintLayout) 右侧
                if (mountedParent == null && statusIconsView instanceof ViewGroup
                        && isConstraintLayout(statusIconsView)) {
                    ViewGroup.LayoutParams clp = createEndPinnedConstraintParams(
                            (ViewGroup) statusIconsView, marginPx);
                    if (clp != null) {
                        ((ViewGroup) statusIconsView).addView(cv, clp);
                        if (bat != null && bat.getId() != View.NO_ID) {
                            redirectSiblingConstraints((ViewGroup) statusIconsView, bat.getId(), cv.getId());
                        }
                        mountedParent = (ViewGroup) statusIconsView;
                    }
                }
                // 路径 4：非受限容器兜底（如 FrameLayout）
                if (mountedParent == null && batParent != null
                        && !ctx.mountHelper.isExcludedContainer(batParent)) {
                    if (batParent instanceof FrameLayout) {
                        FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                Gravity.END | Gravity.CENTER_VERTICAL
                        );
                        flp.setMarginEnd(marginPx);
                        batParent.addView(cv, flp);
                    } else {
                        batParent.addView(cv, new ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT
                        ));
                    }
                    mountedParent = batParent;
                }

                if (mountedParent == null) return;

                disableClippingUpwards(mountedParent, 3);
                cv.syncOffsetXLayout();
                ctx.viewManager.registerAndBindView(header.getContext(), cv);
                Object im = HookBridge.getObjectField(header, "mTintedIconManager");
                syncShadeTintFromTintedIconManager(im, ctx);
                header.requestLayout();
            } catch (Throwable t) {
                HookBridge.log("CapsuleBar OplusQuickHeader err: " + t);
            }
        }

        private static boolean isConstraintLayout(View v) {
            if (v == null) return false;
            Class<?> c = v.getClass();
            while (c != null && c != ViewGroup.class && c != Object.class) {
                if (c.getName().contains("ConstraintLayout")) return true;
                c = c.getSuperclass();
            }
            return false;
        }

        private static ViewGroup.LayoutParams cloneConstraintLayoutParams(View srcView, int marginPx) {
            try {
                ViewGroup.LayoutParams srcLp = srcView.getLayoutParams();
                if (srcLp == null) return null;
                Class<?> lpClass = srcLp.getClass();
                Constructor<?> ctor = lpClass.getConstructor(int.class, int.class);
                ViewGroup.LayoutParams dstLp = (ViewGroup.LayoutParams) ctor.newInstance(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                );
                for (String fn : CL_INT_FIELDS) {
                    copyFieldIfPresent(lpClass, srcLp, dstLp, fn);
                }
                for (String fn : CL_FLOAT_FIELDS) {
                    copyFieldIfPresent(lpClass, srcLp, dstLp, fn);
                }
                if (srcLp instanceof ViewGroup.MarginLayoutParams
                        && dstLp instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams sm = (ViewGroup.MarginLayoutParams) srcLp;
                    ViewGroup.MarginLayoutParams dm = (ViewGroup.MarginLayoutParams) dstLp;
                    dm.topMargin = sm.topMargin;
                    dm.bottomMargin = sm.bottomMargin;
                    dm.setMarginStart(Math.max(marginPx, sm.getMarginStart()));
                    dm.setMarginEnd(sm.getMarginEnd());
                }
                // 确保至少有垂直居中与右边缘约束
                int endToEnd = getIntField(lpClass, dstLp, "endToEnd", -1);
                int rightToRight = getIntField(lpClass, dstLp, "rightToRight", -1);
                int startToEnd = getIntField(lpClass, dstLp, "startToEnd", -1);
                if (endToEnd == -1 && rightToRight == -1 && startToEnd == -1) {
                    setIntField(lpClass, dstLp, "endToEnd", 0);
                }
                int topToTop = getIntField(lpClass, dstLp, "topToTop", -1);
                int bottomToBottom = getIntField(lpClass, dstLp, "bottomToBottom", -1);
                if (topToTop == -1 && bottomToBottom == -1) {
                    setIntField(lpClass, dstLp, "topToTop", 0);
                    setIntField(lpClass, dstLp, "bottomToBottom", 0);
                }
                return dstLp;
            } catch (Throwable ignored) {
                return null;
            }
        }

        private static ViewGroup.LayoutParams createEndPinnedConstraintParams(
                ViewGroup clParent, int marginPx) {
            try {
                Class<?> lpClass = null;
                for (int i = 0; i < clParent.getChildCount(); i++) {
                    ViewGroup.LayoutParams lp = clParent.getChildAt(i).getLayoutParams();
                    if (lp != null && lp.getClass().getName().contains("ConstraintLayout")) {
                        lpClass = lp.getClass();
                        break;
                    }
                }
                if (lpClass == null) return null;
                Constructor<?> ctor = lpClass.getConstructor(int.class, int.class);
                ViewGroup.LayoutParams dstLp = (ViewGroup.LayoutParams) ctor.newInstance(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                );
                setIntField(lpClass, dstLp, "endToEnd", 0);
                setIntField(lpClass, dstLp, "topToTop", 0);
                setIntField(lpClass, dstLp, "bottomToBottom", 0);
                if (dstLp instanceof ViewGroup.MarginLayoutParams) {
                    ((ViewGroup.MarginLayoutParams) dstLp).setMarginStart(marginPx);
                    ((ViewGroup.MarginLayoutParams) dstLp).setMarginEnd(marginPx);
                }
                return dstLp;
            } catch (Throwable ignored) {
                return null;
            }
        }

        private static void redirectSiblingConstraints(ViewGroup clParent, int oldId, int newId) {
            if (oldId == View.NO_ID || newId == View.NO_ID) return;
            for (int i = 0; i < clParent.getChildCount(); i++) {
                View child = clParent.getChildAt(i);
                if (child.getId() == oldId || child.getId() == newId) continue;
                ViewGroup.LayoutParams lp = child.getLayoutParams();
                if (lp == null) continue;
                Class<?> lpClass = lp.getClass();
                boolean changed = false;
                for (String fn : CL_REF_FIELDS) {
                    if (getIntField(lpClass, lp, fn, -1) == oldId) {
                        setIntField(lpClass, lp, fn, newId);
                        changed = true;
                    }
                }
                if (changed) {
                    child.setLayoutParams(lp);
                }
            }
        }

        private static void copyFieldIfPresent(Class<?> cls, Object src, Object dst, String name) {
            try {
                Field f = cls.getField(name);
                f.set(dst, f.get(src));
            } catch (Throwable ignored) {}
        }

        private static int getIntField(Class<?> cls, Object obj, String name, int defVal) {
            try {
                return cls.getField(name).getInt(obj);
            } catch (Throwable ignored) {
                return defVal;
            }
        }

        private static void setIntField(Class<?> cls, Object obj, String name, int val) {
            try {
                cls.getField(name).setInt(obj, val);
            } catch (Throwable ignored) {}
        }

        private static void disableClippingUpwards(ViewGroup start, int maxLevels) {
            start.setClipChildren(false);
            start.setClipToPadding(false);
            ViewParent tp = start.getParent();
            for (int i = 0; i < maxLevels && tp instanceof ViewGroup; i++) {
                ((ViewGroup) tp).setClipChildren(false);
                ((ViewGroup) tp).setClipToPadding(false);
                tp = tp.getParent();
            }
        }

        private static View firstView(Object obj, String... fields) {
            for (String fn : fields) {
                Object v = HookBridge.getObjectField(obj, fn);
                if (v instanceof View) return (View) v;
            }
            return null;
        }

        private static View findShadeCapsuleInController(Object ctrl) {
            for (String fn : new String[]{"iconsStrip", "qsStatusIcon", "splitHeaderRow", "splitStatusbar"}) {
                Object v = HookBridge.getObjectField(ctrl, fn);
                if (v instanceof View) {
                    View found = ViewMountHelper.findExistingCapsuleView((View) v);
                    if (found != null) return found;
                }
            }
            return null;
        }

        private static int measureCapsuleWidthWithMargins(View cap) {
            int w = cap.getMeasuredWidth();
            if (w <= 0) {
                cap.measure(
                        View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                        View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
                );
                w = cap.getMeasuredWidth();
            }
            int margins = 0;
            ViewGroup.LayoutParams lp = cap.getLayoutParams();
            if (lp instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
                margins = mlp.leftMargin + mlp.rightMargin;
            }
            return Math.max(0, w + margins);
        }

        private static void syncShadeTintFromIconManager(Object ctrl, HookContext ctx) {
            Object im = HookBridge.getObjectField(ctrl, "iconManager");
            syncShadeTintFromTintedIconManager(im, ctx);
        }

        private static void syncShadeTintFromTintedIconManager(Object im, HookContext ctx) {
            try {
                if (im != null) {
                    Object colorObj = HookBridge.getObjectField(im, "mColor");
                    if (colorObj instanceof Integer) {
                        ctx.viewManager.updateShadeTint((Integer) colorObj);
                    }
                }
            } catch (Throwable ignored) {}
        }
    }
}
