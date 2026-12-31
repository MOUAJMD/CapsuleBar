package com.circular.evox.core;

import android.content.Context;
import android.graphics.drawable.Drawable;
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
import java.util.WeakHashMap;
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
    private static final int KIND_EXCLUDED = 5;

    private static final int AREA_FLAG_QS = 1;
    private static final int AREA_FLAG_KG = 2;
    private static final int AREA_FLAG_AOD = 4;

    private static final String[] AOD_CLASS_KEYWORDS = new String[]{
            "aod", "doze", "ambient", "screenoff", "alwayson", "panoramicaod"
    };
    private static final String[] AOD_ID_KEYWORDS = new String[]{
            "aod", "doze", "ambient", "screen_off", "always_on"
    };

    /** 反射负缓存哨兵（ConcurrentHashMap 不允许 null 值） */
    private static final Object REFLECT_MISS = new Object();

    private final CapsuleViewManager viewManager;
    private volatile HookDescriptor descriptor;
    private final ConcurrentHashMap<Integer, String> resNameCache = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Integer, Boolean> batteryIdCache = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Class<?>, Integer> viewClassKindCache = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Class<?>, Integer> classAreaFlagsCache = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Integer, Integer> resIdAreaFlagsCache = new ConcurrentHashMap<>();
    private final WeakHashMap<View, Integer> viewAreaCache = new WeakHashMap<>();
    private final ConcurrentHashMap<Class<?>, Object> notifGetterCache = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Class<?>, Object> notifFieldCache = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Class<?>, Object> slotGetterCache = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Class<?>, Object> slotFieldCache = new ConcurrentHashMap<>();

    private static final class SavedSlotState {
        final String slot;
        final int width;
        final int height;
        final int leftMargin;
        final int topMargin;
        final int rightMargin;
        final int bottomMargin;
        final int marginStart;
        final int marginEnd;
        final boolean hasMarginLp;
        final int padL, padT, padR, padB;
        final int visibility;
        final Drawable drawable;

        SavedSlotState(View v, String slot) {
            this.slot = slot;
            this.padL = v.getPaddingLeft();
            this.padT = v.getPaddingTop();
            this.padR = v.getPaddingRight();
            this.padB = v.getPaddingBottom();
            this.visibility = v.getVisibility();
            ViewGroup.LayoutParams lp = v.getLayoutParams();
            if (lp != null) {
                this.width = lp.width;
                this.height = lp.height;
                if (lp instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
                    this.hasMarginLp = true;
                    this.leftMargin = mlp.leftMargin;
                    this.topMargin = mlp.topMargin;
                    this.rightMargin = mlp.rightMargin;
                    this.bottomMargin = mlp.bottomMargin;
                    this.marginStart = mlp.getMarginStart();
                    this.marginEnd = mlp.getMarginEnd();
                } else {
                    this.hasMarginLp = false;
                    this.leftMargin = this.topMargin = this.rightMargin = this.bottomMargin = 0;
                    this.marginStart = this.marginEnd = 0;
                }
            } else {
                this.width = ViewGroup.LayoutParams.WRAP_CONTENT;
                this.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                this.hasMarginLp = false;
                this.leftMargin = this.topMargin = this.rightMargin = this.bottomMargin = 0;
                this.marginStart = this.marginEnd = 0;
            }
            Drawable d = null;
            if (v instanceof ImageView) {
                try { d = ((ImageView) v).getDrawable(); } catch (Throwable ignored) {}
            }
            this.drawable = d;
        }
    }

    private final WeakHashMap<View, SavedSlotState> trackedOptionalSlots = new WeakHashMap<>();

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
                if (excluded) {
                    kind = KIND_EXCLUDED;
                } else {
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
            if (com.circular.evox.family.AospComposeFamily.isActive) return 0;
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
        if (kind == KIND_EXCLUDED) {
            return 0;
        }
        // KIND_COMPOSE
        if (com.circular.evox.family.AospComposeFamily.isActive) return 0;
        return isBatteryRelatedView(v) ? 1 : 0;
    }

    public HookDescriptor getDescriptor() {
        return descriptor;
    }

    private int getClassAreaFlags(Class<?> cls) {
        Integer cached = classAreaFlagsCache.get(cls);
        if (cached != null) return cached;
        int flags = 0;
        String cn = cls.getName();
        HookDescriptor desc = descriptor;
        for (String kw : desc.qsHeaderClassKeywords) {
            if (cn.contains(kw)) {
                flags |= AREA_FLAG_QS;
                break;
            }
        }
        for (String kw : desc.keyguardClassKeywords) {
            if (cn.contains(kw)) {
                flags |= AREA_FLAG_KG;
                break;
            }
        }
        String lowerCn = cn.toLowerCase(Locale.US);
        for (String kw : AOD_CLASS_KEYWORDS) {
            if (lowerCn.contains(kw)) {
                flags |= AREA_FLAG_AOD;
                break;
            }
        }
        classAreaFlagsCache.put(cls, flags);
        return flags;
    }

    private int getResIdAreaFlags(View v, int id) {
        if (id == View.NO_ID || id <= 0) return 0;
        Integer cached = resIdAreaFlagsCache.get(id);
        if (cached != null) return cached;
        int flags = 0;
        String name = getResEntryNameCached(v, id);
        if (!name.isEmpty()) {
            HookDescriptor desc = descriptor;
            for (String kw : desc.qsHeaderIdKeywords) {
                if (name.contains(kw)) {
                    flags |= AREA_FLAG_QS;
                    break;
                }
            }
            for (String kw : desc.keyguardIdKeywords) {
                if (name.contains(kw)) {
                    flags |= AREA_FLAG_KG;
                    break;
                }
            }
            String lowerName = name.toLowerCase(Locale.US);
            for (String kw : AOD_ID_KEYWORDS) {
                if (lowerName.contains(kw)) {
                    flags |= AREA_FLAG_AOD;
                    break;
                }
            }
        }
        resIdAreaFlagsCache.put(id, flags);
        return flags;
    }

    /**
     * 单趟解析 View 所属的结构区域掩码（AREA_FLAG_QS / AREA_FLAG_KG）：
     * - 仅缓存结构区域，不缓存配置开关，实时修改 showOnQsHeader / showOnLockscreen 立即生效。
     * - 对已挂载到 Window 的 View 走 WeakHashMap O(1) 缓存，彻底消除 measure/layout 热路径爬祖先树与 String.indexOf。
     */
    private int resolveViewAreaFlags(View v) {
        if (v == null) return 0;
        boolean attached = v.isAttachedToWindow();
        if (attached) {
            synchronized (viewAreaCache) {
                Integer cached = viewAreaCache.get(v);
                if (cached != null) return cached;
            }
        }
        int flags = 0;
        View p = v;
        while (p != null) {
            flags |= getClassAreaFlags(p.getClass());
            int id = p.getId();
            if (id != View.NO_ID && id > 0) {
                flags |= getResIdAreaFlags(p, id);
            }
            if (flags == (AREA_FLAG_QS | AREA_FLAG_KG | AREA_FLAG_AOD)) break;
            ViewParent parent = p.getParent();
            if (parent instanceof View) p = (View) parent;
            else break;
        }
        if (attached) {
            synchronized (viewAreaCache) {
                viewAreaCache.put(v, flags);
            }
        }
        return flags;
    }

    public boolean isInsideQuickStatusBar(View v) {
        return (resolveViewAreaFlags(v) & AREA_FLAG_QS) != 0;
    }

    public boolean isInsideKeyguardHeader(View v) {
        return (resolveViewAreaFlags(v) & AREA_FLAG_KG) != 0;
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
        int flags = resolveViewAreaFlags(v);
        // 息屏显示（AOD / Doze / 全景息屏）视图始终豁免，避免隐藏息屏电量图标
        if ((flags & AREA_FLAG_AOD) != 0) {
            return true;
        }
        if ((flags & AREA_FLAG_QS) != 0) {
            return !cfg.showOnQsHeader;
        }
        if ((flags & AREA_FLAG_KG) != 0) {
            return !cfg.showOnLockscreen;
        }
        return false;
    }

    public boolean isWifiSignalView(View v) {
        if (v == null) return false;
        String cn = v.getClass().getName().toLowerCase(Locale.US);
        return cn.contains("wifi") && !cn.contains("mobile");
    }

    public boolean isSignalOrWifiView(Object obj) {
        if (!(obj instanceof View)) return false;
        View v = (View) obj;
        if (CapsuleViewManager.isOurCapsuleView(v)) return false;
        if (classifyViewClass(v.getClass()) != KIND_SIGNAL) return false;
        if (isExemptArea(v)) return false;
        if (isWifiSignalView(v) && !isSlotEnabledInCapsule(com.circular.evox.GestureConfig.SLOT_NET)) {
            return false;
        }
        return true;
    }

    public boolean isBatteryRelatedView(View v) {
        if (v == null || CapsuleViewManager.isOurCapsuleView(v) || viewManager.isComposeHostView(v)) return false;
        Object tag = v.getTag();
        if (tag == CapsuleViewManager.HIDDEN_BATTERY_TAG || CapsuleViewManager.HIDDEN_BATTERY_TAG.equals(tag)) {
            return !isExemptArea(v);
        }
        int kind = classifyViewClass(v.getClass());
        if (kind == KIND_EXCLUDED) {
            return false;
        }
        if (kind == KIND_BATTERY) {
            return !isExemptArea(v);
        }
        if (kind == KIND_NONE || kind == KIND_COMPOSE) {
            if (com.circular.evox.family.AospComposeFamily.isActive) return false;
            int id = v.getId();
            if (id != View.NO_ID && id > 0 && isBatteryIdCached(v, id)) {
                return !isExemptArea(v);
            }
            if (kind == KIND_COMPOSE) {
                if (isExemptArea(v)) return false;
                // 锁屏/AOSP16 中 ComposeView 电池（含 KeyguardStatusBarView 内的无 ID ComposeView）
                if (isInsideKeyguardHeader(v) && viewManager.getConfig().showOnLockscreen) return true;
                if (v.getParent() instanceof View) {
                    View p = (View) v.getParent();
                    int pid = p.getId();
                    if (pid != View.NO_ID && pid > 0 && isBatteryIdCached(p, pid)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    public boolean isSlotIconClass(View v) {
        if (v == null) return false;
        return classifyViewClass(v.getClass()) == KIND_SLOT;
    }

    private Object getNotifGetterCached(Class<?> cls) {
        Object cached = notifGetterCache.get(cls);
        if (cached != null) return cached;
        Object resolved = REFLECT_MISS;
        try {
            Method m = cls.getMethod("getNotification");
            m.setAccessible(true);
            resolved = m;
        } catch (Throwable ignored) {}
        notifGetterCache.put(cls, resolved);
        return resolved;
    }

    private Object getNotifFieldCached(Class<?> cls) {
        Object cached = notifFieldCache.get(cls);
        if (cached != null) return cached;
        Object resolved = REFLECT_MISS;
        Class<?> c = cls;
        int levels = 0;
        while (c != null && c != Object.class && levels < 8) {
            try {
                Field f = c.getDeclaredField("mNotification");
                f.setAccessible(true);
                resolved = f;
                break;
            } catch (Throwable ignored) {}
            c = c.getSuperclass();
            levels++;
        }
        notifFieldCache.put(cls, resolved);
        return resolved;
    }

    public boolean isNotificationIconView(View v) {
        if (v == null) return false;
        Class<?> cls = v.getClass();
        Object getter = getNotifGetterCached(cls);
        if (getter instanceof Method) {
            try {
                if (((Method) getter).invoke(v) != null) return true;
            } catch (Throwable ignored) {}
        }
        Object field = getNotifFieldCached(cls);
        if (field instanceof Field) {
            try {
                if (((Field) field).get(v) != null) return true;
            } catch (Throwable ignored) {}
        }
        return false;
    }

    private boolean isSlotEnabledInCapsule(String slotId) {
        com.circular.evox.GestureConfig cfg = viewManager.getConfig();
        if (cfg == null) return false;
        if (com.circular.evox.GestureConfig.STYLE_RING.equals(cfg.style)) {
            return slotId.equals(cfg.ringCenterItem);
        }
        return com.circular.evox.GestureConfig.parseCapsuleItems(cfg.capsuleItems, cfg.capsuleMaxItems).contains(slotId);
    }

    public boolean isTargetHiddenSlot(String slot) {
        if (slot == null) return false;
        // 通知图标的 slot 通常为应用包名或 "包名/id"，绝不拦截
        if (slot.indexOf('.') >= 0 || slot.indexOf('/') >= 0) return false;
        String lower = slot.toLowerCase(Locale.US).trim();

        // 信号点阵与 VPN 始终由胶囊边框接管，保持隐藏原生图标
        if (lower.equals("vpn")
                || lower.equals("nosim")
                || lower.equals("no_sim")
                || lower.equals("mobile")
                || lower.equals("mobile2")
                || lower.equals("mobile_2")
                || lower.startsWith("mobile_")
                || lower.endsWith("_mobile")
                || lower.equals("stacked")
                || lower.startsWith("stacked_")) {
            return true;
        }

        // 以下原生状态栏图标仅在胶囊/圆环中已勾选对应显示项时才隐藏，未勾选保持原样
        if (lower.equals("wifi")
                || lower.equals("slave_wifi")
                || lower.equals("wifi_slave")
                || lower.equals("dual_wifi")
                || lower.endsWith("_wifi")
                || lower.startsWith("wifi_")) {
            return isSlotEnabledInCapsule(com.circular.evox.GestureConfig.SLOT_NET);
        }
        if (lower.equals("bluetooth") || lower.equals("bt") || lower.equals("bluetooth_handsfree_battery") || lower.equals("headset")) {
            return isSlotEnabledInCapsule(com.circular.evox.GestureConfig.SLOT_BLUETOOTH);
        }
        if (lower.equals("nfc") || lower.equals("nfc_on") || lower.equals("nfcs")) {
            return isSlotEnabledInCapsule(com.circular.evox.GestureConfig.SLOT_NFC);
        }
        if (lower.equals("volume") || lower.equals("mute") || lower.equals("vibrate") || lower.equals("silent") || lower.equals("ringer")) {
            return isSlotEnabledInCapsule(com.circular.evox.GestureConfig.SLOT_RINGER);
        }
        if (lower.equals("alarm_clock") || lower.equals("alarm")) {
            return isSlotEnabledInCapsule(com.circular.evox.GestureConfig.SLOT_ALARM);
        }
        if (lower.equals("location") || lower.equals("gps") || lower.equals("gnss")
                || lower.equals("lbs") || lower.equals("location_active")
                || lower.equals("location_service") || lower.startsWith("location_")
                || lower.endsWith("_location") || lower.contains("gps")) {
            return isSlotEnabledInCapsule(com.circular.evox.GestureConfig.SLOT_LOCATION);
        }
        if (lower.equals("zen") || lower.equals("dnd") || lower.equals("do_not_disturb")) {
            return isSlotEnabledInCapsule(com.circular.evox.GestureConfig.SLOT_DND);
        }
        if (lower.equals("hotspot") || lower.equals("wifi_ap")) {
            return isSlotEnabledInCapsule(com.circular.evox.GestureConfig.SLOT_HOTSPOT);
        }
        if (lower.equals("airplane") || lower.equals("flight") || lower.equals("flight_mode")) {
            return isSlotEnabledInCapsule(com.circular.evox.GestureConfig.SLOT_AIRPLANE);
        }
        if (lower.equals("networkspeed") || lower.equals("network_speed") || lower.equals("netspeed")
                || lower.equals("net_speed") || lower.equals("speed") || lower.equals("traffic")) {
            return isSlotEnabledInCapsule(com.circular.evox.GestureConfig.SLOT_NET_SPEED);
        }
        return false;
    }

    public boolean isHiddenSlotIcon(View v) {
        if (v == null || CapsuleViewManager.isOurCapsuleView(v)) return false;
        if (classifyViewClass(v.getClass()) != KIND_SLOT) return false;
        if (isNotificationIconView(v)) return false;
        if (!isTargetHiddenSlot(readStatIconSlot(v))) return false;
        return !isExemptArea(v);
    }

    /**
     * 彻底折叠被隐藏的原生信号 / Wi-Fi / 电池 / 槽位视图，清零宽高、内边距与水平外边距，
     * 防止在状态栏或锁屏网速与胶囊之间留下空白占位。
     */
    public void collapseHiddenView(View v) {
        if (v == null || CapsuleViewManager.isOurCapsuleView(v) || viewManager.isComposeHostView(v)) return;
        v.setVisibility(View.GONE);
        if (v.getPaddingLeft() != 0 || v.getPaddingRight() != 0
                || v.getPaddingTop() != 0 || v.getPaddingBottom() != 0) {
            try { v.setPadding(0, 0, 0, 0); } catch (Throwable ignored) {}
        }
        ViewGroup.LayoutParams lp = v.getLayoutParams();
        if (lp != null && !lp.getClass().getName().contains("ConstraintLayout")) {
            boolean changed = false;
            if (lp.width != 0 || lp.height != 0) {
                lp.width = 0;
                lp.height = 0;
                changed = true;
            }
            if (lp instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
                if (mlp.leftMargin != 0 || mlp.rightMargin != 0
                        || mlp.getMarginStart() != 0 || mlp.getMarginEnd() != 0) {
                    mlp.leftMargin = 0;
                    mlp.rightMargin = 0;
                    mlp.setMarginStart(0);
                    mlp.setMarginEnd(0);
                    changed = true;
                }
            }
            if (changed) {
                try { v.setLayoutParams(lp); } catch (Throwable ignored) {}
            }
        }
    }

    public void killSlotIcon(View child, String slot) {
        if (child == null) return;
        if (slot != null && !slot.isEmpty()) {
            synchronized (trackedOptionalSlots) {
                if (!trackedOptionalSlots.containsKey(child)) {
                    trackedOptionalSlots.put(child, new SavedSlotState(child, slot));
                }
            }
        }
        if (child instanceof ImageView) {
            try { ((ImageView) child).setImageDrawable(null); }
            catch (Throwable ignored) {}
        }
        collapseHiddenView(child);
    }

    private void restoreTrackedSlotView(View v, SavedSlotState saved) {
        if (v == null || saved == null) return;
        try {
            v.setPadding(saved.padL, saved.padT, saved.padR, saved.padB);
        } catch (Throwable ignored) {}
        ViewGroup.LayoutParams lp = v.getLayoutParams();
        if (lp != null && !lp.getClass().getName().contains("ConstraintLayout")) {
            lp.width = saved.width;
            lp.height = saved.height;
            if (saved.hasMarginLp && lp instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
                mlp.leftMargin = saved.leftMargin;
                mlp.topMargin = saved.topMargin;
                mlp.rightMargin = saved.rightMargin;
                mlp.bottomMargin = saved.bottomMargin;
                mlp.setMarginStart(saved.marginStart);
                mlp.setMarginEnd(saved.marginEnd);
            }
            try { v.setLayoutParams(lp); } catch (Throwable ignored) {}
        }
        if (v instanceof ImageView && saved.drawable != null) {
            try {
                ImageView iv = (ImageView) v;
                if (iv.getDrawable() == null) {
                    iv.setImageDrawable(saved.drawable);
                }
            } catch (Throwable ignored) {}
        }
        try {
            v.setVisibility(saved.visibility == View.GONE ? View.GONE : View.VISIBLE);
            v.requestLayout();
            ViewParent p = v.getParent();
            if (p != null) p.requestLayout();
        } catch (Throwable ignored) {}
    }

    /**
     * 切换模式（如胶囊 <-> 圆环）或修改显示项后，同步所有已接管的可选原生图标：
     * 当前模式未显示的项目立即恢复显示，当前模式已接管的项目保持折叠隐藏。
     */
    public void syncOptionalSlotVisibility() {
        java.util.List<java.util.Map.Entry<View, SavedSlotState>> snapshot;
        synchronized (trackedOptionalSlots) {
            if (trackedOptionalSlots.isEmpty()) return;
            snapshot = new java.util.ArrayList<>(trackedOptionalSlots.entrySet());
        }
        for (java.util.Map.Entry<View, SavedSlotState> entry : snapshot) {
            final View v = entry.getKey();
            final SavedSlotState saved = entry.getValue();
            if (v == null || saved == null) continue;
            final boolean shouldHide = isTargetHiddenSlot(saved.slot) && !isExemptArea(v);
            v.post(() -> {
                if (shouldHide) {
                    killSlotIcon(v, saved.slot);
                } else {
                    restoreTrackedSlotView(v, saved);
                }
            });
        }
    }

    private Object getSlotGetterCached(Class<?> cls) {
        Object cached = slotGetterCache.get(cls);
        if (cached != null) return cached;
        Object resolved = REFLECT_MISS;
        try {
            Method m = cls.getMethod("getSlot");
            m.setAccessible(true);
            resolved = m;
        } catch (Throwable ignored) {}
        slotGetterCache.put(cls, resolved);
        return resolved;
    }

    private Object getSlotFieldCached(Class<?> cls) {
        Object cached = slotFieldCache.get(cls);
        if (cached != null) return cached;
        Object resolved = REFLECT_MISS;
        try {
            Class<?> c = cls;
            int levels = 0;
            outer:
            while (c != null && c != Object.class && levels < 6) {
                for (Field f : c.getDeclaredFields()) {
                    String fn = f.getName();
                    if (("mSlot".equals(fn) || "slot".equals(fn)) && f.getType() == String.class) {
                        f.setAccessible(true);
                        resolved = f;
                        break outer;
                    }
                }
                c = c.getSuperclass();
                levels++;
            }
        } catch (Throwable ignored) {}
        slotFieldCache.put(cls, resolved);
        return resolved;
    }

    public String readStatIconSlot(View v) {
        if (v == null) return null;
        Class<?> cls = v.getClass();
        Object getter = getSlotGetterCached(cls);
        if (getter instanceof Method) {
            try {
                Object res = ((Method) getter).invoke(v);
                if (res instanceof String) return (String) res;
            } catch (Throwable ignored) {}
        }
        Object field = getSlotFieldCached(cls);
        if (field instanceof Field) {
            try {
                Object res = ((Field) field).get(v);
                if (res instanceof String) return (String) res;
            } catch (Throwable ignored) {}
        }
        return null;
    }

    public void enforceHiddenBatteryView(View bv) {
        if (android.os.Build.VERSION.SDK_INT >= 37 && com.circular.evox.family.AospComposeFamily.isActive) return;
        if (bv == null || CapsuleViewManager.isOurCapsuleView(bv) || viewManager.isComposeHostView(bv)) return;
        if (viewManager.isComposeHomeSlotMounted() && !isInsideKeyguardHeader(bv) && !isInsideQuickStatusBar(bv)) {
            if (findExistingCapsuleView(bv) != null) {
                viewManager.markComposeHostView(bv);
                return;
            }
        }
        if (!isExemptArea(bv)) {
            bv.setTag(CapsuleViewManager.HIDDEN_BATTERY_TAG);
            bv.setAlpha(0f);
            collapseHiddenView(bv);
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
        if (android.os.Build.VERSION.SDK_INT >= 37 && com.circular.evox.family.AospComposeFamily.isActive) return;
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
            if (resId == 0 && ctx.getPackageName() != null && !"com.android.systemui".equals(ctx.getPackageName())) {
                resId = ctx.getResources().getIdentifier(idName, "id", ctx.getPackageName());
            }
            if (resId == 0 && idName.startsWith("vivo_")) {
                resId = ctx.getResources().getIdentifier(idName, "id", "com.vivo.systemuiplugin");
            }
            if (resId != 0) {
                View found = kgView.findViewById(resId);
                if (found != null && !CapsuleViewManager.isOurCapsuleView(found)) {
                    enforceHiddenBatteryView(found);
                }
            }
        }
        if (kgView instanceof ViewGroup) {
            hideMatchingKeyguardIdViewsRecursive((ViewGroup) kgView, desc.keyguardBatteryIdNames);
            purgeNativeChildrenRecursive((ViewGroup) kgView);
        }
    }

    private void hideMatchingKeyguardIdViewsRecursive(ViewGroup vg, java.util.Set<String> idNames) {
        if (vg == null || idNames == null || idNames.isEmpty()) return;
        for (int i = 0; i < vg.getChildCount(); i++) {
            View child = vg.getChildAt(i);
            if (child == null || CapsuleViewManager.isOurCapsuleView(child)) continue;
            int id = child.getId();
            if (id != View.NO_ID) {
                try {
                    String entry = child.getResources().getResourceEntryName(id);
                    if (idNames.contains(entry)) {
                        enforceHiddenBatteryView(child);
                        continue;
                    }
                } catch (Throwable ignored) {}
            }
            if (child instanceof ViewGroup) {
                hideMatchingKeyguardIdViewsRecursive((ViewGroup) child, idNames);
            }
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
        collapseHiddenView(v);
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
                } else if (isWifiSignalView(child)) {
                    killSlotIcon(child, "wifi");
                } else {
                    if (isBatteryRelatedView(child)) {
                        child.setAlpha(0f);
                    }
                    collapseHiddenView(child);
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

    public boolean isPrivacyContainer(View v) {
        if (v == null) return false;
        int id = v.getId();
        if (id != View.NO_ID && id > 0) {
            String name = getResEntryNameCached(v, id).toLowerCase(Locale.US);
            if (name.contains("privacy")) return true;
        }
        return v.getClass().getName().toLowerCase(Locale.US).contains("privacy");
    }

    public LinearLayout findSafeHorizontalLinearLayout(View root) {
        if (root == null || root.getVisibility() == View.GONE || isPrivacyContainer(root)) return null;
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

        View kgDedupRoot = isInsideKeyguardHeader(rootView) ? findAreaRootView(rootView, AREA_FLAG_KG) : null;
        if (kgDedupRoot == null && isInsideKeyguardHeader(rootView)) kgDedupRoot = rootView;
        View existing = findExistingCapsuleView(kgDedupRoot != null ? kgDedupRoot : rootView);
        if (existing != null) {
            if (kgDedupRoot != null) {
                removeDuplicateCapsulesInSubtree(kgDedupRoot, existing);
            }
            boolean alreadyInSafeLinear = (existing.getParent() instanceof View)
                    && isSafeHorizontalLinearLayout((View) existing.getParent());
            boolean needMigrateToLinear = !alreadyInSafeLinear && isSafeHorizontalLinearLayout(targetContainer);
            if (!needMigrateToLinear && isViewAndAncestorsNotGone(existing, kgDedupRoot != null ? kgDedupRoot : rootView)) {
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
        if (CapsuleViewManager.KG_VIEW_TAG.equals(viewTag)
                && viewManager.hasAttachedKeyguardCapsule(targetContainer)) {
            return;
        }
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
                    && !isSafeHorizontalLinearLayout((View) prev.getParent())
                    && !prev.getParent().getClass().getName().contains("MiuiStatusBatteryContainer")) {
                try { ((ViewGroup) prev.getParent()).removeView(prev); } catch (Throwable ignored) {}
            }
        }
        targetContainer.addView(circularView, lp);
        if (CapsuleViewManager.KG_VIEW_TAG.equals(viewTag)) {
            View kgCleanupRoot = findAreaRootView(targetContainer, AREA_FLAG_KG);
            removeDuplicateCapsulesInSubtree(kgCleanupRoot != null ? kgCleanupRoot : rootView, circularView);
        } else if (CapsuleViewManager.SHADE_VIEW_TAG.equals(viewTag)) {
            View qsCleanupRoot = findAreaRootView(targetContainer, AREA_FLAG_QS);
            removeDuplicateCapsulesInSubtree(qsCleanupRoot != null ? qsCleanupRoot : rootView, circularView);
        }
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
                if (prevParent == targetLl) return;
                // 若主胶囊已稳定挂载在状态栏水平 LinearLayout 或 HyperOS 4 原生电池容器中且仍在窗口树内，绝不因其他电池视图绑定而被误拆迁
                if (prev.isAttachedToWindow() && (isSafeHorizontalLinearLayout(prevParent)
                        || prevParent.getClass().getName().contains("MiuiStatusBatteryContainer"))) {
                    return;
                }
                try { prevParent.removeView(prev); } catch (Throwable ignored) {}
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

    public static void removeDuplicateCapsulesInSubtree(View root, View keepCapsule) {
        if (!(root instanceof ViewGroup)) return;
        ViewGroup vg = (ViewGroup) root;
        for (int i = vg.getChildCount() - 1; i >= 0; i--) {
            View c = vg.getChildAt(i);
            if (c == keepCapsule) continue;
            if (CapsuleViewManager.isOurCapsuleView(c)) {
                try { vg.removeViewAt(i); } catch (Throwable ignored) {}
            } else if (c instanceof ViewGroup) {
                removeDuplicateCapsulesInSubtree(c, keepCapsule);
            }
        }
    }

    private View findAreaRootView(View start, int targetFlag) {
        View cur = start;
        View matched = null;
        int depth = 0;
        while (cur != null && depth < 14) {
            int f = getClassAreaFlags(cur.getClass());
            int id = cur.getId();
            if (id != View.NO_ID && id > 0) {
                f |= getResIdAreaFlags(cur, id);
            }
            if ((f & targetFlag) != 0) {
                matched = cur;
            }
            ViewParent parent = cur.getParent();
            cur = (parent instanceof View) ? (View) parent : null;
            depth++;
        }
        return matched;
    }

    private static boolean isInsideMiuiManagedShadeHeader(View v) {
        View cur = v;
        int depth = 0;
        while (cur != null && depth < 12) {
            String cn = cur.getClass().getName();
            if (cn.contains("MiuiNotificationHeaderView")
                    || cn.contains("QSControlCenterHeaderView")
                    || cn.contains("ControlCenterStatusBar")
                    || cn.contains("MiuiHeaderView")
                    || cn.contains("MiuiQSHeader")
                    || cn.contains("MiuiStatusBarHeader")
                    || cn.contains("MiuiCombinedHeader")
                    || cn.contains("ControlCenterHeader")
                    || cn.contains("MiuiQuickStatusBarHeader")
                    || cn.contains("ControlCenterFakeStatusIcons")) {
                return true;
            }
            ViewParent parent = cur.getParent();
            cur = (parent instanceof View) ? (View) parent : null;
            depth++;
        }
        return false;
    }

    public void tryAttachKeyguardCapsuleNear(View batteryView) {
        if (batteryView == null || !viewManager.getConfig().showOnLockscreen) return;
        try {
            if (viewManager.hasAttachedKeyguardCapsule(batteryView)) return;
            View kgRoot = findAreaRootView(batteryView, AREA_FLAG_KG);
            if (kgRoot != null && findExistingCapsuleView(kgRoot) != null) return;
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
            removeDuplicateCapsulesInSubtree(kgRoot != null ? kgRoot : targetLl, cv);
            viewManager.registerAndBindView(ctx, cv);
        } catch (Throwable t) {
            HookBridge.log("CapsuleBar tryAttachKeyguardCapsuleNear safe-catch: " + t);
        }
    }

    public void tryAttachShadeCapsuleNear(View batteryView) {
        if (batteryView == null || !viewManager.getConfig().showOnQsHeader) return;
        try {
            // MIUI/HyperOS 下拉通知栏与控制中心由 MiuiHeaderAndControlCenterPatch 统一托管，防止重复挂载多个胶囊
            if (isInsideMiuiManagedShadeHeader(batteryView)) return;
            View qsRoot = findAreaRootView(batteryView, AREA_FLAG_QS);
            if (qsRoot != null && findExistingCapsuleView(qsRoot) != null) return;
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
            removeDuplicateCapsulesInSubtree(qsRoot != null ? qsRoot : targetLl, cv);
            viewManager.registerAndBindView(ctx, cv);
        } catch (Throwable t) {
            HookBridge.log("CapsuleBar tryAttachShadeCapsuleNear safe-catch: " + t);
        }
    }
}
