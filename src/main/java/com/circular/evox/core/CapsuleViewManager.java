package com.circular.evox.core;

import android.annotation.SuppressLint;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import com.circular.evox.CircularStatusView;
import com.circular.evox.GestureConfig;
import com.circular.evox.GestureExecutor;
import com.circular.evox.HookBridge;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * 跨厂商公共层：管理活跃胶囊视图、配置读写与热更新广播、反色同步及锁屏显隐状态。
 */
public final class CapsuleViewManager {

    public static final String SYSUI_CACHE_PREFS = "capsulebar_sysui_cache";
    public static final String HOME_VIEW_TAG = "circular_status_view_home";
    public static final String KG_VIEW_TAG = "circular_status_view_kg";
    public static final String SHADE_VIEW_TAG = "circular_status_view_shade";
    public static final String COMPOSE_WRAPPER_TAG = "capsulebar_compose_wrapper";
    public static final String HIDDEN_BATTERY_TAG = "capsulebar_hidden_battery";

    private final CapsuleState state;
    private final QsTileBridge tileBridge;
    private volatile ViewMountHelper mountHelper;

    private final GestureConfig config = new GestureConfig();
    private final List<WeakReference<CircularStatusView>> activeViews = new ArrayList<>();
    private final Set<View> boundBatteryViews = Collections.synchronizedSet(
            Collections.newSetFromMap(new WeakHashMap<>()));
    private final Set<View> composeHostViews = Collections.synchronizedSet(
            Collections.newSetFromMap(new WeakHashMap<>()));

    private volatile boolean controlReceiverRegistered = false;
    private volatile boolean sysuiCacheLoaded = false;
    private volatile boolean keyguardShowing = false;
    private volatile float shadeExpansion = 0f;
    private final Map<String, Float> panelExpansions = new HashMap<>();
    private volatile boolean shadeTransitionMutexEnabled = false;
    private volatile boolean composeHomeSlotMounted = false;
    private volatile WeakReference<CircularStatusView> primaryViewRef = null;

    private volatile int lastIconTint = Color.WHITE;
    private volatile int lastKeyguardTint = Color.WHITE;
    private volatile int lastShadeTint = Color.WHITE;

    public CapsuleViewManager(CapsuleState state, QsTileBridge tileBridge) {
        this.state = state;
        this.tileBridge = tileBridge;
    }

    public void attachMountHelper(ViewMountHelper helper) {
        this.mountHelper = helper;
    }

    public GestureConfig getConfig() {
        return config;
    }

    public boolean isSysuiCacheLoaded() {
        return sysuiCacheLoaded;
    }

    public boolean isKeyguardShowing() {
        return keyguardShowing;
    }

    public void setKeyguardShowing(boolean showing) {
        this.keyguardShowing = showing;
        syncLockscreenVisibility();
    }

    public boolean isComposeHomeSlotMounted() {
        return composeHomeSlotMounted;
    }

    public void setComposeHomeSlotMounted(boolean mounted) {
        this.composeHomeSlotMounted = mounted;
    }

    public CircularStatusView getPrimaryView() {
        WeakReference<CircularStatusView> ref = primaryViewRef;
        return ref != null ? ref.get() : null;
    }

    public void setPrimaryView(CircularStatusView view) {
        this.primaryViewRef = view != null ? new WeakReference<>(view) : null;
    }

    public void trackBoundBatteryView(View bv) {
        if (bv != null) boundBatteryViews.add(bv);
    }

    public void markComposeHostView(View pv) {
        if (pv != null) composeHostViews.add(pv);
    }

    public boolean isComposeHostView(View v) {
        return v != null && composeHostViews.contains(v);
    }


    public int resolveTintForTag(String tag) {
        if (SHADE_VIEW_TAG.equals(tag)) return lastShadeTint;
        if (KG_VIEW_TAG.equals(tag)) return lastKeyguardTint;
        return lastIconTint;
    }

    public void setLastKeyguardTint(int tint) {
        this.lastKeyguardTint = tint;
    }

    public void setLastShadeTint(int tint) {
        this.lastShadeTint = tint;
    }

    public void updateHomeTint(int tint) {
        this.lastIconTint = tint;
        for (CircularStatusView v : getActiveViewsSnapshot()) {
            Object tag = v.getTag();
            if (KG_VIEW_TAG.equals(tag) || SHADE_VIEW_TAG.equals(tag)) continue;
            if (v.tintColor != tint) {
                v.tintColor = tint;
                v.postInvalidate();
            }
        }
    }

