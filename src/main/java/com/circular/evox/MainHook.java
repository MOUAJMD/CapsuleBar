package com.circular.evox;

import android.annotation.SuppressLint;
import android.content.*;
import android.net.*;
import android.net.wifi.WifiManager;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.telephony.*;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class MainHook {

    private static final String SYSUI_CACHE_PREFS = "capsulebar_sysui_cache";
    private static final String HOME_VIEW_TAG = "circular_status_view_home";
    private static final String KG_VIEW_TAG = "circular_status_view_kg";
    private static final String SHADE_VIEW_TAG = "circular_status_view_shade";
    private static final String COMPOSE_WRAPPER_TAG = "capsulebar_compose_wrapper";

    private static final List<WeakReference<CircularStatusView>> sActiveViews = new ArrayList<>();
    private static final Set<Class<?>> sHookedClasses = new HashSet<>();
    private static final Handler sMainHandler = new Handler(Looper.getMainLooper());

    private static final GestureConfig sConfig = new GestureConfig();
    private static volatile boolean sControlReceiverRegistered = false;
    private static volatile boolean sSysuiCacheLoaded = false;
    private static volatile boolean sSystemDataBound = false;

    private static final List<WeakReference<Object>> sQsHostRefs = Collections.synchronizedList(new ArrayList<>());
    private static final ConcurrentHashMap<String, WeakReference<Object>> sDiscoveredTiles = new ConcurrentHashMap<>();

    private static final ThreadLocal<Boolean> sInStatusBarCompose = new ThreadLocal<>();
    private static final ThreadLocal<Boolean> sInHomeStatusIcons = new ThreadLocal<>();
    private static final ThreadLocal<Boolean> sInKeyguardStatusBarCompose = new ThreadLocal<>();
    private static final Set<Object> sKeyguardBatteryVms = Collections.synchronizedSet(
            Collections.newSetFromMap(new WeakHashMap<>()));
    private static volatile boolean sIsAndroid17Compose = false;
    private static volatile boolean sComposeHomeSlotMounted = false;
    private static volatile boolean sUseComposeBatterySlot = false;
    private static final Set<View> sBoundBatteryViews = Collections.synchronizedSet(
            Collections.newSetFromMap(new WeakHashMap<>()));
    private static final Set<View> sComposeHostViews = Collections.synchronizedSet(
            Collections.newSetFromMap(new WeakHashMap<>()));
    private static volatile boolean sIsKeyguardShowing = false;
    private static volatile WeakReference<CircularStatusView> sPrimaryViewRef = null;

    private static volatile int sLastIconTint = android.graphics.Color.WHITE;
    private static volatile int sLastKeyguardTint = android.graphics.Color.WHITE;
    private static volatile int sLastShadeTint = android.graphics.Color.WHITE;

    // Compose AndroidView 反射桥接（Android 17 原位替换电池）
    private static volatile Method sAndroidViewMethod = null;
    private static volatile Method sFunction0InvokeMethod = null;
    private static volatile Class<?> sModifierCls = null;
    private static volatile Class<?> sComposerCls = null;
    private static volatile Object sKotlinUnit = null;
    private static volatile Object sHomeFactoryFn = null;
    private static volatile Object sHomeUpdateFn = null;
    private static volatile Object sKgFactoryFn = null;
    private static volatile Object sKgUpdateFn = null;
    private static volatile Object sShadeFactoryFn = null;
    private static volatile Object sShadeUpdateFn = null;

    // 全局单实例系统状态快照（全系统共享，所有状态栏/锁屏/下拉胶囊实时同步）
    private static volatile int sSnapBattery = 100;
    private static volatile boolean sSnapCharging = false;
    private static volatile boolean sSnapPowerSave = false;
    private static volatile boolean sSnapWifiConn = false;
    private static volatile int sSnapWifiLevel = 0;
    private static volatile boolean sSnapCellActive = false;
    private static volatile boolean sSnapVpnWifi = false;
    private static volatile int sSnapVpnCellSlot = -1;
    private static volatile int sSnapSim1Level = -1;
    private static volatile boolean sSnapSim1Is5G = false;
    private static volatile boolean sSnapSim1Roam = false;
    private static volatile int sSnapSim2Level = -1;
    private static volatile boolean sSnapSim2Is5G = false;
    private static volatile boolean sSnapSim2Roam = false;
    private static volatile String sSnapSim1NetGen = "4G";
    private static volatile String sSnapSim2NetGen = "4G";
    private static volatile int sSnapDataSlot = -1;

    public void onSystemUiLoaded(ClassLoader cl) {
        HookBridge.log("CapsuleBar v73 (v5.0 · API 101) LOADED pid=" + android.os.Process.myPid());
        loadRemoteConfig();

        try {
            try { collapseModernSignalSlots(cl); }
            catch (Throwable t) { HookBridge.log("CapsuleBar 阶段1异常: " + t); }
            try { hideNativeBatteryViews(cl); }
            catch (Throwable t) { HookBridge.log("CapsuleBar 阶段2异常: " + t); }
            try { hookAndroid17ComposeStatusBar(cl); }
            catch (Throwable t) { HookBridge.log("CapsuleBar 阶段3(Android17)异常: " + t); }
            try { hookDarkColorChange(cl); }
            catch (Throwable t) { HookBridge.log("CapsuleBar 阶段4异常: " + t); }
            try { hookQsTilesAndHosts(cl); }
            catch (Throwable t) { HookBridge.log("CapsuleBar 阶段5(QS)异常: " + t); }
            try { hookStatusBarContainers(cl); }
            catch (Throwable t) { HookBridge.log("CapsuleBar 阶段6异常: " + t); }
        } catch (Throwable t) {
            HookBridge.log("CapsuleBar 异常: " + t.getMessage());
        }
    }

    private void loadRemoteConfig() {
        try {
            SharedPreferences sp = HookBridge.getRemotePreferences(GestureConfig.PREFS_NAME);
            if (sp != null) {
                readConfigFromPrefs(sp);
            }
        } catch (Throwable ignored) {}
    }

    private void loadSysuiCacheIfNeeded(Context context) {
        if (sSysuiCacheLoaded || context == null) return;
        sSysuiCacheLoaded = true;
        try {
            Context appCtx = context.getApplicationContext() != null ? context.getApplicationContext() : context;
            SharedPreferences sp = appCtx.getSharedPreferences(SYSUI_CACHE_PREFS, Context.MODE_PRIVATE);
            if (sp.contains(GestureConfig.KEY_TAP_ACTION) || sp.contains(GestureConfig.KEY_STYLE)) {
                readConfigFromPrefs(sp);
            }
        } catch (Throwable ignored) {}
    }

    private void saveSysuiCache(Context context) {
        if (context == null) return;
        try {
            Context appCtx = context.getApplicationContext() != null ? context.getApplicationContext() : context;
            appCtx.getSharedPreferences(SYSUI_CACHE_PREFS, Context.MODE_PRIVATE).edit()
                    .putString(GestureConfig.KEY_TAP_ACTION, sConfig.tapAction)
                    .putString(GestureConfig.KEY_TAP_TILE_SPEC, sConfig.tapTileSpec)
                    .putString(GestureConfig.KEY_TAP_TILE_LABEL, sConfig.tapTileLabel)
                    .putString(GestureConfig.KEY_LONG_ACTION, sConfig.longAction)
                    .putString(GestureConfig.KEY_LONG_TILE_SPEC, sConfig.longTileSpec)
                    .putString(GestureConfig.KEY_LONG_TILE_LABEL, sConfig.longTileLabel)
                    .putBoolean(GestureConfig.KEY_HAPTIC_ENABLED, sConfig.hapticEnabled)
                    .putBoolean(GestureConfig.KEY_TOAST_ENABLED, sConfig.toastEnabled)
                    .putInt(GestureConfig.KEY_LOW_BATT_THRESHOLD, sConfig.lowBattThreshold)
                    .putString(GestureConfig.KEY_STYLE, sConfig.style)
                    .putInt(GestureConfig.KEY_OFFSET_X, sConfig.offsetXdp)
                    .putInt(GestureConfig.KEY_OFFSET_Y, sConfig.offsetYdp)
                    .putInt(GestureConfig.KEY_SCALE_PCT, sConfig.scalePercent)
                    .putBoolean(GestureConfig.KEY_SHOW_LOCKSCREEN, sConfig.showOnLockscreen)
                    .putBoolean(GestureConfig.KEY_SHOW_QS_HEADER, sConfig.showOnQsHeader)
                    .putString(GestureConfig.KEY_COLOR_MODE, sConfig.colorMode)
                    .putInt(GestureConfig.KEY_CUSTOM_CHARGE_COLOR, sConfig.customChargeColor)
                    .putInt(GestureConfig.KEY_CUSTOM_LOW_BATT_COLOR, sConfig.customLowBattColor)
                    .putInt(GestureConfig.KEY_CUSTOM_POWER_SAVE_COLOR, sConfig.customPowerSaveColor)
                    .putInt(GestureConfig.KEY_CUSTOM_VPN_COLOR, sConfig.customVpnColor)
                    .putInt(GestureConfig.KEY_INNER_GAP_DP, sConfig.innerGapDp)
                    .putString(GestureConfig.KEY_CELL_DISPLAY_MODE, sConfig.cellDisplayMode)
                    .putBoolean(GestureConfig.KEY_CAPSULE_FILL_ENABLED, sConfig.capsuleFillEnabled)
                    .putInt(GestureConfig.KEY_CAPSULE_FILL_COLOR, sConfig.capsuleFillColor)
                    .putInt(GestureConfig.KEY_CAPSULE_FILL_ALPHA, sConfig.capsuleFillAlpha)
                    .apply();
        } catch (Throwable ignored) {}
    }

    private void readConfigFromPrefs(SharedPreferences sp) {
        sConfig.tapAction = sp.getString(GestureConfig.KEY_TAP_ACTION, GestureConfig.DEFAULT_TAP_ACTION);
        sConfig.tapTileSpec = sp.getString(GestureConfig.KEY_TAP_TILE_SPEC, "");
        sConfig.tapTileLabel = sp.getString(GestureConfig.KEY_TAP_TILE_LABEL, "");
        sConfig.longAction = sp.getString(GestureConfig.KEY_LONG_ACTION, GestureConfig.DEFAULT_LONG_ACTION);
        sConfig.longTileSpec = sp.getString(GestureConfig.KEY_LONG_TILE_SPEC, "");
        sConfig.longTileLabel = sp.getString(GestureConfig.KEY_LONG_TILE_LABEL, "");
        sConfig.hapticEnabled = sp.getBoolean(GestureConfig.KEY_HAPTIC_ENABLED, true);
        sConfig.toastEnabled = sp.getBoolean(GestureConfig.KEY_TOAST_ENABLED, true);
        sConfig.lowBattThreshold = GestureConfig.clampThreshold(
                sp.getInt(GestureConfig.KEY_LOW_BATT_THRESHOLD, GestureConfig.DEFAULT_LOW_BATT_THRESHOLD));

        sConfig.style = sp.getString(GestureConfig.KEY_STYLE, GestureConfig.STYLE_CAPSULE);
        sConfig.offsetXdp = GestureConfig.clampOffsetX(sp.getInt(GestureConfig.KEY_OFFSET_X, 0));
        sConfig.offsetYdp = GestureConfig.clampOffsetY(sp.getInt(GestureConfig.KEY_OFFSET_Y, 0));
        sConfig.scalePercent = GestureConfig.clampScale(sp.getInt(GestureConfig.KEY_SCALE_PCT, 100));
        sConfig.showOnLockscreen = sp.getBoolean(GestureConfig.KEY_SHOW_LOCKSCREEN, false);
        sConfig.showOnQsHeader = sp.getBoolean(GestureConfig.KEY_SHOW_QS_HEADER, false);
        sConfig.colorMode = sp.getString(GestureConfig.KEY_COLOR_MODE, GestureConfig.COLOR_MODE_MONET);
        sConfig.customChargeColor = sp.getInt(GestureConfig.KEY_CUSTOM_CHARGE_COLOR, GestureConfig.DEFAULT_CUSTOM_CHARGE_COLOR);
        sConfig.customLowBattColor = sp.getInt(GestureConfig.KEY_CUSTOM_LOW_BATT_COLOR, GestureConfig.DEFAULT_CUSTOM_LOW_BATT_COLOR);
        sConfig.customPowerSaveColor = sp.getInt(GestureConfig.KEY_CUSTOM_POWER_SAVE_COLOR, GestureConfig.DEFAULT_CUSTOM_POWER_SAVE_COLOR);
        sConfig.customVpnColor = sp.getInt(GestureConfig.KEY_CUSTOM_VPN_COLOR, GestureConfig.DEFAULT_CUSTOM_VPN_COLOR);
        sConfig.innerGapDp = GestureConfig.clampInnerGap(sp.getInt(GestureConfig.KEY_INNER_GAP_DP, 0));
        sConfig.cellDisplayMode = sp.getString(GestureConfig.KEY_CELL_DISPLAY_MODE, GestureConfig.CELL_DISPLAY_ICON);
        sConfig.capsuleFillEnabled = sp.getBoolean(GestureConfig.KEY_CAPSULE_FILL_ENABLED, false);
        sConfig.capsuleFillColor = sp.getInt(GestureConfig.KEY_CAPSULE_FILL_COLOR, GestureConfig.DEFAULT_CAPSULE_FILL_COLOR);
        sConfig.capsuleFillAlpha = GestureConfig.clampFillAlpha(sp.getInt(GestureConfig.KEY_CAPSULE_FILL_ALPHA, GestureConfig.DEFAULT_CAPSULE_FILL_ALPHA));
    }

    private static boolean isOurCapsuleView(View v) {
        if (v == null) return false;
        Object tag = v.getTag();
        if (tag instanceof String) {
            String s = (String) tag;
            return s.startsWith("circular_status_view") || COMPOSE_WRAPPER_TAG.equals(s);
        }
        return v instanceof CircularStatusView;
    }

    private static int resolveTintForTag(String tag) {
        if (SHADE_VIEW_TAG.equals(tag)) return sLastShadeTint;
        if (KG_VIEW_TAG.equals(tag)) return sLastKeyguardTint;
        return sLastIconTint;
    }

    private static CircularStatusView unwrapCapsuleView(Object viewObj) {
        if (viewObj instanceof CircularStatusView) return (CircularStatusView) viewObj;
        if (viewObj instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) viewObj;
            for (int i = 0; i < vg.getChildCount(); i++) {
                View c = vg.getChildAt(i);
                if (c instanceof CircularStatusView) return (CircularStatusView) c;
            }
        }
        return null;
    }

    private void syncLockscreenVisibility() {
        WeakReference<CircularStatusView> ref = sPrimaryViewRef;
        final CircularStatusView primary = (ref != null) ? ref.get() : null;
        if (primary == null) return;
        boolean primaryInFrame = primary.getParent() instanceof FrameLayout
                && !COMPOSE_WRAPPER_TAG.equals(((View) primary.getParent()).getTag());
        final boolean hidePrimary = sIsKeyguardShowing && (!sConfig.showOnLockscreen || primaryInFrame);
        primary.post(() -> {
            int targetVis = hidePrimary ? View.INVISIBLE : View.VISIBLE;
            if (primary.getVisibility() != targetVis) {
                primary.setVisibility(targetVis);
            }
        });
    }

    private void enforceHiddenBatteryView(View bv) {
        if (bv == null || isOurCapsuleView(bv) || sComposeHostViews.contains(bv)) return;
        if (sComposeHomeSlotMounted && !isInsideKeyguardHeader(bv) && !isInsideQuickStatusBar(bv)) {
            if (findExistingCapsuleView(bv) != null) {
                sComposeHostViews.add(bv);
                return;
            }
        }
        if (!isExemptArea(bv)) {
            bv.setTag("capsulebar_hidden_battery");
            bv.setVisibility(View.GONE);
            bv.setAlpha(0f);
            ViewGroup.LayoutParams lp = bv.getLayoutParams();
            if (lp != null && (lp.width != 0 || lp.height != 0)) {
                lp.width = 0;
                lp.height = 0;
                bv.setLayoutParams(lp);
            }
            if (isInsideQuickStatusBar(bv) && sConfig.showOnQsHeader) {
                tryAttachShadeCapsuleNear(bv);
            } else if (!isInsideKeyguardHeader(bv) && !isInsideQuickStatusBar(bv) && !sComposeHomeSlotMounted) {
                tryAttachHomeCapsuleNear(bv);
            }
        }
    }

    private void hideKeyguardNativeBattery(View kgView) {
        if (kgView == null || !sConfig.showOnLockscreen) return;
        // 1. 直接反射 KeyguardStatusBarView 的 mBatteryView / batteryView 字段强制隐藏
        for (String fn : new String[]{"mBatteryView", "batteryView", "mBattery"}) {
            Object bvObj = HookBridge.getObjectField(kgView, fn);
            if (bvObj instanceof View) {
                enforceHiddenBatteryView((View) bvObj);
            }
        }
        // 2. 按常见电池容器 ID 查找隐藏
        Context ctx = kgView.getContext();
        for (String idName : new String[]{"battery", "battery_container", "unified_battery", "batteryRemainingIcon"}) {
            int resId = ctx.getResources().getIdentifier(idName, "id", "com.android.systemui");
            if (resId != 0) {
                View found = kgView.findViewById(resId);
                if (found != null && !isOurCapsuleView(found)) {
                    enforceHiddenBatteryView(found);
                }
            }
        }
        // 3. 递归清理锁屏容器内全部原生电池/信号/Wi-Fi/ComposeView 电池
        if (kgView instanceof ViewGroup) {
            purgeNativeChildrenRecursive((ViewGroup) kgView);
        }
    }

    private void applyConfigToActiveViews() {
        List<CircularStatusView> alive = new ArrayList<>();
        synchronized (sActiveViews) {
            sActiveViews.removeIf(r -> r.get() == null);
            for (WeakReference<CircularStatusView> r : sActiveViews) {
                CircularStatusView v = r.get();
                if (v != null) alive.add(v);
            }
        }
        for (CircularStatusView v : alive) {
            v.post(() -> {
                v.applyVisualConfig(sConfig);
                v.syncOffsetXLayout();
            });
        }
        syncLockscreenVisibility();
        synchronized (sBoundBatteryViews) {
            for (View bv : new ArrayList<>(sBoundBatteryViews)) {
                if (bv != null) {
                    bv.post(() -> enforceHiddenBatteryView(bv));
                }
            }
        }
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    private void ensureControlReceiver(Context context) {
        loadSysuiCacheIfNeeded(context);
        if (sControlReceiverRegistered || context == null) return;
        sControlReceiverRegistered = true;
        Context appCtx = context.getApplicationContext() != null ? context.getApplicationContext() : context;

        IntentFilter filter = new IntentFilter();
        filter.addAction(GestureConfig.ACTION_CONFIG_CHANGED);
        filter.addAction(GestureConfig.ACTION_REQUEST_TILES);

        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context ctx, Intent intent) {
                String act = intent.getAction();
                if (GestureConfig.ACTION_CONFIG_CHANGED.equals(act)) {
                    sConfig.readFromIntent(intent);
                    saveSysuiCache(ctx);
                    applyConfigToActiveViews();
                } else if (GestureConfig.ACTION_REQUEST_TILES.equals(act)) {
                    sendLiveTilesReply(ctx);
                }
            }
        };

        try {
            if (Build.VERSION.SDK_INT >= 33) {
                appCtx.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
            } else {
                appCtx.registerReceiver(receiver, filter);
            }
        } catch (Throwable t) {
            sControlReceiverRegistered = false;
            HookBridge.log("CapsuleBar control receiver fail: " + t);
        }
    }

    // ==================== Android 17 Compose 状态栏 / 锁屏 / 下拉顶栏 + 全系统充电气泡拦截 ====================

    private void initAndroidViewBridge(ClassLoader cl) {
        if (sAndroidViewMethod != null) return;
        try {
            Class<?> avKt = HookBridge.findClassIfExists("androidx.compose.ui.viewinterop.AndroidView_androidKt", cl);
            Class<?> fn1Cls = HookBridge.findClassIfExists("kotlin.jvm.functions.Function1", cl);
            Class<?> fn0Cls = HookBridge.findClassIfExists("kotlin.jvm.functions.Function0", cl);
            Class<?> modCls = HookBridge.findClassIfExists("androidx.compose.ui.Modifier", cl);
            Class<?> compCls = HookBridge.findClassIfExists("androidx.compose.runtime.Composer", cl);
            Class<?> unitCls = HookBridge.findClassIfExists("kotlin.Unit", cl);
            if (avKt == null || fn1Cls == null || modCls == null || compCls == null || unitCls == null) return;

            Method targetAv = null;
            for (Method m : avKt.getDeclaredMethods()) {
                if ("AndroidView".equals(m.getName()) && m.getParameterCount() == 6) {
                    Class<?>[] pts = m.getParameterTypes();
                    if (pts[0] == fn1Cls && pts[1] == modCls && pts[2] == fn1Cls
                            && pts[3] == compCls && pts[4] == int.class && pts[5] == int.class) {
                        targetAv = m;
                        break;
                    }
                }
            }
            if (targetAv == null) {
                HookBridge.log("CapsuleBar: AndroidView(6) method not found");
                return;
            }
            targetAv.setAccessible(true);
            Field instField = unitCls.getDeclaredField("INSTANCE");
            instField.setAccessible(true);
            Object unitInst = instField.get(null);

            if (fn0Cls != null) {
                try {
                    Method inv0 = fn0Cls.getDeclaredMethod("invoke");
                    inv0.setAccessible(true);
                    sFunction0InvokeMethod = inv0;
                } catch (Throwable ignored) {}
            }

            sAndroidViewMethod = targetAv;
            sModifierCls = modCls;
            sComposerCls = compCls;
            sKotlinUnit = unitInst;

            sHomeFactoryFn = makeFactoryProxy(cl, fn1Cls, HOME_VIEW_TAG);
            sHomeUpdateFn = makeUpdateProxy(cl, fn1Cls, HOME_VIEW_TAG);
            sKgFactoryFn = makeFactoryProxy(cl, fn1Cls, KG_VIEW_TAG);
            sKgUpdateFn = makeUpdateProxy(cl, fn1Cls, KG_VIEW_TAG);
            sShadeFactoryFn = makeFactoryProxy(cl, fn1Cls, SHADE_VIEW_TAG);
            sShadeUpdateFn = makeUpdateProxy(cl, fn1Cls, SHADE_VIEW_TAG);
        } catch (Throwable t) {
            HookBridge.log("CapsuleBar initAndroidViewBridge fail: " + t);
        }
    }

    private Object makeFactoryProxy(ClassLoader cl, Class<?> fn1Cls, final String tag) {
        return Proxy.newProxyInstance(cl, new Class<?>[]{fn1Cls}, new InvocationHandler() {
            @Override
            public Object invoke(Object proxy, Method method, Object[] args) {
                String mn = method.getName();
                if ("equals".equals(mn)) return proxy == (args != null && args.length > 0 ? args[0] : null);
                if ("hashCode".equals(mn)) return System.identityHashCode(proxy);
                if ("toString".equals(mn)) return "CapsuleBarFactory_" + tag;
                Context ctx = (args != null && args.length > 0 && args[0] instanceof Context) ? (Context) args[0] : null;
                return createComposeBatteryWrapper(ctx, tag);
            }
        });
    }

    private Object makeUpdateProxy(ClassLoader cl, Class<?> fn1Cls, final String tag) {
        final Object unit = sKotlinUnit;
        return Proxy.newProxyInstance(cl, new Class<?>[]{fn1Cls}, new InvocationHandler() {
            @Override
            public Object invoke(Object proxy, Method method, Object[] args) {
                String mn = method.getName();
                if ("equals".equals(mn)) return proxy == (args != null && args.length > 0 ? args[0] : null);
                if ("hashCode".equals(mn)) return System.identityHashCode(proxy);
                if ("toString".equals(mn)) return "CapsuleBarUpdate_" + tag;
                if (args != null && args.length > 0) {
                    CircularStatusView cv = unwrapCapsuleView(args[0]);
                    if (cv != null) {
                        int wantTint = resolveTintForTag(tag);
                        if (cv.tintColor != wantTint) {
                            cv.tintColor = wantTint;
                            cv.postInvalidate();
                        }
                        applySnapshotToView(cv);
                        cv.syncOffsetXLayout();
                    }
                }
                return unit;
            }
        });
    }

    private FrameLayout createComposeBatteryWrapper(Context context, String tag) {
        ensureControlReceiver(context);
        final CircularStatusView view = createConfiguredView(context, tag);
        view.tintColor = resolveTintForTag(tag);
        applySnapshotToView(view);

        FrameLayout wrapper = new FrameLayout(context) {
            @Override
            protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
                super.onLayout(changed, left, top, right, bottom);
                if (view.getTranslationX() != 0f) {
                    view.setTranslationX(0f);
                }
            }
        };
        wrapper.setTag(COMPOSE_WRAPPER_TAG);
        wrapper.setClipChildren(false);
        wrapper.setClipToPadding(false);

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lp.gravity = Gravity.CENTER_VERTICAL;
        wrapper.addView(view, lp);
        view.syncOffsetXLayout();

        registerAndBindView(context, view);
        if (HOME_VIEW_TAG.equals(tag)) {
            sComposeHomeSlotMounted = true;
            // 若此前已有非 Compose 路径挂载的主状态栏胶囊，移除旧实例防止双胶囊
            WeakReference<CircularStatusView> prevRef = sPrimaryViewRef;
            CircularStatusView prev = (prevRef != null) ? prevRef.get() : null;
            if (prev != null && prev != view) {
                ViewParent pp = prev.getParent();
                if (pp instanceof ViewGroup && !COMPOSE_WRAPPER_TAG.equals(((ViewGroup) pp).getTag())) {
                    ((ViewGroup) pp).removeView(prev);
                }
            }
            sPrimaryViewRef = new WeakReference<>(view);
            // 自动保护并恢复承载本 AndroidView 的宿主 ComposeView / battery 容器，防止被旧隐藏逻辑置为 GONE/0x0
            wrapper.post(() -> {
                try {
                    ViewParent vp = wrapper.getParent();
                    int depth = 0;
                    while (vp instanceof View && depth < 5) {
                        View pv = (View) vp;
                        String cn = pv.getClass().getName().toLowerCase(Locale.US);
                        boolean isHost = cn.contains("composeview")
                                || cn.contains("battery")
                                || "capsulebar_hidden_battery".equals(pv.getTag());
                        if (!isHost && pv.getId() != View.NO_ID && pv.getId() > 0) {
                            try {
                                String en = pv.getResources().getResourceEntryName(pv.getId()).toLowerCase(Locale.US);
                                if (en.contains("battery")) isHost = true;
                            } catch (Throwable ignored) {}
                        }
                        if (isHost) {
                            sComposeHostViews.add(pv);
                            if ("capsulebar_hidden_battery".equals(pv.getTag())) {
                                pv.setTag(null);
                            }
                            if (pv.getAlpha() < 0.99f) pv.setAlpha(1f);
                            ViewGroup.LayoutParams hlp = pv.getLayoutParams();
                            if (hlp != null && (hlp.width == 0 || hlp.height == 0)) {
                                hlp.width = ViewGroup.LayoutParams.WRAP_CONTENT;
                                hlp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                                pv.setLayoutParams(hlp);
                            }
                            if (pv.getVisibility() != View.VISIBLE) {
                                pv.setVisibility(View.VISIBLE);
                            }
                        }
                        vp = pv.getParent();
                        depth++;
                    }
                } catch (Throwable ignored) {}
            });
        }
        HookBridge.log("CapsuleBar COMPOSE-SLOT-ATTACH tag=" + tag
                + " style=" + sConfig.style + " offX=" + sConfig.offsetXdp
                + " tint=" + Integer.toHexString(view.tintColor));
        return wrapper;
    }

    private static boolean isCalledFromShadeOrQs() {
        try {
            StackTraceElement[] st = Thread.currentThread().getStackTrace();
            int limit = Math.min(st.length, 32);
            for (int i = 3; i < limit; i++) {
                String cn = st[i].getClassName();
                if (cn == null) continue;
                if (cn.contains("ShadeHeader")
                        || cn.contains("QuickStatusBar")
                        || cn.contains("CombinedShadeHeaders")
                        || cn.contains("KeyguardStatusBar")
                        || cn.contains("QSPanel")) {
                    return true;
                }
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private void hookAndroid17ComposeStatusBar(ClassLoader cl) {
        initAndroidViewBridge(cl);

        Class<?> rootKt = HookBridge.findClassIfExists(
                "com.android.systemui.statusbar.pipeline.shared.ui.composable.StatusBarRootKt", cl);
        if (rootKt != null) {
            sIsAndroid17Compose = true;
            HookBridge.log("CapsuleBar: HOOK Android17 StatusBarRootKt");
            HookBridge.hookAllMethods(rootKt, "SystemStatusIconsContainer", new HookBridge.HookCallback() {
                @Override
                protected void before(HookBridge.HookParam cb) {
                    sInStatusBarCompose.set(Boolean.TRUE);
                }
                @Override
                protected void after(HookBridge.HookParam cb) {
                    sInStatusBarCompose.set(Boolean.FALSE);
                }
            });

            HookBridge.hookAllMethods(rootKt, "StatusBarRoot", new HookBridge.HookCallback() {
                @Override
                protected void after(HookBridge.HookParam cb) {
                    Object[] args = cb.args;
                    if (args != null && args.length > 0 && args[0] instanceof ViewGroup) {
                        final ViewGroup rootVg = (ViewGroup) args[0];
                        rootVg.postDelayed(() -> {
                            // 仅在 Compose 原位替换未实际触发（如 AOSP 16 / EvoX 16 或未开 Compose 电池）时兜底挂载
                            if (sComposeHomeSlotMounted) return;
                            attachToComposeRoot(rootVg);
                        }, 300);
                    }
                }
            });
        }

        // Pixel Android 17 SceneContainer 锁屏状态栏 Compose 容器
        Class<?> kgElemKt = HookBridge.findClassIfExists(
                "com.android.systemui.keyguard.ui.composable.elements.StatusBarElementProviderKt", cl);
        if (kgElemKt != null) {
            HookBridge.log("CapsuleBar: HOOK Android17 Keyguard StatusBarElementProviderKt");
            HookBridge.hookAllMethods(kgElemKt, "SystemStatusIconsContainer", new HookBridge.HookCallback() {
                @Override
                protected void before(HookBridge.HookParam cb) {
                    sInKeyguardStatusBarCompose.set(Boolean.TRUE);
                }
                @Override
                protected void after(HookBridge.HookParam cb) {
                    sInKeyguardStatusBarCompose.set(Boolean.FALSE);
                }
            });
        }

        // 锁屏显示状态追踪（避免关闭覆盖锁屏时主状态栏胶囊透传到锁屏）
        Class<?> kgStateCtrl = HookBridge.findClassIfExists(
                "com.android.systemui.statusbar.policy.KeyguardStateControllerImpl", cl);
        if (kgStateCtrl != null) {
            HookBridge.hookAllMethods(kgStateCtrl, "notifyKeyguardState", new HookBridge.HookCallback() {
                @Override
                protected void after(HookBridge.HookParam cb) {
                    Object[] args = cb.args;
                    if (args != null && args.length > 0 && args[0] instanceof Boolean) {
                        sIsKeyguardShowing = (Boolean) args[0];
                        syncLockscreenVisibility();
                    }
                }
            });
        }

        // AOSP 16 / EvoX 锁屏、主状态栏与下拉顶栏新版药丸电池绑定器（UnifiedBatteryViewBinder.bind）
        Class<?> unifiedBatBinder = HookBridge.findClassIfExists(
                "com.android.systemui.statusbar.pipeline.battery.ui.binder.UnifiedBatteryViewBinder", cl);
        if (unifiedBatBinder != null) {
            HookBridge.hookAllMethods(unifiedBatBinder, "bind", new HookBridge.HookCallback() {
                @Override
                protected void after(HookBridge.HookParam cb) {
                    Object[] args = cb.args;
                    if (args != null && args.length > 0 && args[0] instanceof View) {
                        final View bv = (View) args[0];
                        sBoundBatteryViews.add(bv);
                        Runnable hideRun = () -> enforceHiddenBatteryView(bv);
                        bv.post(hideRun);
                        bv.postDelayed(hideRun, 400);
                        bv.postDelayed(hideRun, 1200);
                    }
                }
            });
        }

        // Compose UnifiedBatteryKt.UnifiedBattery：优先用 AndroidView 原位替换，支持主状态栏与锁屏
        Class<?> unifiedBatKt = HookBridge.findClassIfExists(
                "com.android.systemui.statusbar.pipeline.battery.ui.composable.UnifiedBatteryKt", cl);
        if (unifiedBatKt != null) {
            sUseComposeBatterySlot = (sAndroidViewMethod != null && sHomeFactoryFn != null);
            HookBridge.log("CapsuleBar: HOOK Android17 UnifiedBatteryKt composeSlot=" + sUseComposeBatterySlot);
            HookBridge.hookAllMethods(unifiedBatKt, "UnifiedBattery", new HookBridge.HookCallback() {
                @Override
                protected void before(HookBridge.HookParam cb) {
                    Object[] args = cb.args;
                    boolean inKg = Boolean.TRUE.equals(sInKeyguardStatusBarCompose.get());
                    if (inKg && args != null && args.length > 0 && args[0] != null) {
                        sKeyguardBatteryVms.add(args[0]);
                    }
                    boolean isKg = inKg || (args != null && args.length > 0 && args[0] != null && sKeyguardBatteryVms.contains(args[0]));
                    boolean inHome = Boolean.TRUE.equals(sInStatusBarCompose.get());

                    if (isKg) {
                        if (!sConfig.showOnLockscreen) return;
                    } else if (!inHome) {
                        // 非 Android 17 StatusBarRootKt.SystemStatusIconsContainer 上下文（如 EvoX 16）：
                        // 仅在锁屏开启覆盖时隐藏锁屏原生电池，绝不抢占主状态栏导致 PhoneStatusBarView 挂载被跳过
                        if (sIsKeyguardShowing && sConfig.showOnLockscreen) {
                            cb.returnAndSkip(null);
                        }
                        return;
                    }

                    if (sUseComposeBatterySlot && sComposerCls != null && args != null) {
                        Object composer = null;
                        for (Object a : args) {
                            if (sComposerCls.isInstance(a)) {
                                composer = a;
                            }
                            if (isKg && sFunction0InvokeMethod != null && a != null
                                    && a.getClass().getName().contains("Lambda")) {
                                try {
                                    Object res = sFunction0InvokeMethod.invoke(a);
                                    if (res instanceof Boolean) {
                                        sLastKeyguardTint = ((Boolean) res) ? android.graphics.Color.BLACK : android.graphics.Color.WHITE;
                                    }
                                } catch (Throwable ignored) {}
                            }
                        }
                        if (composer != null) {
                            try {
                                Object factory = isKg ? sKgFactoryFn : sHomeFactoryFn;
                                Object update = isKg ? sKgUpdateFn : sHomeUpdateFn;
                                sAndroidViewMethod.invoke(null, factory, null, update, composer, 0, 2);
                                cb.returnAndSkip(null);
                                return;
                            } catch (Throwable t) {
                                HookBridge.log("CapsuleBar UnifiedBattery AndroidView fail: " + t);
                            }
                        }
                    }
                    cb.returnAndSkip(null);
                }
            });
        }

        // Compose SystemStatusIconsKt + Wi-Fi / Mobile / VPN Icon ViewModels（按开关同步覆盖主状态栏/锁屏/下拉）
        Class<?> sysIconsKt = HookBridge.findClassIfExists(
                "com.android.systemui.statusbar.systemstatusicons.ui.compose.SystemStatusIconsKt", cl);
        if (sysIconsKt != null) {
            for (Method m : sysIconsKt.getDeclaredMethods()) {
                if (m.getName().startsWith("SystemStatusIcons") && !Modifier.isAbstract(m.getModifiers())) {
                    HookBridge.log("CapsuleBar: HOOK " + m.getName());
                    HookBridge.hookExecutable(m, new HookBridge.HookCallback() {
                        @Override
                        protected void before(HookBridge.HookParam cb) {
                            boolean inKg = Boolean.TRUE.equals(sInKeyguardStatusBarCompose.get());
                            if (inKg) {
                                if (sConfig.showOnLockscreen) {
                                    sInHomeStatusIcons.set(Boolean.TRUE);
                                }
                                return;
                            }
                            boolean shouldHide = Boolean.TRUE.equals(sInStatusBarCompose.get());
                            if (!shouldHide && cb.args != null) {
                                for (Object arg : cb.args) {
                                    if (arg == null) continue;
                                    String cn = arg.getClass().getName();
                                    if (cn.contains("HomeStatusBarIconBlockListInteractor")) {
                                        shouldHide = true;
                                        break;
                                    }
                                    if (sConfig.showOnQsHeader && cn.contains("ShadeHeaderStatusIconBlocklistInteractor")) {
                                        shouldHide = true;
                                        break;
                                    }
                                }
                            }
                            if (shouldHide) {
                                sInHomeStatusIcons.set(Boolean.TRUE);
                            }
                        }
                        @Override
                        protected void after(HookBridge.HookParam cb) {
                            sInHomeStatusIcons.set(Boolean.FALSE);
                        }
                    });
                }
            }
        }

        String[] composeIconVms = new String[]{
                "com.android.systemui.statusbar.systemstatusicons.wifi.ui.viewmodel.WifiIconViewModel",
                "com.android.systemui.statusbar.systemstatusicons.vpn.ui.viewmodel.VpnIconViewModel",
                "com.android.systemui.statusbar.systemstatusicons.mobile.ui.viewmodel.MobileSystemStatusIconsViewModel"
        };
        for (String vmName : composeIconVms) {
            Class<?> vmCls = HookBridge.findClassIfExists(vmName, cl);
            if (vmCls != null) {
                HookBridge.log("CapsuleBar: HOOK Compose VM " + vmCls.getSimpleName());
                HookBridge.hookAllMethods(vmCls, "getVisible", new HookBridge.HookCallback() {
                    @Override
                    protected void before(HookBridge.HookParam cb) {
                        if (Boolean.TRUE.equals(sInKeyguardStatusBarCompose.get()) && !sConfig.showOnLockscreen) {
                            return;
                        }
                        if (Boolean.TRUE.equals(sInHomeStatusIcons.get())
                                || Boolean.TRUE.equals(sInStatusBarCompose.get())) {
                            cb.returnAndSkip(Boolean.FALSE);
                        }
                    }
                });
            }
        }

        // Android 17 下拉顶栏（ShadeHeaderKt）+ 全系统 TintedIconManager 槽位屏蔽
        hookAndroid17ShadeHeader(cl);

        // 全系统（AOSP 13–17 / EvoX / Pixel / LineageOS）屏蔽插电时弹出的原生充电电池气泡，保留隐私指示器
        Class<?> animScheduler = HookBridge.findClassIfExists(
                "com.android.systemui.statusbar.events.SystemStatusAnimationSchedulerImpl", cl);
        if (animScheduler != null) {
            HookBridge.log("CapsuleBar: HOOK SystemStatusAnimationSchedulerImpl.onStatusEvent");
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
            HookBridge.log("CapsuleBar: HOOK BatteryStatusEventComposeChipKt.UnifiedBatteryChip");
            HookBridge.hookAllMethods(batChipKt, "UnifiedBatteryChip", new HookBridge.HookCallback() {
                @Override
                protected void before(HookBridge.HookParam cb) {
                    cb.returnAndSkip(null);
                }
            });
        }

        // 旧版 Android 17 SystemStatusIconsViewModelImpl 兜底
        Class<?> sysIconsVm = HookBridge.findClassIfExists(
                "com.android.systemui.statusbar.systemstatusicons.ui.viewmodel.SystemStatusIconsViewModelImpl", cl);
        if (sysIconsVm != null) {
            HookBridge.hookAllMethods(sysIconsVm, "getBlockedSlots", new HookBridge.HookCallback() {
                @Override
                protected void after(HookBridge.HookParam cb) {
                    if (!Boolean.TRUE.equals(sInStatusBarCompose.get())) return;
                    Set<String> merged = new HashSet<>();
                    if (cb.result instanceof Collection<?>) {
                        for (Object o : (Collection<?>) cb.result) {
                            if (o instanceof String) merged.add((String) o);
                        }
                    }
                    merged.add("wifi");
                    merged.add("mobile");
                    merged.add("vpn");
                    merged.add("nosim");
                    cb.result = merged;
                }
            });
            HookBridge.hookAllMethods(sysIconsVm, "getSlotNames", new HookBridge.HookCallback() {
                @Override
                protected void after(HookBridge.HookParam cb) {
                    if (!Boolean.TRUE.equals(sInStatusBarCompose.get())) return;
                    if (cb.result instanceof List<?>) {
                        List<String> filtered = new ArrayList<>();
                        for (Object o : (List<?>) cb.result) {
                            if (o instanceof String && !isTargetHiddenSlot((String) o)) {
                                filtered.add((String) o);
                            }
                        }
                        cb.result = filtered;
                    }
                }
            });
        }

        Class<?> singleBindable = HookBridge.findClassIfExists(
                "com.android.systemui.statusbar.pipeline.shared.ui.view.SingleBindableStatusBarIconView", cl);
        if (singleBindable != null) {
            hookSlotVisibilityClass(singleBindable);
            HookBridge.hookAllMethods(singleBindable, "initView", new HookBridge.HookCallback() {
                @Override
                protected void after(HookBridge.HookParam cb) {
                    if (cb.thisObject instanceof View) {
                        final View v = (View) cb.thisObject;
                        Object[] args = cb.args;
                        final String slot = (args != null && args.length > 0 && args[0] instanceof String)
                                ? (String) args[0] : readStatIconSlot(v);
                        if (isTargetHiddenSlot(slot)) {
                            v.post(() -> {
                                if (!isExemptArea(v)) {
                                    killSlotIcon(v, slot);
                                }
                            });
                        }
                    }
                }
            });
        }
    }

    private static boolean shouldBlockIconManagerLocation(Object iconManager) {
        if (iconManager == null) return true;
        Object loc = HookBridge.getObjectField(iconManager, "mLocation");
        if (loc == null) return true;
        String ls = String.valueOf(loc).toUpperCase(Locale.US);
        if (ls.contains("KEYGUARD")) return sConfig.showOnLockscreen;
        if (ls.contains("QS") || ls.contains("SHADE")) return sConfig.showOnQsHeader;
        return true;
    }

    private void hookAndroid17ShadeHeader(ClassLoader cl) {
        try {
            Class<?> shadeKt = HookBridge.findClassIfExists(
                    "com.android.systemui.shade.ui.composable.ShadeHeaderKt", cl);
            if (shadeKt != null && sAndroidViewMethod != null && sComposerCls != null && sModifierCls != null) {
                for (Method m : shadeKt.getDeclaredMethods()) {
                    if (m.getName().startsWith("BatteryInfo") && !Modifier.isAbstract(m.getModifiers())) {
                        HookBridge.log("CapsuleBar: HOOK ShadeHeaderKt." + m.getName());
                        HookBridge.hookExecutable(m, new HookBridge.HookCallback() {
                            @Override
                            protected void before(HookBridge.HookParam cb) {
                                if (!sConfig.showOnQsHeader) return;
                                Object[] args = cb.args;
                                if (args == null) return;
                                Object composer = null;
                                for (Object a : args) {
                                    if (sComposerCls.isInstance(a)) {
                                        composer = a;
                                    } else if (a instanceof Long) {
                                        long cv = (Long) a;
                                        if (cv != 0L) {
                                            sLastShadeTint = (int) (cv >>> 32);
                                        }
                                    }
                                }
                                if (composer != null && sShadeFactoryFn != null) {
                                    try {
                                        sAndroidViewMethod.invoke(null, sShadeFactoryFn, null, sShadeUpdateFn, composer, 0, 2);
                                        cb.returnAndSkip(null);
                                    } catch (Throwable t) {
                                        HookBridge.log("CapsuleBar ShadeHeader AndroidView fail: " + t);
                                    }
                                }
                            }
                        });
                    }
                }
            }

            // 全系统 AOSP 12–17：在 TintedIconManager / StatusBarIconControllerImpl 槽位黑名单中按区域开关拦截 wifi/mobile/vpn
            Class<?> tintedMgr = HookBridge.findClassIfExists(
                    "com.android.systemui.statusbar.phone.ui.TintedIconManager", cl);
            if (tintedMgr != null) {
                HookBridge.log("CapsuleBar: HOOK TintedIconManager.setBlockList");
                HookBridge.hookAllMethods(tintedMgr, "setBlockList", new HookBridge.HookCallback() {
                    @Override
                    protected void before(HookBridge.HookParam cb) {
                        if (!shouldBlockIconManagerLocation(cb.thisObject)) return;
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
                HookBridge.hookAllMethods(iconCtrl, "addIconGroup", new HookBridge.HookCallback() {
                    @Override
                    protected void before(HookBridge.HookParam cb) {
                        if (cb.args == null || cb.args.length == 0) return;
                        Object group = cb.args[0];
                        if (!shouldBlockIconManagerLocation(group)) return;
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
        } catch (Throwable t) {
            HookBridge.log("CapsuleBar hookAndroid17ShadeHeader fail: " + t);
        }
    }

    // ==================== 三重通道捕获快捷磁贴与触发 ====================

    private void recordHost(Object host) {
        if (host == null) return;
        synchronized (sQsHostRefs) {
            sQsHostRefs.removeIf(r -> r.get() == null);
            for (WeakReference<Object> r : sQsHostRefs) {
                if (r.get() == host) return;
            }
            sQsHostRefs.add(new WeakReference<>(host));
        }
    }

    private void recordTile(Object tile) {
        if (tile == null) return;
        String spec = readTileSpec(tile);
        if (spec != null && !spec.isEmpty()) {
            sDiscoveredTiles.put(spec, new WeakReference<>(tile));
        }
    }

    private void hookQsTilesAndHosts(ClassLoader cl) {
        String[] tileBaseClasses = new String[]{
                "com.android.systemui.qs.tileimpl.QSTileImpl",
                "com.oplus.systemui.qs.tileimpl.OplusQSTileImpl"
        };
        for (String clsName : tileBaseClasses) {
            Class<?> c = HookBridge.findClassIfExists(clsName, cl);
            if (c == null) continue;
            HookBridge.hookAllConstructors(c, new HookBridge.HookCallback() {
                @Override
                protected void after(HookBridge.HookParam cb) {
                    recordTile(cb.thisObject);
                }
            });
            for (String mName : new String[]{"setTileSpec", "refreshState", "handleStateUpdate", "getState"}) {
                HookBridge.hookAllMethods(c, mName, new HookBridge.HookCallback() {
                    @Override
                    protected void after(HookBridge.HookParam cb) {
                        recordTile(cb.thisObject);
                    }
                });
            }
        }

        String[] hostClasses = new String[]{
                "com.android.systemui.qs.QSTileHost",
                "com.android.systemui.qs.QSHostAdapter",
                "com.oplus.systemui.qs.OplusQSTileHost",
                "com.oplus.systemui.qs.OplusQSHostAdapter",
                "com.android.systemui.qs.pipeline.domain.interactor.CurrentTilesInteractorImpl"
        };
        for (String clsName : hostClasses) {
            Class<?> c = HookBridge.findClassIfExists(clsName, cl);
            if (c == null) continue;
            HookBridge.hookAllConstructors(c, new HookBridge.HookCallback() {
                @Override
                protected void after(HookBridge.HookParam cb) {
                    recordHost(cb.thisObject);
                }
            });
            for (String mName : new String[]{"getTiles", "onTuningChanged", "recreateTiles", "getCurrentTiles"}) {
                HookBridge.hookAllMethods(c, mName, new HookBridge.HookCallback() {
                    @Override
                    protected void after(HookBridge.HookParam cb) {
                        recordHost(cb.thisObject);
                    }
                });
            }
        }
    }

    private Map<String, Object> collectLiveTileMap() {
        Map<String, Object> map = new LinkedHashMap<>();

        List<Object> hosts = new ArrayList<>();
        synchronized (sQsHostRefs) {
            sQsHostRefs.removeIf(r -> r.get() == null);
            for (WeakReference<Object> r : sQsHostRefs) {
                Object h = r.get();
                if (h != null) hosts.add(h);
            }
        }
        for (Object host : hosts) {
            extractTilesFromHost(host, map);
        }

        for (Map.Entry<String, WeakReference<Object>> e : sDiscoveredTiles.entrySet()) {
            Object tile = e.getValue().get();
            if (tile == null) {
                sDiscoveredTiles.remove(e.getKey());
                continue;
            }
            String spec = readTileSpec(tile);
            if (spec != null && !spec.isEmpty() && !map.containsKey(spec)) {
                map.put(spec, tile);
            }
        }
        return map;
    }

    private void extractTilesFromHost(Object host, Map<String, Object> out) {
        if (host == null) return;
        for (String mName : new String[]{"getTiles", "getCurrentTiles"}) {
            try {
                Object res = host.getClass().getMethod(mName).invoke(host);
                if (res instanceof Collection<?>) {
                    for (Object item : (Collection<?>) res) {
                        Object tile = unwrapTileModel(item);
                        String spec = readTileSpec(tile);
                        if (tile != null && spec != null && !spec.isEmpty()) {
                            out.put(spec, tile);
                        }
                    }
                }
            } catch (Throwable ignored) {}
        }
        try {
            Class<?> c = host.getClass();
            while (c != null && c != Object.class) {
                for (Field f : c.getDeclaredFields()) {
                    if ("mTiles".equals(f.getName()) && Map.class.isAssignableFrom(f.getType())) {
                        f.setAccessible(true);
                        Object mapObj = f.get(host);
                        if (mapObj instanceof Map<?, ?>) {
                            for (Object tile : ((Map<?, ?>) mapObj).values()) {
                                String spec = readTileSpec(tile);
                                if (tile != null && spec != null && !spec.isEmpty()) {
                                    out.put(spec, tile);
                                }
                            }
                        }
                    }
                }
                c = c.getSuperclass();
            }
        } catch (Throwable ignored) {}
    }

    private Object unwrapTileModel(Object item) {
        if (item == null) return null;
        try {
            Method m = item.getClass().getMethod("getTile");
            Object inner = m.invoke(item);
            if (inner != null) return inner;
        } catch (Throwable ignored) {}
        return item;
    }

    private String readTileSpec(Object tile) {
        if (tile == null) return "";
        try {
            Object s = tile.getClass().getMethod("getTileSpec").invoke(tile);
            if (s != null) return s.toString();
        } catch (Throwable ignored) {}
        Object s = HookBridge.getObjectField(tile, "mTileSpec");
        return s != null ? s.toString() : "";
    }

    private String readTileLabel(Object tile) {
        if (tile == null) return "";
        try {
            Object state = tile.getClass().getMethod("getState").invoke(tile);
            if (state != null) {
                Object label = HookBridge.getObjectField(state, "label");
                if (label != null && label.toString().trim().length() > 0) {
                    return label.toString().trim();
                }
            }
        } catch (Throwable ignored) {}
        try {
            Object label = tile.getClass().getMethod("getTileLabel").invoke(tile);
            if (label != null && label.toString().trim().length() > 0) {
                return label.toString().trim();
            }
        } catch (Throwable ignored) {}
        return readTileSpec(tile);
    }

    private void sendLiveTilesReply(Context context) {
        ArrayList<String> specs = new ArrayList<>();
        ArrayList<String> labels = new ArrayList<>();
        Set<String> seen = new HashSet<>();

        try {
            Map<String, Object> liveMap = collectLiveTileMap();
            for (Map.Entry<String, Object> e : liveMap.entrySet()) {
                String spec = e.getKey();
                if (spec == null || spec.isEmpty() || !seen.add(spec)) continue;
                String label = readTileLabel(e.getValue());
                specs.add(spec);
                labels.add(label != null && !label.isEmpty() ? label : spec);
            }
        } catch (Throwable t) {
            HookBridge.log("CapsuleBar collect tiles fail: " + t);
        }

        try {
            String raw = Settings.Secure.getString(context.getContentResolver(), "sysui_qs_tiles");
            if (raw != null && !raw.trim().isEmpty()) {
                for (String token : raw.split(",")) {
                    String s = token.trim();
                    if (!s.isEmpty() && seen.add(s)) {
                        specs.add(s);
                        labels.add(prettySpecFallback(s));
                    }
                }
            }
        } catch (Throwable ignored) {}

        Intent reply = new Intent(GestureConfig.ACTION_TILES_RESULT);
        reply.setPackage(GestureConfig.MODULE_PKG);
        reply.putStringArrayListExtra(GestureConfig.EXTRA_TILE_SPECS, specs);
        reply.putStringArrayListExtra(GestureConfig.EXTRA_TILE_LABELS, labels);
        try {
            context.sendBroadcast(reply);
        } catch (Throwable t) {
            HookBridge.log("CapsuleBar send tiles reply fail: " + t);
        }
    }

    private String prettySpecFallback(String spec) {
        if (spec.startsWith("custom(") && spec.endsWith(")")) {
            String inner = spec.substring(7, spec.length() - 1);
            int slash = inner.lastIndexOf('/');
            if (slash >= 0 && slash + 1 < inner.length()) {
                return inner.substring(slash + 1).replace(".", "");
            }
        }
        return spec;
    }

    private String toggleQsTile(Context context, String targetSpecOrLabel) {
        if (targetSpecOrLabel == null || targetSpecOrLabel.trim().isEmpty()) {
            return "尚未设置目标快捷磁贴";
        }
        String query = targetSpecOrLabel.trim();
        Map<String, Object> tileMap = collectLiveTileMap();
        if (tileMap.isEmpty()) {
            return "未捕获到活体磁贴（请先下拉一次控制中心）";
        }

        Object matched = tileMap.get(query);
        if (matched == null) {
            for (Map.Entry<String, Object> e : tileMap.entrySet()) {
                String spec = e.getKey();
                String label = readTileLabel(e.getValue());
                if (query.equalsIgnoreCase(spec) || query.equalsIgnoreCase(label)) {
                    matched = e.getValue();
                    break;
                }
            }
        }
        if (matched == null) {
            String lowerQ = query.toLowerCase(Locale.US);
            for (Map.Entry<String, Object> e : tileMap.entrySet()) {
                String spec = e.getKey().toLowerCase(Locale.US);
                String label = readTileLabel(e.getValue()).toLowerCase(Locale.US);
                String cls = e.getValue().getClass().getName().toLowerCase(Locale.US);
                if (spec.contains(lowerQ) || label.contains(lowerQ) || cls.contains(lowerQ)) {
                    matched = e.getValue();
                    break;
                }
            }
        }

        if (matched == null) {
            return "未找到磁贴：" + query;
        }

        final Object targetTile = matched;
        final String displayLabel = readTileLabel(targetTile);
        boolean invoked = invokeTileClick(targetTile);
        return invoked ? ("已切换磁贴：" + displayLabel) : ("磁贴触发失败：" + displayLabel);
    }

    private boolean invokeTileClick(Object tile) {
        try {
            Method clickOne = null;
            Method clickZero = null;
            for (Method m : tile.getClass().getMethods()) {
                if (!"click".equals(m.getName())) continue;
                if (m.getParameterTypes().length == 1) {
                    clickOne = m;
                    break;
                } else if (m.getParameterTypes().length == 0) {
                    clickZero = m;
                }
            }
            if (clickOne != null) {
                final Method fM = clickOne;
                new Handler(Looper.getMainLooper()).post(() -> {
                    try { fM.invoke(tile, new Object[]{null}); }
                    catch (Throwable t) { HookBridge.log("CapsuleBar click(1) err: " + t); }
                });
                return true;
            }
            if (clickZero != null) {
                final Method fM = clickZero;
                new Handler(Looper.getMainLooper()).post(() -> {
                    try { fM.invoke(tile); }
                    catch (Throwable t) { HookBridge.log("CapsuleBar click(0) err: " + t); }
                });
                return true;
            }
            Class<?> c = tile.getClass();
            while (c != null && c != Object.class) {
                for (Method m : c.getDeclaredMethods()) {
                    if ("handleClick".equals(m.getName()) && m.getParameterTypes().length <= 1) {
                        m.setAccessible(true);
                        final Method fM = m;
                        new Handler(Looper.getMainLooper()).post(() -> {
                            try {
                                if (fM.getParameterTypes().length == 1) fM.invoke(tile, new Object[]{null});
                                else fM.invoke(tile);
                            } catch (Throwable t) {
                                HookBridge.log("CapsuleBar handleClick err: " + t);
                            }
                        });
                        return true;
                    }
                }
                c = c.getSuperclass();
            }
        } catch (Throwable t) {
            HookBridge.log("CapsuleBar invokeTileClick fail: " + t);
        }
        return false;
    }

    // ==================== 隐藏原生图标（按开关同步覆盖锁屏与下拉控制栏） ====================

    private boolean isInsideQuickStatusBar(View v) {
        View p = v;
        while (p != null) {
            int id = p.getId();
            if (id != View.NO_ID && id > 0) {
                try {
                    String name = p.getResources().getResourceEntryName(id);
                    if (name.contains("quick_status_bar") || name.contains("qs_header")
                            || name.contains("shade_header") || name.contains("split_shade_status_bar")) {
                        return true;
                    }
                } catch (Throwable ignored) {}
            }
            String cn = p.getClass().getName();
            if (cn.contains("QuickStatusBarHeader") || cn.contains("ShadeHeader")
                    || cn.contains("ControlCenterHeaderView")) {
                return true;
            }
            if (p.getParent() instanceof View) p = (View) p.getParent();
            else break;
        }
        return false;
    }

    private boolean isInsideKeyguardHeader(View v) {
        View p = v;
        while (p != null) {
            String cn = p.getClass().getName();
            if (cn.contains("KeyguardStatusBarView")) return true;
            int id = p.getId();
            if (id != View.NO_ID && id > 0) {
                try {
                    String name = p.getResources().getResourceEntryName(id);
                    if (name.contains("keyguard_header") || name.contains("keyguard_status_bar")) {
                        return true;
                    }
                } catch (Throwable ignored) {}
            }
            if (p.getParent() instanceof View) p = (View) p.getParent();
            else break;
        }
        return false;
    }

    /**
     * 判断当前视图是否应被豁免（不隐藏）：
     * - 下拉控制栏：当 showOnQsHeader=true 时不豁免（隐藏原生图标并挂载胶囊）；关闭时豁免。
     * - 锁屏状态栏：当 showOnLockscreen=true 时不豁免（隐藏原生图标并挂载胶囊）；关闭时豁免。
     */
    private boolean isExemptArea(View v) {
        if (v == null) return true;
        if (!sSysuiCacheLoaded) {
            loadSysuiCacheIfNeeded(v.getContext());
        }
        if (isInsideQuickStatusBar(v)) {
            return !sConfig.showOnQsHeader;
        }
        if (isInsideKeyguardHeader(v)) {
            return !sConfig.showOnLockscreen;
        }
        return false;
    }

    private boolean isSignalOrWifiView(Object obj) {
        if (!(obj instanceof View)) return false;
        View v = (View) obj;
        if (isOurCapsuleView(v)) return false;
        if (isExemptArea(v)) return false;

        String cls = v.getClass().getName();
        return cls.contains("ModernStatusBarWifiView")
            || cls.contains("ModernStatusBarMobileView")
            || cls.contains("StatusBarWifiView")
            || cls.contains("StatusBarMobileView");
    }

    private void hookHierarchyVisibility(Class<?> startClass) {
        Class<?> curr = startClass;
        while (curr != null && curr != ViewGroup.class && curr != View.class && curr != Object.class) {
            if (sHookedClasses.add(curr)) {
                HookBridge.hookAllMethods(curr, "isIconVisible", new HookBridge.HookCallback() {
                    @Override
                    protected void before(HookBridge.HookParam cb) {
                        if (isSignalOrWifiView(cb.thisObject)) {
                            cb.returnAndSkip(false);
                        }
                    }
                });
                HookBridge.hookAllMethods(curr, "getVisibleState", new HookBridge.HookCallback() {
                    @Override
                    protected void before(HookBridge.HookParam cb) {
                        if (isSignalOrWifiView(cb.thisObject)) {
                            cb.returnAndSkip(2);
                        }
                    }
                });
                HookBridge.hookAllMethods(curr, "setVisibleState", new HookBridge.HookCallback() {
                    @Override
                    protected void before(HookBridge.HookParam cb) {
                        Object[] args = cb.args;
                        if (isSignalOrWifiView(cb.thisObject) && args != null && args.length > 0) {
                            cb.setArg(0, 2);
                        }
                    }
                });
            }
            curr = curr.getSuperclass();
        }
    }

    private void hookSlotVisibilityClass(Class<?> ic) {
        if (ic == null) return;
        HookBridge.hookAllMethods(ic, "isIconVisible", new HookBridge.HookCallback() {
            @Override
            protected void before(HookBridge.HookParam cb) {
                if (cb.thisObject instanceof View && isHiddenSlotIcon((View) cb.thisObject)) {
                    cb.returnAndSkip(false);
                }
            }
        });
        HookBridge.hookAllMethods(ic, "getVisibleState", new HookBridge.HookCallback() {
            @Override
            protected void before(HookBridge.HookParam cb) {
                if (cb.thisObject instanceof View && isHiddenSlotIcon((View) cb.thisObject)) {
                    cb.returnAndSkip(2);
                }
            }
        });
        HookBridge.hookAllMethods(ic, "setVisibleState", new HookBridge.HookCallback() {
            @Override
            protected void before(HookBridge.HookParam cb) {
                Object[] args = cb.args;
                if (cb.thisObject instanceof View && isHiddenSlotIcon((View) cb.thisObject)
                        && args != null && args.length > 0) {
                    cb.setArg(0, 2);
                }
            }
        });
    }

    private void collapseModernSignalSlots(ClassLoader cl) {
        String[] slotClasses = new String[]{
            "com.android.systemui.statusbar.pipeline.wifi.ui.view.ModernStatusBarWifiView",
            "com.android.systemui.statusbar.pipeline.mobile.ui.view.ModernStatusBarMobileView",
            "com.android.systemui.statusbar.StatusBarWifiView",
            "com.android.systemui.statusbar.StatusBarMobileView",
            "com.oplus.systemui.statusbar.phone.signal.widget.OplusModernStatusBarWifiView",
            "com.oplus.systemui.statusbar.phone.signal.widget.OplusModernStatusBarMobileView"
        };
        for (String clsName : slotClasses) {
            Class<?> c = HookBridge.findClassIfExists(clsName, cl);
            if (c == null) continue;
            hookHierarchyVisibility(c);
            HookBridge.hookAllConstructors(c, new HookBridge.HookCallback() {
                @Override
                protected void after(HookBridge.HookParam cb) {
                    if (cb.thisObject instanceof View) {
                        final View v = (View) cb.thisObject;
                        v.post(() -> deferredGoneIfNotExempt(v, 0));
                    }
                }
            });
        }

        String[] statusIconClasses = new String[]{
            "com.android.systemui.statusbar.StatusBarIconView",
            "com.oplus.systemui.statusbar.widget.StatIconView"
        };
        for (String icName : statusIconClasses) {
            hookSlotVisibilityClass(HookBridge.findClassIfExists(icName, cl));
        }

        Class<?> iconContainerClass = HookBridge.findClassIfExists(
                "com.android.systemui.statusbar.phone.StatusIconContainer", cl);
        if (iconContainerClass != null) {
            HookBridge.hookAllMethods(iconContainerClass, "onViewAdded", new HookBridge.HookCallback() {
                @Override
                protected void after(HookBridge.HookParam cb) {
                    Object[] args = cb.args;
                    if (args != null && args.length > 0 && args[0] instanceof View) {
                        View child = (View) args[0];
                        if (!isOurCapsuleView(child) && !isExemptArea(child)) {
                            if (isSlotIconClass(child)) {
                                String slot = readStatIconSlot(child);
                                if (isTargetHiddenSlot(slot)) {
                                    killSlotIcon(child, slot);
                                }
                                child.postDelayed(() -> {
                                    try {
                                        String s2 = readStatIconSlot(child);
                                        if (isTargetHiddenSlot(s2) && !isExemptArea(child)) {
                                            killSlotIcon(child, s2);
                                        }
                                    } catch (Throwable ignored) {}
                                }, 600);
                            }
                        }
                        if (isSignalOrWifiView(child)) {
                            child.setVisibility(View.GONE);
                        }
                    }
                }
            });
        }
    }

    private boolean isBatteryRelatedView(View v) {
        if (v == null || isOurCapsuleView(v) || sComposeHostViews.contains(v)) return false;
        if (isExemptArea(v)) return false;
        if ("capsulebar_hidden_battery".equals(v.getTag())) return true;

        String cls = v.getClass().getName().toLowerCase(Locale.US);
        if (cls.contains("battery")) return true;

        int id = v.getId();
        if (id != View.NO_ID && id > 0) {
            try {
                String entry = v.getResources().getResourceEntryName(id).toLowerCase(Locale.US);
                if (entry.contains("battery")) return true;
            } catch (Throwable ignored) {}
        }
        // 锁屏/AOSP16 中 ComposeView 电池（含 KeyguardStatusBarView 内的无 ID ComposeView）
        if (cls.contains("composeview")) {
            if (isInsideKeyguardHeader(v) && sConfig.showOnLockscreen) return true;
        }
        if (cls.contains("composeview") && v.getParent() instanceof View) {
            View p = (View) v.getParent();
            int pid = p.getId();
            if (pid != View.NO_ID && pid > 0) {
                try {
                    String pe = p.getResources().getResourceEntryName(pid).toLowerCase(Locale.US);
                    if (pe.contains("battery")) return true;
                } catch (Throwable ignored) {}
            }
        }
        return false;
    }

    private boolean isSlotIconClass(View v) {
        if (v == null) return false;
        String cn = v.getClass().getName();
        return cn.endsWith("StatIconView")
                || cn.endsWith("StatusBarIconView")
                || cn.contains("StatusBarIconView")
                || cn.endsWith("SingleBindableStatusBarIconView");
    }

    private boolean isNotificationIconView(View v) {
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

    private boolean isTargetHiddenSlot(String slot) {
        if (slot == null) return false;
        // 通知图标的 slot 通常为应用包名或 "包名/id"（如 com.tencent.mobileqq/0x...），绝不拦截
        if (slot.indexOf('.') >= 0 || slot.indexOf('/') >= 0) return false;
        String lower = slot.toLowerCase(Locale.US).trim();
        return lower.equals("wifi")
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

    private boolean isHiddenSlotIcon(View v) {
        if (v == null || isOurCapsuleView(v)) return false;
        if (isExemptArea(v)) return false;
        if (!isSlotIconClass(v)) return false;
        if (isNotificationIconView(v)) return false;
        return isTargetHiddenSlot(readStatIconSlot(v));
    }

    private void killSlotIcon(View child, String slot) {
        child.setVisibility(View.GONE);
        if (child instanceof android.widget.ImageView) {
            try { ((android.widget.ImageView) child).setImageDrawable(null); }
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

    private int resolveDataSlot(View view) {
        try {
            int dataSub = -1;
            try {
                Method m = SubscriptionManager.class.getMethod("getDefaultDataSubscriptionId");
                dataSub = (Integer) m.invoke(null);
            } catch (Throwable ignored) {}
            if (dataSub < 0) return -1;
            SubscriptionManager sm = (SubscriptionManager) view.getContext()
                    .getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE);
            if (sm == null) return -1;
            List<SubscriptionInfo> subs = sm.getActiveSubscriptionInfoList();
            if (subs == null) return -1;
            for (SubscriptionInfo si : subs) {
                if (si.getSubscriptionId() == dataSub) return si.getSimSlotIndex();
            }
        } catch (Throwable ignored) {}
        return -1;
    }

    private String readStatIconSlot(View v) {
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

    private void deferredGoneIfNotExempt(View v, int depth) {
        if (v == null) return;
        if (isOurCapsuleView(v)) return;
        if (isExemptArea(v)) return;
        if (v.getParent() == null && depth == 0) {
            v.postDelayed(() -> deferredGoneIfNotExempt(v, 1), 600);
            return;
        }
        v.setVisibility(View.GONE);
        if (isBatteryRelatedView(v)) {
            if (isInsideQuickStatusBar(v) && sConfig.showOnQsHeader) {
                tryAttachShadeCapsuleNear(v);
            } else if (!isInsideKeyguardHeader(v) && !isInsideQuickStatusBar(v) && !sComposeHomeSlotMounted) {
                tryAttachHomeCapsuleNear(v);
            }
        }
    }

    private void hideNativeBatteryViews(ClassLoader cl) {
        HookBridge.findAndHookMethod(View.class, "setVisibility", new Class<?>[]{int.class}, new HookBridge.HookCallback() {
            @Override
            protected void before(HookBridge.HookParam cb) {
                Object[] args = cb.args;
                if (args == null || args.length == 0 || ((int) args[0]) == View.GONE) return;
                Object obj = cb.thisObject;
                if (isSignalOrWifiView(obj) || (obj instanceof View && isBatteryRelatedView((View) obj))) {
                    cb.setArg(0, View.GONE);
                } else if (obj instanceof View && isHiddenSlotIcon((View) obj)) {
                    cb.setArg(0, View.GONE);
                    if (obj instanceof android.widget.ImageView) {
                        try { ((android.widget.ImageView) obj).setImageDrawable(null); }
                        catch (Throwable ignored) {}
                    }
                }
            }
        });

        String[] batClasses = new String[]{
            "com.android.systemui.battery.BatteryMeterView",
            "com.android.systemui.statusbar.pipeline.battery.ui.view.ModernStatusBarBatteryView",
            "com.oplus.systemui.statusbar.pipeline.battery.ui.view.StatBatteryMeterView",
            "com.oplus.systemui.statusbar.pipeline.battery.ui.view.BaseBatteryMeterView",
            "com.android.systemui.statusbar.views.MiuiBatteryMeterView",
            "com.android.systemui.statusbar.views.MiuiBatteryMeterIconView",
            "com.android.systemui.statusbar.views.MiuiStatusBatteryContainer",
            "com.android.systemui.statusbar.views.MiuiHollowBatteryMeterIconView"
        };
        for (String clsName : batClasses) {
            Class<?> c = HookBridge.findClassIfExists(clsName, cl);
            if (c == null) continue;
            HookBridge.hookAllConstructors(c, new HookBridge.HookCallback() {
                @Override
                protected void after(HookBridge.HookParam cb) {
                    if (cb.thisObject instanceof View) {
                        final View v = (View) cb.thisObject;
                        v.post(() -> deferredGoneIfNotExempt(v, 0));
                    }
                }
            });
        }
    }

    private void hookDarkColorChange(ClassLoader cl) {
        Class<?> darkImpl = HookBridge.findClassIfExists(
                "com.android.systemui.statusbar.phone.DarkIconDispatcherImpl", cl);
        if (darkImpl != null) {
            String[] tintMethodNames = new String[]{
                    "applyIconTint", "applyIconTint$3", "applyDarkIntensity", "setIconsDarkArea"
            };
            for (String m : tintMethodNames) {
                HookBridge.hookAllMethods(darkImpl, m, new HookBridge.HookCallback() {
                    @Override
                    protected void after(HookBridge.HookParam cb) {
                        try {
                            Object tintObj = HookBridge.getObjectField(cb.thisObject, "mIconTint");
                            if (!(tintObj instanceof Integer)) return;
                            int tint = (Integer) tintObj;
                            sLastIconTint = tint;
                            List<CircularStatusView> alive = new ArrayList<>();
                            synchronized (sActiveViews) {
                                sActiveViews.removeIf(r -> r.get() == null);
                                for (WeakReference<CircularStatusView> r : sActiveViews) {
                                    CircularStatusView v = r.get();
                                    if (v != null) alive.add(v);
                                }
                            }
                            for (CircularStatusView v : alive) {
                                Object tag = v.getTag();
                                if (KG_VIEW_TAG.equals(tag) || SHADE_VIEW_TAG.equals(tag)) continue;
                                if (v.tintColor != tint) {
                                    v.tintColor = tint;
                                    v.postInvalidate();
                                }
                            }
                        } catch (Throwable ignored) {}
                    }
                });
            }
        }
    }

    // ==================== 容器挂载（主状态栏 + 锁屏 + 下拉控制栏） ====================

    private void hookStatusBarContainers(ClassLoader cl) {
        // 1. 主状态栏（仅当 Compose 原位电池真正挂载 sComposeHomeSlotMounted=true 时才跳过，确保 EvoX/AOSP 16 正常挂载）
        Class<?> phoneSbClass = HookBridge.findClassIfExists(
                "com.android.systemui.statusbar.phone.PhoneStatusBarView", cl);
        if (phoneSbClass != null) {
            HookBridge.findAndHookMethod(phoneSbClass, "onFinishInflate", new Class<?>[0], new HookBridge.HookCallback() {
                @Override
                protected void after(HookBridge.HookParam cb) {
                    if (cb.thisObject instanceof View) {
                        if (sComposeHomeSlotMounted) return;
                        tryAttachToRoot((View) cb.thisObject, false);
                    }
                }
            });
        }

        Class<?> fragClass = HookBridge.findClassIfExists(
                "com.android.systemui.statusbar.phone.fragment.CollapsedStatusBarFragment", cl);
        if (fragClass != null) {
            HookBridge.findAndHookMethod(fragClass, "onViewCreated", new Class<?>[]{View.class, Bundle.class}, new HookBridge.HookCallback() {
                @Override
                protected void after(HookBridge.HookParam cb) {
                    Object[] args = cb.args;
                    if (args != null && args.length > 0 && args[0] instanceof View) {
                        if (sComposeHomeSlotMounted) return;
                        tryAttachToRoot((View) args[0], false);
                    }
                }
            });
        }

        // 2. 锁屏状态栏（按 showOnLockscreen 开关挂载并彻底隐藏锁屏原生电池/信号/Wi-Fi，兼容 AOSP 16 / EvoX / Pixel 17）
        Class<?> kgSbClass = HookBridge.findClassIfExists(
                "com.android.systemui.statusbar.phone.KeyguardStatusBarView", cl);
        if (kgSbClass != null) {
            boolean declared = false;
            for (Method m : kgSbClass.getDeclaredMethods()) {
                if ("onFinishInflate".equals(m.getName())) { declared = true; break; }
            }
            if (declared) {
                HookBridge.findAndHookMethod(kgSbClass, "onFinishInflate", new Class<?>[0], new HookBridge.HookCallback() {
                    @Override
                    protected void after(HookBridge.HookParam cb) {
                        if (cb.thisObject instanceof View) {
                            final View kgView = (View) cb.thisObject;
                            loadSysuiCacheIfNeeded(kgView.getContext());
                            if (sConfig.showOnLockscreen) {
                                kgView.post(() -> {
                                    hideKeyguardNativeBattery(kgView);
                                    tryAttachToRoot(kgView, false);
                                });
                                kgView.postDelayed(() -> {
                                    if (sConfig.showOnLockscreen) {
                                        hideKeyguardNativeBattery(kgView);
                                        tryAttachToRoot(kgView, false);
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
                    if (cb.thisObject instanceof View && sConfig.showOnLockscreen) {
                        hideKeyguardNativeBattery((View) cb.thisObject);
                    }
                }
            });
        }

        Class<?> kgCtrlClass = HookBridge.findClassIfExists(
                "com.android.systemui.statusbar.phone.KeyguardStatusBarViewController", cl);
        if (kgCtrlClass != null) {
            HookBridge.hookAllMethods(kgCtrlClass, "onViewAttached", new HookBridge.HookCallback() {
                @Override
                protected void after(HookBridge.HookParam cb) {
                    Object mv = HookBridge.getObjectField(cb.thisObject, "mView");
                    if (mv instanceof View) {
                        final View kgView = (View) mv;
                        loadSysuiCacheIfNeeded(kgView.getContext());
                        if (sConfig.showOnLockscreen) {
                            kgView.post(() -> {
                                hideKeyguardNativeBattery(kgView);
                                tryAttachToRoot(kgView, false);
                            });
                            kgView.postDelayed(() -> {
                                if (sConfig.showOnLockscreen) {
                                    hideKeyguardNativeBattery(kgView);
                                    tryAttachToRoot(kgView, false);
                                }
                            }, 350);
                        }
                    }
                }
            });
        }

        // 已移除下拉控制栏覆盖挂点，确保重启 SystemUI 零崩溃

        // 4. MIUI / HyperOS 主状态栏与锁屏容器
        String[] miuiBarClasses = new String[]{
                "com.android.systemui.statusbar.phone.MiuiPhoneStatusBarView"
        };
        for (String clsName : miuiBarClasses) {
            Class<?> c = HookBridge.findClassIfExists(clsName, cl);
            if (c == null) continue;
            for (Method m : c.getDeclaredMethods()) {
                if ("onFinishInflate".equals(m.getName())) {
                    HookBridge.findAndHookMethod(c, "onFinishInflate", new Class<?>[0], new HookBridge.HookCallback() {
                        @Override
                        protected void after(HookBridge.HookParam cb) {
                            if (cb.thisObject instanceof View) {
                                final View v = (View) cb.thisObject;
                                v.post(() -> tryAttachToRoot(v, false));
                            }
                        }
                    });
                    break;
                }
            }
        }

        Class<?> miuiFrag = HookBridge.findClassIfExists(
                "com.android.systemui.statusbar.phone.MiuiCollapsedStatusBarFragment", cl);
        if (miuiFrag != null) {
            HookBridge.findAndHookMethod(miuiFrag, "onViewCreated", new Class<?>[]{View.class, Bundle.class}, new HookBridge.HookCallback() {
                @Override
                protected void after(HookBridge.HookParam cb) {
                    Object[] args = cb.args;
                    if (args != null && args.length > 0 && args[0] instanceof View) {
                        final View v = (View) args[0];
                        v.post(() -> tryAttachToRoot(v, false));
                    }
                }
            });
        }

        Class<?> miuiKg = HookBridge.findClassIfExists(
                "com.android.systemui.statusbar.phone.MiuiKeyguardStatusBarView", cl);
        if (miuiKg != null) {
            for (Method m : miuiKg.getDeclaredMethods()) {
                if ("onFinishInflate".equals(m.getName())) {
                    HookBridge.findAndHookMethod(miuiKg, "onFinishInflate", new Class<?>[0], new HookBridge.HookCallback() {
                        @Override
                        protected void after(HookBridge.HookParam cb) {
                            if (cb.thisObject instanceof View) {
                                final View kgView = (View) cb.thisObject;
                                loadSysuiCacheIfNeeded(kgView.getContext());
                                if (sConfig.showOnLockscreen) {
                                    kgView.post(() -> tryAttachToRoot(kgView, false));
                                }
                            }
                        }
                    });
                    break;
                }
            }
        }


    }

    private void purgeNativeChildrenRecursive(ViewGroup vg) {
        if (vg == null) return;
        for (int i = 0; i < vg.getChildCount(); i++) {
            View child = vg.getChildAt(i);
            if (isOurCapsuleView(child) || sComposeHostViews.contains(child)) continue;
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
                if (lp != null) {
                    lp.width = 0;
                    lp.height = 0;
                    child.setLayoutParams(lp);
                }
            } else if (child instanceof ViewGroup) {
                purgeNativeChildrenRecursive((ViewGroup) child);
            }
        }
    }

    private View findViewByClassName(View root, String className) {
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

    private void attachToComposeRoot(ViewGroup rootVg) {
        try {
            attachToComposeRootInternal(rootVg);
        } catch (Throwable t) {
            HookBridge.log("CapsuleBar attachToComposeRoot safe-catch: " + t);
        }
    }

    private static View findExistingCapsuleView(View root) {
        if (root == null) return null;
        if (isOurCapsuleView(root)) return root;
        if (root instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) root;
            for (int i = 0; i < vg.getChildCount(); i++) {
                View found = findExistingCapsuleView(vg.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    /**
     * 检查视图及其直到 stopAt 的父链路是否均不为 View.GONE。
     * 注意：不能用 != View.VISIBLE，因为 AOSP/EvoX 在 inflate 或锁屏未亮时父视图常处于 INVISIBLE，
     * 而 Pixel 17 废弃旧 system_icons 时专门将其设为 View.GONE。
     */
    private boolean isViewAndAncestorsNotGone(View v, View stopAt) {
        View cur = v;
        while (cur != null) {
            if (cur.getVisibility() == View.GONE) return false;
            if (cur == stopAt) break;
            ViewParent p = cur.getParent();
            cur = (p instanceof View) ? (View) p : null;
        }
        return true;
    }

    private void attachToComposeRootInternal(ViewGroup rootVg) {
        if (rootVg == null) return;
        Context context = rootVg.getContext();
        ensureControlReceiver(context);

        // 若 PhoneStatusBarView 已将主状态栏胶囊挂载在安全水平 LinearLayout（如 system_icons）内，
        // 绝不再于 Compose 根容器叠放 FrameLayout 浮层（防止 EvoX 16 覆盖网速）
        WeakReference<CircularStatusView> pRef = sPrimaryViewRef;
        CircularStatusView livePrimary = (pRef != null) ? pRef.get() : null;
        if (livePrimary != null && livePrimary.getParent() instanceof View
                && isSafeHorizontalLinearLayout((View) livePrimary.getParent())) {
            return;
        }

        // 优先查找未被置为 GONE 的 LinearLayout 容器（system_icons / status_bar_end_side_content），
        // 避免落入 FrameLayout 顶层浮层导致遮挡网速/闹钟图标。
        ViewGroup target = null;
        boolean usedEndSide = false;
        for (String idName : new String[]{"system_icons", "status_bar_end_side_content"}) {
            int resId = context.getResources().getIdentifier(idName, "id", "com.android.systemui");
            if (resId != 0) {
                View cand = rootVg.findViewById(resId);
                if (cand instanceof LinearLayout && isViewAndAncestorsNotGone(cand, rootVg)) {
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

        CircularStatusView circularView = createConfiguredView(context, HOME_VIEW_TAG);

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
        sPrimaryViewRef = new WeakReference<>(circularView);
        HookBridge.log("CapsuleBar COMPOSE-ATTACH target=" + target.getClass().getName()
                + " endSide=" + usedEndSide
                + " w=" + target.getWidth() + " h=" + target.getHeight());

        registerAndBindView(context, circularView);
    }

    private void tryAttachToRoot(View rootView, boolean allowDirectRootFallback) {
        try {
            tryAttachToRootInternal(rootView, allowDirectRootFallback);
        } catch (Throwable t) {
            HookBridge.log("CapsuleBar tryAttachToRoot safe-catch: " + t);
        }
    }

    private void tryAttachToRootInternal(View rootView, boolean allowDirectRootFallback) {
        if (rootView == null) return;
        Context context = rootView.getContext();
        ensureControlReceiver(context);

        if (rootView instanceof ViewGroup) {
            purgeNativeChildrenRecursive((ViewGroup) rootView);
        }

        String[] candidateIds = new String[]{
            "system_icons", "status_bar_end_side_content", "system_icons_container",
            "statusIcons", "batteryRemainingIcon", "status_icon_area", "qs_status_icons"
        };
        String[] iconContainerNames = new String[]{
            "com.android.systemui.statusbar.phone.StatusIconContainer",
            "com.android.systemui.statusbar.views.MiuiStatusIconContainer",
            "com.android.systemui.statusbar.views.MiuiStatusBatteryContainer"
        };
        ViewGroup targetContainer = null;

        // Pass 1: 优先匹配水平 LinearLayout（与 v60 一致，不在 inflate 阶段因临时 GONE 跳过 system_icons，同时排除 StatusIconContainer）
        for (String idName : candidateIds) {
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
            for (String icn : iconContainerNames) {
                View iconContainer = findViewByClassName(rootView, icn);
                if (iconContainer != null && iconContainer.getParent() instanceof View
                        && isSafeHorizontalLinearLayout((View) iconContainer.getParent())) {
                    targetContainer = (ViewGroup) iconContainer.getParent();
                    break;
                }
            }
        }
        // Pass 2: 仅当无可用水平 LinearLayout 时再降级匹配其他 ViewGroup
        if (targetContainer == null) {
            for (String idName : candidateIds) {
                int resId = context.getResources().getIdentifier(idName, "id", "com.android.systemui");
                if (resId != 0) {
                    View found = rootView.findViewById(resId);
                    if (found instanceof ViewGroup) {
                        targetContainer = (ViewGroup) found;
                        break;
                    }
                }
            }
        }
        if (targetContainer == null) {
            for (String icn : iconContainerNames) {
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

        if (targetContainer == null) {
            int[] oosIds = new int[]{2131365212, 2131365222};
            for (int oosId : oosIds) {
                View found = rootView.findViewById(oosId);
                if (found instanceof ViewGroup) {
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
        // 安全铁律：绝不直接向 MotionLayout / ConstraintLayout 插入无约束子 View（防止 OOS16/AOSP 崩溃）
        if (!(targetContainer instanceof LinearLayout) && !(targetContainer instanceof FrameLayout)) {
            View safeChild = findViewByClassName(targetContainer, "com.android.systemui.statusbar.phone.StatusIconContainer");
            if (safeChild instanceof LinearLayout) {
                targetContainer = (ViewGroup) safeChild;
            } else {
                HookBridge.log("CapsuleBar skip non-Linear/Frame container: " + targetContainer.getClass().getName());
                return;
            }
        }

        targetContainer.setClipChildren(false);
        targetContainer.setClipToPadding(false);

        if (!isDirectOverlay) {
            targetContainer.setOnHierarchyChangeListener(new ViewGroup.OnHierarchyChangeListener() {
                @Override
                public void onChildViewAdded(View parent, View child) {
                    if (!isOurCapsuleView(child)) {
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

        String viewTag = isInsideKeyguardHeader(rootView) ? KG_VIEW_TAG
                : (isInsideQuickStatusBar(rootView) ? SHADE_VIEW_TAG : HOME_VIEW_TAG);
        CircularStatusView circularView = createConfiguredView(context, viewTag);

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
            // ConstraintLayout / MotionLayout / RelativeLayout 等容器必须传通用 LayoutParams，
            // 否则传 LinearLayout/FrameLayout.LayoutParams 会触发 ClassCastException 导致 SystemUI 崩溃！
            lp = new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
        }

        // 若主状态栏成功挂载至安全水平 LinearLayout，顺带清理此前残留在 FrameLayout / StatusIconContainer 上的旧主胶囊
        if (HOME_VIEW_TAG.equals(viewTag) && isSafeHorizontalLinearLayout(targetContainer)) {
            WeakReference<CircularStatusView> prevRef = sPrimaryViewRef;
            CircularStatusView prev = (prevRef != null) ? prevRef.get() : null;
            if (prev != null && prev != circularView && prev.getParent() instanceof ViewGroup
                    && !isSafeHorizontalLinearLayout((View) prev.getParent())) {
                try { ((ViewGroup) prev.getParent()).removeView(prev); } catch (Throwable ignored) {}
            }
        }
        targetContainer.addView(circularView, lp);
        if (targetContainer instanceof LinearLayout) {
            circularView.syncOffsetXLayout();
        }
        if (HOME_VIEW_TAG.equals(viewTag)) {
            sPrimaryViewRef = new WeakReference<>(circularView);
        }
        registerAndBindView(context, circularView);
    }

    private static boolean isSafeHorizontalLinearLayout(View v) {
        if (!(v instanceof LinearLayout)) return false;
        LinearLayout ll = (LinearLayout) v;
        if (ll.getOrientation() != LinearLayout.HORIZONTAL) return false;
        String cn = v.getClass().getName();
        return !cn.contains("StatusIconContainer") && !cn.contains("MiuiStatusIconContainer");
    }

    /**
     * 主状态栏原生电池原位挂载：沿原生电池向上查找最近的水平 LinearLayout（排除 StatusIconContainer），
     * 直接插在原生电池相邻位置，确保与网速、勿扰、静音等状态栏图标真实占位排布、绝不重叠。
     */
    private void tryAttachHomeCapsuleNear(View batteryView) {
        if (batteryView == null || sComposeHomeSlotMounted) return;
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

            // 已挂载在同一安全水平 LinearLayout 中则直接返回
            for (int i = 0; i < targetLl.getChildCount(); i++) {
                View c = targetLl.getChildAt(i);
                if (isOurCapsuleView(c)) {
                    if (c instanceof CircularStatusView) {
                        sPrimaryViewRef = new WeakReference<>((CircularStatusView) c);
                    }
                    return;
                }
            }

            // 清理此前可能错挂在 FrameLayout 或 StatusIconContainer 中的主状态栏胶囊
            WeakReference<CircularStatusView> prevRef = sPrimaryViewRef;
            CircularStatusView prev = (prevRef != null) ? prevRef.get() : null;
            if (prev != null && prev.getParent() instanceof ViewGroup) {
                ViewGroup prevParent = (ViewGroup) prev.getParent();
                if (prevParent != targetLl) {
                    try { prevParent.removeView(prev); } catch (Throwable ignored) {}
                }
            }

            Context ctx = targetLl.getContext();
            ensureControlReceiver(ctx);
            targetLl.setClipChildren(false);
            targetLl.setClipToPadding(false);

            CircularStatusView cv = createConfiguredView(ctx, HOME_VIEW_TAG);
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
            sPrimaryViewRef = new WeakReference<>(cv);
            HookBridge.log("CapsuleBar HOME-NEAR-BATTERY target=" + targetLl.getClass().getName()
                    + " idx=" + idx + " children=" + targetLl.getChildCount());
            registerAndBindView(ctx, cv);
        } catch (Throwable t) {
            HookBridge.log("CapsuleBar tryAttachHomeCapsuleNear safe-catch: " + t);
        }
    }

    private void tryAttachShadeCapsuleNear(View batteryView) {
        if (batteryView == null || !sConfig.showOnQsHeader) return;
        try {
            ViewParent vp = batteryView.getParent();
            // 安全铁律：仅向 LinearLayout 挂载下拉顶栏胶囊，绝不向 MotionLayout / ConstraintLayout 直接 addView
            LinearLayout targetLl = null;
            if (vp instanceof LinearLayout) {
                targetLl = (LinearLayout) vp;
            } else if (vp instanceof ViewGroup) {
                ViewGroup pvg = (ViewGroup) vp;
                int siId = batteryView.getContext().getResources().getIdentifier("statusIcons", "id", "com.android.systemui");
                if (siId != 0) {
                    View si = pvg.findViewById(siId);
                    if (si instanceof LinearLayout) targetLl = (LinearLayout) si;
                }
            }
            if (targetLl == null) return;
            if (targetLl.findViewWithTag(SHADE_VIEW_TAG) != null) return;
            for (int i = 0; i < targetLl.getChildCount(); i++) {
                if (isOurCapsuleView(targetLl.getChildAt(i))) return;
            }
            Context ctx = targetLl.getContext();
            ensureControlReceiver(ctx);
            targetLl.setClipChildren(false);
            targetLl.setClipToPadding(false);

            CircularStatusView cv = createConfiguredView(ctx, SHADE_VIEW_TAG);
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
            registerAndBindView(ctx, cv);
        } catch (Throwable t) {
            HookBridge.log("CapsuleBar tryAttachShadeCapsuleNear safe-catch: " + t);
        }
    }

    private CircularStatusView createConfiguredView(Context context) {
        return createConfiguredView(context, HOME_VIEW_TAG);
    }

    private CircularStatusView createConfiguredView(Context context, String tag) {
        CircularStatusView circularView = new CircularStatusView(context);
        circularView.setTag(tag != null ? tag : HOME_VIEW_TAG);
        circularView.tintColor = resolveTintForTag(tag);
        circularView.applyVisualConfig(sConfig);
        applySnapshotToView(circularView);

        circularView.setOnClickListener(v -> GestureExecutor.execute(
                context, sConfig.tapAction, sConfig.tapTileSpec,
                sConfig.toastEnabled, this::toggleQsTile));

        circularView.setOnLongClickListener(v -> {
            if (GestureConfig.ACTION_NONE.equals(sConfig.longAction)) return false;
            GestureExecutor.execute(
                    context, sConfig.longAction, sConfig.longTileSpec,
                    sConfig.toastEnabled, this::toggleQsTile);
            return true;
        });
        return circularView;
    }

    private void registerAndBindView(Context context, CircularStatusView circularView) {
        synchronized (sActiveViews) {
            sActiveViews.removeIf(r -> r.get() == null);
            boolean exists = false;
            for (WeakReference<CircularStatusView> r : sActiveViews) {
                if (r.get() == circularView) { exists = true; break; }
            }
            if (!exists) {
                sActiveViews.add(new WeakReference<>(circularView));
            }
        }
        applySnapshotToView(circularView);
        ensureSystemDataBound(context);
    }

    private static void applySnapshotToView(CircularStatusView v) {
        if (v == null) return;
        boolean changed = false;
        if (v.batteryLevel != sSnapBattery) { v.batteryLevel = sSnapBattery; changed = true; }
        if (v.isCharging != sSnapCharging) { v.setChargingState(sSnapCharging); changed = true; }
        if (v.isPowerSaveMode != sSnapPowerSave) { v.isPowerSaveMode = sSnapPowerSave; changed = true; }
        if (v.wifiConnected != sSnapWifiConn) { v.wifiConnected = sSnapWifiConn; changed = true; }
        if (v.wifiLevel != sSnapWifiLevel) { v.wifiLevel = sSnapWifiLevel; changed = true; }
        if (v.cellularDataActive != sSnapCellActive) { v.cellularDataActive = sSnapCellActive; changed = true; }
        if (v.vpnOnWifi != sSnapVpnWifi) { v.vpnOnWifi = sSnapVpnWifi; changed = true; }
        if (v.vpnCellularSlot != sSnapVpnCellSlot) { v.vpnCellularSlot = sSnapVpnCellSlot; changed = true; }
        if (v.sim1Level != sSnapSim1Level) { v.sim1Level = sSnapSim1Level; changed = true; }
        if (v.sim1Is5G != sSnapSim1Is5G) { v.sim1Is5G = sSnapSim1Is5G; changed = true; }
        if (v.sim1Roam != sSnapSim1Roam) { v.sim1Roam = sSnapSim1Roam; changed = true; }
        if (v.sim2Level != sSnapSim2Level) { v.sim2Level = sSnapSim2Level; changed = true; }
        if (v.sim2Is5G != sSnapSim2Is5G) { v.sim2Is5G = sSnapSim2Is5G; changed = true; }
        if (v.sim2Roam != sSnapSim2Roam) { v.sim2Roam = sSnapSim2Roam; changed = true; }
        if (!sSnapSim1NetGen.equals(v.sim1NetGen)) { v.sim1NetGen = sSnapSim1NetGen; changed = true; }
        if (!sSnapSim2NetGen.equals(v.sim2NetGen)) { v.sim2NetGen = sSnapSim2NetGen; changed = true; }
        if (v.dataSlot != sSnapDataSlot) { v.dataSlot = sSnapDataSlot; changed = true; }
        if (changed) {
            v.postInvalidate();
        }
    }

    private static void syncSnapshotToAllActiveViews() {
        sMainHandler.post(() -> {
            List<CircularStatusView> alive = new ArrayList<>();
            synchronized (sActiveViews) {
                sActiveViews.removeIf(r -> r.get() == null);
                for (WeakReference<CircularStatusView> r : sActiveViews) {
                    CircularStatusView v = r.get();
                    if (v != null) alive.add(v);
                }
            }
            for (CircularStatusView v : alive) {
                applySnapshotToView(v);
            }
        });
    }

    private void ensureSystemDataBound(Context context) {
        if (sSystemDataBound || context == null) return;
        synchronized (MainHook.class) {
            if (sSystemDataBound) return;
            sSystemDataBound = true;
        }
        Context appCtx = context.getApplicationContext() != null ? context.getApplicationContext() : context;
        bindSystemDataOnce(appCtx);
    }

    private static int resolveGlobalDataSlot() {
        try {
            int defSub = SubscriptionManager.getDefaultDataSubscriptionId();
            if (defSub != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
                int slot = SubscriptionManager.getSlotIndex(defSub);
                if (slot == 0 || slot == 1) return slot;
            }
        } catch (Throwable ignored) {}
        if (sSnapSim1Level >= 0 && sSnapSim2Level < 0) return 0;
        if (sSnapSim2Level >= 0 && sSnapSim1Level < 0) return 1;
        return 0;
    }

    @SuppressLint("MissingPermission")
    private void bindSystemDataOnce(Context context) {
        try {
            // 1. 电池电量与充电状态监听（全局单实例）
            Intent stickyBat = context.registerReceiver(new BroadcastReceiver() {
                @Override
                public void onReceive(Context ctx, Intent intent) {
                    int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                    int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
                    int status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
                    if (level >= 0 && scale > 0) {
                        sSnapBattery = (level * 100) / scale;
                    }
                    sSnapCharging = (status == BatteryManager.BATTERY_STATUS_CHARGING ||
                                     status == BatteryManager.BATTERY_STATUS_FULL);
                    syncSnapshotToAllActiveViews();
                }
            }, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (stickyBat != null) {
                int level = stickyBat.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int scale = stickyBat.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
                int status = stickyBat.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
                if (level >= 0 && scale > 0) sSnapBattery = (level * 100) / scale;
                sSnapCharging = (status == BatteryManager.BATTERY_STATUS_CHARGING ||
                                 status == BatteryManager.BATTERY_STATUS_FULL);
                syncSnapshotToAllActiveViews();
            }

            // 1.5 省电模式监听
            final PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
            if (pm != null) {
                sSnapPowerSave = pm.isPowerSaveMode();
                syncSnapshotToAllActiveViews();
                context.registerReceiver(new BroadcastReceiver() {
                    @Override
                    public void onReceive(Context ctx, Intent intent) {
                        sSnapPowerSave = pm.isPowerSaveMode();
                        syncSnapshotToAllActiveViews();
                    }
                }, new IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED));
            }

            // 2. 独立监听 Wi-Fi 与移动数据
            ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            WifiManager wm = (WifiManager) context.getSystemService(Context.WIFI_SERVICE);
            final boolean[] wifiUp = {false};
            final int[] wifiLvl = {4};
            final boolean[] cellUp = {false};

            final Runnable applyNetIcon = () -> {
                boolean onWifi = wifiUp[0];
                boolean onCell = !onWifi && cellUp[0];
                int lvl = onWifi ? Math.max(1, wifiLvl[0]) : 0;
                sSnapWifiConn = onWifi;
                sSnapCellActive = onCell;
                sSnapWifiLevel = lvl;
                syncSnapshotToAllActiveViews();
            };

            NetworkRequest wifiReq = new NetworkRequest.Builder()
                    .addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build();
            cm.registerNetworkCallback(wifiReq, new ConnectivityManager.NetworkCallback() {
                @Override
                public void onAvailable(Network network) {
                    wifiUp[0] = true;
                    applyNetIcon.run();
                }
                @Override
                public void onCapabilitiesChanged(Network network, NetworkCapabilities caps) {
                    wifiUp[0] = true;
                    int rssi = caps.getSignalStrength();
                    wifiLvl[0] = (rssi != SignalStrength.INVALID && wm != null) ? wm.calculateSignalLevel(rssi) : 4;
                    applyNetIcon.run();
                }
                @Override
                public void onLost(Network network) {
                    wifiUp[0] = false;
                    wifiLvl[0] = 0;
                    applyNetIcon.run();
                }
            });

            NetworkRequest cellReq = new NetworkRequest.Builder()
                    .addTransportType(NetworkCapabilities.TRANSPORT_CELLULAR)
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build();
            cm.registerNetworkCallback(cellReq, new ConnectivityManager.NetworkCallback() {
                @Override
                public void onAvailable(Network network) {
                    cellUp[0] = true;
                    sSnapDataSlot = resolveGlobalDataSlot();
                    applyNetIcon.run();
                }
                @Override
                public void onLost(Network network) {
                    cellUp[0] = false;
                    applyNetIcon.run();
                }
            });

            // 3. 隧道网络状态探测
            final boolean[] mUp = {false}, mWifi = {false}, mCell = {false};
            final int[] mSlot = {-1};
            final boolean[] legacyUp = {false};
            final boolean[] tunUp = {false};
            final String[] vpnNetStr = {null};
            final Runnable applyVpnVisual = () -> {
                boolean vpnOnWifi;
                int vpnSlot;
                if (mUp[0]) {
                    vpnOnWifi = mWifi[0] && !mCell[0];
                    vpnSlot = mCell[0] ? mSlot[0] : -1;
                } else if (legacyUp[0] || tunUp[0]) {
                    vpnOnWifi = sSnapWifiConn;
                    vpnSlot = sSnapWifiConn ? -1 : resolveGlobalDataSlot();
                } else {
                    vpnOnWifi = false;
                    vpnSlot = -1;
                }
                sSnapVpnWifi = vpnOnWifi;
                sSnapVpnCellSlot = vpnSlot;
                syncSnapshotToAllActiveViews();
            };

            try {
                NetworkRequest allReq = new NetworkRequest.Builder().clearCapabilities().build();
                cm.registerNetworkCallback(allReq, new ConnectivityManager.NetworkCallback() {
                    @Override
                    public void onCapabilitiesChanged(Network network, NetworkCapabilities caps) {
                        if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return;
                        vpnNetStr[0] = String.valueOf(network);
                        final boolean w = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
                        final boolean c = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR);
                        final int s = c ? resolveGlobalDataSlot() : -1;
                        sMainHandler.post(() -> {
                            mUp[0] = true; mWifi[0] = w; mCell[0] = c; mSlot[0] = s;
                            applyVpnVisual.run();
                        });
                    }
                    @Override
                    public void onLost(Network network) {
                        if (vpnNetStr[0] == null || !vpnNetStr[0].equals(String.valueOf(network))) return;
                        sMainHandler.post(() -> {
                            mUp[0] = false; mWifi[0] = false; mCell[0] = false; mSlot[0] = -1;
                            vpnNetStr[0] = null;
                            applyVpnVisual.run();
                        });
                    }
                });
            } catch (Throwable t) {
                HookBridge.log("CapsuleBar VPN-listener FAIL: " + t);
            }

            final Runnable pollLegacy = new Runnable() {
                @Override
                public void run() {
                    boolean up = false, tun = false;
                    try {
                        Method m = ConnectivityManager.class.getMethod("getNetworkInfo", int.class);
                        Object ni = m.invoke(cm, 17);
                        if (ni != null) {
                            Method isc = ni.getClass().getMethod("isConnected");
                            up = (Boolean) isc.invoke(ni);
                        }
                    } catch (Throwable ignored) {}
                    try {
                        Enumeration<java.net.NetworkInterface> ens =
                                java.net.NetworkInterface.getNetworkInterfaces();
                        while (ens != null && ens.hasMoreElements()) {
                            java.net.NetworkInterface nif = ens.nextElement();
                            String n = nif.getName();
                            if (n == null || !(n.startsWith("tun") || n.startsWith("tap"))) continue;
                            try {
                                if (nif.isUp()) { tun = true; break; }
                            } catch (Throwable ignored) {}
                        }
                    } catch (Throwable ignored) {}
                    legacyUp[0] = up;
                    tunUp[0] = tun;
                    applyVpnVisual.run();
                    sMainHandler.postDelayed(this, 2000);
                }
            };
            sMainHandler.postDelayed(pollLegacy, 1500);

            // 4. 动态 SIM 卡与实时信号/制式追踪（全局单实例）
            SubscriptionManager sm = (SubscriptionManager) context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE);
            TelephonyManager tm = (TelephonyManager) context.getSystemService(Context.TELEPHONY_SERVICE);
            SignalTracker tracker = new SignalTracker(context, sm, tm);
            tracker.register();
        } catch (Throwable t) {
            HookBridge.log("CapsuleBar 数据绑定异常: " + t.getMessage());
        }
    }

    /**
     * 修复部分机型满信号却只显示 1 格的问题：
     * 综合 SignalStrength.getLevel()、所有子制式 CellSignalStrength.getLevel() 的最大值，
     * 并在部分 OEM 对 5G/LTE 上报 level=1 但 dBm 明显很强时通过 dBm 兜底校正。
     */
    private static int extractSignalLevel(SignalStrength sig) {
        if (sig == null) return 0;
        int best = sig.getLevel();
        try {
            List<CellSignalStrength> list = sig.getCellSignalStrengths();
            if (list != null) {
                for (CellSignalStrength cs : list) {
                    if (cs == null) continue;
                    int lvl = cs.getLevel();
                    if (lvl > best) best = lvl;
                    int dbm = cs.getDbm();
                    if (dbm < 0 && dbm > -140 && best <= 1) {
                        if (dbm >= -95) best = Math.max(best, 4);
                        else if (dbm >= -105) best = Math.max(best, 3);
                        else if (dbm >= -115) best = Math.max(best, 2);
                    }
                }
            }
        } catch (Throwable ignored) {}
        return Math.max(0, Math.min(4, best));
    }

    /**
     * 兼容纯数据卡 / 5G SA / VoLTE-only 卡：语音域为 OUT_OF_SERVICE 但数据域 IN_SERVICE 时仍判为在服务区。
     */
    private static boolean isServiceAvailable(ServiceState ss) {
        if (ss == null) return false;
        if (ss.getState() == ServiceState.STATE_IN_SERVICE) return true;
        try {
            Method m = ServiceState.class.getMethod("getDataRegState");
            Object r = m.invoke(ss);
            if (r instanceof Integer && ((Integer) r) == ServiceState.STATE_IN_SERVICE) {
                return true;
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private static class SignalTracker {
        private final Context context;
        private final SubscriptionManager sm;
        private final TelephonyManager tm;
        private final List<ActiveSubBinding> activeBindings = new ArrayList<>();

        private static class ActiveSubBinding {
            final TelephonyManager subTm;
            final MySignalCallback callback;
            ActiveSubBinding(TelephonyManager subTm, MySignalCallback callback) {
                this.subTm = subTm;
                this.callback = callback;
            }
        }

        SignalTracker(Context context, SubscriptionManager sm, TelephonyManager tm) {
            this.context = context;
            this.sm = sm;
            this.tm = tm;
        }

        @SuppressLint("MissingPermission")
        void register() {
            refreshSubscriptions();

            sm.addOnSubscriptionsChangedListener(context.getMainExecutor(), new SubscriptionManager.OnSubscriptionsChangedListener() {
                @Override
                public void onSubscriptionsChanged() {
                    refreshSubscriptions();
                }
            });

            IntentFilter filter = new IntentFilter();
            filter.addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED);
            filter.addAction("android.intent.action.SIM_STATE_CHANGED");
            context.registerReceiver(new BroadcastReceiver() {
                @Override
                public void onReceive(Context ctx, Intent intent) {
                    sMainHandler.postDelayed(() -> refreshSubscriptions(), 300);
                }
            }, filter);
        }

        @SuppressLint("MissingPermission")
        synchronized void refreshSubscriptions() {
            for (ActiveSubBinding b : activeBindings) {
                try {
                    b.subTm.unregisterTelephonyCallback(b.callback);
                } catch (Throwable ignored) {}
            }
            activeBindings.clear();

            boolean airplaneOn = Settings.Global.getInt(
                    context.getContentResolver(), Settings.Global.AIRPLANE_MODE_ON, 0) != 0;

            List<SubscriptionInfo> subs = null;
            try {
                subs = sm.getActiveSubscriptionInfoList();
            } catch (Throwable t) {
                HookBridge.log("CapsuleBar 获取 SIM 列表异常: " + t.getMessage());
            }

            if (subs == null || subs.isEmpty()) {
                sSnapSim1Level = -1;
                sSnapSim2Level = -1;
                sSnapSim1Is5G = false;
                sSnapSim2Is5G = false;
                sSnapSim1Roam = false;
                sSnapSim2Roam = false;
                syncSnapshotToAllActiveViews();
                return;
            }

            boolean hasSlot0 = false, hasSlot1 = false;
            for (SubscriptionInfo si : subs) {
                int slot = si.getSimSlotIndex();
                if (slot == 0) hasSlot0 = true;
                else if (slot == 1) hasSlot1 = true;
            }
            sSnapSim1Level = hasSlot0 ? 0 : -1;
            sSnapSim2Level = hasSlot1 ? 0 : -1;
            if (!hasSlot0) { sSnapSim1Is5G = false; sSnapSim1Roam = false; }
            if (!hasSlot1) { sSnapSim2Is5G = false; sSnapSim2Roam = false; }
            syncSnapshotToAllActiveViews();

            for (int i = 0; i < subs.size(); i++) {
                int realSlot = subs.get(i).getSimSlotIndex();
                if (realSlot < 0 || realSlot > 1) continue;
                int subId = subs.get(i).getSubscriptionId();
                TelephonyManager subTm = tm.createForSubscriptionId(subId);
                MySignalCallback cb = new MySignalCallback(realSlot, airplaneOn);

                try {
                    ServiceState ss = subTm.getServiceState();
                    SignalStrength sig = subTm.getSignalStrength();
                    cb.updateImmediate(ss, sig);
                } catch (Throwable ignored) {}

                try {
                    subTm.registerTelephonyCallback(context.getMainExecutor(), cb);
                    activeBindings.add(new ActiveSubBinding(subTm, cb));
                } catch (Throwable ignored) {}
            }
        }
    }

    private static class MySignalCallback extends TelephonyCallback
            implements TelephonyCallback.SignalStrengthsListener, TelephonyCallback.ServiceStateListener,
            TelephonyCallback.DisplayInfoListener {
        private final int slotIdx;
        private boolean inService;
        private int lastLevel = 0;
        private boolean is5G = false;
        private boolean roaming = false;
        private String netGen = "4G";

        MySignalCallback(int slotIdx, boolean airplaneOn) {
            this.slotIdx = slotIdx;
            this.inService = !airplaneOn;
        }

        void updateImmediate(ServiceState ss, SignalStrength sig) {
            if (ss != null) {
                inService = isServiceAvailable(ss);
                try { roaming = ss.getRoaming(); } catch (Throwable ignored) {}
            }
            if (sig != null) {
                lastLevel = extractSignalLevel(sig);
            }
            dispatchLevel();
            dispatchMeta();
        }

        @Override
        public void onServiceStateChanged(ServiceState serviceState) {
            inService = isServiceAvailable(serviceState);
            if (serviceState != null) {
                try { roaming = serviceState.getRoaming(); } catch (Throwable ignored) {}
            }
            dispatchLevel();
            dispatchMeta();
        }

        @Override
        public void onSignalStrengthsChanged(SignalStrength signalStrength) {
            if (signalStrength != null) {
                lastLevel = extractSignalLevel(signalStrength);
            }
            dispatchLevel();
        }

        @Override
        public void onDisplayInfoChanged(TelephonyDisplayInfo info) {
            try {
                int nt = info.getNetworkType();
                int ov = info.getOverrideNetworkType();
                boolean nr = (nt == TelephonyManager.NETWORK_TYPE_NR)
                        || (ov == TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_NSA)
                        || (ov == TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_ADVANCED);
                String gen = resolveNetGen(nt, ov, nr);
                boolean r = info.isRoaming();
                if (nr != is5G || r != roaming || !gen.equals(netGen)) {
                    is5G = nr;
                    roaming = r;
                    netGen = gen;
                    dispatchMeta();
                }
            } catch (Throwable t) {
                HookBridge.log("CapsuleBar onDisplayInfoChanged 异常: " + t);
            }
        }

        private static String resolveNetGen(int nt, int ov, boolean nr) {
            if (nr) return "5G";
            if (nt == TelephonyManager.NETWORK_TYPE_LTE
                    || nt == TelephonyManager.NETWORK_TYPE_IWLAN
                    || ov == TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_LTE_CA
                    || ov == TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_LTE_ADVANCED_PRO) {
                return "4G";
            }
            switch (nt) {
                case TelephonyManager.NETWORK_TYPE_UMTS:
                case TelephonyManager.NETWORK_TYPE_EVDO_0:
                case TelephonyManager.NETWORK_TYPE_EVDO_A:
                case TelephonyManager.NETWORK_TYPE_HSDPA:
                case TelephonyManager.NETWORK_TYPE_HSUPA:
                case TelephonyManager.NETWORK_TYPE_HSPA:
                case TelephonyManager.NETWORK_TYPE_EVDO_B:
                case TelephonyManager.NETWORK_TYPE_EHRPD:
                case TelephonyManager.NETWORK_TYPE_HSPAP:
                case TelephonyManager.NETWORK_TYPE_TD_SCDMA:
                    return "3G";
                case TelephonyManager.NETWORK_TYPE_GPRS:
                case TelephonyManager.NETWORK_TYPE_EDGE:
                case TelephonyManager.NETWORK_TYPE_CDMA:
                case TelephonyManager.NETWORK_TYPE_1xRTT:
                case TelephonyManager.NETWORK_TYPE_IDEN:
                case TelephonyManager.NETWORK_TYPE_GSM:
                    return "2G";
                default:
                    return "4G";
            }
        }

        private void dispatchMeta() {
            if (slotIdx == 0) {
                sSnapSim1Is5G = is5G;
                sSnapSim1Roam = roaming;
                sSnapSim1NetGen = netGen;
            } else {
                sSnapSim2Is5G = is5G;
                sSnapSim2Roam = roaming;
                sSnapSim2NetGen = netGen;
            }
            sSnapDataSlot = resolveGlobalDataSlot();
            syncSnapshotToAllActiveViews();
        }

        private void dispatchLevel() {
            int effectiveLevel = inService ? lastLevel : 0;
            if (slotIdx == 0) {
                sSnapSim1Level = effectiveLevel;
            } else if (sSnapSim2Level >= 0) {
                sSnapSim2Level = effectiveLevel;
            }
            syncSnapshotToAllActiveViews();
        }
    }
}
