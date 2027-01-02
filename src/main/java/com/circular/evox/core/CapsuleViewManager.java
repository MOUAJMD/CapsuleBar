package com.circular.evox.core;

import android.annotation.SuppressLint;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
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
    private final int[] homeRestingLoc = new int[2];
    private int homeRestingW = 0;
    private int homeRestingH = 0;
    private boolean hasHomeRestingLoc = false;
    private final int[] shadeRestingLoc = new int[2];
    private int shadeRestingW = 0;
    private int shadeRestingH = 0;
    private boolean hasShadeRestingLoc = false;
    private WeakReference<CircularStatusView> glideOverlayRef;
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
                if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
                    v.invalidate();
                } else {
                    v.postInvalidate();
                }
            }
        }
    }

    public void updateShadeTint(int tint) {
        this.lastShadeTint = tint;
        for (CircularStatusView v : getActiveViewsSnapshot()) {
            if (!SHADE_VIEW_TAG.equals(v.getTag())) continue;
            if (v.tintColor != tint) {
                v.tintColor = tint;
                if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
                    v.invalidate();
                } else {
                    v.postInvalidate();
                }
            }
        }
    }

    public void updateKeyguardTint(int tint) {
        this.lastKeyguardTint = tint;
        for (CircularStatusView v : getActiveViewsSnapshot()) {
            if (!KG_VIEW_TAG.equals(v.getTag())) continue;
            if (v.tintColor != tint) {
                v.tintColor = tint;
                if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
                    v.invalidate();
                } else {
                    v.postInvalidate();
                }
            }
        }
    }

    public android.graphics.Rect getSlotBoundsRect(String tag) {
        if (tag != null) {
            int[] loc = new int[2];
            for (CircularStatusView v : getActiveViewsSnapshot()) {
                if (!tag.equals(v.getTag())) continue;
                if (!v.isAttachedToWindow() || v.getWidth() <= 0 || v.getHeight() <= 0) continue;
                v.getLocationOnScreen(loc);
                return new android.graphics.Rect(loc[0], loc[1], loc[0] + v.getWidth(), loc[1] + v.getHeight());
            }
        }
        return new android.graphics.Rect(0, 0, 1, 1);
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
            // 远程配置为空时绝不能读取：那只会得到默认值，覆盖已从 SystemUI 缓存恢复的配置，
            // 而 sysuiCacheLoaded 仍为 true，缓存不会再被读取第二次。
            if (sp != null && (sp.contains(GestureConfig.KEY_TAP_ACTION) || sp.contains(GestureConfig.KEY_STYLE))) {
                readConfigFromPrefs(sp);
                sysuiCacheLoaded = true;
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
                .putString(GestureConfig.KEY_DOUBLE_TAP_ACTION, config.doubleTapAction)
                .putString(GestureConfig.KEY_DOUBLE_TAP_TILE_SPEC, config.doubleTapTileSpec)
                .putString(GestureConfig.KEY_DOUBLE_TAP_TILE_LABEL, config.doubleTapTileLabel)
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
                .putInt(GestureConfig.KEY_CUSTOM_CHARGE_COLOR, config.customChargeColor)
                .putInt(GestureConfig.KEY_CUSTOM_FAST_CHARGE_COLOR, config.customFastChargeColor)
                .putInt(GestureConfig.KEY_CUSTOM_LOW_BATT_COLOR, config.customLowBattColor)
                .putInt(GestureConfig.KEY_CUSTOM_POWER_SAVE_COLOR, config.customPowerSaveColor)
                .putInt(GestureConfig.KEY_CUSTOM_VPN_COLOR, config.customVpnColor)
                .putInt(GestureConfig.KEY_INNER_GAP_DP, config.innerGapDp)
                .putString(GestureConfig.KEY_CELL_DISPLAY_MODE, config.cellDisplayMode)
                .putBoolean(GestureConfig.KEY_CAPSULE_FILL_ENABLED, config.capsuleFillEnabled)
                .putInt(GestureConfig.KEY_CAPSULE_FILL_COLOR, config.capsuleFillColor)
                .putInt(GestureConfig.KEY_CAPSULE_FILL_ALPHA, config.capsuleFillAlpha)
                .putBoolean(GestureConfig.KEY_ADAPTIVE_WIDTH, config.adaptiveWidth)
                .putInt(GestureConfig.KEY_CAPSULE_MAX_ITEMS, config.capsuleMaxItems)
                .putString(GestureConfig.KEY_CAPSULE_ITEMS, config.capsuleItems)
                .putString(GestureConfig.KEY_RING_CENTER_ITEM, config.ringCenterItem)
                .putBoolean(GestureConfig.KEY_ANTI_BURN_IN, config.antiBurnIn)
                .putBoolean(GestureConfig.KEY_CHARGING_WAVY_PROGRESS, config.chargingWavyProgress)
                .putBoolean(GestureConfig.KEY_CAPSULE_SEPARATOR_DOT, config.capsuleSeparatorDot)
                .putBoolean(GestureConfig.KEY_SHADE_GLIDE_ANIM, config.shadeGlideAnim)
                .putBoolean(GestureConfig.KEY_DUAL_CELL_BATTERY, config.dualCellBattery)
                .putBoolean(GestureConfig.KEY_SINGLE_DATA_SIM, config.singleDataSim)
                .putInt(GestureConfig.KEY_CONTENT_SCALE_PCT, config.contentScalePercent)
                .putInt(GestureConfig.KEY_ICON_SCALE_PCT, config.iconScalePercent)
                .putInt(GestureConfig.KEY_FONT_WEIGHT, config.fontWeight)
                .putString(GestureConfig.KEY_RING_SHAPE_MODE, config.ringShapeMode)
                .putBoolean(GestureConfig.KEY_SHOW_WIFI_ICON, config.showWifiIcon)
                .putBoolean(GestureConfig.KEY_SHOW_SIGNAL_DOTS, config.showSignalDots)
                .putBoolean(GestureConfig.KEY_NO_SIM_BOTTOM_BATTERY, config.noSimBottomBattery)
                .putBoolean(GestureConfig.KEY_CHRISTMAS_SNOW_BADGE, config.christmasSnowBadge)
                .putBoolean(GestureConfig.KEY_RING_CHARGE_LIGHTNING, config.ringChargeLightning)
                .putString(GestureConfig.KEY_RING_BOLT_POS, config.ringBoltPos)
                .putString(GestureConfig.KEY_RING_OUTER_INFO, config.ringOuterInfo)
                .putString(GestureConfig.KEY_RING_OUTER_SIDE, config.ringOuterSide)
                .commit();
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
        // 兼容旧版本写在 CE 存储的配置：仅当确实读到有效配置键时才置 sysuiCacheLoaded = true
        SharedPreferences ceSp = getCachePrefs(context, false);
        if (ceSp != null && (ceSp.contains(GestureConfig.KEY_TAP_ACTION) || ceSp.contains(GestureConfig.KEY_STYLE))) {
            readConfigFromPrefs(ceSp);
            writeConfigToPrefs(deSp);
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
        config.doubleTapAction = sp.getString(GestureConfig.KEY_DOUBLE_TAP_ACTION, GestureConfig.DEFAULT_DOUBLE_TAP_ACTION);
        config.doubleTapTileSpec = sp.getString(GestureConfig.KEY_DOUBLE_TAP_TILE_SPEC, "");
        config.doubleTapTileLabel = sp.getString(GestureConfig.KEY_DOUBLE_TAP_TILE_LABEL, "");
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
        config.customChargeColor = sp.getInt(GestureConfig.KEY_CUSTOM_CHARGE_COLOR, GestureConfig.DEFAULT_CUSTOM_CHARGE_COLOR);
        config.customFastChargeColor = sp.getInt(GestureConfig.KEY_CUSTOM_FAST_CHARGE_COLOR, GestureConfig.DEFAULT_CUSTOM_FAST_CHARGE_COLOR);
        config.customLowBattColor = sp.getInt(GestureConfig.KEY_CUSTOM_LOW_BATT_COLOR, GestureConfig.DEFAULT_CUSTOM_LOW_BATT_COLOR);
        config.customPowerSaveColor = sp.getInt(GestureConfig.KEY_CUSTOM_POWER_SAVE_COLOR, GestureConfig.DEFAULT_CUSTOM_POWER_SAVE_COLOR);
        config.customVpnColor = sp.getInt(GestureConfig.KEY_CUSTOM_VPN_COLOR, GestureConfig.DEFAULT_CUSTOM_VPN_COLOR);
        config.innerGapDp = GestureConfig.clampInnerGap(sp.getInt(GestureConfig.KEY_INNER_GAP_DP, 0));
        config.cellDisplayMode = sp.getString(GestureConfig.KEY_CELL_DISPLAY_MODE, GestureConfig.CELL_DISPLAY_ICON);
        config.capsuleFillEnabled = sp.getBoolean(GestureConfig.KEY_CAPSULE_FILL_ENABLED, false);
        config.capsuleFillColor = sp.getInt(GestureConfig.KEY_CAPSULE_FILL_COLOR, GestureConfig.DEFAULT_CAPSULE_FILL_COLOR);
        config.capsuleFillAlpha = GestureConfig.clampFillAlpha(
                sp.getInt(GestureConfig.KEY_CAPSULE_FILL_ALPHA, GestureConfig.DEFAULT_CAPSULE_FILL_ALPHA));
        config.adaptiveWidth = sp.getBoolean(GestureConfig.KEY_ADAPTIVE_WIDTH, true);
        config.capsuleMaxItems = GestureConfig.clampMaxItems(
                sp.getInt(GestureConfig.KEY_CAPSULE_MAX_ITEMS, GestureConfig.DEFAULT_CAPSULE_MAX_ITEMS));
        config.capsuleItems = GestureConfig.joinCapsuleItems(GestureConfig.parseCapsuleItems(
                sp.getString(GestureConfig.KEY_CAPSULE_ITEMS, GestureConfig.DEFAULT_CAPSULE_ITEMS),
                config.capsuleMaxItems));
        config.ringCenterItem = sp.getString(GestureConfig.KEY_RING_CENTER_ITEM, GestureConfig.DEFAULT_RING_CENTER_ITEM);
        config.antiBurnIn = sp.getBoolean(GestureConfig.KEY_ANTI_BURN_IN, true);
        config.chargingWavyProgress = sp.getBoolean(GestureConfig.KEY_CHARGING_WAVY_PROGRESS, false);
        config.capsuleSeparatorDot = sp.getBoolean(GestureConfig.KEY_CAPSULE_SEPARATOR_DOT, true);
        config.shadeGlideAnim = sp.getBoolean(GestureConfig.KEY_SHADE_GLIDE_ANIM, true);
        config.dualCellBattery = sp.getBoolean(GestureConfig.KEY_DUAL_CELL_BATTERY, false);
        config.singleDataSim = sp.getBoolean(GestureConfig.KEY_SINGLE_DATA_SIM, false);
        config.contentScalePercent = GestureConfig.clampContentScale(sp.getInt(GestureConfig.KEY_CONTENT_SCALE_PCT, 100));
        config.iconScalePercent = GestureConfig.clampContentScale(sp.getInt(GestureConfig.KEY_ICON_SCALE_PCT, config.contentScalePercent));
        config.fontWeight = GestureConfig.clampFontWeight(sp.getInt(GestureConfig.KEY_FONT_WEIGHT, GestureConfig.DEFAULT_FONT_WEIGHT));
        config.ringShapeMode = sp.getString(GestureConfig.KEY_RING_SHAPE_MODE, GestureConfig.RING_SHAPE_OPEN);
        config.showWifiIcon = sp.getBoolean(GestureConfig.KEY_SHOW_WIFI_ICON, true);
        config.showSignalDots = sp.getBoolean(GestureConfig.KEY_SHOW_SIGNAL_DOTS, true);
        config.noSimBottomBattery = sp.getBoolean(GestureConfig.KEY_NO_SIM_BOTTOM_BATTERY, false);
        config.christmasSnowBadge = sp.getBoolean(GestureConfig.KEY_CHRISTMAS_SNOW_BADGE, false);
        config.ringChargeLightning = sp.getBoolean(GestureConfig.KEY_RING_CHARGE_LIGHTNING, true);
        config.ringBoltPos = sp.getString(GestureConfig.KEY_RING_BOLT_POS, GestureConfig.RING_BOLT_TOP);
        config.ringOuterInfo = sp.getString(GestureConfig.KEY_RING_OUTER_INFO, GestureConfig.RING_OUTER_INFO_NONE);
        config.ringOuterSide = sp.getString(GestureConfig.KEY_RING_OUTER_SIDE, GestureConfig.RING_OUTER_SIDE_LEFT);
        state.setDualCellBattery(config.dualCellBattery);
    }

    public void syncLockscreenVisibility() {
        final CircularStatusView primary = getPrimaryView();
        for (CircularStatusView v : getActiveViewsSnapshot()) {
            if (!HOME_VIEW_TAG.equals(v.getTag()) && v != primary) continue;
            v.post(() -> {
                // 仅当主胶囊直接挂载在 FrameLayout 覆盖层（锁屏时父容器不会被系统隐藏）时，才在锁屏态主动隐藏；
                // 挂载在 PhoneStatusBarView 等 LinearLayout 内部时随系统主状态栏统一显隐，
                // 且在 UI 线程实时读取 volatile keyguardShowing，彻底消除解锁竞态/漏回调导致胶囊永久 INVISIBLE。
                ViewParent vp = v.getParent();
                boolean inFrame = vp instanceof FrameLayout
                        && !COMPOSE_WRAPPER_TAG.equals(((View) vp).getTag())
                        && !vp.getClass().getName().contains("MiuiStatusBatteryContainer");
                boolean hideHome = this.keyguardShowing && inFrame;
                int targetVis = hideHome ? View.INVISIBLE : View.VISIBLE;
                if (v.getVisibility() != targetVis) {
                    v.setVisibility(targetVis);
                }
                if (!hideHome && (!this.shadeTransitionMutexEnabled || this.shadeExpansion <= 0.05f)
                        && v.getAlpha() < 0.99f) {
                    v.setAlpha(1f);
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

    private void setViewsSuppressed(List<CircularStatusView> views, String targetTag, boolean suppress, float alpha) {
        for (CircularStatusView v : views) {
            if (!targetTag.equals(v.getTag())) continue;
            if (v.suppressDrawForGlide != suppress) {
                v.suppressDrawForGlide = suppress;
                v.invalidate();
            }
            if (v.getAlpha() != alpha) {
                v.setAlpha(alpha);
            }
        }
    }

    private void applyShadeTransitionMutex() {
        if (Build.VERSION.SDK_INT >= 37 && com.circular.evox.family.AospComposeFamily.isActive) return;
        if (!shadeTransitionMutexEnabled) return;
        final List<CircularStatusView> views = getActiveViewsSnapshot();
        CircularStatusView homeView = null;
        CircularStatusView shadeView = null;
        for (CircularStatusView v : views) {
            Object tag = v.getTag();
            if (HOME_VIEW_TAG.equals(tag)) {
                if (homeView == null || (v.isAttachedToWindow() && v.getWidth() > 0)) {
                    homeView = v;
                }
            } else if (SHADE_VIEW_TAG.equals(tag)) {
                if (shadeView == null
                        || (v.isShown() && v.getWidth() > 0 && (!shadeView.isShown() || shadeView.getWidth() <= 0))
                        || (!shadeView.isAttachedToWindow() && v.isAttachedToWindow())) {
                    shadeView = v;
                }
            }
        }

        final boolean hasShadeCap = config.showOnQsHeader && shadeView != null;
        final float t = Math.max(0f, Math.min(1f, shadeExpansion));
        final boolean glideEnabled = config.shadeGlideAnim && hasShadeCap && homeView != null && !keyguardShowing;

        if (!glideEnabled) {
            hideGlideOverlay();
            final boolean shadeActive = hasShadeCap && !keyguardShowing && t > 0.05f;
            for (CircularStatusView v : views) {
                Object tag = v.getTag();
                if (HOME_VIEW_TAG.equals(tag)) {
                    final float targetAlpha = shadeActive ? 0f : 1f;
                    v.post(() -> {
                        if (v.suppressDrawForGlide) {
                            v.suppressDrawForGlide = false;
                            v.invalidate();
                        }
                        if (v.getAlpha() != targetAlpha) v.setAlpha(targetAlpha);
                    });
                } else if (SHADE_VIEW_TAG.equals(tag)) {
                    v.post(() -> {
                        if (v.suppressDrawForGlide) {
                            v.suppressDrawForGlide = false;
                            v.invalidate();
                        }
                        if (v.getAlpha() != 1f) v.setAlpha(1f);
                    });
                }
            }
            return;
        }

        final CircularStatusView fHome = homeView;
        final CircularStatusView fShade = shadeView;
        if (Looper.myLooper() == Looper.getMainLooper()) {
            applyContinuousGlide(views, fHome, fShade, t);
        } else {
            fShade.post(() -> applyContinuousGlide(views, fHome, fShade, t));
        }
    }

    private void disableClippingUpward(View v, int levels) {
        android.view.ViewParent p = v.getParent();
        int step = 0;
        while (p instanceof ViewGroup && step < levels) {
            ViewGroup vg = (ViewGroup) p;
            if (vg.getClipChildren()) vg.setClipChildren(false);
            if (vg.getClipToPadding()) vg.setClipToPadding(false);
            if (vg.getBackground() == null && vg.getClipToOutline()) vg.setClipToOutline(false);
            p = vg.getParent();
            step++;
        }
    }

    private float computeEffectiveAlpha(View v) {
        return computeChainAlpha(v, false);
    }

    private float computeParentEffectiveAlpha(View v) {
        return computeChainAlpha(v, true);
    }

    private float computeChainAlpha(View v, boolean startFromParent) {
        if (v == null || !v.isShown()) return 0f;
        float a = 1f;
        View cur;
        if (startFromParent) {
            android.view.ViewParent p = v.getParent();
            cur = (p instanceof View) ? (View) p : null;
        } else {
            cur = v;
        }
        int depth = 0;
        while (cur != null && depth < 24) {
            if (cur.getVisibility() != View.VISIBLE) return 0f;
            a *= cur.getAlpha();
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                try {
                    a *= cur.getTransitionAlpha();
                } catch (Throwable ignored) {}
            }
            if (a <= 0.01f) return 0f;
            android.view.ViewParent p = cur.getParent();
            cur = (p instanceof View) ? (View) p : null;
            depth++;
        }
        return Math.max(0f, Math.min(1f, a));
    }

    private void hideGlideOverlay() {
        CircularStatusView ov = glideOverlayRef != null ? glideOverlayRef.get() : null;
        if (ov != null) {
            if (Looper.myLooper() == Looper.getMainLooper()) {
                if (ov.getVisibility() != View.GONE) ov.setVisibility(View.GONE);
            } else {
                ov.post(() -> {
                    if (ov.getVisibility() != View.GONE) ov.setVisibility(View.GONE);
                });
            }
        }
    }

    private CircularStatusView ensureGlideOverlay(CircularStatusView shadeV) {
        if (shadeV == null || !shadeV.isAttachedToWindow()) return null;
        View root = shadeV.getRootView();
        if (!(root instanceof ViewGroup)) return null;
        ViewGroup rootGroup = (ViewGroup) root;

        CircularStatusView existing = glideOverlayRef != null ? glideOverlayRef.get() : null;
        if (existing != null && existing.getParent() == rootGroup) {
            return existing;
        }
        if (existing != null && existing.getParent() instanceof ViewGroup) {
            try { ((ViewGroup) existing.getParent()).removeView(existing); } catch (Throwable ignored) {}
        }

        try {
            CircularStatusView ov = new CircularStatusView(shadeV.getContext());
            ov.setTag("circular_status_view_glide_overlay");
            ov.isTransitionOverlay = true;
            ov.hasGestureActive = false;
            ov.setClickable(false);
            ov.setLongClickable(false);
            ov.setFocusable(false);
            ov.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            ov.setElevation(100f);
            ov.setVisibility(View.GONE);
            ov.applyVisualConfig(config);
            state.applySnapshotToView(ov);

            ViewGroup.LayoutParams lp = (rootGroup instanceof FrameLayout)
                    ? new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    : new ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rootGroup.addView(ov, lp);
            glideOverlayRef = new WeakReference<>(ov);
            return ov;
        } catch (Throwable t) {
            HookBridge.log("CapsuleBar ensureGlideOverlay err: " + t);
            return null;
        }
    }

    private static int blendArgb(int c1, int c2, float f) {
        float inv = 1f - f;
        int a = Math.round(Color.alpha(c1) * inv + Color.alpha(c2) * f);
        int r = Math.round(Color.red(c1) * inv + Color.red(c2) * f);
        int g = Math.round(Color.green(c1) * inv + Color.green(c2) * f);
        int b = Math.round(Color.blue(c1) * inv + Color.blue(c2) * f);
        return Color.argb(a, r, g, b);
    }

    private float computeVisibleParentAlpha(List<CircularStatusView> allViews, String targetTag,
                                            int screenW, int screenH) {
        float maxA = 0f;
        int[] loc = new int[2];
        for (CircularStatusView v : allViews) {
            if (!targetTag.equals(v.getTag())) continue;
            if (!v.isAttachedToWindow() || !v.isShown() || v.getWidth() <= 0 || v.getHeight() <= 0) continue;
            v.getLocationOnScreen(loc);
            if (loc[0] + v.getWidth() <= 0 || loc[0] >= screenW
                    || loc[1] + v.getHeight() <= 0 || loc[1] >= screenH) {
                continue;
            }
            float a = computeParentEffectiveAlpha(v);
            if (a > maxA) maxA = a;
        }
        return maxA;
    }

    private void applyContinuousGlide(List<CircularStatusView> allViews,
                                      CircularStatusView homeV, CircularStatusView shadeV, float t) {
        if (homeV == null || shadeV == null) return;
        // 保持胶囊跟随系统原状态栏 / 控制中心 / 通知中心容器原生运动，
        // 仅在交叉淡入淡出重叠的瞬间按父容器真实透明度（含 transitionAlpha）单胜者切换，
        // 消除 2 帧纵向重叠虚影，同时确保任意时刻至少有一个可见胶囊不断帧。
        hideGlideOverlay();

        int screenW = shadeV.getResources().getDisplayMetrics().widthPixels;
        int screenH = shadeV.getResources().getDisplayMetrics().heightPixels;

        if (t <= 0.01f) {
            setViewsSuppressed(allViews, HOME_VIEW_TAG, false, 1f);
            setViewsSuppressed(allViews, SHADE_VIEW_TAG, false, 1f);
            return;
        }

        float homeParentEff = computeVisibleParentAlpha(allViews, HOME_VIEW_TAG, screenW, screenH);
        float shadeParentEff = computeVisibleParentAlpha(allViews, SHADE_VIEW_TAG, screenW, screenH);

        if (t >= 0.98f && shadeParentEff >= 0.85f) {
            setViewsSuppressed(allViews, HOME_VIEW_TAG, true, 0f);
            setViewsSuppressed(allViews, SHADE_VIEW_TAG, false, 1f);
            return;
        }

        if (homeParentEff > 0.05f && shadeParentEff > 0.05f) {
            // 两者同时在屏幕上重叠的 1~2 帧：谁的父容器更清晰谁绘制，另一方短暂让位，避免重影跳变
            if (shadeParentEff > homeParentEff + 0.02f) {
                setViewsSuppressed(allViews, HOME_VIEW_TAG, true, 0f);
                setViewsSuppressed(allViews, SHADE_VIEW_TAG, false, 1f);
            } else {
                setViewsSuppressed(allViews, HOME_VIEW_TAG, false, 1f);
                setViewsSuppressed(allViews, SHADE_VIEW_TAG, true, 0f);
            }
        } else {
            // 非重叠期两者均不抑制，完全跟随系统原生动画，绝不出现空白帧
            setViewsSuppressed(allViews, HOME_VIEW_TAG, false, 1f);
            setViewsSuppressed(allViews, SHADE_VIEW_TAG, false, 1f);
        }
    }

    private boolean hasActiveViewWithTag(String tag) {
        for (CircularStatusView v : getActiveViewsSnapshot()) {
            if (tag.equals(v.getTag())) return true;
        }
        return false;
    }

    public void applyConfigToActiveViews() {
        state.setDualCellBattery(config.dualCellBattery);
        hasHomeRestingLoc = false;
        hasShadeRestingLoc = false;
        hideGlideOverlay();
        CircularStatusView ov = glideOverlayRef != null ? glideOverlayRef.get() : null;
        if (ov != null) {
            ov.post(() -> ov.applyVisualConfig(config));
        }
        for (CircularStatusView v : getActiveViewsSnapshot()) {
            v.post(() -> {
                v.applyVisualConfig(config);
                v.syncOffsetXLayout();
            });
        }
        syncLockscreenVisibility();
        final ViewMountHelper helper = mountHelper;
        if (helper != null) {
            helper.syncOptionalSlotVisibility();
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
        filter.addAction(GestureConfig.ACTION_REQUEST_DIAG_LOG);
        filter.addAction(Intent.ACTION_USER_UNLOCKED);
        filter.addAction(Intent.ACTION_USER_PRESENT);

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
                } else if (GestureConfig.ACTION_REQUEST_DIAG_LOG.equals(act)) {
                    sendDiagnosticLogReply(ctx);
                } else if (Intent.ACTION_USER_UNLOCKED.equals(act)) {
                    boolean reloaded = false;
                    try {
                        SharedPreferences remoteSp = HookBridge.getRemotePreferences(GestureConfig.PREFS_NAME);
                        if (remoteSp != null && (remoteSp.contains(GestureConfig.KEY_TAP_ACTION) || remoteSp.contains(GestureConfig.KEY_STYLE))) {
                            readConfigFromPrefs(remoteSp);
                            saveSysuiCache(ctx);
                            reloaded = true;
                        }
                    } catch (Throwable ignored) {}
                    if (!reloaded && !sysuiCacheLoaded) {
                        loadSysuiCacheIfNeeded(ctx);
                    }
                    applyConfigToActiveViews();
                } else if (Intent.ACTION_USER_PRESENT.equals(act)) {
                    setKeyguardShowing(false);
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

    private void sendDiagnosticLogReply(Context ctx) {
        if (ctx == null) return;
        try {
            StringBuilder sb = new StringBuilder();
            sb.append("=== CapsuleBar 诊断报告 ===\n");
            sb.append("版本: v9.0 (117) · API 101\n");
            sb.append("设备: ").append(Build.BRAND).append(" ").append(Build.MODEL)
                    .append(" (").append(Build.DEVICE).append(")\n");
            sb.append("系统: Android ").append(Build.VERSION.RELEASE)
                    .append(" (SDK ").append(Build.VERSION.SDK_INT).append(")\n");
            sb.append("构建: ").append(Build.DISPLAY).append("\n");
            sb.append("框架: ").append(HookBridge.getFrameworkInfo()).append("\n");
            sb.append("派系: ").append(HookBridge.getActiveFamilySummary()).append("\n");

            List<CircularStatusView> views = getActiveViewsSnapshot();
            sb.append("活跃视图 (").append(views.size()).append("):\n");
            int[] loc = new int[2];
            for (int i = 0; i < views.size(); i++) {
                CircularStatusView v = views.get(i);
                Object t = v.getTag();
                String tagStr = (t != null) ? t.toString().replace("circular_status_view_", "") : "null";
                int vis = v.getVisibility();
                String visStr = (vis == View.VISIBLE) ? "VIS" : (vis == View.INVISIBLE ? "INVIS" : "GONE");
                String parentStr = (v.getParent() != null) ? v.getParent().getClass().getSimpleName() : "null";
                loc[0] = 0; loc[1] = 0;
                try { v.getLocationOnScreen(loc); } catch (Throwable ignored) {}
                sb.append("  - ").append(tagStr)
                        .append(" [").append(visStr)
                        .append(", att=").append(v.isAttachedToWindow())
                        .append(", ").append(v.getWidth()).append("x").append(v.getHeight())
                        .append(", @(").append(loc[0]).append(",").append(loc[1]).append(")")
                        .append(", parent=").append(parentStr).append("]\n");
            }
            sb.append("锁屏状态: keyguardShowing=").append(keyguardShowing)
                    .append(" shadeExpansion=").append(String.format(java.util.Locale.US, "%.2f", shadeExpansion)).append("\n");
            sb.append("实时快照: ").append(state.formatDiagSummary()).append("\n");
            sb.append("当前配置: style=").append(config.style)
                    .append(" colorMode=").append(config.colorMode)
                    .append(" fontWeight=").append(config.fontWeight)
                    .append(" adaptive=").append(config.adaptiveWidth)
                    .append(" lockscreen=").append(config.showOnLockscreen)
                    .append(" shade=").append(config.showOnQsHeader)
                    .append(" cacheLoaded=").append(sysuiCacheLoaded).append("\n");
            if (!views.isEmpty()) {
                sb.append("字体探测: ").append(views.get(0).formatFontDiag()).append("\n");
            }
            sb.append("\n");
            sb.append("=== SystemUI 运行日志 ===\n");
            sb.append(HookBridge.getDiagnosticLogSnapshot());

            Intent reply = new Intent(GestureConfig.ACTION_DIAG_LOG_RESULT);
            reply.setPackage("com.circular.evox");
            reply.putExtra(GestureConfig.EXTRA_DIAG_LOG_TEXT, sb.toString());
            ctx.sendBroadcast(reply);
        } catch (Throwable t) {
            HookBridge.log("sendDiagnosticLogReply fail: " + t);
        }
    }

    public CircularStatusView createConfiguredView(Context context, String tag) {
        loadSysuiCacheIfNeeded(context);
        CircularStatusView circularView = new CircularStatusView(context);
        circularView.setTag(tag != null ? tag : HOME_VIEW_TAG);
        circularView.tintColor = resolveTintForTag(tag);

        circularView.applyVisualConfig(config);
        state.applySnapshotToView(circularView);

        final Handler tapHandler = new Handler(Looper.getMainLooper());
        final Runnable[] pendingSingleTap = new Runnable[1];
        final long[] lastTapTime = new long[1];
        final int doubleTapWindowMs = Math.min(350, Math.max(220,
                android.view.ViewConfiguration.getDoubleTapTimeout()));

        circularView.setOnClickListener(v -> {
            if (GestureConfig.ACTION_NONE.equals(config.doubleTapAction)) {
                if (pendingSingleTap[0] != null) {
                    tapHandler.removeCallbacks(pendingSingleTap[0]);
                    pendingSingleTap[0] = null;
                }
                lastTapTime[0] = 0L;
                GestureExecutor.execute(
                        context, config.tapAction, config.tapTileSpec,
                        config.toastEnabled, tileBridge::toggleQsTile);
                return;
            }
            long now = android.os.SystemClock.uptimeMillis();
            if (pendingSingleTap[0] != null && (now - lastTapTime[0]) <= doubleTapWindowMs) {
                tapHandler.removeCallbacks(pendingSingleTap[0]);
                pendingSingleTap[0] = null;
                lastTapTime[0] = 0L;
                GestureExecutor.execute(
                        context, config.doubleTapAction, config.doubleTapTileSpec,
                        config.toastEnabled, tileBridge::toggleQsTile);
                return;
            }
            if (pendingSingleTap[0] != null) {
                tapHandler.removeCallbacks(pendingSingleTap[0]);
            }
            lastTapTime[0] = now;
            pendingSingleTap[0] = () -> {
                pendingSingleTap[0] = null;
                lastTapTime[0] = 0L;
                GestureExecutor.execute(
                        context, config.tapAction, config.tapTileSpec,
                        config.toastEnabled, tileBridge::toggleQsTile);
            };
            tapHandler.postDelayed(pendingSingleTap[0], doubleTapWindowMs);
        });

        circularView.setOnLongClickListener(v -> {
            if (pendingSingleTap[0] != null) {
                tapHandler.removeCallbacks(pendingSingleTap[0]);
                pendingSingleTap[0] = null;
                lastTapTime[0] = 0L;
            }
            if (GestureConfig.ACTION_NONE.equals(config.longAction)) return false;
            GestureExecutor.execute(
                    context, config.longAction, config.longTileSpec,
                    config.toastEnabled, tileBridge::toggleQsTile);
            return true;
        });
        return circularView;
    }

    private static boolean isSameDisplay(View a, View b) {
        if (a == null || b == null) return true;
        android.view.Display da = a.getDisplay();
        android.view.Display db = b.getDisplay();
        if (da == null || db == null) return true;
        return da.getDisplayId() == db.getDisplayId();
    }

    /**
     * 检查同屏是否已有存活且挂在窗口树上的锁屏胶囊（防止 HyperOS / ColorOS 多容器同时挂载双锁屏胶囊）。
     */
    public boolean hasAttachedKeyguardCapsule(View anchor) {
        for (CircularStatusView v : getActiveViewsSnapshot()) {
            if (!KG_VIEW_TAG.equals(v.getTag())) continue;
            if (!isSameDisplay(anchor, v)) continue;
            if (v.getParent() instanceof ViewGroup && v.isAttachedToWindow()) {
                return true;
            }
        }
        return false;
    }

    /**
     * 强制同屏全局仅保留唯一一个锁屏胶囊：移除 activeViews 中其他所有同屏 KG_VIEW_TAG 实例及其父容器挂载。
     */
    public void enforceSingleKeyguardCapsule(CircularStatusView keep) {
        if (keep == null) return;
        java.util.List<CircularStatusView> toRemove = new java.util.ArrayList<>();
        synchronized (activeViews) {
            java.util.Iterator<WeakReference<CircularStatusView>> it = activeViews.iterator();
            while (it.hasNext()) {
                CircularStatusView v = it.next().get();
                if (v == null) {
                    it.remove();
                    continue;
                }
                if (v != keep && KG_VIEW_TAG.equals(v.getTag()) && isSameDisplay(keep, v)) {
                    toRemove.add(v);
                    it.remove();
                }
            }
        }
        for (CircularStatusView old : toRemove) {
            android.view.ViewParent p = old.getParent();
            if (p instanceof View && COMPOSE_WRAPPER_TAG.equals(((View) p).getTag())) {
                continue;
            }
            if (p instanceof ViewGroup) {
                try { ((ViewGroup) p).removeView(old); } catch (Throwable ignored) {}
            }
        }
    }

    private static boolean isMiuiBatterySlotChild(View v) {
        if (v == null || !(v.getParent() instanceof View)) return false;
        return ((View) v.getParent()).getClass().getName().contains("MiuiStatusBatteryContainer");
    }

    private static boolean shareLocalHeaderAncestor(View a, View b) {
        if (a == null || b == null) return false;
        java.util.HashSet<View> ancestorsA = new java.util.HashSet<>();
        android.view.ViewParent p = a.getParent();
        int d = 0;
        while (p instanceof View && d < 4) {
            View pv = (View) p;
            String cn = pv.getClass().getName();
            if (cn.contains("ShadeWindowView") || cn.contains("NotificationPanel")
                    || cn.contains("WindowRootView") || cn.contains("DecorView")) break;
            ancestorsA.add(pv);
            if (cn.contains("HeaderView") || cn.contains("ControlCenterStatusBar")
                    || cn.contains("ControlCenterFakeStatusIcons")) break;
            p = pv.getParent();
            d++;
        }
        p = b.getParent();
        d = 0;
        while (p instanceof View && d < 4) {
            View pv = (View) p;
            if (ancestorsA.contains(pv)) return true;
            String cn = pv.getClass().getName();
            if (cn.contains("ShadeWindowView") || cn.contains("NotificationPanel")
                    || cn.contains("WindowRootView") || cn.contains("DecorView")) break;
            if (cn.contains("HeaderView") || cn.contains("ControlCenterStatusBar")
                    || cn.contains("ControlCenterFakeStatusIcons")) break;
            p = pv.getParent();
            d++;
        }
        return false;
    }

    public void enforceNoDuplicateShadeCapsule(CircularStatusView keep) {
        if (keep == null) return;
        // HyperOS 3/4 的通知栏与控制中心各自拥有独立的 MiuiStatusBatteryContainer 槽位，绝不互相误拆
        if (isMiuiBatterySlotChild(keep)) return;
        java.util.List<CircularStatusView> toRemove = new java.util.ArrayList<>();
        synchronized (activeViews) {
            java.util.Iterator<WeakReference<CircularStatusView>> it = activeViews.iterator();
            while (it.hasNext()) {
                CircularStatusView v = it.next().get();
                if (v == null) {
                    it.remove();
                    continue;
                }
                if (v != keep && SHADE_VIEW_TAG.equals(v.getTag()) && isSameDisplay(keep, v)
                        && !isMiuiBatterySlotChild(v)) {
                    if (shareLocalHeaderAncestor(keep, v)) {
                        toRemove.add(v);
                        it.remove();
                    }
                }
            }
        }
        for (CircularStatusView old : toRemove) {
            android.view.ViewParent p = old.getParent();
            if (p instanceof ViewGroup) {
                try { ((ViewGroup) p).removeView(old); } catch (Throwable ignored) {}
            }
        }
    }

    public void registerAndBindView(Context context, CircularStatusView circularView) {
        if (KG_VIEW_TAG.equals(circularView.getTag())) {
            enforceSingleKeyguardCapsule(circularView);
        } else if (SHADE_VIEW_TAG.equals(circularView.getTag())) {
            enforceNoDuplicateShadeCapsule(circularView);
        }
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