    public void updateShadeTint(int tint) {
        this.lastShadeTint = tint;
        for (CircularStatusView v : getActiveViewsSnapshot()) {
            if (!SHADE_VIEW_TAG.equals(v.getTag())) continue;
            if (v.tintColor != tint) {
                v.tintColor = tint;
                v.postInvalidate();
            }
        }
    }

    public List<CircularStatusView> getActiveViewsSnapshot() {
        List<CircularStatusView> alive = new ArrayList<>();
        synchronized (activeViews) {
            activeViews.removeIf(r -> r.get() == null);
            for (WeakReference<CircularStatusView> r : activeViews) {
                CircularStatusView v = r.get();
                if (v != null) alive.add(v);
            }
        }
        return alive;
    }

    public void loadRemoteConfig() {
        try {
            SharedPreferences sp = HookBridge.getRemotePreferences(GestureConfig.PREFS_NAME);
            if (sp != null) {
                readConfigFromPrefs(sp);
            }
        } catch (Throwable ignored) {}
    }

    private static SharedPreferences getCachePrefs(Context context, boolean deviceProtected) {
        if (context == null) return null;
        try {
            Context appCtx = context.getApplicationContext() != null ? context.getApplicationContext() : context;
            Context targetCtx = (deviceProtected && Build.VERSION.SDK_INT >= 24)
                    ? appCtx.createDeviceProtectedStorageContext() : appCtx;
            return targetCtx.getSharedPreferences(SYSUI_CACHE_PREFS, Context.MODE_PRIVATE);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private void writeConfigToPrefs(SharedPreferences sp) {
        if (sp == null) return;
        sp.edit()
                .putString(GestureConfig.KEY_TAP_ACTION, config.tapAction)
                .putString(GestureConfig.KEY_TAP_TILE_SPEC, config.tapTileSpec)
                .putString(GestureConfig.KEY_TAP_TILE_LABEL, config.tapTileLabel)
                .putString(GestureConfig.KEY_LONG_ACTION, config.longAction)
                .putString(GestureConfig.KEY_LONG_TILE_SPEC, config.longTileSpec)
                .putString(GestureConfig.KEY_LONG_TILE_LABEL, config.longTileLabel)
                .putBoolean(GestureConfig.KEY_HAPTIC_ENABLED, config.hapticEnabled)
                .putBoolean(GestureConfig.KEY_TOAST_ENABLED, config.toastEnabled)
                .putInt(GestureConfig.KEY_LOW_BATT_THRESHOLD, config.lowBattThreshold)
                .putString(GestureConfig.KEY_STYLE, config.style)
                .putInt(GestureConfig.KEY_OFFSET_X, config.offsetXdp)
                .putInt(GestureConfig.KEY_OFFSET_Y, config.offsetYdp)
                .putInt(GestureConfig.KEY_SCALE_PCT, config.scalePercent)
                .putBoolean(GestureConfig.KEY_SHOW_LOCKSCREEN, config.showOnLockscreen)
                .putBoolean(GestureConfig.KEY_SHOW_QS_HEADER, config.showOnQsHeader)
                .putString(GestureConfig.KEY_COLOR_MODE, config.colorMode)
                .putBoolean(GestureConfig.KEY_CHARGE_COLOR_ENABLED, config.chargeColorEnabled)
                .putBoolean(GestureConfig.KEY_POWER_SAVE_COLOR_ENABLED, config.powerSaveColorEnabled)
                .putInt(GestureConfig.KEY_CUSTOM_CHARGE_COLOR, config.customChargeColor)
                .putInt(GestureConfig.KEY_CUSTOM_LOW_BATT_COLOR, config.customLowBattColor)
                .putInt(GestureConfig.KEY_CUSTOM_POWER_SAVE_COLOR, config.customPowerSaveColor)
                .putInt(GestureConfig.KEY_CUSTOM_VPN_COLOR, config.customVpnColor)
                .putInt(GestureConfig.KEY_INNER_GAP_DP, config.innerGapDp)
                .putString(GestureConfig.KEY_CELL_DISPLAY_MODE, config.cellDisplayMode)
                .putBoolean(GestureConfig.KEY_SINGLE_DATA_SIM, config.singleDataSim)
                .putBoolean(GestureConfig.KEY_CAPSULE_FILL_ENABLED, config.capsuleFillEnabled)
                .putInt(GestureConfig.KEY_CAPSULE_FILL_COLOR, config.capsuleFillColor)
                .putInt(GestureConfig.KEY_CAPSULE_FILL_ALPHA, config.capsuleFillAlpha)
                .apply();
    }

    public void loadSysuiCacheIfNeeded(Context context) {
        if (sysuiCacheLoaded || context == null) return;
        // 优先从 Device-Protected Storage 读取（Direct Boot 锁屏未解锁时即可正常读取，避免重启后手势回退默认）
        SharedPreferences deSp = getCachePrefs(context, true);
        if (deSp != null && (deSp.contains(GestureConfig.KEY_TAP_ACTION) || deSp.contains(GestureConfig.KEY_STYLE))) {
            readConfigFromPrefs(deSp);
            sysuiCacheLoaded = true;
            return;
        }
        // 兼容旧版本写在 CE 存储的配置：若已解锁则读出并自动迁移到 DE 存储；若尚未解锁（抛异常）则不置 true，等解锁后再读
        SharedPreferences ceSp = getCachePrefs(context, false);
        if (ceSp != null) {
            if (ceSp.contains(GestureConfig.KEY_TAP_ACTION) || ceSp.contains(GestureConfig.KEY_STYLE)) {
                readConfigFromPrefs(ceSp);
                writeConfigToPrefs(deSp);
            }
            sysuiCacheLoaded = true;
        }
    }

    public void saveSysuiCache(Context context) {
        if (context == null) return;
        writeConfigToPrefs(getCachePrefs(context, true));
        writeConfigToPrefs(getCachePrefs(context, false));
        sysuiCacheLoaded = true;
    }

    private void readConfigFromPrefs(SharedPreferences sp) {
        config.tapAction = sp.getString(GestureConfig.KEY_TAP_ACTION, GestureConfig.DEFAULT_TAP_ACTION);
        config.tapTileSpec = sp.getString(GestureConfig.KEY_TAP_TILE_SPEC, "");
        config.tapTileLabel = sp.getString(GestureConfig.KEY_TAP_TILE_LABEL, "");
        config.longAction = sp.getString(GestureConfig.KEY_LONG_ACTION, GestureConfig.DEFAULT_LONG_ACTION);
        config.longTileSpec = sp.getString(GestureConfig.KEY_LONG_TILE_SPEC, "");
        config.longTileLabel = sp.getString(GestureConfig.KEY_LONG_TILE_LABEL, "");
        config.hapticEnabled = sp.getBoolean(GestureConfig.KEY_HAPTIC_ENABLED, true);
        config.toastEnabled = sp.getBoolean(GestureConfig.KEY_TOAST_ENABLED, true);
        config.lowBattThreshold = GestureConfig.clampThreshold(
                sp.getInt(GestureConfig.KEY_LOW_BATT_THRESHOLD, GestureConfig.DEFAULT_LOW_BATT_THRESHOLD));

        config.style = sp.getString(GestureConfig.KEY_STYLE, GestureConfig.STYLE_CAPSULE);
        config.offsetXdp = GestureConfig.clampOffsetX(sp.getInt(GestureConfig.KEY_OFFSET_X, 0));
        config.offsetYdp = GestureConfig.clampOffsetY(sp.getInt(GestureConfig.KEY_OFFSET_Y, 0));
        config.scalePercent = GestureConfig.clampScale(sp.getInt(GestureConfig.KEY_SCALE_PCT, 100));
        config.showOnLockscreen = sp.getBoolean(GestureConfig.KEY_SHOW_LOCKSCREEN, false);
        config.showOnQsHeader = sp.getBoolean(GestureConfig.KEY_SHOW_QS_HEADER, false);
        config.colorMode = sp.getString(GestureConfig.KEY_COLOR_MODE, GestureConfig.COLOR_MODE_MONET);
        config.chargeColorEnabled = sp.getBoolean(GestureConfig.KEY_CHARGE_COLOR_ENABLED, GestureConfig.DEFAULT_BATTERY_STATE_COLOR_ENABLED);
        config.powerSaveColorEnabled = sp.getBoolean(GestureConfig.KEY_POWER_SAVE_COLOR_ENABLED, GestureConfig.DEFAULT_BATTERY_STATE_COLOR_ENABLED);
        config.customChargeColor = sp.getInt(GestureConfig.KEY_CUSTOM_CHARGE_COLOR, GestureConfig.DEFAULT_CUSTOM_CHARGE_COLOR);
        config.customLowBattColor = sp.getInt(GestureConfig.KEY_CUSTOM_LOW_BATT_COLOR, GestureConfig.DEFAULT_CUSTOM_LOW_BATT_COLOR);
        config.customPowerSaveColor = sp.getInt(GestureConfig.KEY_CUSTOM_POWER_SAVE_COLOR, GestureConfig.DEFAULT_CUSTOM_POWER_SAVE_COLOR);
        config.customVpnColor = sp.getInt(GestureConfig.KEY_CUSTOM_VPN_COLOR, GestureConfig.DEFAULT_CUSTOM_VPN_COLOR);
        config.innerGapDp = GestureConfig.clampInnerGap(sp.getInt(GestureConfig.KEY_INNER_GAP_DP, 0));
        config.cellDisplayMode = sp.getString(GestureConfig.KEY_CELL_DISPLAY_MODE, GestureConfig.CELL_DISPLAY_ICON);
        config.singleDataSim = sp.getBoolean(GestureConfig.KEY_SINGLE_DATA_SIM, false);
        config.capsuleFillEnabled = sp.getBoolean(GestureConfig.KEY_CAPSULE_FILL_ENABLED, false);
        config.capsuleFillColor = sp.getInt(GestureConfig.KEY_CAPSULE_FILL_COLOR, GestureConfig.DEFAULT_CAPSULE_FILL_COLOR);
        config.capsuleFillAlpha = GestureConfig.clampFillAlpha(
                sp.getInt(GestureConfig.KEY_CAPSULE_FILL_ALPHA, GestureConfig.DEFAULT_CAPSULE_FILL_ALPHA));
    }

    public void syncLockscreenVisibility() {
        final boolean hasDedicatedKg = hasActiveViewWithTag(KG_VIEW_TAG);
        final CircularStatusView primary = getPrimaryView();
        for (CircularStatusView v : getActiveViewsSnapshot()) {
            if (!HOME_VIEW_TAG.equals(v.getTag()) && v != primary) continue;
            boolean inFrame = v.getParent() instanceof FrameLayout
                    && !COMPOSE_WRAPPER_TAG.equals(((View) v.getParent()).getTag());
            // 若锁屏状态栏已独立挂载 KG_VIEW_TAG，锁屏时必须隐藏主状态栏胶囊，避免双胶囊重叠
            final boolean hideHome = keyguardShowing && (!config.showOnLockscreen || inFrame || hasDedicatedKg);
            v.post(() -> {
                int targetVis = hideHome ? View.INVISIBLE : View.VISIBLE;
                if (v.getVisibility() != targetVis) {
                    v.setVisibility(targetVis);
                }
            });
        }
        applyShadeTransitionMutex();
    }

    public void updateShadeExpansion(float fraction) {
        updatePanelExpansion("DEFAULT", fraction);
    }

    public void updatePanelExpansion(String panelKey, float fraction) {
        this.shadeTransitionMutexEnabled = true;
        float maxFrac = 0f;
        synchronized (panelExpansions) {
            panelExpansions.put(panelKey != null ? panelKey : "DEFAULT", fraction);
            for (Float f : panelExpansions.values()) {
                if (f != null && f > maxFrac) maxFrac = f;
            }
        }
        this.shadeExpansion = maxFrac;
        applyShadeTransitionMutex();
    }

    private void applyShadeTransitionMutex() {
        if (!shadeTransitionMutexEnabled) return;
        final boolean hasShadeCap = config.showOnQsHeader && hasActiveViewWithTag(SHADE_VIEW_TAG);
        final boolean shadeActive = hasShadeCap && !keyguardShowing && shadeExpansion > 0.05f;
        for (CircularStatusView v : getActiveViewsSnapshot()) {
            Object tag = v.getTag();
            if (HOME_VIEW_TAG.equals(tag)) {
                final float targetAlpha = shadeActive ? 0f : 1f;
                if (v.getAlpha() != targetAlpha) {
                    v.post(() -> v.setAlpha(targetAlpha));
                }
            } else if (SHADE_VIEW_TAG.equals(tag)) {
                // 下拉顶栏胶囊由系统顶栏自身控制显隐与动画，始终保持 alpha=1 防止分离面板切换/清通知时闪烁
                if (v.getAlpha() != 1f) {
                    v.post(() -> v.setAlpha(1f));
                }
            }
        }
    }

    private boolean hasActiveViewWithTag(String tag) {
        for (CircularStatusView v : getActiveViewsSnapshot()) {
            if (tag.equals(v.getTag())) return true;
        }
        return false;
    }

    public void applyConfigToActiveViews() {
        for (CircularStatusView v : getActiveViewsSnapshot()) {
            v.post(() -> {
                v.applyVisualConfig(config);
                v.syncOffsetXLayout();
            });
        }
        syncLockscreenVisibility();
        final ViewMountHelper helper = mountHelper;
        if (helper != null) {
            synchronized (boundBatteryViews) {
                for (View bv : new ArrayList<>(boundBatteryViews)) {
                    if (bv != null) {
                        bv.post(() -> helper.enforceHiddenBatteryView(bv));
                    }
                }
            }
        }
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    public void ensureControlReceiver(Context context) {
        loadSysuiCacheIfNeeded(context);
        if (controlReceiverRegistered || context == null) return;
        controlReceiverRegistered = true;
        Context appCtx = context.getApplicationContext() != null ? context.getApplicationContext() : context;

        IntentFilter filter = new IntentFilter();
        filter.addAction(GestureConfig.ACTION_CONFIG_CHANGED);
        filter.addAction(GestureConfig.ACTION_REQUEST_TILES);
        filter.addAction(Intent.ACTION_USER_UNLOCKED);

        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context ctx, Intent intent) {
                String act = intent.getAction();
                if (GestureConfig.ACTION_CONFIG_CHANGED.equals(act)) {
                    config.readFromIntent(intent);
                    saveSysuiCache(ctx);
                    applyConfigToActiveViews();
                } else if (GestureConfig.ACTION_REQUEST_TILES.equals(act)) {
                    tileBridge.sendLiveTilesReply(ctx);
                } else if (Intent.ACTION_USER_UNLOCKED.equals(act)) {
                    if (!sysuiCacheLoaded) {
                        loadSysuiCacheIfNeeded(ctx);
                        applyConfigToActiveViews();
                    }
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
            controlReceiverRegistered = false;
            HookBridge.log("CapsuleBar control receiver fail: " + t);
        }
    }

    public CircularStatusView createConfiguredView(Context context, String tag) {
        CircularStatusView circularView = new CircularStatusView(context);
        circularView.setTag(tag != null ? tag : HOME_VIEW_TAG);
        circularView.tintColor = resolveTintForTag(tag);

        circularView.applyVisualConfig(config);
        state.applySnapshotToView(circularView);

        circularView.setOnClickListener(v -> GestureExecutor.execute(
                context, config.tapAction, config.tapTileSpec,
                config.toastEnabled, tileBridge::toggleQsTile));

        circularView.setOnLongClickListener(v -> {
            if (GestureConfig.ACTION_NONE.equals(config.longAction)) return false;
            GestureExecutor.execute(
                    context, config.longAction, config.longTileSpec,
                    config.toastEnabled, tileBridge::toggleQsTile);
            return true;
        });
        return circularView;
    }

    public void registerAndBindView(Context context, CircularStatusView circularView) {
        synchronized (activeViews) {
            activeViews.removeIf(r -> r.get() == null);
            boolean exists = false;
            for (WeakReference<CircularStatusView> r : activeViews) {
                if (r.get() == circularView) {
                    exists = true;
                    break;
                }
            }
            if (!exists) {
                activeViews.add(new WeakReference<>(circularView));
            }
        }
        state.applySnapshotToView(circularView);
        state.ensureSystemDataBound(context);
        if (KG_VIEW_TAG.equals(circularView.getTag()) && keyguardShowing) {
            syncLockscreenVisibility();
        }
    }

    public static boolean isOurCapsuleView(View v) {
        if (v == null) return false;
        Object tag = v.getTag();
        if (tag instanceof String) {
            String s = (String) tag;
            return s.startsWith("circular_status_view") || COMPOSE_WRAPPER_TAG.equals(s);
        }
        return v instanceof CircularStatusView;
    }

    public static CircularStatusView unwrapCapsuleView(Object viewObj) {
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
}
