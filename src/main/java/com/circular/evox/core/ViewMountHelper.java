package com.circular.evox.core;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;

import com.circular.evox.CircularStatusView;
import com.circular.evox.GestureConfig;
import com.circular.evox.HookBridge;
import com.circular.evox.family.HookDescriptor;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 跨厂商公共层：基于 HookDescriptor 规则执行容器查找、胶囊挂载、原生图标清理与区域豁免判断。
 */
public final class ViewMountHelper {

    private static final int KIND_NONE = 0;
    private static final int KIND_SIGNAL = 1;
    private static final int KIND_BATTERY = 2;
    private static final int KIND_SLOT = 3;
    private static final int KIND_COMPOSE = 4;

    private final CapsuleViewManager viewManager;
    private volatile HookDescriptor descriptor;
    private final ConcurrentHashMap<Integer, String> resNameCache = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Integer, Boolean> batteryIdCache = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Class<?>, Integer> viewClassKindCache = new ConcurrentHashMap<>();

    public ViewMountHelper(CapsuleViewManager viewManager, HookDescriptor descriptor) {
        this.viewManager = viewManager;
        this.descriptor = descriptor;
    }

    private String getResEntryNameCached(View v, int id) {
        if (id == View.NO_ID || id <= 0) return "";
        String cached = resNameCache.get(id);
        if (cached != null) return cached;
        String name = "";
        try {
            name = v.getResources().getResourceEntryName(id);
            if (name == null) name = "";
        } catch (Throwable ignored) {}
        resNameCache.put(id, name);
        return name;
    }

    private boolean isBatteryIdCached(View v, int id) {
        if (id == View.NO_ID || id <= 0) return false;
        Boolean cached = batteryIdCache.get(id);
        if (cached != null) return cached;
        String entry = getResEntryNameCached(v, id).toLowerCase(Locale.US);
        boolean match = false;
        if (!entry.isEmpty()) {
            for (String kw : descriptor.batteryIdKeywords) {
                if (entry.contains(kw)) {
                    match = true;
                    break;
                }
            }
        }
        batteryIdCache.put(id, match);
        return match;
    }

    private int classifyViewClass(Class<?> cls) {
        Integer cached = viewClassKindCache.get(cls);
        if (cached != null) return cached;
        HookDescriptor desc = descriptor;
        String rawCls = cls.getName();
        int kind = KIND_NONE;
        if (desc.signalWifiClasses.contains(rawCls)) {
            kind = KIND_SIGNAL;
        } else {
            for (String kw : desc.signalClassKeywords) {
                if (rawCls.contains(kw)) {
                    kind = KIND_SIGNAL;
                    break;
                }
            }
        }
        if (kind == KIND_NONE) {
            if (desc.batteryClasses.contains(rawCls)) {
                kind = KIND_BATTERY;
            } else {
                String lower = rawCls.toLowerCase(Locale.US);
                boolean excluded = false;
                for (String ex : desc.batteryClassExclusions) {
                    if (lower.contains(ex)) {
                        excluded = true;
                        break;
                    }
                }
                if (!excluded) {
                    for (String kw : desc.batteryClassKeywords) {
                        if (lower.contains(kw)) {
                            kind = KIND_BATTERY;
                            break;
                        }
                    }
                }
            }
        }
        if (kind == KIND_NONE) {
            if (desc.statusIconClasses.contains(rawCls)) {
                kind = KIND_SLOT;
            } else {
                for (String kw : desc.slotIconClassKeywords) {
                    if (rawCls.endsWith(kw) || rawCls.contains(kw)) {
                        kind = KIND_SLOT;
                        break;
                    }
                }
            }
        }
        if (kind == KIND_NONE && rawCls.toLowerCase(Locale.US).contains("composeview")) {
            kind = KIND_COMPOSE;
        }
        viewClassKindCache.put(cls, kind);
        return kind;
    }

    /**
     * 全局 View.setVisibility(int) 极速快路径：
     * 99%+ 无关视图仅做一次 HashMap.get(cls) + id 缓存检查即返回 0（< 100ns），
     * 彻底避免下拉/展开动画期间每帧重复爬祖先树和调用 Resources.getResourceEntryName 导致的掉帧卡顿。
     * 返回值：0 = 不拦截；1 = 隐藏信号/电池；2 = 隐藏槽位图标（需清空 ImageView）。
     */
    public int fastCheckVisibilityInterception(View v) {
        if (v == null) return 0;
        Object tag = v.getTag();
        if (tag == CapsuleViewManager.HIDDEN_BATTERY_TAG || CapsuleViewManager.HIDDEN_BATTERY_TAG.equals(tag)) {
            return isExemptArea(v) ? 0 : 1;
        }
        if (CapsuleViewManager.isOurCapsuleView(v) || viewManager.isComposeHostView(v)) return 0;

        int kind = classifyViewClass(v.getClass());
        if (kind == KIND_NONE) {
            int id = v.getId();
            if (id == View.NO_ID || id <= 0 || !isBatteryIdCached(v, id)) {
                return 0;
            }
            return isExemptArea(v) ? 0 : 1;
        }
        if (kind == KIND_SIGNAL || kind == KIND_BATTERY) {
            return isExemptArea(v) ? 0 : 1;
        }
        if (kind == KIND_SLOT) {
            return isHiddenSlotIcon(v) ? 2 : 0;
        }
        // KIND_COMPOSE
        return isBatteryRelatedView(v) ? 1 : 0;
    }

