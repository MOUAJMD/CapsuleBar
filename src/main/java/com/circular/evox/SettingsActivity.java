package com.circular.evox;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.Window;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * CapsuleBar 图形化设置界面（纯原生 Framework Views，MD3E 4-Tab 悬浮胶囊导航 + 实时双模式预览）。
 */
public class SettingsActivity extends Activity {

    private static final int REQ_EXPORT_DIAG_LOG = 4108;
    private static final String STATE_SELECTED_TAB = "selected_tab";
    private static final String KEY_XMAS_SNOW_ENABLED = "xmas_snow_enabled";
    private static final String KEY_XMAS_LIGHTS_ON = "xmas_lights_on";
    private static final String KEY_XMAS_EGG_PREFIX = "xmas_egg_";
    private static final String XMAS_FINAL_EGG_URL = "https://n103.top:84/christmas_awamew/";
    private static final String[] XMAS_BLESSINGS = new String[]{
            "愿你这个冬天电量常满、信号满格、Bug 退散 🎄",
            "圣诞快乐！愿状态栏里的每一格电量都奔向好消息 ✨",
            "冬日漫漫，感谢陪伴 CapsuleBar 一起折腾每一帧细节 ❄️"
    };

    private static final int TAB_STYLE = 0;
    private static final int TAB_CONTENT = 1;
    private static final int TAB_INTERACT = 2;
    private static final int TAB_SETTINGS = 3;

    private static final int PREVIEW_NORMAL = 0;
    private static final int PREVIEW_CHARGING = 1;
    private static final int PREVIEW_LOW_BATT = 2;

    private static final int GESTURE_TAP = 0;
    private static final int GESTURE_DOUBLE_TAP = 1;
    private static final int GESTURE_LONG_PRESS = 2;

    private static final int[] PRESET_COLORS = new int[]{
            Color.parseColor("#3898C8"), Color.parseColor("#3B8CE2"),
            Color.parseColor("#8474DC"), Color.parseColor("#18CC47"),
            Color.parseColor("#34D399"), Color.parseColor("#F472B6"),
            Color.parseColor("#EF4444"), Color.parseColor("#FFC917"),
            Color.parseColor("#F59E0B"), Color.parseColor("#FFFFFF")
    };

    private static final int[] PRESET_FILL_COLORS = new int[]{
            Color.parseColor("#55000000"), Color.parseColor("#88000000"),
            Color.parseColor("#CC000000"), Color.parseColor("#40FFFFFF"),
            Color.parseColor("#80FFFFFF"), Color.parseColor("#5560A5FA"),
            Color.parseColor("#5534D399"), Color.parseColor("#55A78BFA"),
            Color.parseColor("#55F59E0B"), Color.parseColor("#55EF4444")
    };

    private SharedPreferences prefs;
    private final GestureConfig config = new GestureConfig();
    private M3EViews.M3ETheme theme;

    private final List<String> liveTileSpecs = new ArrayList<>();
    private final List<String> liveTileLabels = new ArrayList<>();
    private boolean tilesLoaded = false;

    // 实时预览共享沙盒状态（严格与真实 config.style / SharedPreferences 解耦）
    private String previewStyle = GestureConfig.STYLE_CAPSULE;
    private int previewPreset = PREVIEW_NORMAL;
    private boolean previewLightBg = false;
    private boolean previewPreferCellular = false;
    private boolean previewSimulateNoSim = false;
    private final List<PreviewStageHolder> previewHolders = new ArrayList<>();
    private boolean uiInitialized = false;
    private Object tabBackController;

    // 框架与导航引用
    private int currentTab = TAB_STYLE;
    private final ScrollView[] tabScrolls = new ScrollView[4];
    private TopBarBlurView topBarBlur;
    private M3EViews.BottomScrimView bottomScrim;
    private LinearLayout topHeader;
    private M3EViews.FloatingPillNavBar floatingNav;
    private int cachedStatusBarTop = 0;
    private int cachedNavBarBottom = 0;

    // 顶部状态区
    private LinearLayout statusCompactRow;
    private TextView statusCompactText;
    private M3EViews.VectorIconView compactRefreshIcon;
    private LinearLayout statusAlertBanner;
    private TextView statusAlertText;
    private M3EViews.VectorIconView alertRefreshIcon;

    // Tab 1：样式
    private Button styleCapsuleBtn, styleRingBtn, ringShapeOpenBtn, ringShapeRoundBtn;
    private LinearLayout ringShapeRow, ringStyleOptionsBox, ringBoltPosBox;
    private M3EViews.M3ESwitch adaptiveWidthSwitch, separatorDotSwitch, wavyChargeSwitch, ringChargeLightningSwitch;
    private TextView ringBoltPosValue;
    private TextView scaleValue, iconScaleValue, contentScaleValue, fontWeightValue, positionTuneValue;
    private M3EViews.M3ESlider scaleSeekBar, iconScaleSeekBar, contentScaleSeekBar, fontWeightSeekBar;
    private TextView colorModeValue, fillAlphaValue, lowBattValue;
    private LinearLayout customColorBox, capsuleFillColorBox;
    private View chargeSwatch, fastChargeSwatch, lowBattSwatch, powerSaveSwatch, vpnSwatch, capsuleFillSwatch;
    private M3EViews.M3ESwitch capsuleFillSwitch;
    private M3EViews.M3ESlider fillAlphaSeekBar, lowBattSeekBar;

    // Tab 2：内容
    private TextView capsuleMaxItemsValue, capsuleItemsValue, ringCenterItemValue, ringOuterInfoValue;
    private LinearLayout ringOuterSideBox;
    private Button ringOuterLeftBtn, ringOuterRightBtn;
    private M3EViews.M3ESlider capsuleMaxItemsSeekBar;
    private Button cellModeIconBtn, cellModeGenBtn;
    private M3EViews.M3ESwitch showWifiIconSwitch, showSignalDotsSwitch, singleDataSimSwitch, noSimBottomBatterySwitch;

    // Tab 3：交互
    private TextView tapActionValue, tapTileValue, doubleTapActionValue, doubleTapTileValue, longActionValue, longTileValue;
    private LinearLayout tapTileContainer, doubleTapTileContainer, longTileContainer;
    private M3EViews.M3ESwitch hapticSwitch, toastSwitch, lockscreenSwitch, qsHeaderSwitch, shadeGlideSwitch;

    // Tab 4：设置
    private M3EViews.M3ESwitch dualCellSwitch, antiBurnInSwitch, hideLauncherIconSwitch, christmasSnowBadgeSwitch;

    // 圣诞特别版飘雪与 5 个彩蛋状态（零权限加速度计监听）
    private boolean xmasSnowEnabled = true;
    private boolean xmasLightsOn = false;
    private SnowfallOverlayView snowfallOverlay;
    private SnowfallOverlayView.ChristmasLightsView christmasLightsView;
    private final List<SnowfallOverlayView.SnowCapDrawable> snowCapDrawables = new ArrayList<>();
    private int snowCapSeed = 0;
    private TextView xmasCornerPill;
    private SensorManager sensorManager;
    private Sensor accelerometer;
    private long lastShakeMs = 0L;
    private int verTapCount = 0;
    private long lastVerTapMs = 0L;
    private int savedNormalOffsetX = 0;
    private int savedNormalOffsetY = 0;
    private CountDownTimer finalEggCountdownTimer;
    private final SensorEventListener shakeListener = new SensorEventListener() {
        @Override
        public void onSensorChanged(SensorEvent event) {
            if (event == null || event.values == null || event.values.length < 3) return;
            float gx = event.values[0] / SensorManager.GRAVITY_EARTH;
            float gy = event.values[1] / SensorManager.GRAVITY_EARTH;
            float gz = event.values[2] / SensorManager.GRAVITY_EARTH;
            double gForce = Math.sqrt(gx * gx + gy * gy + gz * gz);
            long now = SystemClock.uptimeMillis();
            if (gForce > 2.35 && now - lastShakeMs > 2200L) {
                lastShakeMs = now;
                onChristmasShakeDetected();
            }
        }
        @Override
        public void onAccuracyChanged(Sensor sensor, int accuracy) {}
    };

    // 诊断日志
    private volatile boolean awaitingDiagLog = false;
    private String lastDiagLogText = "";
    private final Handler diagHandler = new Handler(Looper.getMainLooper());
    private final Runnable diagTimeoutTask = () -> {
        if (!awaitingDiagLog) return;
        awaitingDiagLog = false;
        showDiagLogDialog(buildLocalFallbackDiagLog());
    };