    public HookDescriptor getDescriptor() {
        return descriptor;
    }

    public boolean isInsideQuickStatusBar(View v) {
        View p = v;
        HookDescriptor desc = descriptor;
        while (p != null) {
            int id = p.getId();
            if (id != View.NO_ID && id > 0) {
                String name = getResEntryNameCached(p, id);
                if (!name.isEmpty()) {
                    for (String kw : desc.qsHeaderIdKeywords) {
                        if (name.contains(kw)) return true;
                    }
                }
            }
            String cn = p.getClass().getName();
            for (String kw : desc.qsHeaderClassKeywords) {
                if (cn.contains(kw)) return true;
            }
            if (p.getParent() instanceof View) p = (View) p.getParent();
            else break;
        }
        return false;
    }

    public boolean isInsideKeyguardHeader(View v) {
        View p = v;
        HookDescriptor desc = descriptor;
        while (p != null) {
            String cn = p.getClass().getName();
            for (String kw : desc.keyguardClassKeywords) {
                if (cn.contains(kw)) return true;
            }
            int id = p.getId();
            if (id != View.NO_ID && id > 0) {
                String name = getResEntryNameCached(p, id);
                if (!name.isEmpty()) {
                    for (String kw : desc.keyguardIdKeywords) {
                        if (name.contains(kw)) return true;
                    }
                }
            }
            if (p.getParent() instanceof View) p = (View) p.getParent();
            else break;
        }
        return false;
    }

    /**
     * 判断当前视图是否应被豁免（不隐藏）：
     * - 下拉控制栏：当 showOnQsHeader=true 时不豁免；关闭时豁免。
     * - 锁屏状态栏：当 showOnLockscreen=true 时不豁免；关闭时豁免。
     */
    public boolean isExemptArea(View v) {
        if (v == null) return true;
        if (!viewManager.isSysuiCacheLoaded()) {
            viewManager.loadSysuiCacheIfNeeded(v.getContext());
        }
        GestureConfig cfg = viewManager.getConfig();
        if (isInsideQuickStatusBar(v)) {
            return !cfg.showOnQsHeader;
        }
        if (isInsideKeyguardHeader(v)) {
            return !cfg.showOnLockscreen;
        }
        return false;
    }

    public boolean isSignalOrWifiView(Object obj) {
        if (!(obj instanceof View)) return false;
        View v = (View) obj;
        if (CapsuleViewManager.isOurCapsuleView(v)) return false;
        if (isExemptArea(v)) return false;

        String cls = v.getClass().getName();
        HookDescriptor desc = descriptor;
        if (desc.signalWifiClasses.contains(cls)) return true;
        for (String kw : desc.signalClassKeywords) {
            if (cls.contains(kw)) return true;
        }
        return false;
    }

    public boolean isBatteryRelatedView(View v) {
        if (v == null || CapsuleViewManager.isOurCapsuleView(v) || viewManager.isComposeHostView(v)) return false;
        if (isExemptArea(v)) return false;
        if (CapsuleViewManager.HIDDEN_BATTERY_TAG.equals(v.getTag())) return true;

        HookDescriptor desc = descriptor;
        String rawCls = v.getClass().getName();
        if (desc.batteryClasses.contains(rawCls)) return true;

        String cls = rawCls.toLowerCase(Locale.US);
        for (String ex : desc.batteryClassExclusions) {
            if (cls.contains(ex)) return false;
        }
        for (String kw : desc.batteryClassKeywords) {
            if (cls.contains(kw)) return true;
        }

        int id = v.getId();
        if (id != View.NO_ID && id > 0 && isBatteryIdCached(v, id)) {
            return true;
        }

        // 锁屏/AOSP16 中 ComposeView 电池（含 KeyguardStatusBarView 内的无 ID ComposeView）
        if (cls.contains("composeview")) {
            if (isInsideKeyguardHeader(v) && viewManager.getConfig().showOnLockscreen) return true;
        }
        if (cls.contains("composeview") && v.getParent() instanceof View) {
            View p = (View) v.getParent();
            int pid = p.getId();
            if (pid != View.NO_ID && pid > 0 && isBatteryIdCached(p, pid)) {
                return true;
            }
        }
        return false;
    }

    public boolean isSlotIconClass(View v) {
        if (v == null) return false;
        String cn = v.getClass().getName();
        HookDescriptor desc = descriptor;
        if (desc.statusIconClasses.contains(cn)) return true;
        for (String kw : desc.slotIconClassKeywords) {
            if (cn.endsWith(kw) || cn.contains(kw)) return true;
        }
        return false;
    }

    public boolean isNotificationIconView(View v) {
        if (v == null) return false;
        try {
            Method m = v.getClass().getMethod("getNotification");
            if (m.invoke(v) != null) return true;
        } catch (Throwable ignored) {}
        try {
            Object n = HookBridge.getObjectField(v, "mNotification");
            if (n != null) return true;
        } catch (Throwable ignored) {}
        return false;
    }

    public boolean isTargetHiddenSlot(String slot) {
        if (slot == null) return false;
        // 通知图标的 slot 通常为应用包名或 "包名/id"，绝不拦截
        if (slot.indexOf('.') >= 0 || slot.indexOf('/') >= 0) return false;
        String lower = slot.toLowerCase(Locale.US).trim();
        return lower.equals("wifi")
                || lower.equals("slave_wifi")
                || lower.equals("wifi_slave")
                || lower.equals("dual_wifi")
                || lower.endsWith("_wifi")
                || lower.startsWith("wifi_")
                || lower.equals("vpn")
                || lower.equals("nosim")
                || lower.equals("no_sim")
                || lower.equals("mobile")
                || lower.equals("mobile2")
                || lower.equals("mobile_2")
                || lower.startsWith("mobile_")
                || lower.endsWith("_mobile")
                || lower.equals("stacked")
                || lower.startsWith("stacked_");
    }

    public boolean isHiddenSlotIcon(View v) {
        if (v == null || CapsuleViewManager.isOurCapsuleView(v)) return false;
        if (isExemptArea(v)) return false;
        if (!isSlotIconClass(v)) return false;
        if (isNotificationIconView(v)) return false;
        return isTargetHiddenSlot(readStatIconSlot(v));
    }

    public void killSlotIcon(View child, String slot) {
        child.setVisibility(View.GONE);
        if (child instanceof ImageView) {
            try { ((ImageView) child).setImageDrawable(null); }
            catch (Throwable ignored) {}
        } else {
            ViewGroup.LayoutParams lp = child.getLayoutParams();
            if (lp != null && (lp.width != 0 || lp.height != 0)) {
                lp.width = 0;
                lp.height = 0;
                child.setLayoutParams(lp);
            }
        }
    }

    public String readStatIconSlot(View v) {
        try {
            Method m = v.getClass().getMethod("getSlot");
            Object res = m.invoke(v);
            if (res instanceof String) return (String) res;
        } catch (Throwable ignored) {}
        try {
            Class<?> c = v.getClass();
            int levels = 0;
            while (c != null && c != Object.class && levels < 6) {
                for (Field f : c.getDeclaredFields()) {
                    String fn = f.getName();
                    if (("mSlot".equals(fn) || "slot".equals(fn)) && f.getType() == String.class) {
                        f.setAccessible(true);
                        return (String) f.get(v);
                    }
                }
                c = c.getSuperclass();
                levels++;
            }
        } catch (Throwable ignored) {}
        return null;
    }

    public void enforceHiddenBatteryView(View bv) {
        if (bv == null || CapsuleViewManager.isOurCapsuleView(bv) || viewManager.isComposeHostView(bv)) return;
        if (viewManager.isComposeHomeSlotMounted() && !isInsideKeyguardHeader(bv) && !isInsideQuickStatusBar(bv)) {
            if (findExistingCapsuleView(bv) != null) {
                viewManager.markComposeHostView(bv);
                return;
            }
        }
        if (!isExemptArea(bv)) {
            bv.setTag(CapsuleViewManager.HIDDEN_BATTERY_TAG);
            bv.setVisibility(View.GONE);
            bv.setAlpha(0f);
            ViewGroup.LayoutParams lp = bv.getLayoutParams();
            if (lp != null && !lp.getClass().getName().contains("ConstraintLayout")
                    && (lp.width != 0 || lp.height != 0)) {
                lp.width = 0;
                lp.height = 0;
                bv.setLayoutParams(lp);
            }
            if (isInsideQuickStatusBar(bv) && viewManager.getConfig().showOnQsHeader) {
                tryAttachShadeCapsuleNear(bv);
            } else if (isInsideKeyguardHeader(bv) && viewManager.getConfig().showOnLockscreen) {
                tryAttachKeyguardCapsuleNear(bv);
            } else if (!isInsideKeyguardHeader(bv) && !isInsideQuickStatusBar(bv)
                    && !viewManager.isComposeHomeSlotMounted()) {
                tryAttachHomeCapsuleNear(bv);
            }
        }
    }