    private final BroadcastReceiver diagLogReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null || !GestureConfig.ACTION_DIAG_LOG_RESULT.equals(intent.getAction())) return;
            if (!awaitingDiagLog) return;
            awaitingDiagLog = false;
            diagHandler.removeCallbacks(diagTimeoutTask);
            String txt = intent.getStringExtra(GestureConfig.EXTRA_DIAG_LOG_TEXT);
            showDiagLogDialog(TextUtils.isEmpty(txt) ? buildLocalFallbackDiagLog() : txt);
        }
    };

    private final BroadcastReceiver tilesReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null || !GestureConfig.ACTION_TILES_RESULT.equals(intent.getAction())) return;
            ArrayList<String> specs = intent.getStringArrayListExtra(GestureConfig.EXTRA_TILE_SPECS);
            ArrayList<String> labels = intent.getStringArrayListExtra(GestureConfig.EXTRA_TILE_LABELS);
            liveTileSpecs.clear();
            liveTileLabels.clear();
            if (specs != null) {
                for (int i = 0; i < specs.size(); i++) {
                    String s = specs.get(i);
                    String l = (labels != null && i < labels.size()) ? labels.get(i) : s;
                    if (!TextUtils.isEmpty(s)) {
                        liveTileSpecs.add(s);
                        liveTileLabels.add(TextUtils.isEmpty(l) ? s : l);
                    }
                }
            }
            tilesLoaded = true;
            updateStatusArea();
        }
    };

    /** 实时预览舞台持有者：Tab 1 Hero 卡片与 Tab 2 紧凑预览条共用同一份真实渲染链路。 */
    private static final class PreviewStageHolder {
        final boolean fullMode;
        final LinearLayout stageBar;
        final GradientDrawable stageBgDrawable;
        final TextView clockTv;
        final TextView summaryTv;
        final CircularStatusView statusView;
        final Button modeCapsuleBtn;
        final Button modeRingBtn;
        final TextView[] presetPills;
        final LinearLayout bgTogglePill;
        final M3EViews.VectorIconView bgToggleIcon;
        final TextView bgToggleText;

        PreviewStageHolder(boolean fullMode, LinearLayout stageBar, GradientDrawable stageBgDrawable,
                           TextView clockTv, TextView summaryTv, CircularStatusView statusView,
                           Button modeCapsuleBtn, Button modeRingBtn, TextView[] presetPills,
                           LinearLayout bgTogglePill, M3EViews.VectorIconView bgToggleIcon, TextView bgToggleText) {
            this.fullMode = fullMode;
            this.stageBar = stageBar;
            this.stageBgDrawable = stageBgDrawable;
            this.clockTv = clockTv;
            this.summaryTv = summaryTv;
            this.statusView = statusView;
            this.modeCapsuleBtn = modeCapsuleBtn;
            this.modeRingBtn = modeRingBtn;
            this.presetPills = presetPills;
            this.bgTogglePill = bgTogglePill;
            this.bgToggleIcon = bgToggleIcon;
            this.bgToggleText = bgToggleText;
        }
    }

    /** API 33+ 非首 Tab 动态返回回调（隔离在独立静态类以兼容 minSdk=31）。 */
    private static final class TabBackControllerApi33 {
        private final android.window.OnBackInvokedDispatcher dispatcher;
        private final android.window.OnBackInvokedCallback callback;
        private boolean registered = false;

        TabBackControllerApi33(Activity activity, Runnable onReturnToFirstTab) {
            this.dispatcher = activity.getOnBackInvokedDispatcher();
            this.callback = onReturnToFirstTab::run;
        }

        void register() {
            if (registered || dispatcher == null) return;
            try {
                dispatcher.registerOnBackInvokedCallback(
                        android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, callback);
                registered = true;
            } catch (Throwable ignored) {}
        }

        void unregister() {
            if (!registered || dispatcher == null) return;
            try {
                dispatcher.unregisterOnBackInvokedCallback(callback);
            } catch (Throwable ignored) {}
            registered = false;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        if (savedInstanceState != null) {
            currentTab = Math.max(0, Math.min(3, savedInstanceState.getInt(STATE_SELECTED_TAB, TAB_STYLE)));
        }
        theme = M3EViews.M3ETheme.resolve(this);
        M3EViews.M3ETheme.applyEdgeToEdge(this, theme.isDark);

        prefs = getSharedPreferences(GestureConfig.PREFS_NAME, Context.MODE_PRIVATE);
        loadConfig();
        xmasSnowEnabled = prefs.getBoolean(KEY_XMAS_SNOW_ENABLED, true);
        xmasLightsOn = prefs.getBoolean(KEY_XMAS_LIGHTS_ON, false);
        savedNormalOffsetX = config.offsetXdp;
        savedNormalOffsetY = config.offsetYdp;
        try {
            sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
            if (sensorManager != null) {
                accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            }
        } catch (Throwable ignored) {}
        previewStyle = config.style != null ? config.style : GestureConfig.STYLE_CAPSULE;
        cachedStatusBarTop = getStatusBarHeightFallback();

        if (Build.VERSION.SDK_INT >= 33) {
            tabBackController = new TabBackControllerApi33(this, () -> {
                if (floatingNav != null) floatingNav.setSelectedIndex(TAB_STYLE, true);
                switchToTab(TAB_STYLE, true);
            });
        }

        setContentView(buildContentView());
        M3EViews.M3ETheme.applyEdgeToEdge(this, theme.isDark);
        refreshUi();
        updateXmasCornerPill();
        switchToTab(currentTab, false);
        uiInitialized = true;

        // 首帧挂载后强制补刷一次完整模拟状态与测量，确保无需滚动即可看到预览
        for (PreviewStageHolder h : previewHolders) {
            h.statusView.post(this::updateLivePreviews);
        }

        registerReceivers();
        requestLiveTiles();
    }

    private void syncPredictiveBackCallback() {
        if (Build.VERSION.SDK_INT < 33 || !(tabBackController instanceof TabBackControllerApi33)) return;
        TabBackControllerApi33 ctrl = (TabBackControllerApi33) tabBackController;
        if (currentTab != TAB_STYLE) {
            ctrl.register();
        } else {
            // 首 Tab 立即注销回调，交还系统触发原生 Back-to-Home 缩放预演动画
            ctrl.unregister();
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_SELECTED_TAB, currentTab);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && theme != null) {
            M3EViews.M3ETheme.applyEdgeToEdge(this, theme.isDark);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (sensorManager != null && accelerometer != null && canTriggerEgg(2)) {
            try {
                sensorManager.registerListener(shakeListener, accelerometer, SensorManager.SENSOR_DELAY_UI);
            } catch (Throwable ignored) {}
        }
    }

    @Override
    protected void onPause() {
        if (sensorManager != null) {
            try { sensorManager.unregisterListener(shakeListener); } catch (Throwable ignored) {}
        }
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (finalEggCountdownTimer != null) {
            finalEggCountdownTimer.cancel();
            finalEggCountdownTimer = null;
        }
        if (Build.VERSION.SDK_INT >= 33 && tabBackController instanceof TabBackControllerApi33) {
            ((TabBackControllerApi33) tabBackController).unregister();
        }
        diagHandler.removeCallbacks(diagTimeoutTask);
        try { unregisterReceiver(tilesReceiver); } catch (Throwable ignored) {}
        try { unregisterReceiver(diagLogReceiver); } catch (Throwable ignored) {}
        super.onDestroy();
    }

    private int getStatusBarHeightFallback() {
        int resId = getResources().getIdentifier("status_bar_height", "dimen", "android");
        return resId > 0 ? getResources().getDimensionPixelSize(resId) : dp(28);
    }

    private int computeScrollTopPadding(int headerH) {
        return headerH + dp(14);
    }

    private int computeScrollBottomPadding() {
        return dp(132) + cachedNavBarBottom;
    }

    private String getVersionNameLabel() {
        try {
            PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
            if (!TextUtils.isEmpty(pi.versionName)) return "v" + pi.versionName;
        } catch (Throwable ignored) {}
        return "v9.0";
    }

    private long getVersionCodeValue() {
        try {
            PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
            return Build.VERSION.SDK_INT >= 28 ? pi.getLongVersionCode() : pi.versionCode;
        } catch (Throwable ignored) {
            return 117L;
        }
    }

    private void loadConfig() {
        config.tapAction = prefs.getString(GestureConfig.KEY_TAP_ACTION, GestureConfig.DEFAULT_TAP_ACTION);
        config.tapTileSpec = prefs.getString(GestureConfig.KEY_TAP_TILE_SPEC, "");
        config.tapTileLabel = prefs.getString(GestureConfig.KEY_TAP_TILE_LABEL, "");
        config.doubleTapAction = prefs.getString(GestureConfig.KEY_DOUBLE_TAP_ACTION, GestureConfig.DEFAULT_DOUBLE_TAP_ACTION);
        config.doubleTapTileSpec = prefs.getString(GestureConfig.KEY_DOUBLE_TAP_TILE_SPEC, "");
        config.doubleTapTileLabel = prefs.getString(GestureConfig.KEY_DOUBLE_TAP_TILE_LABEL, "");
        config.longAction = prefs.getString(GestureConfig.KEY_LONG_ACTION, GestureConfig.DEFAULT_LONG_ACTION);
        config.longTileSpec = prefs.getString(GestureConfig.KEY_LONG_TILE_SPEC, "");
        config.longTileLabel = prefs.getString(GestureConfig.KEY_LONG_TILE_LABEL, "");
        config.hapticEnabled = prefs.getBoolean(GestureConfig.KEY_HAPTIC_ENABLED, true);
        config.toastEnabled = prefs.getBoolean(GestureConfig.KEY_TOAST_ENABLED, true);
        config.lowBattThreshold = GestureConfig.clampThreshold(
                prefs.getInt(GestureConfig.KEY_LOW_BATT_THRESHOLD, GestureConfig.DEFAULT_LOW_BATT_THRESHOLD));

        config.style = prefs.getString(GestureConfig.KEY_STYLE, GestureConfig.STYLE_CAPSULE);
        config.offsetXdp = GestureConfig.clampOffsetX(prefs.getInt(GestureConfig.KEY_OFFSET_X, 0));
        config.offsetYdp = GestureConfig.clampOffsetY(prefs.getInt(GestureConfig.KEY_OFFSET_Y, 0));
        config.scalePercent = GestureConfig.clampScale(prefs.getInt(GestureConfig.KEY_SCALE_PCT, 100));
        config.showOnLockscreen = prefs.getBoolean(GestureConfig.KEY_SHOW_LOCKSCREEN, false);
        config.showOnQsHeader = prefs.getBoolean(GestureConfig.KEY_SHOW_QS_HEADER, false);
        config.colorMode = prefs.getString(GestureConfig.KEY_COLOR_MODE, GestureConfig.COLOR_MODE_MONET);
        config.customChargeColor = prefs.getInt(GestureConfig.KEY_CUSTOM_CHARGE_COLOR, GestureConfig.DEFAULT_CUSTOM_CHARGE_COLOR);
        config.customFastChargeColor = prefs.getInt(GestureConfig.KEY_CUSTOM_FAST_CHARGE_COLOR, GestureConfig.DEFAULT_CUSTOM_FAST_CHARGE_COLOR);
        config.customLowBattColor = prefs.getInt(GestureConfig.KEY_CUSTOM_LOW_BATT_COLOR, GestureConfig.DEFAULT_CUSTOM_LOW_BATT_COLOR);
        config.customPowerSaveColor = prefs.getInt(GestureConfig.KEY_CUSTOM_POWER_SAVE_COLOR, GestureConfig.DEFAULT_CUSTOM_POWER_SAVE_COLOR);
        config.customVpnColor = prefs.getInt(GestureConfig.KEY_CUSTOM_VPN_COLOR, GestureConfig.DEFAULT_CUSTOM_VPN_COLOR);
        config.innerGapDp = GestureConfig.clampInnerGap(prefs.getInt(GestureConfig.KEY_INNER_GAP_DP, 0));
        config.cellDisplayMode = prefs.getString(GestureConfig.KEY_CELL_DISPLAY_MODE, GestureConfig.CELL_DISPLAY_ICON);
        config.capsuleFillEnabled = prefs.getBoolean(GestureConfig.KEY_CAPSULE_FILL_ENABLED, false);
        config.capsuleFillColor = prefs.getInt(GestureConfig.KEY_CAPSULE_FILL_COLOR, GestureConfig.DEFAULT_CAPSULE_FILL_COLOR);
        config.capsuleFillAlpha = GestureConfig.clampFillAlpha(prefs.getInt(GestureConfig.KEY_CAPSULE_FILL_ALPHA, GestureConfig.DEFAULT_CAPSULE_FILL_ALPHA));
        config.adaptiveWidth = prefs.getBoolean(GestureConfig.KEY_ADAPTIVE_WIDTH, true);
        config.capsuleMaxItems = GestureConfig.clampMaxItems(
                prefs.getInt(GestureConfig.KEY_CAPSULE_MAX_ITEMS, GestureConfig.DEFAULT_CAPSULE_MAX_ITEMS));
        config.capsuleItems = GestureConfig.joinCapsuleItems(GestureConfig.parseCapsuleItems(
                prefs.getString(GestureConfig.KEY_CAPSULE_ITEMS, GestureConfig.DEFAULT_CAPSULE_ITEMS),
                config.capsuleMaxItems));
        config.ringCenterItem = prefs.getString(GestureConfig.KEY_RING_CENTER_ITEM, GestureConfig.DEFAULT_RING_CENTER_ITEM);
        config.antiBurnIn = prefs.getBoolean(GestureConfig.KEY_ANTI_BURN_IN, true);
        config.chargingWavyProgress = prefs.getBoolean(GestureConfig.KEY_CHARGING_WAVY_PROGRESS, false);
        config.capsuleSeparatorDot = prefs.getBoolean(GestureConfig.KEY_CAPSULE_SEPARATOR_DOT, true);
        config.shadeGlideAnim = prefs.getBoolean(GestureConfig.KEY_SHADE_GLIDE_ANIM, true);
        config.dualCellBattery = prefs.getBoolean(GestureConfig.KEY_DUAL_CELL_BATTERY, false);
        config.singleDataSim = prefs.getBoolean(GestureConfig.KEY_SINGLE_DATA_SIM, false);
        config.contentScalePercent = GestureConfig.clampContentScale(prefs.getInt(GestureConfig.KEY_CONTENT_SCALE_PCT, 100));
        config.iconScalePercent = GestureConfig.clampContentScale(prefs.getInt(GestureConfig.KEY_ICON_SCALE_PCT, config.contentScalePercent));
        config.fontWeight = GestureConfig.clampFontWeight(prefs.getInt(GestureConfig.KEY_FONT_WEIGHT, GestureConfig.DEFAULT_FONT_WEIGHT));
        config.ringShapeMode = prefs.getString(GestureConfig.KEY_RING_SHAPE_MODE, GestureConfig.RING_SHAPE_OPEN);
        config.showWifiIcon = prefs.getBoolean(GestureConfig.KEY_SHOW_WIFI_ICON, true);
        config.showSignalDots = prefs.getBoolean(GestureConfig.KEY_SHOW_SIGNAL_DOTS, true);
        config.noSimBottomBattery = prefs.getBoolean(GestureConfig.KEY_NO_SIM_BOTTOM_BATTERY, false);
        config.christmasSnowBadge = prefs.getBoolean(GestureConfig.KEY_CHRISTMAS_SNOW_BADGE, false);
        config.ringChargeLightning = prefs.getBoolean(GestureConfig.KEY_RING_CHARGE_LIGHTNING, true);
        config.ringBoltPos = prefs.getString(GestureConfig.KEY_RING_BOLT_POS, GestureConfig.RING_BOLT_TOP);
        config.ringOuterInfo = prefs.getString(GestureConfig.KEY_RING_OUTER_INFO, GestureConfig.RING_OUTER_INFO_NONE);
        config.ringOuterSide = prefs.getString(GestureConfig.KEY_RING_OUTER_SIDE, GestureConfig.RING_OUTER_SIDE_LEFT);
    }

    private void saveAndBroadcast() {
        prefs.edit()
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
                .apply();

        Intent intent = new Intent(GestureConfig.ACTION_CONFIG_CHANGED);
        intent.setPackage("com.android.systemui");
        config.writeToIntent(intent);
        try { sendBroadcast(intent); } catch (Throwable ignored) {}
        refreshUi();
    }

    private void restartSystemUiWithRootCheck() {
        new Thread(() -> {
            boolean ok = false;
            try {
                Process p = Runtime.getRuntime().exec(new String[]{
                        "su", "-c", "pid=$(pidof com.android.systemui); if [ -n \"$pid\" ]; then kill $pid; else killall com.android.systemui; fi"
                });
                ok = (p.waitFor() == 0);
            } catch (Throwable ignored) {}
            final boolean success = ok;
            runOnUiThread(() -> {
                if (success) {
                    Toast.makeText(this, "正在重启 SystemUI…", Toast.LENGTH_SHORT).show();
                } else {
                    TextView msg = createBodyText("重启 SystemUI 需要超级用户权限。请在 Root 管理器中授权 CapsuleBar，或手动重启系统界面。");
                    M3EViews.M3EBottomSheet.showCustom(this, theme, "未获取 Root 权限", null, msg, false,
                            M3EViews.M3EBottomSheet.Action.primary("知道了", true, null));
                }
            });
        }).start();
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    private void registerReceivers() {
        IntentFilter filter = new IntentFilter(GestureConfig.ACTION_TILES_RESULT);
        IntentFilter diagFilter = new IntentFilter(GestureConfig.ACTION_DIAG_LOG_RESULT);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(tilesReceiver, filter, Context.RECEIVER_EXPORTED);
            registerReceiver(diagLogReceiver, diagFilter, Context.RECEIVER_EXPORTED);
        } else {
            registerReceiver(tilesReceiver, filter);
            registerReceiver(diagLogReceiver, diagFilter);
        }
    }

    private void requestLiveTiles() {
        Intent req = new Intent(GestureConfig.ACTION_REQUEST_TILES);
        req.setPackage("com.android.systemui");
        try { sendBroadcast(req); } catch (Throwable ignored) {}
    }

    private void triggerRefreshWithSpin(M3EViews.VectorIconView icon, boolean showToast) {
        if (icon != null) {
            icon.animate().cancel();
            icon.setRotation(0f);
            M3EViews.M3ESpring s = M3EViews.M3ESpring.defaultSpatial();
            icon.animate().rotation(360f).setDuration(s.getRecommendedDurationMs()).setInterpolator(s).start();
        }
        requestLiveTiles();
        if (showToast) Toast.makeText(this, "正在刷新快捷磁贴…", Toast.LENGTH_SHORT).show();
    }

    private void requestAndShowDiagLog() {
        awaitingDiagLog = true;
        diagHandler.removeCallbacks(diagTimeoutTask);
        diagHandler.postDelayed(diagTimeoutTask, 1500L);
        Toast.makeText(this, "正在获取诊断日志…", Toast.LENGTH_SHORT).show();
        Intent req = new Intent(GestureConfig.ACTION_REQUEST_DIAG_LOG);
        req.setPackage("com.android.systemui");
        try { sendBroadcast(req); } catch (Throwable ignored) {}
    }

    private String buildLocalFallbackDiagLog() {
        return "=== CapsuleBar 诊断报告（本地兜底）===\n"
                + "提示: SystemUI 未在 1.5s 内响应诊断请求（请确认模块已勾选 SystemUI 并激活）。\n"
                + "版本: " + getVersionNameLabel() + " (" + getVersionCodeValue() + ") · API 101\n"
                + "设备: " + Build.BRAND + " " + Build.MODEL + " (" + Build.DEVICE + ")\n"
                + "系统: Android " + Build.VERSION.RELEASE + " (SDK " + Build.VERSION.SDK_INT + ")\n"
                + "构建: " + Build.DISPLAY + "\n"
                + "配置: style=" + config.style + " colorMode=" + config.colorMode
                + " adaptive=" + config.adaptiveWidth + " lockscreen=" + config.showOnLockscreen
                + " shade=" + config.showOnQsHeader + " liveTiles=" + liveTileSpecs.size() + "\n";
    }

    private void showDiagLogDialog(String logText) {
        if (isFinishing() || isDestroyed()) return;
        lastDiagLogText = (logText != null) ? logText : "";

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(M3EViews.M3ETheme.createNoStrokeCardBg(theme.surface, dp(16)));
        int p = dp(14);
        box.setPadding(p, p, p, p);

        TextView tv = new TextView(this);
        tv.setText(lastDiagLogText);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setTextColor(theme.onSurface);
        tv.setTextIsSelectable(true);
        box.addView(tv, matchWrap());

        M3EViews.M3EBottomSheet.showCustom(this, theme, "诊断日志", "SystemUI 运行状态快照", box, true,
                M3EViews.M3EBottomSheet.Action.text("分享", false, () -> {
                    try {
                        Intent share = new Intent(Intent.ACTION_SEND);
                        share.setType("text/plain");
                        share.putExtra(Intent.EXTRA_SUBJECT, "CapsuleBar 诊断日志");
                        share.putExtra(Intent.EXTRA_TEXT, lastDiagLogText);
                        startActivity(Intent.createChooser(share, "分享诊断日志"));
                    } catch (Throwable ignored) {}
                }),
                M3EViews.M3EBottomSheet.Action.tonal("复制", false, () -> {
                    try {
                        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                        if (cm != null) {
                            cm.setPrimaryClip(ClipData.newPlainText("CapsuleBarDiagLog", lastDiagLogText));
                            Toast.makeText(this, "已复制诊断日志", Toast.LENGTH_SHORT).show();
                        }
                    } catch (Throwable ignored) {}
                }),
                M3EViews.M3EBottomSheet.Action.primary("导出 .txt", true, this::exportDiagLogToFile));
    }

    private void exportDiagLogToFile() {
        try {
            String ts = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("text/plain");
            intent.putExtra(Intent.EXTRA_TITLE, "CapsuleBar_diag_" + ts + ".txt");
            startActivityForResult(intent, REQ_EXPORT_DIAG_LOG);
        } catch (Throwable t) {
            Toast.makeText(this, "无法打开文件选择器", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_EXPORT_DIAG_LOG && resultCode == RESULT_OK && data != null && data.getData() != null) {
            try (OutputStream os = getContentResolver().openOutputStream(data.getData())) {
                if (os != null) {
                    os.write(lastDiagLogText.getBytes(StandardCharsets.UTF_8));
                    os.flush();
                    Toast.makeText(this, "诊断日志已导出", Toast.LENGTH_SHORT).show();
                }
            } catch (Throwable t) {
                Toast.makeText(this, "导出失败：" + t.getMessage(), Toast.LENGTH_SHORT).show();
            }
        }
    }

    // ==================== 主界面布局 ====================

    private View buildContentView() {
        previewHolders.clear();
        FrameLayout rootContainer = new FrameLayout(this);
        rootContainer.setBackgroundColor(theme.surface);
        rootContainer.setClipChildren(false);

        // 1. 底层：4 个独立 ScrollView
        FrameLayout tabContainer = new FrameLayout(this);
        tabScrolls[TAB_STYLE] = buildTabScroll(buildStyleTabContent());
        tabScrolls[TAB_CONTENT] = buildTabScroll(buildContentTabContent());
        tabScrolls[TAB_INTERACT] = buildTabScroll(buildInteractTabContent());
        tabScrolls[TAB_SETTINGS] = buildTabScroll(buildSettingsTabContent());
        for (int i = 0; i < tabScrolls.length; i++) {
            tabScrolls[i].setVisibility(i == currentTab ? View.VISIBLE : View.GONE);
            tabContainer.addView(tabScrolls[i], new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        rootContainer.addView(tabContainer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // 2. 顶部无硬边渐进模糊遮罩（y=0 起，额外拉长 48dp 羽化过渡带）
        int initHeaderH = cachedStatusBarTop + dp(72);
        topBarBlur = new TopBarBlurView(this, tabScrolls[currentTab], initHeaderH, theme.surface);
        rootContainer.addView(topBarBlur, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, initHeaderH + dp(48), Gravity.TOP));

        // 3. 顶部透明标题与轻量状态区
        topHeader = buildTopHeader();
        rootContainer.addView(topHeader, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP));

        topHeader.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            int h = b - t;
            if (h <= 0) return;
            int blurH = h + dp(48);
            ViewGroup.LayoutParams bLp = topBarBlur.getLayoutParams();
            if (bLp.height != blurH) {
                bLp.height = blurH;
                topBarBlur.setLayoutParams(bLp);
            }
            topBarBlur.updateHeaderHeight(h);
            int topPad = computeScrollTopPadding(h);
            int botPad = computeScrollBottomPadding();
            for (ScrollView sv : tabScrolls) {
                if (sv != null && (sv.getPaddingTop() != topPad || sv.getPaddingBottom() != botPad)) {
                    sv.setPadding(0, topPad, 0, botPad);
                }
            }
        });

        // 4. 底部渐隐护垫（116dp + 导航条高度，位于悬浮胶囊导航栏正下方）
        bottomScrim = new M3EViews.BottomScrimView(this, theme.surface);
        rootContainer.addView(bottomScrim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(116) + cachedNavBarBottom, Gravity.BOTTOM));

        // 5. 底部居中悬浮胶囊导航栏（4 个等长 2 字 Tab）
        floatingNav = new M3EViews.FloatingPillNavBar(
                this, theme,
                new String[]{"样式", "内容", "交互", "设置"},
                new int[]{
                        M3EViews.VectorIconView.ICON_APPEARANCE,
                        M3EViews.VectorIconView.ICON_CONTENT,
                        M3EViews.VectorIconView.ICON_INTERACT,
                        M3EViews.VectorIconView.ICON_MORE
                }
        );
        floatingNav.setSelectedIndex(currentTab, false);
        floatingNav.setOnTabSelectedListener(index -> switchToTab(index, true));
        FrameLayout.LayoutParams navLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        navLp.bottomMargin = dp(12);
        rootContainer.addView(floatingNav, navLp);

        // 6. 圣诞特别版飘雪与顶部彩灯覆盖层（全透传触摸，浮于顶栏与导航之上）
        snowfallOverlay = new SnowfallOverlayView(this);
        snowfallOverlay.setElevation(dp(10));
        snowfallOverlay.setSnowEnabled(isSnowEffective());
        rootContainer.addView(snowfallOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        christmasLightsView = new SnowfallOverlayView.ChristmasLightsView(this);
        christmasLightsView.setElevation(dp(12));
        christmasLightsView.setLightsOn(isLightsEffective(), false);
        FrameLayout.LayoutParams lightsLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(52), Gravity.TOP);
        lightsLp.topMargin = cachedStatusBarTop;
        rootContainer.addView(christmasLightsView, lightsLp);

        rootContainer.setOnApplyWindowInsetsListener((v, insets) -> {
            int topInset = insets.getInsets(WindowInsets.Type.statusBars()).top;
            int bottomInset = insets.getInsets(WindowInsets.Type.navigationBars()).bottom;
            cachedStatusBarTop = topInset;
            cachedNavBarBottom = bottomInset;
            topHeader.setPadding(dp(20), topInset + dp(10), dp(20), dp(8));

            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) floatingNav.getLayoutParams();
            int targetMargin = bottomInset + dp(12);
            if (lp.bottomMargin != targetMargin) {
                lp.bottomMargin = targetMargin;
                floatingNav.setLayoutParams(lp);
            }

            ViewGroup.LayoutParams scrimLp = bottomScrim.getLayoutParams();
            int targetScrimH = dp(116) + bottomInset;
            if (scrimLp.height != targetScrimH) {
                scrimLp.height = targetScrimH;
                bottomScrim.setLayoutParams(scrimLp);
            }

            int headerH = topHeader.getHeight();
            int topPad = computeScrollTopPadding(headerH > 0 ? headerH : (topInset + dp(72)));
            int botPad = computeScrollBottomPadding();
            for (ScrollView sv : tabScrolls) {
                if (sv != null) sv.setPadding(0, topPad, 0, botPad);
            }
            if (christmasLightsView != null) {
                FrameLayout.LayoutParams llp = (FrameLayout.LayoutParams) christmasLightsView.getLayoutParams();
                if (llp != null && llp.topMargin != topInset) {
                    llp.topMargin = topInset;
                    christmasLightsView.setLayoutParams(llp);
                }
            }
            if (topBarBlur != null) topBarBlur.forceRefresh();
            return insets;
        });

        return rootContainer;
    }

    private LinearLayout buildTopHeader() {
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(20), cachedStatusBarTop + dp(10), dp(20), dp(8));

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout brandGroup = new LinearLayout(this);
        brandGroup.setOrientation(LinearLayout.HORIZONTAL);
        brandGroup.setGravity(Gravity.CENTER_VERTICAL);

        TextView titleTv = new TextView(this);
        titleTv.setText("CapsuleBar");
        titleTv.setTextColor(theme.onSurface);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f);
        titleTv.setLetterSpacing(-0.02f);
        titleTv.setSingleLine(true);
        titleTv.setMaxLines(1);
        M3EViews.M3ETheme.applyExpressiveTypeface(titleTv, 600, true, false);
        brandGroup.addView(titleTv);

        TextView verPill = new TextView(this);
        verPill.setText(getVersionNameLabel());
        verPill.setTextColor(theme.onSecondaryContainer);
        verPill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        verPill.setSingleLine(true);
        verPill.setMaxLines(1);
        verPill.setPadding(dp(8), dp(2), dp(8), dp(2));
        verPill.setBackground(M3EViews.M3ETheme.createNoStrokeCardBg(theme.secondaryContainer, dp(999)));
        M3EViews.M3ETheme.applyExpressiveTypeface(verPill, 600, true, true);
        verPill.setOnClickListener(v -> onVersionBadgeTapped(verPill));
        LinearLayout.LayoutParams verLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        verLp.leftMargin = dp(8);
        brandGroup.addView(verPill, verLp);

        titleRow.addView(brandGroup, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button restartBtn = createTonalButton("重启 SystemUI");
        restartBtn.setSingleLine(true);
        restartBtn.setMaxLines(1);
        restartBtn.setOnClickListener(v -> restartSystemUiWithRootCheck());
        restartBtn.setOnLongClickListener(v -> {
            triggerEgg3LongPressRestart(v);
            return true;
        });
        titleRow.addView(restartBtn);
        header.addView(titleRow, matchWrap());

        // 正常已连接：轻量单行状态 + 图标级刷新按钮 + 右侧圣诞留存胶囊（避免挤压顶行）
        statusCompactRow = new LinearLayout(this);
        statusCompactRow.setOrientation(LinearLayout.HORIZONTAL);
        statusCompactRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams compactLp = matchWrap();
        compactLp.topMargin = dp(6);

        View greenDot = new View(this);
        greenDot.setBackground(ovalBg(Color.parseColor("#22C55E")));
        LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dp(7), dp(7));
        dotLp.rightMargin = dp(6);
        statusCompactRow.addView(greenDot, dotLp);

        statusCompactText = new TextView(this);
        statusCompactText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        statusCompactText.setTextColor(theme.onSurfaceVariant);
        statusCompactText.setSingleLine(true);
        statusCompactText.setMaxLines(1);
        M3EViews.M3ETheme.applyExpressiveTypeface(statusCompactText, 400, false, true);
        statusCompactRow.addView(statusCompactText);

        FrameLayout compactRefreshBtn = createIconButton(
                M3EViews.VectorIconView.ICON_REFRESH, theme.onSurfaceVariant, Color.TRANSPARENT, 15, "刷新磁贴");
        compactRefreshIcon = (M3EViews.VectorIconView) compactRefreshBtn.getChildAt(0);
        compactRefreshBtn.setOnClickListener(v -> triggerRefreshWithSpin(compactRefreshIcon, true));
        LinearLayout.LayoutParams crLp = new LinearLayout.LayoutParams(dp(28), dp(28));
        crLp.leftMargin = dp(4);
        statusCompactRow.addView(compactRefreshBtn, crLp);

        View statusSpacer = new View(this);
        statusCompactRow.addView(statusSpacer, new LinearLayout.LayoutParams(0, 1, 1f));

        xmasCornerPill = new TextView(this);
        xmasCornerPill.setTextColor(theme.onSecondaryContainer);
        xmasCornerPill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        xmasCornerPill.setSingleLine(true);
        xmasCornerPill.setMaxLines(1);
        xmasCornerPill.setPadding(dp(9), dp(3), dp(9), dp(3));
        xmasCornerPill.setBackground(M3EViews.M3ETheme.createNoStrokeCardBg(theme.secondaryContainer, dp(999)));
        M3EViews.M3ETheme.applyExpressiveTypeface(xmasCornerPill, 600, true, true);
        xmasCornerPill.setOnClickListener(v -> showChristmasGuideDialog());
        LinearLayout.LayoutParams xpLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        xpLp.leftMargin = dp(8);
        statusCompactRow.addView(xmasCornerPill, xpLp);

        attachStatusBannerPullGesture(statusCompactRow);
        header.addView(statusCompactRow, compactLp);

        // 异常态高亮提示 Banner（errorContainer，零描边）
        statusAlertBanner = new LinearLayout(this);
        statusAlertBanner.setOrientation(LinearLayout.HORIZONTAL);
        statusAlertBanner.setGravity(Gravity.CENTER_VERTICAL);
        statusAlertBanner.setBackground(M3EViews.M3ETheme.createNoStrokeCardBg(theme.errorContainer, dp(18)));
        statusAlertBanner.setPadding(dp(14), dp(10), dp(10), dp(10));
        LinearLayout.LayoutParams alertLp = matchWrap();
        alertLp.topMargin = dp(10);

        statusAlertText = new TextView(this);
        statusAlertText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        statusAlertText.setTextColor(theme.onErrorContainer);
        M3EViews.M3ETheme.applyExpressiveTypeface(statusAlertText, 500, false, true);
        statusAlertBanner.addView(statusAlertText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        FrameLayout alertRefreshBtn = createIconButton(
                M3EViews.VectorIconView.ICON_REFRESH, theme.onErrorContainer, Color.TRANSPARENT, 16, "重试刷新磁贴");
        alertRefreshIcon = (M3EViews.VectorIconView) alertRefreshBtn.getChildAt(0);
        alertRefreshBtn.setOnClickListener(v -> triggerRefreshWithSpin(alertRefreshIcon, true));
        LinearLayout.LayoutParams arLp = new LinearLayout.LayoutParams(dp(32), dp(32));
        arLp.leftMargin = dp(6);
        statusAlertBanner.addView(alertRefreshBtn, arLp);
        attachStatusBannerPullGesture(statusAlertBanner);
        header.addView(statusAlertBanner, alertLp);

        return header;
    }

    private ScrollView buildTabScroll(LinearLayout inner) {
        ScrollView sv = new ScrollView(this);
        sv.setClipToPadding(false);
        sv.setVerticalScrollBarEnabled(false);
        sv.setPadding(0, computeScrollTopPadding(cachedStatusBarTop + dp(72)), 0, computeScrollBottomPadding());
        sv.addView(inner, matchWrap());
        return sv;
    }

    private LinearLayout createTabRoot() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(4), dp(20), dp(12));
        return root;
    }

    private void switchToTab(int index, boolean animate) {
        if (index < 0 || index >= tabScrolls.length) return;
        this.currentTab = index;
        for (int i = 0; i < tabScrolls.length; i++) {
            ScrollView sv = tabScrolls[i];
            if (sv == null) continue;
            if (i == index) {
                sv.setVisibility(View.VISIBLE);
                sv.animate().cancel();
                if (animate) {
                    sv.setAlpha(0f);
                    sv.setTranslationY(dp(10));
                    M3EViews.M3ESpring s = new M3EViews.M3ESpring(0.94f, 440f);
                    sv.animate().alpha(1f).translationY(0f)
                            .setDuration(s.getRecommendedDurationMs())
                            .setInterpolator(s)
                            .setUpdateListener(a -> {
                                if (topBarBlur != null) topBarBlur.invalidate();
                            })
                            .start();
                } else {
                    sv.setAlpha(1f);
                    sv.setTranslationY(0f);
                }
            } else {
                sv.animate().cancel();
                sv.setVisibility(View.GONE);
            }
        }
        if (topBarBlur != null) {
            topBarBlur.setTargetScroll(tabScrolls[index]);
            topBarBlur.forceRefresh();
        }
        if (index == TAB_STYLE || index == TAB_CONTENT) {
            updateLivePreviews();
            if (tabScrolls[index] != null) {
                tabScrolls[index].post(this::updateLivePreviews);
            }
        }
        syncPredictiveBackCallback();
    }

    // ==================== 实时双模式状态栏预览沙盒（单向同步，绝不反向改写配置） ====================

    private LinearLayout buildPreviewCard(boolean fullMode) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(M3EViews.M3ETheme.createNoStrokeCardBg(theme.surfaceContainerLow, dp(fullMode ? 24 : 20)));
        int p = dp(fullMode ? 14 : 12);
        card.setPadding(p, p, p, p);

        TextView summaryTv = null;
        if (fullMode) {
            LinearLayout topMeta = createRow();
            topMeta.setGravity(Gravity.CENTER_VERTICAL);
            TextView badge = new TextView(this);
            badge.setText("实时预览");
            badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            badge.setTextColor(theme.primary);
            M3EViews.M3ETheme.applyExpressiveTypeface(badge, 600, true, false);
            topMeta.addView(badge, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            summaryTv = new TextView(this);
            summaryTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            summaryTv.setTextColor(theme.onSurfaceVariant);
            summaryTv.setSingleLine(true);
            summaryTv.setEllipsize(TextUtils.TruncateAt.END);
            M3EViews.M3ETheme.applyExpressiveTypeface(summaryTv, 400, false, true);
            topMeta.addView(summaryTv);

            LinearLayout.LayoutParams tmLp = matchWrap();
            tmLp.bottomMargin = dp(10);
            tmLp.leftMargin = dp(2);
            tmLp.rightMargin = dp(2);
            card.addView(topMeta, tmLp);
        }

        // 模拟状态栏舞台：复用单一 GradientDrawable + ViewOutlineProvider.BACKGROUND 避免首帧 0×0 裁切空白
        LinearLayout stageBar = new LinearLayout(this);
        stageBar.setOrientation(LinearLayout.HORIZONTAL);
        stageBar.setGravity(Gravity.CENTER_VERTICAL);
        stageBar.setPadding(dp(18), 0, dp(18), 0);
        stageBar.setClipChildren(false);
        stageBar.setClipToPadding(false);
        GradientDrawable stageBgDrawable = M3EViews.M3ETheme.createNoStrokeCardBg(
                previewLightBg ? Color.parseColor("#EEF1F7") : Color.parseColor("#14171E"), dp(18));
        stageBar.setBackground(stageBgDrawable);
        stageBar.setOutlineProvider(ViewOutlineProvider.BACKGROUND);
        stageBar.setClipToOutline(true);

        TextView clockTv = new TextView(this);
        clockTv.setText("23:30");
        clockTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        M3EViews.M3ETheme.applyExpressiveTypeface(clockTv, 600, true, true);
        stageBar.addView(clockTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        // 独立居中槽位保证圆环与胶囊模式均具明确非零最小宽高
        FrameLayout previewSlot = new FrameLayout(this);
        previewSlot.setMinimumWidth(dp(44));
        previewSlot.setMinimumHeight(dp(40));
        previewSlot.setClipChildren(false);
        previewSlot.setClipToPadding(false);

        CircularStatusView previewView = new CircularStatusView(this);
        previewView.previewMode = true;
        previewSlot.addView(previewView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        stageBar.addView(previewSlot, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0f));

        LinearLayout.LayoutParams stageLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(fullMode ? 56 : 50));
        card.addView(stageBar, stageLp);

        // Tab 1 完整版底部：纯沙盒双模式切换（绝不改动真实 config.style 或发广播）
        Button modeCapsuleBtn = null;
        Button modeRingBtn = null;
        if (fullMode) {
            LinearLayout modeRow = createRow();
            modeCapsuleBtn = createSegButton("经典胶囊");
            modeCapsuleBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.8f);
            modeCapsuleBtn.setPadding(dp(10), dp(7), dp(10), dp(7));
            modeCapsuleBtn.setMinHeight(dp(36));
            modeCapsuleBtn.setMinimumHeight(dp(36));
            modeCapsuleBtn.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                previewStyle = GestureConfig.STYLE_CAPSULE;
                updateLivePreviews();
                previewView.post(() -> {
                    previewView.requestLayout();
                    previewView.invalidate();
                });
            });

            modeRingBtn = createSegButton("圆环样式");
            modeRingBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.8f);
            modeRingBtn.setPadding(dp(10), dp(7), dp(10), dp(7));
            modeRingBtn.setMinHeight(dp(36));
            modeRingBtn.setMinimumHeight(dp(36));
            modeRingBtn.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                previewStyle = GestureConfig.STYLE_RING;
                updateLivePreviews();
                previewView.post(() -> {
                    previewView.requestLayout();
                    previewView.invalidate();
                });
            });
            addSegPair(card, modeRow, modeCapsuleBtn, modeRingBtn, dp(10));
        }

        // 纯沙盒状态模拟胶囊组 + 深/浅底色切换
        LinearLayout ctrlRow = createRow();
        ctrlRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams crLp = matchWrap();
        crLp.topMargin = dp(fullMode ? 10 : 8);

        String[] presetLabels = new String[]{"常规", "充电中", "低电量"};
        TextView[] presetPills = new TextView[presetLabels.length];
        for (int i = 0; i < presetLabels.length; i++) {
            final int presetIdx = i;
            TextView pill = new TextView(this);
            pill.setText(presetLabels[i]);
            pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            pill.setGravity(Gravity.CENTER);
            pill.setSingleLine(true);
            pill.setPadding(dp(10), dp(6), dp(10), dp(6));
            pill.setClickable(true);
            pill.setFocusable(true);
            M3EViews.M3ETheme.applyExpressiveTypeface(pill, 500, true, false);
            pill.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                previewPreset = presetIdx;
                previewSimulateNoSim = false;
                updateLivePreviews();
            });
            M3EViews.attachSpringPress(pill, 0.93f);
            presetPills[i] = pill;

            LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(0, dp(32), 1f);
            pLp.rightMargin = dp(6);
            ctrlRow.addView(pill, pLp);
        }

        LinearLayout bgTogglePill = new LinearLayout(this);
        bgTogglePill.setOrientation(LinearLayout.HORIZONTAL);
        bgTogglePill.setGravity(Gravity.CENTER);
        bgTogglePill.setPadding(dp(10), dp(0), dp(10), dp(0));
        bgTogglePill.setClickable(true);
        bgTogglePill.setFocusable(true);
        M3EViews.VectorIconView bgIcon = new M3EViews.VectorIconView(
                this, M3EViews.VectorIconView.ICON_THEME_SUN, theme.onSurfaceVariant);
        bgTogglePill.addView(bgIcon, new LinearLayout.LayoutParams(dp(14), dp(14)));

        TextView bgText = new TextView(this);
        bgText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        bgText.setSingleLine(true);
        M3EViews.M3ETheme.applyExpressiveTypeface(bgText, 500, true, false);
        LinearLayout.LayoutParams btLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        btLp.leftMargin = dp(4);
        bgTogglePill.addView(bgText, btLp);
        bgTogglePill.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            previewLightBg = !previewLightBg;
            updateLivePreviews();
        });
        M3EViews.attachSpringPress(bgTogglePill, 0.93f);
        ctrlRow.addView(bgTogglePill, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(32)));

        card.addView(ctrlRow, crLp);

        PreviewStageHolder holder = new PreviewStageHolder(
                fullMode, stageBar, stageBgDrawable, clockTv, summaryTv, previewView,
                modeCapsuleBtn, modeRingBtn, presetPills, bgTogglePill, bgIcon, bgText);
        previewHolders.add(holder);
        return card;
    }

    /** 构建独立预览配置快照：完整复制视觉/内容设置，但使用本地沙盒 previewStyle。 */
    private GestureConfig buildPreviewConfigSnapshot() {
        GestureConfig copy = new GestureConfig();
        copy.style = (previewStyle != null) ? previewStyle : GestureConfig.STYLE_CAPSULE;
        copy.ringShapeMode = config.ringShapeMode;
        copy.scalePercent = config.scalePercent;
        copy.contentScalePercent = config.contentScalePercent;
        copy.iconScalePercent = config.iconScalePercent;
        copy.fontWeight = config.fontWeight;
        copy.offsetXdp = config.offsetXdp;
        copy.offsetYdp = config.offsetYdp;
        copy.lowBattThreshold = config.lowBattThreshold;
        copy.colorMode = config.colorMode;
        copy.customChargeColor = config.customChargeColor;
        copy.customFastChargeColor = config.customFastChargeColor;
        copy.customLowBattColor = config.customLowBattColor;
        copy.customPowerSaveColor = config.customPowerSaveColor;
        copy.customVpnColor = config.customVpnColor;
        copy.innerGapDp = config.innerGapDp;
        copy.cellDisplayMode = config.cellDisplayMode;
        copy.capsuleFillEnabled = config.capsuleFillEnabled;
        copy.capsuleFillColor = config.capsuleFillColor;
        copy.capsuleFillAlpha = config.capsuleFillAlpha;
        copy.adaptiveWidth = config.adaptiveWidth;
        copy.capsuleMaxItems = config.capsuleMaxItems;
        copy.capsuleItems = config.capsuleItems;
        copy.ringCenterItem = config.ringCenterItem;
        copy.antiBurnIn = config.antiBurnIn;
        copy.chargingWavyProgress = config.chargingWavyProgress;
        copy.capsuleSeparatorDot = config.capsuleSeparatorDot;
        copy.singleDataSim = config.singleDataSim;
        copy.showWifiIcon = config.showWifiIcon;
        copy.showSignalDots = config.showSignalDots;
        copy.noSimBottomBattery = config.noSimBottomBattery;
        copy.christmasSnowBadge = config.christmasSnowBadge;
        copy.ringChargeLightning = config.ringChargeLightning;
        copy.ringBoltPos = config.ringBoltPos;
        copy.ringOuterInfo = config.ringOuterInfo;
        copy.ringOuterSide = config.ringOuterSide;
        return copy;
    }

    private void populatePreviewMockState(CircularStatusView v) {
        int fg = previewLightBg ? Color.parseColor("#1C1B1F") : Color.WHITE;
        v.tintColor = fg;

        if (previewSimulateNoSim) {
            v.sim1Level = -1;
            v.sim2Level = -1;
            v.sim1Is5G = false;
            v.sim2Is5G = false;
            v.dataSlot = -1;
            v.cellularDataActive = false;
            v.wifiConnected = true;
            v.wifiLevel = 4;
        } else {
            v.sim1Level = 4;
            v.sim1MaxLevel = 4;
            v.sim1Is5G = true;
            v.sim1NetGen = "5G";
            v.sim2Level = 3;
            v.sim2MaxLevel = 4;
            v.sim2Is5G = false;
            v.sim2NetGen = "4G";
            v.dataSlot = 0;
            v.wifiConnected = !previewPreferCellular;
            v.wifiLevel = 4;
            v.cellularDataActive = previewPreferCellular;
        }

        v.btOn = true;
        v.btConnected = true;
        v.nfcOn = true;
        v.ringerMode = AudioManager.RINGER_MODE_VIBRATE;
        v.alarmOn = true;
        v.locationOn = true;
        v.dndOn = true;
        v.hotspotOn = false;
        v.airplaneOn = false;
        v.isPowerSaveMode = false;
        v.txBps = 12L * 1024L;
        v.rxBps = 85L * 1024L;

        if (previewPreset == PREVIEW_CHARGING) {
            v.batteryLevel = 72;
            v.powerWatts = 28f;
            v.batteryTempC = 38f;
        } else if (previewPreset == PREVIEW_LOW_BATT) {
            v.batteryLevel = 15;
            v.powerWatts = 1.8f;
            v.batteryTempC = 31f;
        } else {
            v.batteryLevel = 86;
            v.powerWatts = 2.4f;
            v.batteryTempC = 34f;
        }
    }

    private String formatPreviewSummary() {
        String net = previewSimulateNoSim ? "无卡" : (previewPreferCellular ? "5G 流量" : "5G · Wi-Fi");
        if (previewPreset == PREVIEW_CHARGING) return "72% · " + net + " · 28W 快充 · 38°";
        if (previewPreset == PREVIEW_LOW_BATT) return "15% · " + net + " · 低电告警";
        return "86% · " + net + " · 2.4W · 34°";
    }

    private void updateSinglePreview(PreviewStageHolder h, GestureConfig previewCfg) {
        int stageBgColor = previewLightBg ? Color.parseColor("#EEF1F7") : Color.parseColor("#14171E");
        int clockColor = previewLightBg ? Color.parseColor("#1C1B1F") : Color.WHITE;
        boolean isPreviewRing = GestureConfig.STYLE_RING.equals(previewCfg.style);
        boolean charging = (previewPreset == PREVIEW_CHARGING);
        float segOuter = dp(999);
        float segInner = dp(10);
        float clampedTx = dp(Math.max(-24, Math.min(12, config.offsetXdp)));
        float clampedTy = dp(Math.max(-8, Math.min(8, config.offsetYdp)));

        h.stageBgDrawable.setColor(stageBgColor);
        h.clockTv.setTextColor(clockColor);
        if (h.summaryTv != null) h.summaryTv.setText(formatPreviewSummary());

        populatePreviewMockState(h.statusView);
        h.statusView.applyVisualConfig(previewCfg);
        h.statusView.setChargingState(charging);
        h.statusView.setTranslationX(clampedTx);
        h.statusView.setTranslationY(clampedTy);
        h.statusView.forceLayout();
        h.statusView.requestLayout();
        h.statusView.invalidate();
        h.stageBar.invalidate();

        if (h.fullMode && h.modeCapsuleBtn != null && h.modeRingBtn != null) {
            h.modeCapsuleBtn.setText(isPreviewRing ? "经典胶囊" : "✓ 经典胶囊");
            h.modeRingBtn.setText(isPreviewRing ? "✓ 圆环样式" : "圆环样式");
            M3EViews.styleSegmentedButton(h.modeCapsuleBtn, !isPreviewRing, true,
                    theme.primary, theme.onPrimary, theme.surfaceContainerHigh, theme.onSurface, segOuter, segInner);
            M3EViews.styleSegmentedButton(h.modeRingBtn, isPreviewRing, false,
                    theme.primary, theme.onPrimary, theme.surfaceContainerHigh, theme.onSurface, segOuter, segInner);
        }

        for (int i = 0; i < h.presetPills.length; i++) {
            boolean sel = (i == previewPreset);
            TextView pill = h.presetPills[i];
            pill.setBackground(M3EViews.M3ETheme.createNoStrokeCardBg(
                    sel ? theme.secondaryContainer : theme.surfaceContainerHigh, dp(999)));
            pill.setTextColor(sel ? theme.onSecondaryContainer : theme.onSurfaceVariant);
            M3EViews.M3ETheme.applyExpressiveTypeface(pill, sel ? 600 : 500, true, false);
        }

        h.bgTogglePill.setBackground(M3EViews.M3ETheme.createNoStrokeCardBg(
                previewLightBg ? theme.secondaryContainer : theme.surfaceContainerHigh, dp(999)));
        int bgBtnFg = previewLightBg ? theme.onSecondaryContainer : theme.onSurfaceVariant;
        h.bgToggleText.setText(previewLightBg ? "浅底" : "深底");
        h.bgToggleText.setTextColor(bgBtnFg);
        h.bgToggleIcon.setTint(bgBtnFg);
        h.bgToggleIcon.setFilled(previewLightBg);
    }

    private void updateLivePreviews() {
        if (previewHolders.isEmpty()) return;
        GestureConfig previewCfg = buildPreviewConfigSnapshot();
        for (PreviewStageHolder h : previewHolders) {
            updateSinglePreview(h, previewCfg);
        }
    }

    // ==================== Tab 1：样式 ====================

    private LinearLayout buildStyleTabContent() {
        LinearLayout root = createTabRoot();

        // 顶部 Hero 卡片：实时状态栏预览沙盒
        LinearLayout heroPreview = buildPreviewCard(true);
        attachStatusBannerPullGesture(heroPreview);
        LinearLayout.LayoutParams hpLp = matchWrap();
        hpLp.bottomMargin = dp(10);
        root.addView(heroPreview, hpLp);

        root.addView(createSectionHeader("形态与动效"), sectionLp(true));
        LinearLayout shapeCard = createCard();
        shapeCard.addView(createRowTitle("图标显示样式"));
        LinearLayout styleBtnRow = createRow();
        styleCapsuleBtn = createSegButton("经典胶囊");
        styleCapsuleBtn.setOnClickListener(v -> {
            config.style = GestureConfig.STYLE_CAPSULE;
            previewStyle = config.style;
            saveAndBroadcast();
        });
        styleRingBtn = createSegButton("圆环样式");
        styleRingBtn.setOnClickListener(v -> {
            config.style = GestureConfig.STYLE_RING;
            previewStyle = config.style;
            saveAndBroadcast();
        });
        addSegPair(shapeCard, styleBtnRow, styleCapsuleBtn, styleRingBtn, dp(8));

        ringStyleOptionsBox = new LinearLayout(this);
        ringStyleOptionsBox.setOrientation(LinearLayout.VERTICAL);
        ringShapeRow = createRow();
        ringShapeOpenBtn = createSegButton("开放圆环");
        ringShapeOpenBtn.setOnClickListener(v -> { config.ringShapeMode = GestureConfig.RING_SHAPE_OPEN; saveAndBroadcast(); });
        ringShapeRoundBtn = createSegButton("完整正圆");
        ringShapeRoundBtn.setOnClickListener(v -> { config.ringShapeMode = GestureConfig.RING_SHAPE_ROUND; saveAndBroadcast(); });
        addSegPair(ringStyleOptionsBox, ringShapeRow, ringShapeOpenBtn, ringShapeRoundBtn, dp(6));
        ringStyleOptionsBox.addView(createDivider());
        ringChargeLightningSwitch = addSwitchRow(ringStyleOptionsBox, "圆环充电闪电图标", "充电时在圆环边缘显示圆角闪电标志", c -> {
            config.ringChargeLightning = c;
            if (c) previewPreset = PREVIEW_CHARGING;
            saveAndBroadcast();
        });
        ringBoltPosBox = new LinearLayout(this);
        ringBoltPosBox.setOrientation(LinearLayout.VERTICAL);
        ringBoltPosBox.addView(createDivider());
        ringBoltPosValue = addChevronRow(ringBoltPosBox, "闪电图标位置", this::showRingBoltPosPicker);
        ringStyleOptionsBox.addView(ringBoltPosBox, matchWrap());
        shapeCard.addView(ringStyleOptionsBox, matchWrap());

        shapeCard.addView(createDivider());
        adaptiveWidthSwitch = addSwitchRow(shapeCard, "胶囊长度自适应", "随启用项目数量动态伸缩宽度", c -> { config.adaptiveWidth = c; saveAndBroadcast(); });
        shapeCard.addView(createDivider());
        separatorDotSwitch = addSwitchRow(shapeCard, "项目间分隔点", "相邻内容间显示圆点分隔", c -> { config.capsuleSeparatorDot = c; saveAndBroadcast(); });
        shapeCard.addView(createDivider());
        wavyChargeSwitch = addSwitchRow(shapeCard, "充电波浪进度条", "胶囊模式充电进度段显示动态波浪（圆环模式使用流光）", c -> {
            config.chargingWavyProgress = c;
            if (c) previewPreset = PREVIEW_CHARGING;
            saveAndBroadcast();
        });
        root.addView(shapeCard, cardLp());

        root.addView(createSectionHeader("比例与位置"), sectionLp(true));
        LinearLayout sizeCard = createCard();
        SliderHandle sh;
        sh = addSliderRow(sizeCard, "胶囊整体缩放", 90, null, p -> {
            config.scalePercent = 60 + p;
            scaleValue.setText(config.scalePercent + "%");
            updateLivePreviews();
        }, this::saveAndBroadcast);
        scaleValue = sh.valueView; scaleSeekBar = sh.slider;
        sizeCard.addView(createDivider());
        sh = addSliderRow(sizeCard, "内部图标大小", 60, null, p -> {
            config.iconScalePercent = 70 + p;
            iconScaleValue.setText(config.iconScalePercent + "%");
            updateLivePreviews();
        }, this::saveAndBroadcast);
        iconScaleValue = sh.valueView; iconScaleSeekBar = sh.slider;
        sizeCard.addView(createDivider());
        sh = addSliderRow(sizeCard, "内部文字与数字大小", 60, null, p -> {
            config.contentScalePercent = 70 + p;
            contentScaleValue.setText(config.contentScalePercent + "%");
            updateLivePreviews();
        }, this::saveAndBroadcast);
        contentScaleValue = sh.valueView; contentScaleSeekBar = sh.slider;
        sizeCard.addView(createDivider());
        sh = addSliderRow(sizeCard, "文字与图标粗细", 5, null, p -> {
            config.fontWeight = 400 + p * 100;
            fontWeightValue.setText(formatFontWeight(config.fontWeight));
            updateLivePreviews();
        }, this::saveAndBroadcast);
        fontWeightValue = sh.valueView; fontWeightSeekBar = sh.slider;
        sizeCard.addView(createDivider());
        positionTuneValue = addChevronRow(sizeCard, "位置与间距微调", this::showPositionTuneSheet);
        root.addView(sizeCard, cardLp());

        root.addView(createSectionHeader("配色与填充"), sectionLp(true));
        LinearLayout colorCard = createCard();
        colorModeValue = addChevronRow(colorCard, "强调色模式", this::showColorModePicker);

        customColorBox = new LinearLayout(this);
        customColorBox.setOrientation(LinearLayout.VERTICAL);
        customColorBox.addView(createDivider());
        chargeSwatch = addColorRow(customColorBox, "充电进度条", () -> showColorPicker("充电进度条颜色", config.customChargeColor, c -> { config.customChargeColor = c; saveAndBroadcast(); }));
        customColorBox.addView(createDivider());
        fastChargeSwatch = addColorRow(customColorBox, "快充进度条 (>10W)", () -> showColorPicker("快充进度条颜色", config.customFastChargeColor, c -> { config.customFastChargeColor = c; saveAndBroadcast(); }));
        customColorBox.addView(createDivider());
        lowBattSwatch = addColorRow(customColorBox, "低电量警告条", () -> showColorPicker("低电量警告条颜色", config.customLowBattColor, c -> { config.customLowBattColor = c; saveAndBroadcast(); }));
        customColorBox.addView(createDivider());
        powerSaveSwatch = addColorRow(customColorBox, "省电模式进度条", () -> showColorPicker("省电模式颜色", config.customPowerSaveColor, c -> { config.customPowerSaveColor = c; saveAndBroadcast(); }));
        customColorBox.addView(createDivider());
        vpnSwatch = addColorRow(customColorBox, "隧道网络指示", () -> showColorPicker("隧道网络颜色", config.customVpnColor, c -> { config.customVpnColor = c; saveAndBroadcast(); }));
        colorCard.addView(customColorBox, matchWrap());

        colorCard.addView(createDivider());
        sh = addSliderRow(colorCard, "低电量红条阈值", 50, "点按右侧数值精确输入（0% 关闭）", p -> {
            config.lowBattThreshold = p;
            lowBattValue.setText(formatThreshold(p));
            updateLivePreviews();
        }, this::saveAndBroadcast);
        lowBattValue = sh.valueView; lowBattSeekBar = sh.slider;
        lowBattValue.setOnClickListener(v -> showManualThresholdDialog());
        M3EViews.attachSpringPress(lowBattValue, 0.90f);

        colorCard.addView(createDivider());
        capsuleFillSwitch = addSwitchRow(colorCard, "胶囊内背景填充", "自定义内部底色与不透明度", c -> { config.capsuleFillEnabled = c; saveAndBroadcast(); });
        capsuleFillColorBox = new LinearLayout(this);
        capsuleFillColorBox.setOrientation(LinearLayout.VERTICAL);
        capsuleFillColorBox.addView(createDivider());
        sh = addSliderRow(capsuleFillColorBox, "填充不透明度", 100, null, p -> {
            config.capsuleFillAlpha = p;
            fillAlphaValue.setText(p + "%");
            updateLivePreviews();
        }, this::saveAndBroadcast);
        fillAlphaValue = sh.valueView; fillAlphaSeekBar = sh.slider;
        capsuleFillColorBox.addView(createDivider());
        capsuleFillSwatch = addColorRow(capsuleFillColorBox, "胶囊填充颜色", () -> showFillColorPicker("胶囊填充颜色", config.capsuleFillColor, c -> { config.capsuleFillColor = c; saveAndBroadcast(); }));
        colorCard.addView(capsuleFillColorBox, matchWrap());
        root.addView(colorCard, cardLp());
        return root;
    }

    // ==================== Tab 2：内容 ====================

    private LinearLayout buildContentTabContent() {
        LinearLayout root = createTabRoot();

        // 顶部紧凑同步预览条
        LinearLayout compactPreview = buildPreviewCard(false);
        attachStatusBannerPullGesture(compactPreview);
        LinearLayout.LayoutParams cpLp = matchWrap();
        cpLp.bottomMargin = dp(10);
        root.addView(compactPreview, cpLp);

        root.addView(createSectionHeader("胶囊数据项"), sectionLp(true));
        LinearLayout dataCard = createCard();
        SliderHandle sh = addSliderRow(dataCard, "胶囊最大显示上限", 6, null, p -> {
            config.capsuleMaxItems = GestureConfig.MIN_CAPSULE_ITEMS + p;
            capsuleMaxItemsValue.setText(config.capsuleMaxItems + " 项");
            updateLivePreviews();
        }, () -> {
            config.capsuleItems = GestureConfig.joinCapsuleItems(
                    GestureConfig.parseCapsuleItems(config.capsuleItems, config.capsuleMaxItems));
            saveAndBroadcast();
        });
        capsuleMaxItemsValue = sh.valueView; capsuleMaxItemsSeekBar = sh.slider;
        dataCard.addView(createDivider());
        capsuleItemsValue = addChevronRow(dataCard, "胶囊模式显示内容", this::showCapsuleItemsPicker);
        dataCard.addView(createDivider());
        addChevronRowWithSub(dataCard, "调整胶囊内显示顺序", "自定义从左到右排列", this::showCapsuleOrderDialog);
        dataCard.addView(createDivider());
        ringCenterItemValue = addChevronRow(dataCard, "圆环模式中心内容", this::showRingCenterItemPicker);
        dataCard.addView(createDivider());
        ringOuterInfoValue = addChevronRow(dataCard, "圆环外侧扩展信息", this::showRingOuterInfoPicker);
        ringOuterSideBox = new LinearLayout(this);
        ringOuterSideBox.setOrientation(LinearLayout.VERTICAL);
        ringOuterSideBox.addView(createDivider());
        ringOuterSideBox.addView(createRowTitle("环外信息位置"));
        LinearLayout outerSideRow = createRow();
        ringOuterLeftBtn = createSegButton("圆环左侧");
        ringOuterLeftBtn.setOnClickListener(v -> {
            config.ringOuterSide = GestureConfig.RING_OUTER_SIDE_LEFT;
            previewStyle = GestureConfig.STYLE_RING;
            saveAndBroadcast();
        });
        ringOuterRightBtn = createSegButton("圆环右侧");
        ringOuterRightBtn.setOnClickListener(v -> {
            config.ringOuterSide = GestureConfig.RING_OUTER_SIDE_RIGHT;
            previewStyle = GestureConfig.STYLE_RING;
            saveAndBroadcast();
        });
        addSegPair(ringOuterSideBox, outerSideRow, ringOuterLeftBtn, ringOuterRightBtn, dp(8));
        dataCard.addView(ringOuterSideBox, matchWrap());
        root.addView(dataCard, cardLp());

        root.addView(createSectionHeader("网络与信号"), sectionLp(true));
        LinearLayout netCard = createCard();
        netCard.addView(createRowTitle("移动数据显示样式"));
        LinearLayout cellBtnRow = createRow();
        cellModeIconBtn = createSegButton("流量图标");
        cellModeIconBtn.setOnClickListener(v -> {
            config.cellDisplayMode = GestureConfig.CELL_DISPLAY_ICON;
            previewPreferCellular = true;
            previewSimulateNoSim = false;
            saveAndBroadcast();
        });
        cellModeGenBtn = createSegButton("4G / 5G");
        cellModeGenBtn.setOnClickListener(v -> {
            config.cellDisplayMode = GestureConfig.CELL_DISPLAY_GEN;
            previewPreferCellular = true;
            previewSimulateNoSim = false;
            saveAndBroadcast();
        });
        addSegPair(netCard, cellBtnRow, cellModeIconBtn, cellModeGenBtn, dp(8));

        netCard.addView(createDivider());
        showWifiIconSwitch = addSwitchRow(netCard, "显示 Wi-Fi 图标", "关闭后胶囊宽度自动收窄", c -> {
            config.showWifiIcon = c;
            previewPreferCellular = false;
            saveAndBroadcast();
        });
        netCard.addView(createDivider());
        showSignalDotsSwitch = addSwitchRow(netCard, "显示信号点阵", "关闭后保留完整电量进度环", c -> {
            config.showSignalDots = c;
            previewSimulateNoSim = false;
            saveAndBroadcast();
        });
        netCard.addView(createDivider());
        singleDataSimSwitch = addSwitchRow(netCard, "仅显示上网卡信号", "双卡时仅显示当前上网卡单排", c -> {
            config.singleDataSim = c;
            previewSimulateNoSim = false;
            saveAndBroadcast();
        });
        netCard.addView(createDivider());
        noSimBottomBatterySwitch = addSwitchRow(netCard, "无卡底部显示电量%", "无 SIM 卡时在底部空位显示", c -> {
            config.noSimBottomBattery = c;
            previewSimulateNoSim = c;
            saveAndBroadcast();
        });
        root.addView(netCard, cardLp());
        return root;
    }

    // ==================== Tab 3：交互 ====================

    private LinearLayout buildInteractTabContent() {
        LinearLayout root = createTabRoot();

        root.addView(createSectionHeader("触摸手势"), sectionLp(false));
        LinearLayout gestureCard = createCard();
        tapActionValue = addChevronRow(gestureCard, "单击胶囊", () -> showActionPicker(GESTURE_TAP));
        tapTileContainer = addTileSelectorBlock(gestureCard, GESTURE_TAP);
        tapTileValue = (TextView) tapTileContainer.getTag();
        gestureCard.addView(createDivider());
        doubleTapActionValue = addChevronRow(gestureCard, "双击胶囊", () -> showActionPicker(GESTURE_DOUBLE_TAP));
        doubleTapTileContainer = addTileSelectorBlock(gestureCard, GESTURE_DOUBLE_TAP);
        doubleTapTileValue = (TextView) doubleTapTileContainer.getTag();
        gestureCard.addView(createDivider());
        longActionValue = addChevronRow(gestureCard, "长按胶囊", () -> showActionPicker(GESTURE_LONG_PRESS));
        longTileContainer = addTileSelectorBlock(gestureCard, GESTURE_LONG_PRESS);
        longTileValue = (TextView) longTileContainer.getTag();
        root.addView(gestureCard, cardLp());

        root.addView(createSectionHeader("反馈与生效区域"), sectionLp(true));
        LinearLayout feedbackCard = createCard();
        hapticSwitch = addSwitchRow(feedbackCard, "触感反馈", "触发手势时轻震动提示", c -> { config.hapticEnabled = c; saveAndBroadcast(); });
        feedbackCard.addView(createDivider());
        toastSwitch = addSwitchRow(feedbackCard, "操作提示 Toast", "执行动作后弹出简短提示", c -> { config.toastEnabled = c; saveAndBroadcast(); });
        feedbackCard.addView(createDivider());
        lockscreenSwitch = addSwitchRow(feedbackCard, "覆盖锁屏状态栏", "隐藏锁屏原生电池与信号图标", c -> { config.showOnLockscreen = c; saveAndBroadcast(); });
        feedbackCard.addView(createDivider());
        qsHeaderSwitch = addSwitchRow(feedbackCard, "覆盖下拉状态栏", "在通知与快捷设置顶栏显示胶囊", c -> { config.showOnQsHeader = c; saveAndBroadcast(); });
        feedbackCard.addView(createDivider());
        shadeGlideSwitch = addSwitchRow(feedbackCard, "下拉连贯过渡动画", "随手势在桌面与顶栏间滑行", c -> { config.shadeGlideAnim = c; saveAndBroadcast(); });
        root.addView(feedbackCard, cardLp());
        return root;
    }

    // ==================== Tab 4：设置 ====================

    private LinearLayout buildSettingsTabContent() {
        LinearLayout root = createTabRoot();

        root.addView(createSectionHeader("设备与保护"), sectionLp(false));
        LinearLayout prefCard = createCard();
        dualCellSwitch = addSwitchRow(prefCard, "双电芯功率翻倍（×2）", "双电芯读数减半时开启校正", c -> { config.dualCellBattery = c; saveAndBroadcast(); });
        prefCard.addView(createDivider());
        antiBurnInSwitch = addSwitchRow(prefCard, "防烧屏（轨道微移）", "定期微移绘制坐标降低 OLED 损耗", c -> { config.antiBurnIn = c; saveAndBroadcast(); });
        prefCard.addView(createDivider());
        hideLauncherIconSwitch = addSwitchRow(prefCard, "隐藏桌面图标", "仍可从 LSPosed 模块列表进入", c -> setLauncherIconHidden(c, true));
        prefCard.addView(createDivider());
        christmasSnowBadgeSwitch = addSwitchRow(prefCard, "状态栏圣诞小红帽", "在胶囊右上角装饰迷你小红帽", c -> { config.christmasSnowBadge = c; saveAndBroadcast(); });
        root.addView(prefCard, cardLp());

        root.addView(createSectionHeader("维护与关于"), sectionLp(true));
        LinearLayout maintCard = createCard();
        addChevronRowWithSub(maintCard, "刷新磁贴", "重新向系统界面获取磁贴列表", () -> {
            requestLiveTiles();
            Toast.makeText(this, "正在刷新快捷磁贴…", Toast.LENGTH_SHORT).show();
        });
        maintCard.addView(createDivider());
        addChevronRowWithSub(maintCard, "诊断日志与导出", "查看运行快照，支持复制或导出", this::requestAndShowDiagLog);
        maintCard.addView(createDivider());
        addChevronRowWithSub(maintCard, "视觉行为说明", "点阵规则、网络图标与着色说明", this::showVisualRulesDialog);
        maintCard.addView(createDivider());
        addChevronRowWithSub(maintCard, "恢复默认设置", "重置样式、缩放、颜色与手势", this::showResetConfirmDialog);
        maintCard.addView(createDivider());
        addAboutEntryRow(maintCard, "关于 CapsuleBar", getVersionNameLabel(),
                () -> startActivity(new Intent(this, AboutActivity.class)));
        root.addView(maintCard, cardLp());
        return root;
    }

    // ==================== 控件构造（全局零描边 surfaceContainerLow 24dp 卡片） ====================

    private LinearLayout createCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = M3EViews.M3ETheme.createNoStrokeCardBg(theme.surfaceContainerLow, dp(24));
        card.setBackground(withSnowCap(bg, dp(24)));
        int p = dp(16);
        card.setPadding(p, dp(12), p, dp(12));
        return card;
    }

    private LinearLayout createRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        return row;
    }

    private void addSegPair(LinearLayout parent, LinearLayout row, Button left, Button right, int topMarginPx) {
        LinearLayout.LayoutParams lp = matchWrap();
        lp.topMargin = topMarginPx;
        LinearLayout.LayoutParams lLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lLp.rightMargin = dp(4);
        row.addView(left, lLp);
        row.addView(right, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        parent.addView(row, lp);
    }

    private TextView createSectionHeader(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(theme.primary);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        M3EViews.M3ETheme.applyExpressiveTypeface(tv, 500, true, false);
        return tv;
    }

    private TextView createRowTitle(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(theme.onSurface);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        M3EViews.M3ETheme.applyExpressiveTypeface(tv, 500, false, false);
        return tv;
    }

    private TextView createBodyText(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(theme.onSurfaceVariant);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        tv.setLineSpacing(dp(4), 1f);
        M3EViews.M3ETheme.applyExpressiveTypeface(tv, 400, false, false);
        return tv;
    }

    private Button createTonalButton(String text) {
        Button btn = new Button(this);
        btn.setText(text);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        M3EViews.M3ETheme.applyExpressiveTypeface(btn, 600, true, false);
        M3EViews.styleTonalPillButton(btn, theme.secondaryContainer, theme.onSecondaryContainer, dp(999));
        btn.setPadding(dp(14), dp(7), dp(14), dp(7));
        btn.setMinHeight(dp(36));
        btn.setMinimumHeight(dp(36));
        return btn;
    }

    private Button createSegButton(String text) {
        Button btn = new Button(this);
        btn.setText(text);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        M3EViews.M3ETheme.applyExpressiveTypeface(btn, 500, false, false);
        btn.setPadding(dp(12), dp(9), dp(12), dp(9));
        btn.setMinHeight(dp(40));
        btn.setMinimumHeight(dp(40));
        M3EViews.attachSpringPress(btn, 0.96f);
        return btn;
    }

    private FrameLayout createIconButton(int iconType, int iconColor, int bgColor, int iconDp, String desc) {
        FrameLayout box = new FrameLayout(this);
        box.setClickable(true);
        box.setFocusable(true);
        box.setContentDescription(desc);
        if (bgColor != Color.TRANSPARENT) {
            box.setBackground(M3EViews.M3ETheme.createNoStrokeCardBg(bgColor, dp(999)));
        }
        M3EViews.VectorIconView icon = new M3EViews.VectorIconView(this, iconType, iconColor);
        box.addView(icon, new FrameLayout.LayoutParams(dp(iconDp), dp(iconDp), Gravity.CENTER));
        M3EViews.attachSpringPress(box, 0.86f);
        return box;
    }

    private View createDivider() {
        View v = new View(this);
        v.setBackgroundColor(theme.divider);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
        lp.topMargin = dp(10);
        lp.bottomMargin = dp(10);
        v.setLayoutParams(lp);
        return v;
    }

    private interface IntConsumer { void accept(int val); }
    private interface OnSwitchChange { void onChanged(boolean checked); }

    private static final class SliderHandle {
        final TextView valueView;
        final M3EViews.M3ESlider slider;
        SliderHandle(TextView valueView, M3EViews.M3ESlider slider) {
            this.valueView = valueView;
            this.slider = slider;
        }
    }

    private SliderHandle addSliderRow(LinearLayout parent, String title, int max, String subHint,
                                      IntConsumer onProgress, Runnable onStop) {
        LinearLayout row = createRow();
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(createRowTitle(title), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvVal = new TextView(this);
        tvVal.setTextColor(theme.primary);
        tvVal.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        M3EViews.M3ETheme.applyExpressiveTypeface(tvVal, 600, true, true);
        row.addView(tvVal);
        parent.addView(row, matchWrap());

        if (!TextUtils.isEmpty(subHint)) {
            TextView tvSub = createBodyText(subHint);
            tvSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            tvSub.setSingleLine(true);
            tvSub.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams subLp = matchWrap();
            subLp.topMargin = dp(2);
            parent.addView(tvSub, subLp);
        }

        // 未激活轨道严格对齐 surfaceContainerHighest
        M3EViews.M3ESlider sb = new M3EViews.M3ESlider(this, theme.primary, theme.surfaceContainerHighest);
        sb.setMax(max);
        sb.setOnChangeListener(new M3EViews.M3ESlider.OnChangeListener() {
            @Override
            public void onProgressChanged(M3EViews.M3ESlider slider, int progress, boolean fromUser) {
                if (fromUser) onProgress.accept(progress);
            }
            @Override
            public void onStopTrackingTouch(M3EViews.M3ESlider slider) { onStop.run(); }
        });
        parent.addView(sb, matchWrap());
        return new SliderHandle(tvVal, sb);
    }

    private M3EViews.M3ESwitch addSwitchRow(LinearLayout parent, String title, String desc, OnSwitchChange listener) {
        LinearLayout row = createRow();
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(2), 0, dp(2));

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        textCol.addView(createRowTitle(title));
        if (!TextUtils.isEmpty(desc)) {
            TextView tvDesc = createBodyText(desc);
            tvDesc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            tvDesc.setSingleLine(true);
            tvDesc.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams dLp = matchWrap();
            dLp.topMargin = dp(2);
            textCol.addView(tvDesc, dLp);
        }
        LinearLayout.LayoutParams tcLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tcLp.rightMargin = dp(12);
        row.addView(textCol, tcLp);

        M3EViews.M3ESwitch sw = new M3EViews.M3ESwitch(
                this, theme.primary, theme.onPrimary, theme.surfaceContainerHighest, theme.outline);
        sw.setOnCheckedChangeListener((view, isChecked) -> listener.onChanged(isChecked));
        row.addView(sw);

        row.setOnClickListener(v -> sw.toggleAnimated());
        M3EViews.attachSpringPress(row, 0.985f);
        parent.addView(row, matchWrap());
        return sw;
    }

    private TextView addChevronRow(LinearLayout parent, String title, Runnable onClick) {
        LinearLayout row = createRow();
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(4), 0, dp(4));
        row.setClickable(true);
        row.setFocusable(true);
        row.setOnClickListener(v -> onClick.run());
        M3EViews.attachSpringPress(row, 0.985f);

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        textCol.addView(createRowTitle(title));

        TextView tvValue = new TextView(this);
        tvValue.setTextColor(theme.primary);
        tvValue.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tvValue.setSingleLine(true);
        tvValue.setEllipsize(TextUtils.TruncateAt.END);
        M3EViews.M3ETheme.applyExpressiveTypeface(tvValue, 500, false, true);
        LinearLayout.LayoutParams valLp = matchWrap();
        valLp.topMargin = dp(2);
        textCol.addView(tvValue, valLp);

        LinearLayout.LayoutParams tcLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tcLp.rightMargin = dp(10);
        row.addView(textCol, tcLp);
        row.addView(new M3EViews.VectorIconView(this, M3EViews.VectorIconView.ICON_CHEVRON, theme.onSurfaceVariant),
                new LinearLayout.LayoutParams(dp(16), dp(16)));
        parent.addView(row, matchWrap());
        return tvValue;
    }

    private void addChevronRowWithSub(LinearLayout parent, String title, String subtitle, Runnable onClick) {
        LinearLayout row = createRow();
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(4), 0, dp(4));
        row.setClickable(true);
        row.setFocusable(true);
        row.setOnClickListener(v -> onClick.run());
        M3EViews.attachSpringPress(row, 0.985f);

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        textCol.addView(createRowTitle(title));
        if (!TextUtils.isEmpty(subtitle)) {
            TextView tvSub = createBodyText(subtitle);
            tvSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            tvSub.setSingleLine(true);
            tvSub.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams subLp = matchWrap();
            subLp.topMargin = dp(2);
            textCol.addView(tvSub, subLp);
        }
        LinearLayout.LayoutParams tcLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tcLp.rightMargin = dp(10);
        row.addView(textCol, tcLp);
        row.addView(new M3EViews.VectorIconView(this, M3EViews.VectorIconView.ICON_CHEVRON, theme.onSurfaceVariant),
                new LinearLayout.LayoutParams(dp(16), dp(16)));
        parent.addView(row, matchWrap());
    }

    private void addAboutEntryRow(LinearLayout parent, String title, String versionTag, Runnable onClick) {
        LinearLayout row = createRow();
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(6), 0, dp(6));
        row.setClickable(true);
        row.setFocusable(true);
        row.setOnClickListener(v -> onClick.run());
        M3EViews.attachSpringPress(row, 0.985f);

        row.addView(createRowTitle(title), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView tvVer = new TextView(this);
        tvVer.setText(versionTag);
        tvVer.setTextColor(theme.onSurfaceVariant);
        tvVer.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        M3EViews.M3ETheme.applyExpressiveTypeface(tvVer, 500, true, true);
        LinearLayout.LayoutParams vLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        vLp.rightMargin = dp(6);
        row.addView(tvVer, vLp);
        row.addView(new M3EViews.VectorIconView(this, M3EViews.VectorIconView.ICON_CHEVRON, theme.onSurfaceVariant),
                new LinearLayout.LayoutParams(dp(16), dp(16)));
        parent.addView(row, matchWrap());
    }

    private View addColorRow(LinearLayout parent, String label, Runnable onClick) {
        LinearLayout row = createRow();
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(4), 0, dp(4));
        row.setClickable(true);
        row.setFocusable(true);
        row.setOnClickListener(v -> onClick.run());
        M3EViews.attachSpringPress(row, 0.985f);

        TextView tv = createRowTitle(label);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        row.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        View swatch = new View(this);
        row.addView(swatch, new LinearLayout.LayoutParams(dp(24), dp(24)));
        parent.addView(row, matchWrap());
        return swatch;
    }

    private void setSwatchColor(View swatch, int color) {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.OVAL);
        gd.setColor(color);
        if ((color & 0x00FFFFFF) == 0xFFFFFF || Color.luminance(color) > 0.85f) {
            gd.setStroke(Math.max(1, dp(1)), M3EViews.M3ETheme.withAlpha(theme.onSurface, 0.16f));
        }
        swatch.setBackground(gd);
    }

    private LinearLayout addTileSelectorBlock(LinearLayout parent, int gestureType) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams boxLp = matchWrap();
        boxLp.topMargin = dp(8);

        TextView tvTile = createBodyText("");
        tvTile.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        LinearLayout.LayoutParams tvLp = matchWrap();
        tvLp.bottomMargin = dp(8);
        box.addView(tvTile, tvLp);

        LinearLayout btnRow = createRow();
        Button pickBtn = createTonalButton("从快捷面板选择");
        pickBtn.setOnClickListener(v -> showLiveTilePicker(gestureType));
        LinearLayout.LayoutParams b1Lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        b1Lp.rightMargin = dp(8);
        btnRow.addView(pickBtn, b1Lp);

        Button manualBtn = createTonalButton("手动填 Spec");
        manualBtn.setOnClickListener(v -> showManualTileDialog(gestureType));
        btnRow.addView(manualBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        box.addView(btnRow, matchWrap());
        box.setTag(tvTile);
        parent.addView(box, boxLp);
        return box;
    }

    // ==================== 全量 MD3E Modal Bottom Sheet 弹窗 ====================

    private void showPositionTuneSheet() {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setBackground(M3EViews.M3ETheme.createNoStrokeCardBg(theme.surfaceContainer, dp(18)));
        int p = dp(16);
        wrap.setPadding(p, dp(12), p, dp(12));

        final TextView[] valRefs = new TextView[3];
        final M3EViews.M3ESlider[] slRefs = new M3EViews.M3ESlider[3];

        Runnable onOffsetReleased = () -> onOffsetSliderReleased(slRefs[0], valRefs[0], slRefs[1], valRefs[1]);
        SliderHandle shX = addSliderRow(wrap, "水平微调 (X)", 72, "负数左移，正数右移", prog -> {
            config.offsetXdp = prog - 36;
            valRefs[0].setText(formatDpOffset(config.offsetXdp));
            updateLivePreviews();
        }, onOffsetReleased);
        valRefs[0] = shX.valueView; slRefs[0] = shX.slider;
        slRefs[0].setProgress(config.offsetXdp + 36);
        valRefs[0].setText(formatDpOffset(config.offsetXdp));

        wrap.addView(createDivider());
        SliderHandle shY = addSliderRow(wrap, "垂直微调 (Y)", 24, "负数上移，正数下移", prog -> {
            config.offsetYdp = prog - 12;
            valRefs[1].setText(formatDpOffset(config.offsetYdp));
            updateLivePreviews();
        }, onOffsetReleased);
        valRefs[1] = shY.valueView; slRefs[1] = shY.slider;
        slRefs[1].setProgress(config.offsetYdp + 12);
        valRefs[1].setText(formatDpOffset(config.offsetYdp));

        wrap.addView(createDivider());
        SliderHandle shGap = addSliderRow(wrap, "电量与网络图标间距", 16, null, prog -> {
            config.innerGapDp = prog - 8;
            valRefs[2].setText(formatDpOffset(config.innerGapDp));
            updateLivePreviews();
        }, this::saveAndBroadcast);
        valRefs[2] = shGap.valueView; slRefs[2] = shGap.slider;
        slRefs[2].setProgress(config.innerGapDp + 8);
        valRefs[2].setText(formatDpOffset(config.innerGapDp));

        M3EViews.M3EBottomSheet.showCustom(this, theme, "位置与间距微调", "拖动滑块可实时观察上方预览变化", wrap, true,
                M3EViews.M3EBottomSheet.Action.text("归零", false, () -> {
                    config.offsetXdp = 0;
                    config.offsetYdp = 0;
                    config.innerGapDp = 0;
                    slRefs[0].setProgress(36);
                    valRefs[0].setText(formatDpOffset(0));
                    slRefs[1].setProgress(12);
                    valRefs[1].setText(formatDpOffset(0));
                    slRefs[2].setProgress(8);
                    valRefs[2].setText(formatDpOffset(0));
                    saveAndBroadcast();
                }),
                M3EViews.M3EBottomSheet.Action.primary("完成", true, this::saveAndBroadcast));
    }

    private void showVisualRulesDialog() {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        String[][] rules = new String[][]{
                {"样式与点阵", "支持经典胶囊与圆环样式；5G 显示 5 颗点，4G 及其他显示 4 颗点；双卡双行（上 SIM1 下 SIM2）。"},
                {"网络图标", "Wi-Fi 在线显示 Wi-Fi 图标，移动数据时切换为双箭头或制式文字，未连接时显示暗图标。"},
                {"电量条与着色", "支持莫奈取色、Pixel 原生融合或自定义色板；内部文字随背景亮度自动反色。"},
                {"隧道网络指示", "在线时着色对应通道与信号点，并隐藏状态栏原生钥匙图标。"},
                {"生效提示", "部分开关修改后若未立即生效，可通过右上角重启 SystemUI 应用。"}
        };
        for (int i = 0; i < rules.length; i++) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackground(M3EViews.M3ETheme.createNoStrokeCardBg(theme.surfaceContainer, dp(16)));
            card.setPadding(dp(16), dp(12), dp(16), dp(12));
            TextView t = createRowTitle(rules[i][0]);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
            card.addView(t);
            TextView d = createBodyText(rules[i][1]);
            d.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.8f);
            LinearLayout.LayoutParams dlp = matchWrap();
            dlp.topMargin = dp(4);
            card.addView(d, dlp);
            LinearLayout.LayoutParams lp = matchWrap();
            if (i > 0) lp.topMargin = dp(8);
            wrap.addView(card, lp);
        }
        M3EViews.M3EBottomSheet.showCustom(this, theme, "视觉行为说明", null, wrap, true,
                M3EViews.M3EBottomSheet.Action.primary("知道了", true, null));
    }

    private void showResetConfirmDialog() {
        TextView msg = createBodyText("将重置样式、缩放、微调、颜色、数据项与手势为默认值，并恢复桌面图标。");
        M3EViews.M3EBottomSheet.showCustom(this, theme, "恢复默认设置", null, msg, false,
                M3EViews.M3EBottomSheet.Action.text("取消", true, null),
                M3EViews.M3EBottomSheet.Action.primary("恢复默认", true, () -> {
                    config.tapAction = GestureConfig.DEFAULT_TAP_ACTION;
                    config.tapTileSpec = ""; config.tapTileLabel = "";
                    config.doubleTapAction = GestureConfig.DEFAULT_DOUBLE_TAP_ACTION;
                    config.doubleTapTileSpec = ""; config.doubleTapTileLabel = "";
                    config.longAction = GestureConfig.DEFAULT_LONG_ACTION;
                    config.longTileSpec = ""; config.longTileLabel = "";
                    config.lowBattThreshold = GestureConfig.DEFAULT_LOW_BATT_THRESHOLD;
                    config.hapticEnabled = true; config.toastEnabled = true;
                    config.style = GestureConfig.STYLE_CAPSULE;
                    config.ringShapeMode = GestureConfig.RING_SHAPE_OPEN;
                    config.offsetXdp = 0; config.offsetYdp = 0;
                    config.scalePercent = 100; config.contentScalePercent = 100; config.iconScalePercent = 100;
                    config.fontWeight = GestureConfig.DEFAULT_FONT_WEIGHT;
                    config.showOnLockscreen = false; config.showOnQsHeader = false;
                    config.colorMode = GestureConfig.COLOR_MODE_MONET;
                    config.customChargeColor = GestureConfig.DEFAULT_CUSTOM_CHARGE_COLOR;
                    config.customFastChargeColor = GestureConfig.DEFAULT_CUSTOM_FAST_CHARGE_COLOR;
                    config.customLowBattColor = GestureConfig.DEFAULT_CUSTOM_LOW_BATT_COLOR;
                    config.customPowerSaveColor = GestureConfig.DEFAULT_CUSTOM_POWER_SAVE_COLOR;
                    config.customVpnColor = GestureConfig.DEFAULT_CUSTOM_VPN_COLOR;
                    config.innerGapDp = 0; config.cellDisplayMode = GestureConfig.CELL_DISPLAY_ICON;
                    config.capsuleFillEnabled = false;
                    config.capsuleFillColor = GestureConfig.DEFAULT_CAPSULE_FILL_COLOR;
                    config.capsuleFillAlpha = GestureConfig.DEFAULT_CAPSULE_FILL_ALPHA;
                    config.adaptiveWidth = true;
                    config.capsuleMaxItems = GestureConfig.DEFAULT_CAPSULE_MAX_ITEMS;
                    config.capsuleItems = GestureConfig.DEFAULT_CAPSULE_ITEMS;
                    config.ringCenterItem = GestureConfig.DEFAULT_RING_CENTER_ITEM;
                    config.ringChargeLightning = true;
                    config.ringBoltPos = GestureConfig.RING_BOLT_TOP;
                    config.ringOuterInfo = GestureConfig.RING_OUTER_INFO_NONE;
                    config.ringOuterSide = GestureConfig.RING_OUTER_SIDE_LEFT;
                    config.antiBurnIn = true; config.chargingWavyProgress = false;
                    config.capsuleSeparatorDot = true; config.shadeGlideAnim = true;
                    config.dualCellBattery = false; config.singleDataSim = false;
                    config.showWifiIcon = true; config.showSignalDots = true;
                    config.noSimBottomBattery = false; config.christmasSnowBadge = false;
                    previewStyle = config.style;
                    previewPreset = PREVIEW_NORMAL;
                    previewPreferCellular = false;
                    previewSimulateNoSim = false;
                    setLauncherIconHidden(false, false);
                    saveAndBroadcast();
                    Toast.makeText(this, "已恢复默认设置", Toast.LENGTH_SHORT).show();
                }));
    }

    private void showColorModePicker() {
        String[] labels = new String[]{"跟随系统莫奈取色", "Pixel 原生融合", "自定义颜色", "关闭强调色"};
        String[] subs = new String[]{"纯莫奈跨色相分色", "原生语义色 + 莫奈快充与 VPN", "自由指定各状态颜色", "保持纯单色外框与图标"};
        int cur = GestureConfig.COLOR_MODE_PIXEL_MONET.equals(config.colorMode) ? 1
                : (GestureConfig.COLOR_MODE_CUSTOM.equals(config.colorMode) ? 2
                : (GestureConfig.COLOR_MODE_OFF.equals(config.colorMode) ? 3 : 0));
        M3EViews.M3EBottomSheet.showSingleChoice(this, theme, "强调色模式", labels, subs, cur, w -> {
            config.colorMode = w == 1 ? GestureConfig.COLOR_MODE_PIXEL_MONET
                    : (w == 2 ? GestureConfig.COLOR_MODE_CUSTOM
                    : (w == 3 ? GestureConfig.COLOR_MODE_OFF : GestureConfig.COLOR_MODE_MONET));
            saveAndBroadcast();
        });
    }

    private void showPaletteSheet(String title, int[] palette, int currentColor, String hint, boolean allowAlpha, IntConsumer onPicked) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);

        final int[] selectedCol = new int[]{currentColor};
        final View[] dots = new View[palette.length];
        final EditText hexInput = new EditText(this);
        M3EViews.M3ETheme.styleFilledInput(hexInput, theme, getResources().getDisplayMetrics().density);
        hexInput.setHint(hint);
        hexInput.setSingleLine(true);
        hexInput.setText(String.format("#%06X", (0xFFFFFF & currentColor)));

        final Runnable refreshDots = () -> {
            for (int i = 0; i < palette.length; i++) {
                boolean isMatch = (palette[i] & 0x00FFFFFF) == (selectedCol[0] & 0x00FFFFFF);
                GradientDrawable gd = new GradientDrawable();
                gd.setShape(GradientDrawable.OVAL);
                gd.setColor(palette[i]);
                if (isMatch) {
                    gd.setStroke(dp(3), theme.primary);
                } else if ((palette[i] & 0x00FFFFFF) == 0xFFFFFF || Color.luminance(palette[i]) > 0.85f) {
                    gd.setStroke(Math.max(1, dp(1)), M3EViews.M3ETheme.withAlpha(theme.onSurface, 0.16f));
                }
                dots[i].setBackground(gd);
            }
        };

        for (int rowIdx = 0; rowIdx < 2; rowIdx++) {
            LinearLayout row = createRow();
            row.setGravity(Gravity.CENTER_HORIZONTAL);
            LinearLayout.LayoutParams rLp = matchWrap();
            rLp.bottomMargin = dp(12);
            for (int j = 0; j < 5; j++) {
                final int idx = rowIdx * 5 + j;
                final int col = palette[idx];
                View dot = new View(this);
                dots[idx] = dot;
                LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(dp(42), dp(42));
                dLp.leftMargin = dp(6);
                dLp.rightMargin = dp(6);
                dot.setOnClickListener(v -> {
                    v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    selectedCol[0] = col;
                    hexInput.setText(String.format("#%06X", (0xFFFFFF & col)));
                    refreshDots.run();
                });
                M3EViews.attachSpringPress(dot, 0.86f);
                row.addView(dot, dLp);
            }
            wrap.addView(row, rLp);
        }
        refreshDots.run();

        LinearLayout.LayoutParams hexLp = matchWrap();
        hexLp.topMargin = dp(4);
        wrap.addView(hexInput, hexLp);

        final M3EViews.M3EBottomSheet[] ref = new M3EViews.M3EBottomSheet[1];
        ref[0] = M3EViews.M3EBottomSheet.showCustom(this, theme, title, "选择预设色点或输入 HEX 色值", wrap, false,
                M3EViews.M3EBottomSheet.Action.text("取消", true, null),
                M3EViews.M3EBottomSheet.Action.primary("确定", false, () -> {
                    try {
                        String raw = hexInput.getText().toString().trim();
                        if (!raw.startsWith("#")) raw = "#" + raw;
                        if (raw.length() != 7 && raw.length() != 9) throw new IllegalArgumentException("hex");
                        int parsed = Color.parseColor(raw);
                        if (allowAlpha) {
                            if (raw.length() == 9) {
                                config.capsuleFillAlpha = GestureConfig.clampFillAlpha(Math.round(Color.alpha(parsed) * 100f / 255f));
                            } else if ((selectedCol[0] & 0x00FFFFFF) == (parsed & 0x00FFFFFF)) {
                                parsed = selectedCol[0];
                            }
                            onPicked.accept(parsed);
                        } else {
                            onPicked.accept(parsed | 0xFF000000);
                        }
                        if (ref[0] != null) ref[0].dismiss();
                    } catch (Throwable t) {
                        Toast.makeText(this, "颜色格式无效", Toast.LENGTH_SHORT).show();
                    }
                }));
    }

    private void showColorPicker(String title, int currentColor, IntConsumer onPicked) {
        showPaletteSheet(title, PRESET_COLORS, currentColor, "#RRGGBB，例如 #4285F4", false, onPicked);
    }

    private void showFillColorPicker(String title, int currentColor, IntConsumer onPicked) {
        showPaletteSheet(title, PRESET_FILL_COLORS, currentColor, "#RRGGBB 或 #AARRGGBB", true, onPicked);
    }

    private void showManualThresholdDialog() {
        EditText input = new EditText(this);
        M3EViews.M3ETheme.styleFilledInput(input, theme, getResources().getDisplayMetrics().density);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setHint("0 ~ 50（0 表示关闭）");
        input.setText(String.valueOf(config.lowBattThreshold));
        input.setSingleLine(true);

        M3EViews.M3EBottomSheet.showCustom(this, theme, "低电量红条阈值 (%)", "输入 0 ~ 50 之间的整数", input, false,
                M3EViews.M3EBottomSheet.Action.text("取消", true, null),
                M3EViews.M3EBottomSheet.Action.primary("确定", true, () -> {
                    try {
                        config.lowBattThreshold = GestureConfig.clampThreshold(Integer.parseInt(input.getText().toString().trim()));
                        saveAndBroadcast();
                    } catch (Throwable ignored) {}
                }));
    }

    private void showActionPicker(int gestureType) {
        String current = gestureType == GESTURE_TAP ? config.tapAction
                : (gestureType == GESTURE_DOUBLE_TAP ? config.doubleTapAction : config.longAction);
        int checked = GestureConfig.getActionIndex(current);
        String title = gestureType == GESTURE_TAP ? "单击胶囊动作"
                : (gestureType == GESTURE_DOUBLE_TAP ? "双击胶囊动作" : "长按胶囊动作");
        M3EViews.M3EBottomSheet.showSingleChoice(this, theme, title, GestureConfig.ACTION_LABELS, null, checked, which -> {
            String selected = GestureConfig.ACTION_VALUES[which];
            if (gestureType == GESTURE_TAP) config.tapAction = selected;
            else if (gestureType == GESTURE_DOUBLE_TAP) config.doubleTapAction = selected;
            else config.longAction = selected;
            saveAndBroadcast();
            if (GestureConfig.ACTION_QS_TILE.equals(selected)) {
                requestLiveTiles();
                String curSpec = gestureType == GESTURE_TAP ? config.tapTileSpec
                        : (gestureType == GESTURE_DOUBLE_TAP ? config.doubleTapTileSpec : config.longTileSpec);
                if (TextUtils.isEmpty(curSpec)) showLiveTilePicker(gestureType);
            }
        });
    }

    private void showLiveTilePicker(int gestureType) {
        if (liveTileSpecs.isEmpty()) {
            requestLiveTiles();
            TextView msg = createBodyText("请确认模块已在 LSPosed 勾选「系统界面」并下拉一次控制中心，或先手动填写 Spec。");
            M3EViews.M3EBottomSheet.showCustom(this, theme, "暂未拉取到快捷磁贴", null, msg, false,
                    M3EViews.M3EBottomSheet.Action.text("取消", true, null),
                    M3EViews.M3EBottomSheet.Action.tonal("重试拉取", true, this::requestLiveTiles),
                    M3EViews.M3EBottomSheet.Action.primary("手动输入", true, () -> showManualTileDialog(gestureType)));
            return;
        }

        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        String curSpec = gestureType == GESTURE_TAP ? config.tapTileSpec
                : (gestureType == GESTURE_DOUBLE_TAP ? config.doubleTapTileSpec : config.longTileSpec);

        final M3EViews.M3EBottomSheet[] ref = new M3EViews.M3EBottomSheet[1];
        for (int i = 0; i < liveTileSpecs.size(); i++) {
            String spec = liveTileSpecs.get(i);
            String label = liveTileLabels.get(i);
            LinearLayout row = M3EViews.M3EBottomSheet.buildOptionCard(
                    this, theme, label, spec, spec.equals(curSpec), false, null);
            row.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                if (gestureType == GESTURE_TAP) { config.tapTileSpec = spec; config.tapTileLabel = label; }
                else if (gestureType == GESTURE_DOUBLE_TAP) { config.doubleTapTileSpec = spec; config.doubleTapTileLabel = label; }
                else { config.longTileSpec = spec; config.longTileLabel = label; }
                saveAndBroadcast();
                Toast.makeText(this, "已绑定：" + label, Toast.LENGTH_SHORT).show();
                if (ref[0] != null) ref[0].dismiss();
            });
            LinearLayout.LayoutParams lp = matchWrap();
            if (i > 0) lp.topMargin = dp(8);
            list.addView(row, lp);
        }

        ref[0] = M3EViews.M3EBottomSheet.showCustom(
                this, theme, "选择快捷磁贴", "共获取 " + liveTileSpecs.size() + " 个可用磁贴", list, true,
                M3EViews.M3EBottomSheet.Action.text("取消", true, null),
                M3EViews.M3EBottomSheet.Action.tonal("手动填 Spec", true, () -> showManualTileDialog(gestureType)));
    }

    private void showManualTileDialog(int gestureType) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);

        EditText input = new EditText(this);
        M3EViews.M3ETheme.styleFilledInput(input, theme, getResources().getDisplayMetrics().density);
        input.setHint("如 wifi、flashlight 或 custom(包名/.服务名)");
        input.setText(gestureType == GESTURE_TAP ? config.tapTileSpec
                : (gestureType == GESTURE_DOUBLE_TAP ? config.doubleTapTileSpec : config.longTileSpec));
        input.setSingleLine(true);
        wrap.addView(input, matchWrap());

        TextView tip = createBodyText("支持系统磁贴 spec、第三方 custom(包名/.TileService)、类名或显示名称。");
        tip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        LinearLayout.LayoutParams tLp = matchWrap();
        tLp.topMargin = dp(8);
        wrap.addView(tip, tLp);

        M3EViews.M3EBottomSheet.showCustom(this, theme, "手动填写磁贴标识", null, wrap, false,
                M3EViews.M3EBottomSheet.Action.text("取消", true, null),
                M3EViews.M3EBottomSheet.Action.primary("保存", true, () -> {
                    String spec = input.getText().toString().trim();
                    if (gestureType == GESTURE_TAP) { config.tapTileSpec = spec; config.tapTileLabel = spec; }
                    else if (gestureType == GESTURE_DOUBLE_TAP) { config.doubleTapTileSpec = spec; config.doubleTapTileLabel = spec; }
                    else { config.longTileSpec = spec; config.longTileLabel = spec; }
                    saveAndBroadcast();
                }));
    }

    private void showCapsuleOrderDialog() {
        final List<String> order = new ArrayList<>(GestureConfig.parseCapsuleItems(config.capsuleItems, config.capsuleMaxItems));
        final LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);

        final Runnable[] rebuild = new Runnable[1];
        rebuild[0] = () -> {
            list.removeAllViews();
            for (int i = 0; i < order.size(); i++) {
                final int idx = i;
                String id = order.get(i);

                LinearLayout card = createRow();
                card.setGravity(Gravity.CENTER_VERTICAL);
                card.setBackground(M3EViews.M3ETheme.createNoStrokeCardBg(theme.surfaceContainer, dp(16)));
                card.setPadding(dp(14), dp(10), dp(10), dp(10));

                TextView badge = new TextView(this);
                badge.setText(String.valueOf(idx + 1));
                badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                badge.setTextColor(theme.onSecondaryContainer);
                badge.setGravity(Gravity.CENTER);
                badge.setBackground(ovalBg(theme.secondaryContainer));
                M3EViews.M3ETheme.applyExpressiveTypeface(badge, 600, true, true);
                LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(dp(24), dp(24));
                bLp.rightMargin = dp(10);
                card.addView(badge, bLp);

                TextView tv = createRowTitle(GestureConfig.getSlotLabel(id));
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
                card.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                FrameLayout up = createIconButton(M3EViews.VectorIconView.ICON_ARROW_UP,
                        theme.onSecondaryContainer, theme.secondaryContainer, 16, "上移");
                up.setEnabled(idx > 0);
                up.setAlpha(idx > 0 ? 1f : 0.30f);
                up.setOnClickListener(v -> {
                    if (idx > 0) {
                        v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                        Collections.swap(order, idx, idx - 1);
                        rebuild[0].run();
                    }
                });
                LinearLayout.LayoutParams uLp = new LinearLayout.LayoutParams(dp(36), dp(36));
                uLp.rightMargin = dp(6);
                card.addView(up, uLp);

                FrameLayout dn = createIconButton(M3EViews.VectorIconView.ICON_ARROW_DOWN,
                        theme.onSecondaryContainer, theme.secondaryContainer, 16, "下移");
                dn.setEnabled(idx < order.size() - 1);
                dn.setAlpha(idx < order.size() - 1 ? 1f : 0.30f);
                dn.setOnClickListener(v -> {
                    if (idx < order.size() - 1) {
                        v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                        Collections.swap(order, idx, idx + 1);
                        rebuild[0].run();
                    }
                });
                card.addView(dn, new LinearLayout.LayoutParams(dp(36), dp(36)));

                LinearLayout.LayoutParams cLp = matchWrap();
                if (i > 0) cLp.topMargin = dp(8);
                list.addView(card, cLp);
            }
        };
        rebuild[0].run();

        M3EViews.M3EBottomSheet.showCustom(this, theme, "调整显示顺序", "点击上下箭头调整从左到右排列", list, true,
                M3EViews.M3EBottomSheet.Action.text("取消", true, null),
                M3EViews.M3EBottomSheet.Action.primary("保存", true, () -> {
                    config.capsuleItems = GestureConfig.joinCapsuleItems(order);
                    saveAndBroadcast();
                }));
    }

    private void showCapsuleItemsPicker() {
        final int maxLimit = GestureConfig.clampMaxItems(config.capsuleMaxItems);
        final List<String> current = GestureConfig.parseCapsuleItems(config.capsuleItems, maxLimit);
        final boolean[] initial = new boolean[GestureConfig.SLOT_VALUES.length];
        for (int i = 0; i < GestureConfig.SLOT_VALUES.length; i++) {
            initial[i] = current.contains(GestureConfig.SLOT_VALUES[i]);
        }

        final M3EViews.M3EBottomSheet[] ref = new M3EViews.M3EBottomSheet[1];
        ref[0] = M3EViews.M3EBottomSheet.showMultiChoice(
                this,
                theme,
                "胶囊显示内容",
                arr -> {
                    int cnt = 0;
                    for (boolean b : arr) if (b) cnt++;
                    return "已选 " + cnt + " / " + maxLimit + " 项（最少 " + GestureConfig.MIN_CAPSULE_ITEMS + " 项）";
                },
                GestureConfig.SLOT_LABELS,
                initial,
                checked -> {
                    List<String> selected = new ArrayList<>();
                    for (String prev : current) {
                        int idx = GestureConfig.getSlotIndex(prev);
                        if (idx >= 0 && checked[idx] && !selected.contains(prev)) selected.add(prev);
                    }
                    for (int i = 0; i < GestureConfig.SLOT_VALUES.length; i++) {
                        String id = GestureConfig.SLOT_VALUES[i];
                        if (checked[i] && !selected.contains(id)) selected.add(id);
                    }
                    if (selected.size() < GestureConfig.MIN_CAPSULE_ITEMS) {
                        Toast.makeText(this, "最少需保留 " + GestureConfig.MIN_CAPSULE_ITEMS + " 项", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (selected.size() > maxLimit) {
                        Toast.makeText(this, "最多选择 " + maxLimit + " 项", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    config.capsuleItems = GestureConfig.joinCapsuleItems(selected);
                    saveAndBroadcast();
                    if (ref[0] != null) ref[0].dismiss();
                });
    }

    private void showRingCenterItemPicker() {
        int n = GestureConfig.SLOT_VALUES.length;
        String[] labels = new String[n + 1];
        String[] values = new String[n + 1];
        int checked = 0;
        for (int i = 0; i < n; i++) {
            labels[i] = GestureConfig.SLOT_LABELS[i];
            values[i] = GestureConfig.SLOT_VALUES[i];
            if (values[i].equals(config.ringCenterItem)) checked = i;
        }
        labels[n] = "不显示（留空）";
        values[n] = GestureConfig.SLOT_NONE;
        if (GestureConfig.SLOT_NONE.equals(config.ringCenterItem)) checked = n;

        M3EViews.M3EBottomSheet.showSingleChoice(this, theme, "圆环中心内容", labels, null, checked, which -> {
            config.ringCenterItem = values[which];
            saveAndBroadcast();
        });
    }

    private void showRingBoltPosPicker() {
        int cur = GestureConfig.getRingBoltPosIndex(config.ringBoltPos);
        M3EViews.M3EBottomSheet.showSingleChoice(this, theme, "圆环充电闪电位置",
                GestureConfig.RING_BOLT_POS_LABELS, null, cur, which -> {
                    config.ringBoltPos = GestureConfig.RING_BOLT_POS_VALUES[which];
                    previewStyle = GestureConfig.STYLE_RING;
                    previewPreset = PREVIEW_CHARGING;
                    saveAndBroadcast();
                });
    }

    private void showRingOuterInfoPicker() {
        int cur = GestureConfig.getRingOuterInfoIndex(config.ringOuterInfo);
        M3EViews.M3EBottomSheet.showSingleChoice(this, theme, "圆环外侧扩展信息",
                GestureConfig.RING_OUTER_INFO_LABELS, null, cur, which -> {
                    config.ringOuterInfo = GestureConfig.RING_OUTER_INFO_VALUES[which];
                    previewStyle = GestureConfig.STYLE_RING;
                    saveAndBroadcast();
                });
    }

    // ==================== 桌面图标切换 ====================

    private boolean isLauncherIconHidden() {
        try {
            ComponentName alias = new ComponentName(this, GestureConfig.MODULE_PKG + ".LauncherAlias");
            return getPackageManager().getComponentEnabledSetting(alias)
                    == PackageManager.COMPONENT_ENABLED_STATE_DISABLED;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private void setLauncherIconHidden(boolean hide, boolean showToast) {
        try {
            ComponentName alias = new ComponentName(this, GestureConfig.MODULE_PKG + ".LauncherAlias");
            int newState = hide
                    ? PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                    : PackageManager.COMPONENT_ENABLED_STATE_ENABLED;
            getPackageManager().setComponentEnabledSetting(alias, newState, PackageManager.DONT_KILL_APP);
            prefs.edit().putBoolean(GestureConfig.KEY_HIDE_LAUNCHER_ICON, hide).apply();
            if (showToast) Toast.makeText(this, hide ? "已隐藏桌面图标" : "已恢复桌面图标", Toast.LENGTH_SHORT).show();
        } catch (Throwable t) {
            if (showToast) Toast.makeText(this, "切换桌面图标失败：" + t.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    // ==================== 状态刷新 ====================

    /** 展开的子区域若落入底部悬浮导航栏遮挡区，自动平滑向下微滚露出完整控件。 */
    private void ensureViewVisibleAboveNav(ScrollView sv, View target) {
        if (sv == null || target == null || target.getVisibility() != View.VISIBLE) return;
        sv.post(() -> {
            View contentRoot = sv.getChildAt(0);
            if (contentRoot == null) return;
            int topInContent = 0;
            View cur = target;
            while (cur != null && cur != contentRoot) {
                topInContent += cur.getTop();
                if (cur.getParent() instanceof View) cur = (View) cur.getParent();
                else break;
            }
            int targetBottom = topInContent + target.getHeight() + dp(14);
            int visibleSafeBottom = sv.getScrollY() + sv.getHeight() - sv.getPaddingBottom();
            if (targetBottom > visibleSafeBottom) {
                sv.smoothScrollBy(0, targetBottom - visibleSafeBottom);
            }
        });
    }

    private void refreshUi() {
        float segOuter = dp(999);
        float segInner = dp(10);

        boolean isRing = GestureConfig.STYLE_RING.equals(config.style);
        styleCapsuleBtn.setText(isRing ? "经典胶囊" : "✓ 经典胶囊");
        styleRingBtn.setText(isRing ? "✓ 圆环样式" : "圆环样式");
        M3EViews.styleSegmentedButton(styleCapsuleBtn, !isRing, true,
                theme.primary, theme.onPrimary, theme.surfaceContainerHigh, theme.onSurface, segOuter, segInner);
        M3EViews.styleSegmentedButton(styleRingBtn, isRing, false,
                theme.primary, theme.onPrimary, theme.surfaceContainerHigh, theme.onSurface, segOuter, segInner);

        M3EViews.setExpandableVisibility(ringStyleOptionsBox, isRing, uiInitialized, null);
        boolean isRound = GestureConfig.RING_SHAPE_ROUND.equals(config.ringShapeMode);
        ringShapeOpenBtn.setText(isRound ? "开放圆环" : "✓ 开放圆环");
        ringShapeRoundBtn.setText(isRound ? "✓ 完整正圆" : "完整正圆");
        M3EViews.styleSegmentedButton(ringShapeOpenBtn, !isRound, true,
                theme.primary, theme.onPrimary, theme.surfaceContainerHigh, theme.onSurface, segOuter, segInner);
        M3EViews.styleSegmentedButton(ringShapeRoundBtn, isRound, false,
                theme.primary, theme.onPrimary, theme.surfaceContainerHigh, theme.onSurface, segOuter, segInner);
        ringChargeLightningSwitch.setChecked(config.ringChargeLightning);
        ringBoltPosValue.setText(GestureConfig.getRingBoltPosLabel(config.ringBoltPos));
        M3EViews.setExpandableVisibility(ringBoltPosBox, config.ringChargeLightning, uiInitialized, null);

        adaptiveWidthSwitch.setChecked(config.adaptiveWidth);
        separatorDotSwitch.setChecked(config.capsuleSeparatorDot);
        wavyChargeSwitch.setChecked(config.chargingWavyProgress);

        scaleSeekBar.setProgress(config.scalePercent - 60);
        scaleValue.setText(config.scalePercent + "%");
        iconScaleSeekBar.setProgress(GestureConfig.clampContentScale(config.iconScalePercent) - 70);
        iconScaleValue.setText(config.iconScalePercent + "%");
        contentScaleSeekBar.setProgress(GestureConfig.clampContentScale(config.contentScalePercent) - 70);
        contentScaleValue.setText(config.contentScalePercent + "%");
        fontWeightSeekBar.setProgress((GestureConfig.clampFontWeight(config.fontWeight) - 400) / 100);
        fontWeightValue.setText(formatFontWeight(config.fontWeight));
        positionTuneValue.setText("X " + formatDpOffset(config.offsetXdp)
                + " · Y " + formatDpOffset(config.offsetYdp)
                + " · 间距 " + formatDpOffset(config.innerGapDp));

        boolean pixelMonet = GestureConfig.COLOR_MODE_PIXEL_MONET.equals(config.colorMode);
        boolean customCol = GestureConfig.COLOR_MODE_CUSTOM.equals(config.colorMode);
        boolean offCol = GestureConfig.COLOR_MODE_OFF.equals(config.colorMode);
        colorModeValue.setText(pixelMonet ? "Pixel 原生融合"
                : (customCol ? "自定义颜色" : (offCol ? "关闭强调色（纯单色）" : "跟随系统莫奈取色")));
        M3EViews.setExpandableVisibility(customColorBox, customCol, uiInitialized,
                () -> ensureViewVisibleAboveNav(tabScrolls[TAB_STYLE], customColorBox));
        setSwatchColor(chargeSwatch, config.customChargeColor);
        setSwatchColor(fastChargeSwatch, config.customFastChargeColor);
        setSwatchColor(lowBattSwatch, config.customLowBattColor);
        setSwatchColor(powerSaveSwatch, config.customPowerSaveColor);
        setSwatchColor(vpnSwatch, config.customVpnColor);

        capsuleFillSwitch.setChecked(config.capsuleFillEnabled);
        M3EViews.setExpandableVisibility(capsuleFillColorBox, config.capsuleFillEnabled, uiInitialized,
                () -> ensureViewVisibleAboveNav(tabScrolls[TAB_STYLE], capsuleFillColorBox));
        fillAlphaSeekBar.setProgress(config.capsuleFillAlpha);
        fillAlphaValue.setText(config.capsuleFillAlpha + "%");
        setSwatchColor(capsuleFillSwatch, Color.argb(
                Math.max(40, Math.round(255f * (config.capsuleFillAlpha / 100f))),
                Color.red(config.capsuleFillColor),
                Color.green(config.capsuleFillColor),
                Color.blue(config.capsuleFillColor)));

        lowBattSeekBar.setProgress(config.lowBattThreshold);
        lowBattValue.setText(formatThreshold(config.lowBattThreshold));

        capsuleMaxItemsSeekBar.setProgress(GestureConfig.clampMaxItems(config.capsuleMaxItems) - GestureConfig.MIN_CAPSULE_ITEMS);
        capsuleMaxItemsValue.setText(config.capsuleMaxItems + " 项");
        capsuleItemsValue.setText(GestureConfig.formatCapsuleItemsSummary(config.capsuleItems, config.capsuleMaxItems));
        ringCenterItemValue.setText(GestureConfig.getSlotLabel(config.ringCenterItem));
        ringOuterInfoValue.setText(GestureConfig.getRingOuterInfoLabel(config.ringOuterInfo));
        boolean hasOuterInfo = config.ringOuterInfo != null && !GestureConfig.RING_OUTER_INFO_NONE.equals(config.ringOuterInfo);
        M3EViews.setExpandableVisibility(ringOuterSideBox, hasOuterInfo, uiInitialized, null);
        boolean outerRight = GestureConfig.RING_OUTER_SIDE_RIGHT.equals(config.ringOuterSide);
        ringOuterLeftBtn.setText(outerRight ? "圆环左侧" : "✓ 圆环左侧");
        ringOuterRightBtn.setText(outerRight ? "✓ 圆环右侧" : "圆环右侧");
        M3EViews.styleSegmentedButton(ringOuterLeftBtn, !outerRight, true,
                theme.primary, theme.onPrimary, theme.surfaceContainerHigh, theme.onSurface, segOuter, segInner);
        M3EViews.styleSegmentedButton(ringOuterRightBtn, outerRight, false,
                theme.primary, theme.onPrimary, theme.surfaceContainerHigh, theme.onSurface, segOuter, segInner);

        boolean useGen = GestureConfig.CELL_DISPLAY_GEN.equals(config.cellDisplayMode);
        cellModeIconBtn.setText(useGen ? "流量图标" : "✓ 流量图标");
        cellModeGenBtn.setText(useGen ? "✓ 4G / 5G" : "4G / 5G");
        M3EViews.styleSegmentedButton(cellModeIconBtn, !useGen, true,
                theme.primary, theme.onPrimary, theme.surfaceContainerHigh, theme.onSurface, segOuter, segInner);
        M3EViews.styleSegmentedButton(cellModeGenBtn, useGen, false,
                theme.primary, theme.onPrimary, theme.surfaceContainerHigh, theme.onSurface, segOuter, segInner);

        showWifiIconSwitch.setChecked(config.showWifiIcon);
        showSignalDotsSwitch.setChecked(config.showSignalDots);
        singleDataSimSwitch.setChecked(config.singleDataSim);
        noSimBottomBatterySwitch.setChecked(config.noSimBottomBattery);

        lockscreenSwitch.setChecked(config.showOnLockscreen);
        qsHeaderSwitch.setChecked(config.showOnQsHeader);
        shadeGlideSwitch.setChecked(config.shadeGlideAnim);
        antiBurnInSwitch.setChecked(config.antiBurnIn);

        tapActionValue.setText(GestureConfig.getActionLabel(config.tapAction));
        M3EViews.setExpandableVisibility(tapTileContainer, GestureConfig.ACTION_QS_TILE.equals(config.tapAction),
                uiInitialized, () -> ensureViewVisibleAboveNav(tabScrolls[TAB_INTERACT], tapTileContainer));
        tapTileValue.setText(formatTileDisplay(config.tapTileLabel, config.tapTileSpec));

        doubleTapActionValue.setText(GestureConfig.getActionLabel(config.doubleTapAction));
        M3EViews.setExpandableVisibility(doubleTapTileContainer, GestureConfig.ACTION_QS_TILE.equals(config.doubleTapAction),
                uiInitialized, () -> ensureViewVisibleAboveNav(tabScrolls[TAB_INTERACT], doubleTapTileContainer));
        doubleTapTileValue.setText(formatTileDisplay(config.doubleTapTileLabel, config.doubleTapTileSpec));

        longActionValue.setText(GestureConfig.getActionLabel(config.longAction));
        M3EViews.setExpandableVisibility(longTileContainer, GestureConfig.ACTION_QS_TILE.equals(config.longAction),
                uiInitialized, () -> ensureViewVisibleAboveNav(tabScrolls[TAB_INTERACT], longTileContainer));
        longTileValue.setText(formatTileDisplay(config.longTileLabel, config.longTileSpec));

        hapticSwitch.setChecked(config.hapticEnabled);
        toastSwitch.setChecked(config.toastEnabled);
        dualCellSwitch.setChecked(config.dualCellBattery);
        hideLauncherIconSwitch.setChecked(isLauncherIconHidden());
        christmasSnowBadgeSwitch.setChecked(config.christmasSnowBadge);

        updateStatusArea();
        updateLivePreviews();
    }

    private void updateStatusArea() {
        boolean healthy = tilesLoaded && !liveTileSpecs.isEmpty();
        if (healthy) {
            statusCompactRow.setVisibility(View.VISIBLE);
            statusAlertBanner.setVisibility(View.GONE);
            statusCompactText.setText("已连接 · " + liveTileSpecs.size() + " 个磁贴");
        } else {
            statusCompactRow.setVisibility(View.GONE);
            statusAlertBanner.setVisibility(View.VISIBLE);
            statusAlertText.setText(tilesLoaded
                    ? "已连接但磁贴为空，请下拉控制中心后刷新"
                    : "等待 SystemUI 响应，请检查模块激活状态");
        }
    }

    private String formatDpOffset(int v) { return (v > 0 ? "+" : "") + v + " dp"; }
    private String formatThreshold(int v) { return v <= 0 ? "已关闭" : (v + "%"); }

    private String formatFontWeight(int w) {
        int cw = GestureConfig.clampFontWeight(w);
        if (cw <= 400) return "400 常规";
        if (cw == 500) return "500 中等";
        if (cw == 600) return "600 半粗";
        if (cw == 700) return "700 粗体";
        if (cw == 800) return "800 特粗";
        return "900 极粗";
    }

    private String formatTileDisplay(String label, String spec) {
        if (TextUtils.isEmpty(spec)) return "当前磁贴：未设置";
        if (!TextUtils.isEmpty(label) && !label.equals(spec)) return "当前磁贴：" + label + " [" + spec + "]";
        return "当前磁贴：" + spec;
    }

    private GradientDrawable ovalBg(int color) {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.OVAL);
        gd.setColor(color);
        return gd;
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private LinearLayout.LayoutParams cardLp() {
        LinearLayout.LayoutParams lp = matchWrap();
        lp.bottomMargin = dp(10);
        return lp;
    }

    private LinearLayout.LayoutParams sectionLp(boolean withTopGap) {
        LinearLayout.LayoutParams lp = matchWrap();
        lp.topMargin = withTopGap ? dp(10) : dp(2);
        lp.bottomMargin = dp(8);
        lp.leftMargin = dp(4);
        return lp;
    }

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics()));
    }

    // ==================== 圣诞特别版 5 彩蛋、卡片积雪与顶部彩灯 ====================

    private boolean isChristmasEventActive() {
        Calendar cal = Calendar.getInstance();
        int month = cal.get(Calendar.MONTH);
        int day = cal.get(Calendar.DAY_OF_MONTH);
        return month == Calendar.DECEMBER && (day == 24 || day == 25);
    }

    private boolean isEggDiscovered(int idx) {
        return prefs != null && prefs.getBoolean(KEY_XMAS_EGG_PREFIX + idx, false);
    }

    private boolean canTriggerEgg(int idx) {
        return isChristmasEventActive() || isEggDiscovered(idx);
    }

    private boolean isSnowFeatureAvailable() {
        return isChristmasEventActive() || isEggDiscovered(2);
    }

    private boolean isSnowEffective() {
        return isSnowFeatureAvailable() && xmasSnowEnabled;
    }

    private boolean isLightsFeatureAvailable() {
        return isChristmasEventActive() || isEggDiscovered(5);
    }

    private boolean isLightsEffective() {
        return isLightsFeatureAvailable() && xmasLightsOn;
    }

    private boolean isHatFeatureAvailable() {
        return isChristmasEventActive() || isEggDiscovered(5) || config.christmasSnowBadge;
    }

    private boolean hasAnyUnlockedLocalXmasFeature() {
        return getDiscoveredEggCount() > 0 || config.christmasSnowBadge;
    }

    private boolean markEggDiscovered(int idx) {
        if (!isChristmasEventActive()) {
            updateXmasCornerPill();
            return false;
        }
        int before = getDiscoveredEggCount();
        if (prefs != null) {
            prefs.edit().putBoolean(KEY_XMAS_EGG_PREFIX + idx, true).apply();
        }
        int after = getDiscoveredEggCount();
        updateXmasCornerPill();
        return before < 5 && after >= 5;
    }

    private int getDiscoveredEggCount() {
        int count = 0;
        for (int i = 1; i <= 5; i++) {
            if (isEggDiscovered(i)) count++;
        }
        return count;
    }

    private void updateXmasCornerPill() {
        if (xmasCornerPill == null) return;
        boolean active = isChristmasEventActive();
        int found = getDiscoveredEggCount();
        if (!active && !hasAnyUnlockedLocalXmasFeature()) {
            xmasCornerPill.setVisibility(View.GONE);
            return;
        }
        xmasCornerPill.setVisibility(View.VISIBLE);
        if (active) {
            xmasCornerPill.setText(found >= 5 ? "🎄 5/5 ✨" : ("🎄 " + found + "/5"));
        } else {
            xmasCornerPill.setText("🎄 已留存");
        }
    }

    private void openFinalChristmasEgg() {
        if (!isChristmasEventActive()) return;
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(XMAS_FINAL_EGG_URL));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } catch (Throwable t) {
            Toast.makeText(this, "无法打开浏览器，请手动访问最终彩蛋链接", Toast.LENGTH_SHORT).show();
        }
    }

    private void showFinalChristmasEggCountdownDialog() {
        if (!isChristmasEventActive() || isFinishing() || isDestroyed()) return;
        if (finalEggCountdownTimer != null) {
            finalEggCountdownTimer.cancel();
            finalEggCountdownTimer = null;
        }
        final boolean[] cancelled = new boolean[]{false};
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("🎄 5/5 全部彩蛋已集齐！")
                .setMessage("恭喜你触发了全部 5 个圣诞彩蛋！\n\n即将跳转浏览器开启最终彩蛋（3 秒后自动跳转）...")
                .setPositiveButton("立即前往", (d, w) -> {
                    cancelled[0] = true;
                    if (finalEggCountdownTimer != null) {
                        finalEggCountdownTimer.cancel();
                        finalEggCountdownTimer = null;
                    }
                    openFinalChristmasEgg();
                })
                .setNegativeButton("暂不跳转", (d, w) -> {
                    cancelled[0] = true;
                    if (finalEggCountdownTimer != null) {
                        finalEggCountdownTimer.cancel();
                        finalEggCountdownTimer = null;
                    }
                })
                .create();
        dialog.setOnDismissListener(d -> {
            cancelled[0] = true;
            if (finalEggCountdownTimer != null) {
                finalEggCountdownTimer.cancel();
                finalEggCountdownTimer = null;
            }
        });
        dialog.show();
        finalEggCountdownTimer = new CountDownTimer(3000L, 1000L) {
            @Override
            public void onTick(long millisUntilFinished) {
                if (cancelled[0] || !dialog.isShowing()) return;
                long sec = Math.max(1L, (millisUntilFinished + 999L) / 1000L);
                dialog.setMessage("恭喜你触发了全部 5 个圣诞彩蛋！\n\n即将跳转浏览器开启最终彩蛋（" + sec + " 秒后自动跳转）...");
            }
            @Override
            public void onFinish() {
                finalEggCountdownTimer = null;
                if (cancelled[0] || isFinishing() || isDestroyed()) return;
                if (dialog.isShowing()) {
                    try { dialog.dismiss(); } catch (Throwable ignored) {}
                }
                openFinalChristmasEgg();
            }
        };
        finalEggCountdownTimer.start();
    }

    private void triggerLightHaptic(View v) {
        try {
            View target = v != null ? v : getWindow().getDecorView();
            if (target != null) {
                target.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            }
        } catch (Throwable ignored) {}
    }

    private void onVersionBadgeTapped(View v) {
        if (!canTriggerEgg(1)) return;
        long now = SystemClock.uptimeMillis();
        if (now - lastVerTapMs > 1500L) verTapCount = 0;
        lastVerTapMs = now;
        verTapCount++;
        if (verTapCount >= 7) {
            verTapCount = 0;
            triggerLightHaptic(v);
            boolean reachedAllFive = markEggDiscovered(1);
            AlertDialog dlg = new AlertDialog.Builder(this)
                    .setTitle("🎄 发现圣诞彩蛋 (1/5)")
                    .setMessage("你解锁了「圣诞红绿金」限定自定义配色方案！\n\n是否立即应用这套配色？（不会覆盖其他设置，随时可在「配色与填充」中切回莫奈取色）")
                    .setPositiveButton("应用圣诞配色", (d, w) -> {
                        config.colorMode = GestureConfig.COLOR_MODE_CUSTOM;
                        config.customChargeColor = Color.parseColor("#22C55E");
                        config.customFastChargeColor = Color.parseColor("#F59E0B");
                        config.customLowBattColor = Color.parseColor("#DC2626");
                        config.customPowerSaveColor = Color.parseColor("#EAB308");
                        saveAndBroadcast();
                        Toast.makeText(this, "已应用圣诞红绿金配色 🎄", Toast.LENGTH_SHORT).show();
                    })
                    .setNegativeButton("先不了", null)
                    .create();
            if (reachedAllFive) dlg.setOnDismissListener(d -> showFinalChristmasEggCountdownDialog());
            dlg.show();
        }
    }

    private void onChristmasShakeDetected() {
        if (isFinishing() || isDestroyed() || !canTriggerEgg(2)) return;
        if (snowfallOverlay != null) snowfallOverlay.triggerBlizzard(5000L);
        triggerLightHaptic(null);
        boolean reachedAllFive = markEggDiscovered(2);
        AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle("❄️ 暴风雪来袭！(彩蛋 2/5)")
                .setMessage("你摇出了一场 5 秒冬日暴风雪！\n\n顺便解锁了「冬日动态波浪充电条」推荐，是否立即开启充电波浪进度条？")
                .setPositiveButton("开启波浪进度", (d, w) -> {
                    config.chargingWavyProgress = true;
                    saveAndBroadcast();
                    Toast.makeText(this, "已开启充电波浪进度条 ❄️", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("保持现状", null)
                .create();
        if (reachedAllFive) dlg.setOnDismissListener(d -> showFinalChristmasEggCountdownDialog());
        dlg.show();
    }

    private void triggerEgg3LongPressRestart(View v) {
        if (!canTriggerEgg(3)) return;
        triggerLightHaptic(v);
        boolean reachedAllFive = markEggDiscovered(3);
        AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle("别慌，长按真的不会炸 🎄 (彩蛋 3/5)")
                .setMessage("被你发现了！单击才会重启 SystemUI，长按只是藏了个小彩蛋。\n\n是否切换为「极简圣诞胶囊」预设（开启长度自适应 + 隐藏项目间分隔点）？")
                .setPositiveButton("应用极简预设", (d, w) -> {
                    config.adaptiveWidth = true;
                    config.capsuleSeparatorDot = false;
                    saveAndBroadcast();
                    Toast.makeText(this, "已应用极简圣诞胶囊预设 🎄", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("保持现状", null)
                .create();
        if (reachedAllFive) dlg.setOnDismissListener(d -> showFinalChristmasEggCountdownDialog());
        dlg.show();
    }

    private Drawable withSnowCap(GradientDrawable baseBg, float radiusPx) {
        SnowfallOverlayView.SnowCapDrawable cap = new SnowfallOverlayView.SnowCapDrawable(
                radiusPx,
                getResources().getDisplayMetrics().density,
                theme.isDark,
                isSnowEffective(),
                snowCapSeed++
        );
        snowCapDrawables.add(cap);
        return new LayerDrawable(new Drawable[]{baseBg, cap});
    }

    private void onOffsetSliderReleased(M3EViews.M3ESlider slX, TextView valX, M3EViews.M3ESlider slY, TextView valY) {
        if (canTriggerEgg(4) && config.offsetYdp == 12 && config.offsetXdp == 25) {
            config.offsetXdp = savedNormalOffsetX;
            config.offsetYdp = savedNormalOffsetY;
            saveAndBroadcast();
            if (slX != null) slX.setProgress(config.offsetXdp + 36);
            if (slY != null) slY.setProgress(config.offsetYdp + 12);
            if (valX != null) valX.setText(formatDpOffset(config.offsetXdp));
            if (valY != null) valY.setText(formatDpOffset(config.offsetYdp));
            triggerLightHaptic(slX);
            boolean reachedAllFive = markEggDiscovered(4);
            AlertDialog dlg = new AlertDialog.Builder(this)
                    .setTitle("发现隐藏坐标密码 12·25 🎅 (彩蛋 4/5)")
                    .setMessage("已自动帮你把 X / Y 坐标还原回原来的位置，完全不用担心胶囊跑偏！\n\n要顺便试试「圆环样式」的圣诞雪球造型吗？")
                    .setPositiveButton("切换圆环样式", (d, w) -> {
                        config.style = GestureConfig.STYLE_RING;
                        previewStyle = GestureConfig.STYLE_RING;
                        saveAndBroadcast();
                        Toast.makeText(this, "已切换为圆环样式 🎅", Toast.LENGTH_SHORT).show();
                    })
                    .setNegativeButton("先不了", null)
                    .create();
            if (reachedAllFive) dlg.setOnDismissListener(d -> showFinalChristmasEggCountdownDialog());
            dlg.show();
        } else {
            if (config.offsetXdp != 25) savedNormalOffsetX = config.offsetXdp;
            if (config.offsetYdp != 12) savedNormalOffsetY = config.offsetYdp;
            saveAndBroadcast();
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private void attachStatusBannerPullGesture(View target) {
        if (target == null) return;
        target.setClickable(true);
        final float touchSlop = dp(4);
        final float triggerDist = dp(28);
        final float maxPull = dp(40);
        final float[] downY = new float[1];
        final boolean[] pulling = new boolean[1];
        final boolean[] armed = new boolean[1];

        target.setOnTouchListener((v, event) -> {
            if (!canTriggerEgg(5)) return false;
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downY[0] = event.getRawY();
                    pulling[0] = false;
                    armed[0] = false;
                    v.animate().cancel();
                    if (v.getParent() != null) v.getParent().requestDisallowInterceptTouchEvent(true);
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    float dy = event.getRawY() - downY[0];
                    if (dy < -dp(10) && !pulling[0]) {
                        if (v.getParent() != null) v.getParent().requestDisallowInterceptTouchEvent(false);
                        return false;
                    }
                    if (dy > touchSlop) {
                        pulling[0] = true;
                        float damped = (float) (maxPull * (1.0 - Math.exp(-dy / (double) dp(56))));
                        v.setTranslationY(damped);
                        if (dy >= triggerDist && !armed[0]) {
                            armed[0] = true;
                            try { v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); } catch (Throwable ignored) {}
                        } else if (dy < triggerDist * 0.7f && armed[0]) {
                            armed[0] = false;
                        }
                    } else if (pulling[0]) {
                        v.setTranslationY(0f);
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL: {
                    if (v.getParent() != null) v.getParent().requestDisallowInterceptTouchEvent(false);
                    boolean shouldTrigger = (event.getActionMasked() == MotionEvent.ACTION_UP) && armed[0];
                    v.animate().translationY(0f).setDuration(380L).setInterpolator(M3EViews.springGentle()).start();
                    if (shouldTrigger) onChristmasLightsPulled(v);
                    pulling[0] = false;
                    armed[0] = false;
                    return true;
                }
                default:
                    return false;
            }
        });
    }

    private void onChristmasLightsPulled(View v) {
        if (!canTriggerEgg(5)) return;
        triggerLightHaptic(v);
        xmasLightsOn = !xmasLightsOn;
        if (prefs != null) prefs.edit().putBoolean(KEY_XMAS_LIGHTS_ON, xmasLightsOn).apply();
        if (christmasLightsView != null) christmasLightsView.setLightsOn(xmasLightsOn, true);
        boolean firstUnlock = !isEggDiscovered(5);
        boolean reachedAllFive = markEggDiscovered(5);
        if (firstUnlock && isChristmasEventActive()) {
            int pick = (int) (Math.abs(SystemClock.uptimeMillis()) % XMAS_BLESSINGS.length);
            String blessing = XMAS_BLESSINGS[pick];
            AlertDialog dlg = new AlertDialog.Builder(this)
                    .setTitle("✨ 圣诞小彩灯已点亮！(彩蛋 5/5)")
                    .setMessage(blessing + "\n\n页面最顶部已垂落暖黄呼吸闪烁小彩灯（再往下拽一次即可关灯）。\n\n同时解锁了状态栏「迷你圣诞小红帽」，是否立即戴上？")
                    .setPositiveButton("戴上小红帽 🎅", (d, w) -> {
                        config.christmasSnowBadge = true;
                        saveAndBroadcast();
                        Toast.makeText(this, "已给状态栏戴上圣诞小红帽 🎅", Toast.LENGTH_SHORT).show();
                    })
                    .setNegativeButton("先不了", null)
                    .create();
            if (reachedAllFive) dlg.setOnDismissListener(d -> showFinalChristmasEggCountdownDialog());
            dlg.show();
        } else {
            Toast.makeText(this, xmasLightsOn ? "✨ 圣诞小彩灯已点亮" : "🌙 圣诞小彩灯已关闭", Toast.LENGTH_SHORT).show();
        }
    }

    private void showChristmasGuideDialog() {
        boolean active = isChristmasEventActive();
        int found = getDiscoveredEggCount();
        if (!active && !hasAnyUnlockedLocalXmasFeature()) return;

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(4), dp(4), dp(4), dp(4));

        TextView riddleTv = createBodyText("");
        riddleTv.setLineSpacing(dp(3), 1f);
        if (active) {
            riddleTv.setText("已发现进度：" + found + " / 5"
                    + (found >= 5 ? "（已解锁最终彩蛋 ✨）" : "（集齐 5 个解锁最终彩蛋）") + "\n\n"
                    + (isEggDiscovered(1) ? "✅" : "🔒") + " 彩蛋 1：版本号那块小徽章，多戳几下试试？\n"
                    + (isEggDiscovered(2) ? "✅" : "🔒") + " 彩蛋 2：晃一晃手机，看看雪会不会下大？\n"
                    + (isEggDiscovered(3) ? "✅" : "🔒") + " 彩蛋 3：右上角那个按钮，长按一下好像不会炸？\n"
                    + (isEggDiscovered(4) ? "✅" : "🔒") + " 彩蛋 4：位置微调滑块里，藏着圣诞节日期密码（Y 是月，X 是日）\n"
                    + (isEggDiscovered(5) ? "✅" : "🔒") + " 彩蛋 5：按住顶部预览卡或状态行往下拽一小段松手试试？");
        } else {
            StringBuilder sb = new StringBuilder();
            sb.append("圣诞节活动已结束，已为你保留当时解锁的本地圣诞功能：\n\n");
            if (isEggDiscovered(1)) sb.append("✅ 圣诞红绿金自定义配色\n");
            if (isEggDiscovered(2)) sb.append("✅ 界面飘雪、卡片积雪与摇一摇暴风雪\n");
            if (isEggDiscovered(3)) sb.append("✅ 极简圣诞胶囊预设\n");
            if (isEggDiscovered(4)) sb.append("✅ 隐藏坐标 12·25 彩蛋\n");
            if (isEggDiscovered(5) || config.christmasSnowBadge) sb.append("✅ 顶部圣诞小彩灯 / 状态栏圣诞小红帽\n");
            riddleTv.setText(sb.toString().trim());
        }
        body.addView(riddleTv, matchWrap());

        if (isSnowFeatureAvailable()) {
            body.addView(createDivider());
            M3EViews.M3ESwitch snowSw = addSwitchRow(body, "界面飘雪与卡片积雪", "开启/关闭设置页飘雪与卡片顶部积雪装饰", checked -> {
                xmasSnowEnabled = checked;
                prefs.edit().putBoolean(KEY_XMAS_SNOW_ENABLED, xmasSnowEnabled).apply();
                if (snowfallOverlay != null) snowfallOverlay.setSnowEnabled(isSnowEffective());
                for (SnowfallOverlayView.SnowCapDrawable cap : snowCapDrawables) {
                    cap.setSnowVisible(isSnowEffective());
                }
            });
            snowSw.setChecked(xmasSnowEnabled);
        }
        if (isLightsFeatureAvailable()) {
            body.addView(createDivider());
            M3EViews.M3ESwitch lightsSw = addSwitchRow(body, "顶部暖黄小彩灯", "快捷开关页面最顶部的圣诞灯串", checked -> {
                xmasLightsOn = checked;
                prefs.edit().putBoolean(KEY_XMAS_LIGHTS_ON, xmasLightsOn).apply();
                if (christmasLightsView != null) christmasLightsView.setLightsOn(isLightsEffective(), true);
            });
            lightsSw.setChecked(xmasLightsOn);
        }
        if (isHatFeatureAvailable()) {
            body.addView(createDivider());
            M3EViews.M3ESwitch hatSw = addSwitchRow(body, "状态栏圣诞小红帽", "随时给状态栏胶囊右上角戴上或摘下小红帽", checked -> {
                config.christmasSnowBadge = checked;
                saveAndBroadcast();
            });
            hatSw.setChecked(config.christmasSnowBadge);
        }

        if (active && found >= 5) {
            M3EViews.M3EBottomSheet.showCustom(this, theme, "🎄 圣诞特别版彩蛋指南", null, body, true,
                    M3EViews.M3EBottomSheet.Action.text("剧透攻略", true, this::showSpoilerConfirmStep1),
                    M3EViews.M3EBottomSheet.Action.primary("前往最终彩蛋 🎄", true, this::showFinalChristmasEggCountdownDialog));
        } else if (active) {
            M3EViews.M3EBottomSheet.showCustom(this, theme, "🎄 圣诞特别版彩蛋指南", null, body, true,
                    M3EViews.M3EBottomSheet.Action.text("查看剧透攻略", true, this::showSpoilerConfirmStep1),
                    M3EViews.M3EBottomSheet.Action.primary("关闭", true, null));
        } else {
            M3EViews.M3EBottomSheet.showCustom(this, theme, "🎄 已保留的圣诞本地功能", null, body, true,
                    M3EViews.M3EBottomSheet.Action.primary("关闭", true, null));
        }
    }

    private void showSpoilerConfirmStep1() {
        if (!isChristmasEventActive()) return;
        new AlertDialog.Builder(this)
                .setTitle("真的要看剧透吗？（第 1/3 次确认）")
                .setMessage("自己摸索彩蛋更有意思哦，确定要直接看剧透攻略吗？")
                .setPositiveButton("我就要看", (d, w) -> showSpoilerConfirmStep2())
                .setNegativeButton("算了自己找", null)
                .show();
    }

    private void showSpoilerConfirmStep2() {
        if (!isChristmasEventActive()) return;
        new AlertDialog.Builder(this)
                .setTitle("再考虑一下？（第 2/3 次确认）")
                .setMessage("剧透之后就没有发现彩蛋的惊喜感了，真的不再试一试吗？")
                .setPositiveButton("真不试了，给我看", (d, w) -> showSpoilerConfirmStep3())
                .setNegativeButton("好吧再找找", null)
                .show();
    }

    private void showSpoilerConfirmStep3() {
        if (!isChristmasEventActive()) return;
        new AlertDialog.Builder(this)
                .setTitle("最后一次机会！（第 3/3 次确认）")
                .setMessage("点了下面这个按钮，5 个彩蛋的精确触发方式就会全部揭晓，确定继续？")
                .setPositiveButton("确定揭晓全部攻略", (d, w) -> showFullSpoilerDialog())
                .setNegativeButton("悬崖勒马", null)
                .show();
    }

    private void showFullSpoilerDialog() {
        if (!isChristmasEventActive()) return;
        String guide = "1. 连点页面顶部的「v9.0」小徽章 7 次 → 解锁圣诞红绿金自定义配色\n\n"
                + "2. 在设置页摇一摇手机 → 触发 5 秒暴风雪 + 解锁冬日波浪充电进度\n\n"
                + "3. 长按「重启 SystemUI」按钮（不会重启） → 解锁极简圣诞胶囊预设\n\n"
                + "4. 把垂直位置微调 (Y) 拉到 +12dp，再把水平位置微调 (X) 拉到 +25dp 松手（触发后自动还原原坐标） → 解锁圆环雪球样式推荐\n\n"
                + "5. 按住顶部「已连接系统界面」淡紫横幅往下拽一小段松手 → 阻尼回弹并点亮页面顶部暖黄呼吸闪烁圣诞小彩灯（再拽一次关灯），首次触发弹窗解锁状态栏圣诞小红帽\n\n"
                + "集齐以上全部 5 个彩蛋后，将自动倒计时 3 秒跳转浏览器开启圣诞最终彩蛋！";
        new AlertDialog.Builder(this)
                .setTitle("🎄 圣诞彩蛋全攻略（剧透）")
                .setMessage(guide)
                .setPositiveButton("知道了", null)
                .show();
    }
}