    public void hideKeyguardNativeBattery(View kgView) {
        if (kgView == null || !viewManager.getConfig().showOnLockscreen) return;
        HookDescriptor desc = descriptor;
        for (String fn : desc.keyguardBatteryFieldNames) {
            Object bvObj = HookBridge.getObjectField(kgView, fn);
            if (bvObj instanceof View) {
                enforceHiddenBatteryView((View) bvObj);
            }
        }
        Context ctx = kgView.getContext();
        for (String idName : desc.keyguardBatteryIdNames) {
            int resId = ctx.getResources().getIdentifier(idName, "id", "com.android.systemui");
            if (resId != 0) {
                View found = kgView.findViewById(resId);
                if (found != null && !CapsuleViewManager.isOurCapsuleView(found)) {
                    enforceHiddenBatteryView(found);
                }
            }
        }
        if (kgView instanceof ViewGroup) {
            purgeNativeChildrenRecursive((ViewGroup) kgView);
        }
    }

    public void deferredGoneIfNotExempt(View v, int depth) {
        if (v == null) return;
        if (CapsuleViewManager.isOurCapsuleView(v)) return;
        if (isExemptArea(v)) return;
        if (v.getParent() == null && depth == 0) {
            v.postDelayed(() -> deferredGoneIfNotExempt(v, 1), 600);
            return;
        }
        v.setVisibility(View.GONE);
        if (isBatteryRelatedView(v)) {
            if (isInsideQuickStatusBar(v) && viewManager.getConfig().showOnQsHeader) {
                tryAttachShadeCapsuleNear(v);
            } else if (isInsideKeyguardHeader(v) && viewManager.getConfig().showOnLockscreen) {
                tryAttachKeyguardCapsuleNear(v);
            } else if (!isInsideKeyguardHeader(v) && !isInsideQuickStatusBar(v)
                    && !viewManager.isComposeHomeSlotMounted()) {
                tryAttachHomeCapsuleNear(v);
            }
        }
    }

    public void purgeNativeChildrenRecursive(ViewGroup vg) {
        if (vg == null) return;
        for (int i = 0; i < vg.getChildCount(); i++) {
            View child = vg.getChildAt(i);
            if (CapsuleViewManager.isOurCapsuleView(child) || viewManager.isComposeHostView(child)) continue;
            if (isBatteryRelatedView(child) || isSignalOrWifiView(child) || isHiddenSlotIcon(child)) {
                if (isHiddenSlotIcon(child)) {
                    killSlotIcon(child, readStatIconSlot(child));
                } else {
                    child.setVisibility(View.GONE);
                    if (isBatteryRelatedView(child)) {
                        child.setAlpha(0f);
                    }
                }
                ViewGroup.LayoutParams lp = child.getLayoutParams();
                if (lp != null && !lp.getClass().getName().contains("ConstraintLayout")
                        && (lp.width != 0 || lp.height != 0)) {
                    lp.width = 0;
                    lp.height = 0;
                    child.setLayoutParams(lp);
                }
            } else if (child instanceof ViewGroup) {
                purgeNativeChildrenRecursive((ViewGroup) child);
            }
        }
    }

    public static View findViewByClassName(View root, String className) {
        if (root == null || className == null) return null;
        if (className.equals(root.getClass().getName())) return root;
        if (root instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) root;
            for (int i = 0; i < vg.getChildCount(); i++) {
                View found = findViewByClassName(vg.getChildAt(i), className);
                if (found != null) return found;
            }
        }
        return null;
    }

    public static View findExistingCapsuleView(View root) {
        if (root == null) return null;
        if (CapsuleViewManager.isOurCapsuleView(root)) return root;
        if (root instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) root;
            for (int i = 0; i < vg.getChildCount(); i++) {
                View found = findExistingCapsuleView(vg.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    public static boolean isViewAndAncestorsNotGone(View v, View stopAt) {
        View cur = v;
        while (cur != null) {
            if (cur.getVisibility() == View.GONE) return false;
            if (cur == stopAt) break;
            ViewParent p = cur.getParent();
            cur = (p instanceof View) ? (View) p : null;
        }
        return true;
    }

    public boolean isExcludedContainer(View v) {
        if (v == null) return true;
        Class<?> c = v.getClass();
        int depth = 0;
        while (c != null && c != ViewGroup.class && c != View.class && c != Object.class && depth < 6) {
            String cn = c.getName();
            if (cn.contains("StatusIconContainer")
                    || cn.contains("QuickStatusBarHeader")
                    || cn.contains("ShadeHeader")
                    || cn.contains("BatteryMeterView")) return true;
            for (String kw : descriptor.excludedLinearLayoutKeywords) {
                if (cn.contains(kw)) return true;
            }
            c = c.getSuperclass();
            depth++;
        }
        return false;
    }

    public boolean isSafeHorizontalLinearLayout(View v) {
        if (!(v instanceof LinearLayout)) return false;
        LinearLayout ll = (LinearLayout) v;
        if (ll.getOrientation() != LinearLayout.HORIZONTAL) return false;
        return !isExcludedContainer(v);
    }

    public LinearLayout findSafeHorizontalLinearLayout(View root) {
        if (root == null) return null;
        if (isSafeHorizontalLinearLayout(root)) return (LinearLayout) root;
        if (root instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) root;
            for (int i = 0; i < vg.getChildCount(); i++) {
                LinearLayout found = findSafeHorizontalLinearLayout(vg.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    public void attachToComposeRoot(ViewGroup rootVg) {
        try {
            attachToComposeRootInternal(rootVg);
        } catch (Throwable t) {
            HookBridge.log("CapsuleBar attachToComposeRoot safe-catch: " + t);
        }
    }

    private void attachToComposeRootInternal(ViewGroup rootVg) {
        if (rootVg == null) return;
        Context context = rootVg.getContext();
        viewManager.ensureControlReceiver(context);

        CircularStatusView livePrimary = viewManager.getPrimaryView();
        if (livePrimary != null && livePrimary.getParent() instanceof View
                && isSafeHorizontalLinearLayout((View) livePrimary.getParent())) {
            return;
        }

        ViewGroup target = null;
        boolean usedEndSide = false;
        for (String idName : new String[]{"system_icons", "status_bar_end_side_content"}) {
            int resId = context.getResources().getIdentifier(idName, "id", "com.android.systemui");
            if (resId != 0) {
                View cand = rootVg.findViewById(resId);
                if (cand instanceof LinearLayout && !isExcludedContainer(cand) && isViewAndAncestorsNotGone(cand, rootVg)) {
                    target = (ViewGroup) cand;
                    usedEndSide = "status_bar_end_side_content".equals(idName);
                    break;
                }
            }
        }

        View existing = findExistingCapsuleView(rootVg);
        if (existing != null) {
            boolean alreadyInLinear = existing.getParent() instanceof LinearLayout;
            boolean needMigrateToLinear = !alreadyInLinear && (target instanceof LinearLayout);
            if (!needMigrateToLinear && isViewAndAncestorsNotGone(existing, rootVg)) {
                return;
            }
            if (existing.getParent() instanceof ViewGroup) {
                ((ViewGroup) existing.getParent()).removeView(existing);
            }
        }

        if (target == null) {
            int endSideId = context.getResources().getIdentifier("status_bar_end_side_content", "id", "com.android.systemui");
            if (endSideId != 0) {
                View endSide = rootVg.findViewById(endSideId);
                if (endSide instanceof ViewGroup && isViewAndAncestorsNotGone(endSide, rootVg)) {
                    target = (ViewGroup) endSide;
                    usedEndSide = true;
                }
            }
        }
        if (target == null) {
            target = rootVg;
        }

        target.setClipChildren(false);
        target.setClipToPadding(false);

        CircularStatusView circularView = viewManager.createConfiguredView(context, CapsuleViewManager.HOME_VIEW_TAG);

        float density = context.getResources().getDisplayMetrics().density;
        ViewGroup.LayoutParams lp;
        if (target instanceof LinearLayout) {
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            llp.gravity = Gravity.CENTER_VERTICAL;
            llp.setMarginStart((int) (2 * density));
            llp.setMarginEnd((int) (2 * density));
            lp = llp;
        } else if (target instanceof FrameLayout) {
            FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            flp.gravity = Gravity.END | Gravity.CENTER_VERTICAL;
            flp.setMarginEnd((int) (12 * density));
            lp = flp;
        } else {
            lp = new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
        }

        target.addView(circularView, lp);
        if (target instanceof LinearLayout) {
            circularView.syncOffsetXLayout();
        } else {
            circularView.bringToFront();
        }
        viewManager.setPrimaryView(circularView);
        HookBridge.log("CapsuleBar COMPOSE-ATTACH target=" + target.getClass().getName()
                + " endSide=" + usedEndSide
                + " w=" + target.getWidth() + " h=" + target.getHeight());

        viewManager.registerAndBindView(context, circularView);
    }

    public void tryAttachToRoot(View rootView, boolean allowDirectRootFallback) {
        try {
            tryAttachToRootInternal(rootView, allowDirectRootFallback);
        } catch (Throwable t) {
            HookBridge.log("CapsuleBar tryAttachToRoot safe-catch: " + t);
        }
    }

    private void tryAttachToRootInternal(View rootView, boolean allowDirectRootFallback) {
        if (rootView == null) return;
        Context context = rootView.getContext();
        viewManager.ensureControlReceiver(context);

        if (rootView instanceof ViewGroup) {
            purgeNativeChildrenRecursive((ViewGroup) rootView);
        }

        HookDescriptor desc = descriptor;
        ViewGroup targetContainer = null;

        // Pass 1: 优先匹配水平 LinearLayout
        for (String idName : desc.candidateContainerIds) {
            int resId = context.getResources().getIdentifier(idName, "id", "com.android.systemui");
            if (resId != 0) {
                View found = rootView.findViewById(resId);
                if (isSafeHorizontalLinearLayout(found)) {
                    targetContainer = (ViewGroup) found;
                    break;
                }
            }
        }
        if (targetContainer == null) {
            for (String icn : desc.iconContainerClasses) {
                View iconContainer = findViewByClassName(rootView, icn);
                if (iconContainer != null && iconContainer.getParent() instanceof View
                        && isSafeHorizontalLinearLayout((View) iconContainer.getParent())) {
                    targetContainer = (ViewGroup) iconContainer.getParent();
                    break;
                }
            }
        }

        // Pass 2: 无可用水平 LinearLayout 时再降级匹配其他安全 ViewGroup（绝不落入 StatusIconContainer）
        if (targetContainer == null) {
            for (String idName : desc.candidateContainerIds) {
                int resId = context.getResources().getIdentifier(idName, "id", "com.android.systemui");
                if (resId != 0) {
                    View found = rootView.findViewById(resId);
                    if (found instanceof ViewGroup && !isExcludedContainer(found)) {
                        targetContainer = (ViewGroup) found;
                        break;
                    }
                }
            }
        }
        if (targetContainer == null) {
            for (String icn : desc.iconContainerClasses) {
                View iconContainer = findViewByClassName(rootView, icn);
                if (iconContainer != null && iconContainer.getParent() instanceof ViewGroup) {
                    targetContainer = (ViewGroup) iconContainer.getParent();
                    break;
                }
            }
        }

        View existing = findExistingCapsuleView(rootView);
        if (existing != null) {
            boolean alreadyInSafeLinear = (existing.getParent() instanceof View)
                    && isSafeHorizontalLinearLayout((View) existing.getParent());
            boolean needMigrateToLinear = !alreadyInSafeLinear && isSafeHorizontalLinearLayout(targetContainer);
            if (!needMigrateToLinear && isViewAndAncestorsNotGone(existing, rootView)) {
                return;
            }
            if (existing.getParent() instanceof ViewGroup) {
                ((ViewGroup) existing.getParent()).removeView(existing);
            }
        }

        if (targetContainer == null && !desc.fallbackContainerResIds.isEmpty()) {
            for (int fbId : desc.fallbackContainerResIds) {
                View found = rootView.findViewById(fbId);
                if (found instanceof ViewGroup && !isExcludedContainer(found)) {
                    targetContainer = (ViewGroup) found;
                    break;
                }
            }
        }

        boolean isDirectOverlay = false;
        if (targetContainer == null && allowDirectRootFallback && rootView instanceof ViewGroup) {
            targetContainer = (ViewGroup) rootView;
            isDirectOverlay = true;
        }

        if (targetContainer == null || findExistingCapsuleView(targetContainer) != null) {
            return;
        }

        // 安全铁律：绝不向 StatusIconContainer（onMeasure 会强转子 View 为 StatusIconDisplayable）或无约束 ConstraintLayout/MotionLayout 插入子 View
        if (isExcludedContainer(targetContainer)) {
            if (targetContainer.getParent() instanceof ViewGroup && !isExcludedContainer((View) targetContainer.getParent())) {
                targetContainer = (ViewGroup) targetContainer.getParent();
            } else {
                HookBridge.log("CapsuleBar skip excluded container: " + targetContainer.getClass().getName());
                return;
            }
        }
        if (targetContainer instanceof FrameLayout) {
            LinearLayout safeChild = findSafeHorizontalLinearLayout(targetContainer);
            if (safeChild != null) {
                targetContainer = safeChild;
            }
        } else if (!(targetContainer instanceof LinearLayout)) {
            LinearLayout safeChild = findSafeHorizontalLinearLayout(targetContainer);
            if (safeChild != null) {
                targetContainer = safeChild;
            } else {
                HookBridge.log("CapsuleBar skip non-Linear/Frame container: " + targetContainer.getClass().getName());
                return;
            }
        }

        targetContainer.setClipChildren(false);
        targetContainer.setClipToPadding(false);
        ViewParent tp = targetContainer.getParent();
        for (int i = 0; i < 2 && tp instanceof ViewGroup; i++) {
            ((ViewGroup) tp).setClipChildren(false);
            ((ViewGroup) tp).setClipToPadding(false);
            tp = tp.getParent();
        }

        if (!isDirectOverlay) {
            targetContainer.setOnHierarchyChangeListener(new ViewGroup.OnHierarchyChangeListener() {
                @Override
                public void onChildViewAdded(View parent, View child) {
                    if (!CapsuleViewManager.isOurCapsuleView(child)) {
                        if (isBatteryRelatedView(child) || isSignalOrWifiView(child)) {
                            child.setVisibility(View.GONE);
                        } else if (isHiddenSlotIcon(child)) {
                            killSlotIcon(child, readStatIconSlot(child));
                        }
                    }
                }

                @Override
                public void onChildViewRemoved(View parent, View child) {}
            });
        }

        String viewTag = isInsideKeyguardHeader(rootView) ? CapsuleViewManager.KG_VIEW_TAG
                : (isInsideQuickStatusBar(rootView) ? CapsuleViewManager.SHADE_VIEW_TAG : CapsuleViewManager.HOME_VIEW_TAG);
        CircularStatusView circularView = viewManager.createConfiguredView(context, viewTag);

        float density = context.getResources().getDisplayMetrics().density;
        ViewGroup.LayoutParams lp;
        if (targetContainer instanceof LinearLayout) {
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            llp.gravity = Gravity.CENTER_VERTICAL;
            llp.setMarginStart((int) (2 * density));
            llp.setMarginEnd((int) (2 * density));
            lp = llp;
        } else if (targetContainer instanceof FrameLayout) {
            FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            flp.gravity = Gravity.END | Gravity.CENTER_VERTICAL;
            flp.setMarginEnd((int) (10 * density));
            lp = flp;
        } else {
            lp = new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
        }

        if (CapsuleViewManager.HOME_VIEW_TAG.equals(viewTag) && isSafeHorizontalLinearLayout(targetContainer)) {
            CircularStatusView prev = viewManager.getPrimaryView();
            if (prev != null && prev != circularView && prev.getParent() instanceof ViewGroup
                    && !isSafeHorizontalLinearLayout((View) prev.getParent())) {
                try { ((ViewGroup) prev.getParent()).removeView(prev); } catch (Throwable ignored) {}
            }
        }
        targetContainer.addView(circularView, lp);
        if (targetContainer instanceof LinearLayout) {
            circularView.syncOffsetXLayout();
        }
        if (CapsuleViewManager.HOME_VIEW_TAG.equals(viewTag)) {
            viewManager.setPrimaryView(circularView);
        }
        viewManager.registerAndBindView(context, circularView);
    }

    public void tryAttachHomeCapsuleNear(View batteryView) {
        if (batteryView == null || viewManager.isComposeHomeSlotMounted()) return;
        if (isInsideKeyguardHeader(batteryView) || isInsideQuickStatusBar(batteryView)) return;
        try {
            LinearLayout targetLl = null;
            View anchorInLl = batteryView;
            ViewParent vp = batteryView.getParent();
            int depth = 0;
            while (vp instanceof View && depth < 4) {
                View pv = (View) vp;
                if (isSafeHorizontalLinearLayout(pv) && isViewAndAncestorsNotGone(pv, null)) {
                    targetLl = (LinearLayout) pv;
                    break;
                }
                anchorInLl = pv;
                vp = pv.getParent();
                depth++;
            }
            if (targetLl == null) return;

            for (int i = 0; i < targetLl.getChildCount(); i++) {
                View c = targetLl.getChildAt(i);
                if (CapsuleViewManager.isOurCapsuleView(c)) {
                    if (c instanceof CircularStatusView) {
                        viewManager.setPrimaryView((CircularStatusView) c);
                    }
                    return;
                }
            }

            CircularStatusView prev = viewManager.getPrimaryView();
            if (prev != null && prev.getParent() instanceof ViewGroup) {
                ViewGroup prevParent = (ViewGroup) prev.getParent();
                if (prevParent != targetLl) {
                    try { prevParent.removeView(prev); } catch (Throwable ignored) {}
                }
            }

            Context ctx = targetLl.getContext();
            viewManager.ensureControlReceiver(ctx);
            targetLl.setClipChildren(false);
            targetLl.setClipToPadding(false);

            CircularStatusView cv = viewManager.createConfiguredView(ctx, CapsuleViewManager.HOME_VIEW_TAG);
            float density = ctx.getResources().getDisplayMetrics().density;
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            llp.gravity = Gravity.CENTER_VERTICAL;
            llp.setMarginStart((int) (2 * density));
            llp.setMarginEnd((int) (2 * density));

            int idx = targetLl.indexOfChild(anchorInLl);
            if (idx >= 0 && idx < targetLl.getChildCount()) {
                targetLl.addView(cv, idx + 1, llp);
            } else {
                targetLl.addView(cv, llp);
            }
            cv.syncOffsetXLayout();
            viewManager.setPrimaryView(cv);
            HookBridge.log("CapsuleBar HOME-NEAR-BATTERY target=" + targetLl.getClass().getName()
                    + " idx=" + idx + " children=" + targetLl.getChildCount());
            viewManager.registerAndBindView(ctx, cv);
        } catch (Throwable t) {
            HookBridge.log("CapsuleBar tryAttachHomeCapsuleNear safe-catch: " + t);
        }
    }

    public void tryAttachKeyguardCapsuleNear(View batteryView) {
        if (batteryView == null || !viewManager.getConfig().showOnLockscreen) return;
        try {
            ViewParent vp = batteryView.getParent();
            LinearLayout targetLl = null;
            View anchorInLl = batteryView;
            int depth = 0;
            while (vp instanceof View && depth < 4) {
                View pv = (View) vp;
                if (isSafeHorizontalLinearLayout(pv)) {
                    targetLl = (LinearLayout) pv;
                    break;
                }
                anchorInLl = pv;
                vp = vp.getParent();
                depth++;
            }
            if (targetLl == null) return;
            if (targetLl.findViewWithTag(CapsuleViewManager.KG_VIEW_TAG) != null) return;
            for (int i = 0; i < targetLl.getChildCount(); i++) {
                if (CapsuleViewManager.isOurCapsuleView(targetLl.getChildAt(i))) return;
            }
            Context ctx = targetLl.getContext();
            viewManager.ensureControlReceiver(ctx);
            targetLl.setClipChildren(false);
            targetLl.setClipToPadding(false);
            ViewParent tp = targetLl.getParent();
            for (int i = 0; i < 2 && tp instanceof ViewGroup; i++) {
                ((ViewGroup) tp).setClipChildren(false);
                ((ViewGroup) tp).setClipToPadding(false);
                tp = tp.getParent();
            }

            CircularStatusView cv = viewManager.createConfiguredView(ctx, CapsuleViewManager.KG_VIEW_TAG);
            float density = ctx.getResources().getDisplayMetrics().density;
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            llp.gravity = Gravity.CENTER_VERTICAL;
            llp.setMarginStart((int) (2 * density));
            llp.setMarginEnd((int) (2 * density));
            int idx = targetLl.indexOfChild(anchorInLl);
            if (idx >= 0 && idx < targetLl.getChildCount()) {
                targetLl.addView(cv, idx + 1, llp);
            } else {
                targetLl.addView(cv, llp);
            }
            cv.syncOffsetXLayout();
            viewManager.registerAndBindView(ctx, cv);
        } catch (Throwable t) {
            HookBridge.log("CapsuleBar tryAttachKeyguardCapsuleNear safe-catch: " + t);
        }
    }

    public void tryAttachShadeCapsuleNear(View batteryView) {
        if (batteryView == null || !viewManager.getConfig().showOnQsHeader) return;
        try {
            ViewParent vp = batteryView.getParent();
            LinearLayout targetLl = null;
            int depth = 0;
            while (vp instanceof View && depth < 4) {
                View pv = (View) vp;
                if (isSafeHorizontalLinearLayout(pv)) {
                    targetLl = (LinearLayout) pv;
                    break;
                }
                vp = vp.getParent();
                depth++;
            }
            if (targetLl == null) return;
            if (targetLl.findViewWithTag(CapsuleViewManager.SHADE_VIEW_TAG) != null) return;
            for (int i = 0; i < targetLl.getChildCount(); i++) {
                if (CapsuleViewManager.isOurCapsuleView(targetLl.getChildAt(i))) return;
            }
            Context ctx = targetLl.getContext();
            viewManager.ensureControlReceiver(ctx);
            targetLl.setClipChildren(false);
            targetLl.setClipToPadding(false);

            CircularStatusView cv = viewManager.createConfiguredView(ctx, CapsuleViewManager.SHADE_VIEW_TAG);
            float density = ctx.getResources().getDisplayMetrics().density;
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            llp.gravity = Gravity.CENTER_VERTICAL;
            llp.setMarginStart((int) (2 * density));
            llp.setMarginEnd((int) (2 * density));
            targetLl.addView(cv, llp);
            cv.syncOffsetXLayout();
            viewManager.registerAndBindView(ctx, cv);
        } catch (Throwable t) {
            HookBridge.log("CapsuleBar tryAttachShadeCapsuleNear safe-catch: " + t);
        }
    }
}
