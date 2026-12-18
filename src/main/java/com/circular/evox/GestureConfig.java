package com.circular.evox;

import android.content.Intent;
import android.graphics.Color;

/**
 * 共享手势、样式、布局缩放、覆盖范围与颜色配置及跨进程广播协议。
 */
public final class GestureConfig {

    public static final String MODULE_PKG = "com.circular.evox";
    public static final String PREFS_NAME = "circular_evox_prefs";

    public static final String ACTION_CONFIG_CHANGED = "com.circular.evox.ACTION_CONFIG_CHANGED";
    public static final String ACTION_REQUEST_TILES = "com.circular.evox.ACTION_REQUEST_TILES";
    public static final String ACTION_TILES_RESULT = "com.circular.evox.ACTION_TILES_RESULT";

    public static final String EXTRA_TILE_SPECS = "tile_specs";
    public static final String EXTRA_TILE_LABELS = "tile_labels";

    // 手势 Preference Keys
    public static final String KEY_TAP_ACTION = "tap_action";
    public static final String KEY_TAP_TILE_SPEC = "tap_tile_spec";
    public static final String KEY_TAP_TILE_LABEL = "tap_tile_label";
    public static final String KEY_LONG_ACTION = "long_press_action";
    public static final String KEY_LONG_TILE_SPEC = "long_press_tile_spec";
    public static final String KEY_LONG_TILE_LABEL = "long_press_tile_label";
    public static final String KEY_HAPTIC_ENABLED = "haptic_enabled";
    public static final String KEY_TOAST_ENABLED = "toast_enabled";
    public static final String KEY_LOW_BATT_THRESHOLD = "low_batt_threshold";

    // 样式、缩放、微调、覆盖与颜色 Preference Keys
    public static final String KEY_STYLE = "capsule_style";
    public static final String KEY_OFFSET_X = "offset_x_dp";
    public static final String KEY_OFFSET_Y = "offset_y_dp";
    public static final String KEY_SCALE_PCT = "scale_percent";
    public static final String KEY_SHOW_LOCKSCREEN = "show_lockscreen";
    public static final String KEY_SHOW_QS_HEADER = "show_qs_header";
    public static final String KEY_COLOR_MODE = "color_mode";
    public static final String KEY_CHARGE_COLOR_ENABLED = "charge_color_enabled";
    public static final String KEY_POWER_SAVE_COLOR_ENABLED = "power_save_color_enabled";
    public static final String KEY_CUSTOM_CHARGE_COLOR = "custom_charge_color";
    public static final String KEY_CUSTOM_LOW_BATT_COLOR = "custom_low_batt_color";
    public static final String KEY_CUSTOM_POWER_SAVE_COLOR = "custom_power_save_color";
    public static final String KEY_CUSTOM_VPN_COLOR = "custom_vpn_color";
    public static final String KEY_INNER_GAP_DP = "inner_gap_dp";
    public static final String KEY_CELL_DISPLAY_MODE = "cell_display_mode";
    public static final String KEY_SINGLE_DATA_SIM = "single_data_sim";
    public static final String KEY_CAPSULE_FILL_ENABLED = "capsule_fill_enabled";
    public static final String KEY_CAPSULE_FILL_COLOR = "capsule_fill_color";
    public static final String KEY_CAPSULE_FILL_ALPHA = "capsule_fill_alpha";

    // 样式常量
    public static final String STYLE_CAPSULE = "capsule";
    public static final String STYLE_RING = "ring";

    // 蜂窝数据显示模式
    public static final String CELL_DISPLAY_ICON = "icon";
    public static final String CELL_DISPLAY_GEN = "gen";

    // 颜色模式
    public static final String COLOR_MODE_MONET = "monet";
    public static final String COLOR_MODE_CUSTOM = "custom";
    public static final String COLOR_MODE_OFF = "off";

    public static final int DEFAULT_CAPSULE_FILL_ALPHA = 30;

    public static final boolean DEFAULT_BATTERY_STATE_COLOR_ENABLED = true;

    // 默认自定义色值
    public static final int DEFAULT_CUSTOM_CHARGE_COLOR = Color.parseColor("#34D399");
    public static final int DEFAULT_CUSTOM_LOW_BATT_COLOR = Color.parseColor("#FF897D");
    public static final int DEFAULT_CUSTOM_POWER_SAVE_COLOR = Color.parseColor("#FDD663");
    public static final int DEFAULT_CUSTOM_VPN_COLOR = Color.parseColor("#4285F4");
    public static final int DEFAULT_CAPSULE_FILL_COLOR = Color.parseColor("#55000000");

    // 手势动作 ID
    public static final String ACTION_NONE = "none";
    public static final String ACTION_MOBILE_DATA = "mobile_data";
    public static final String ACTION_POWER_SAVE = "power_save";
    public static final String ACTION_WIFI = "wifi";
    public static final String ACTION_BLUETOOTH = "bluetooth";
    public static final String ACTION_FLASHLIGHT = "flashlight";
    public static final String ACTION_AUTO_ROTATE = "auto_rotate";
    public static final String ACTION_DND = "dnd";
    public static final String ACTION_RINGER_MODE = "ringer_mode";
    public static final String ACTION_AIRPLANE = "airplane";
    public static final String ACTION_LOCK_SCREEN = "lock_screen";
    public static final String ACTION_SCREENSHOT = "screenshot";
    public static final String ACTION_EXPAND_NOTIF = "expand_notif";
    public static final String ACTION_EXPAND_QS = "expand_qs";
    public static final String ACTION_QS_TILE = "qs_tile";

    public static final String DEFAULT_TAP_ACTION = ACTION_MOBILE_DATA;
    public static final String DEFAULT_LONG_ACTION = ACTION_POWER_SAVE;
    public static final int DEFAULT_LOW_BATT_THRESHOLD = 20;

    public static final String[] ACTION_VALUES = new String[]{
            ACTION_NONE,
            ACTION_MOBILE_DATA,
            ACTION_POWER_SAVE,
            ACTION_WIFI,
            ACTION_BLUETOOTH,
            ACTION_FLASHLIGHT,
            ACTION_AUTO_ROTATE,
            ACTION_DND,
            ACTION_RINGER_MODE,
            ACTION_AIRPLANE,
            ACTION_LOCK_SCREEN,
            ACTION_SCREENSHOT,
            ACTION_EXPAND_NOTIF,
            ACTION_EXPAND_QS,
            ACTION_QS_TILE
    };

    public static final String[] ACTION_LABELS = new String[]{
            "无动作（关闭此手势）",
            "开关移动数据流量",
            "开关省电模式",
            "开关 Wi-Fi",
            "开关蓝牙",
            "开关手电筒",
            "开关自动旋转",
            "开关勿扰模式",
            "切换响铃 / 震动 / 静音",
            "开关飞行模式",
            "息屏锁屏",
            "截取屏幕",
            "展开通知栏",
            "展开快捷设置面板",
            "改变指定快捷磁贴状态"
    };

    public String tapAction = DEFAULT_TAP_ACTION;
    public String tapTileSpec = "";
    public String tapTileLabel = "";

    public String longAction = DEFAULT_LONG_ACTION;
    public String longTileSpec = "";
    public String longTileLabel = "";

    public boolean hapticEnabled = true;
    public boolean toastEnabled = true;
    public int lowBattThreshold = DEFAULT_LOW_BATT_THRESHOLD;

    public String style = STYLE_CAPSULE;
    public int offsetXdp = 0;
    public int offsetYdp = 0;
    public int scalePercent = 100;
    public boolean showOnLockscreen = false;
    public boolean showOnQsHeader = false;

    public String colorMode = COLOR_MODE_MONET;
    public boolean chargeColorEnabled = DEFAULT_BATTERY_STATE_COLOR_ENABLED;
    public boolean powerSaveColorEnabled = DEFAULT_BATTERY_STATE_COLOR_ENABLED;
    public int customChargeColor = DEFAULT_CUSTOM_CHARGE_COLOR;
    public int customLowBattColor = DEFAULT_CUSTOM_LOW_BATT_COLOR;
    public int customPowerSaveColor = DEFAULT_CUSTOM_POWER_SAVE_COLOR;
    public int customVpnColor = DEFAULT_CUSTOM_VPN_COLOR;

    public int innerGapDp = 0;
    public String cellDisplayMode = CELL_DISPLAY_ICON;
    public boolean singleDataSim = false;
    public boolean capsuleFillEnabled = false;
    public int capsuleFillColor = DEFAULT_CAPSULE_FILL_COLOR;
    public int capsuleFillAlpha = DEFAULT_CAPSULE_FILL_ALPHA;

    public static String getActionLabel(String action) {
        if (action == null) return ACTION_LABELS[0];
        for (int i = 0; i < ACTION_VALUES.length; i++) {
            if (ACTION_VALUES[i].equals(action)) return ACTION_LABELS[i];
        }
        return ACTION_LABELS[0];
    }

    public static int getActionIndex(String action) {
        if (action == null) return 0;
        for (int i = 0; i < ACTION_VALUES.length; i++) {
            if (ACTION_VALUES[i].equals(action)) return i;
        }
        return 0;
    }

    public boolean hasAnyGesture() {
        return !ACTION_NONE.equals(tapAction) || !ACTION_NONE.equals(longAction);
    }

    public void readFromIntent(Intent intent) {
        if (intent == null) return;
        if (intent.hasExtra(KEY_TAP_ACTION)) tapAction = nonNull(intent.getStringExtra(KEY_TAP_ACTION), DEFAULT_TAP_ACTION);
        if (intent.hasExtra(KEY_TAP_TILE_SPEC)) tapTileSpec = nonNull(intent.getStringExtra(KEY_TAP_TILE_SPEC), "");
        if (intent.hasExtra(KEY_TAP_TILE_LABEL)) tapTileLabel = nonNull(intent.getStringExtra(KEY_TAP_TILE_LABEL), "");
        if (intent.hasExtra(KEY_LONG_ACTION)) longAction = nonNull(intent.getStringExtra(KEY_LONG_ACTION), DEFAULT_LONG_ACTION);
        if (intent.hasExtra(KEY_LONG_TILE_SPEC)) longTileSpec = nonNull(intent.getStringExtra(KEY_LONG_TILE_SPEC), "");
        if (intent.hasExtra(KEY_LONG_TILE_LABEL)) longTileLabel = nonNull(intent.getStringExtra(KEY_LONG_TILE_LABEL), "");
        if (intent.hasExtra(KEY_HAPTIC_ENABLED)) hapticEnabled = intent.getBooleanExtra(KEY_HAPTIC_ENABLED, true);
        if (intent.hasExtra(KEY_TOAST_ENABLED)) toastEnabled = intent.getBooleanExtra(KEY_TOAST_ENABLED, true);
        if (intent.hasExtra(KEY_LOW_BATT_THRESHOLD)) lowBattThreshold = clampThreshold(intent.getIntExtra(KEY_LOW_BATT_THRESHOLD, DEFAULT_LOW_BATT_THRESHOLD));

        if (intent.hasExtra(KEY_STYLE)) style = nonNull(intent.getStringExtra(KEY_STYLE), STYLE_CAPSULE);
        if (intent.hasExtra(KEY_OFFSET_X)) offsetXdp = clampOffsetX(intent.getIntExtra(KEY_OFFSET_X, 0));
        if (intent.hasExtra(KEY_OFFSET_Y)) offsetYdp = clampOffsetY(intent.getIntExtra(KEY_OFFSET_Y, 0));
        if (intent.hasExtra(KEY_SCALE_PCT)) scalePercent = clampScale(intent.getIntExtra(KEY_SCALE_PCT, 100));
        if (intent.hasExtra(KEY_SHOW_LOCKSCREEN)) showOnLockscreen = intent.getBooleanExtra(KEY_SHOW_LOCKSCREEN, false);
        if (intent.hasExtra(KEY_SHOW_QS_HEADER)) showOnQsHeader = intent.getBooleanExtra(KEY_SHOW_QS_HEADER, false);
        if (intent.hasExtra(KEY_COLOR_MODE)) colorMode = nonNull(intent.getStringExtra(KEY_COLOR_MODE), COLOR_MODE_MONET);
        if (intent.hasExtra(KEY_CHARGE_COLOR_ENABLED)) chargeColorEnabled = intent.getBooleanExtra(KEY_CHARGE_COLOR_ENABLED, DEFAULT_BATTERY_STATE_COLOR_ENABLED);
        if (intent.hasExtra(KEY_POWER_SAVE_COLOR_ENABLED)) powerSaveColorEnabled = intent.getBooleanExtra(KEY_POWER_SAVE_COLOR_ENABLED, DEFAULT_BATTERY_STATE_COLOR_ENABLED);
        if (intent.hasExtra(KEY_CUSTOM_CHARGE_COLOR)) customChargeColor = intent.getIntExtra(KEY_CUSTOM_CHARGE_COLOR, DEFAULT_CUSTOM_CHARGE_COLOR);
        if (intent.hasExtra(KEY_CUSTOM_LOW_BATT_COLOR)) customLowBattColor = intent.getIntExtra(KEY_CUSTOM_LOW_BATT_COLOR, DEFAULT_CUSTOM_LOW_BATT_COLOR);
        if (intent.hasExtra(KEY_CUSTOM_POWER_SAVE_COLOR)) customPowerSaveColor = intent.getIntExtra(KEY_CUSTOM_POWER_SAVE_COLOR, DEFAULT_CUSTOM_POWER_SAVE_COLOR);
        if (intent.hasExtra(KEY_CUSTOM_VPN_COLOR)) customVpnColor = intent.getIntExtra(KEY_CUSTOM_VPN_COLOR, DEFAULT_CUSTOM_VPN_COLOR);
        if (intent.hasExtra(KEY_INNER_GAP_DP)) innerGapDp = clampInnerGap(intent.getIntExtra(KEY_INNER_GAP_DP, 0));
        if (intent.hasExtra(KEY_CELL_DISPLAY_MODE)) cellDisplayMode = nonNull(intent.getStringExtra(KEY_CELL_DISPLAY_MODE), CELL_DISPLAY_ICON);
        if (intent.hasExtra(KEY_SINGLE_DATA_SIM)) singleDataSim = intent.getBooleanExtra(KEY_SINGLE_DATA_SIM, false);
        if (intent.hasExtra(KEY_CAPSULE_FILL_ENABLED)) capsuleFillEnabled = intent.getBooleanExtra(KEY_CAPSULE_FILL_ENABLED, false);
        if (intent.hasExtra(KEY_CAPSULE_FILL_COLOR)) capsuleFillColor = intent.getIntExtra(KEY_CAPSULE_FILL_COLOR, DEFAULT_CAPSULE_FILL_COLOR);
        if (intent.hasExtra(KEY_CAPSULE_FILL_ALPHA)) capsuleFillAlpha = clampFillAlpha(intent.getIntExtra(KEY_CAPSULE_FILL_ALPHA, DEFAULT_CAPSULE_FILL_ALPHA));
    }

    public void writeToIntent(Intent intent) {
        intent.putExtra(KEY_TAP_ACTION, tapAction);
        intent.putExtra(KEY_TAP_TILE_SPEC, tapTileSpec);
        intent.putExtra(KEY_TAP_TILE_LABEL, tapTileLabel);
        intent.putExtra(KEY_LONG_ACTION, longAction);
        intent.putExtra(KEY_LONG_TILE_SPEC, longTileSpec);
        intent.putExtra(KEY_LONG_TILE_LABEL, longTileLabel);
        intent.putExtra(KEY_HAPTIC_ENABLED, hapticEnabled);
        intent.putExtra(KEY_TOAST_ENABLED, toastEnabled);
        intent.putExtra(KEY_LOW_BATT_THRESHOLD, clampThreshold(lowBattThreshold));

        intent.putExtra(KEY_STYLE, style);
        intent.putExtra(KEY_OFFSET_X, clampOffsetX(offsetXdp));
        intent.putExtra(KEY_OFFSET_Y, clampOffsetY(offsetYdp));
        intent.putExtra(KEY_SCALE_PCT, clampScale(scalePercent));
        intent.putExtra(KEY_SHOW_LOCKSCREEN, showOnLockscreen);
        intent.putExtra(KEY_SHOW_QS_HEADER, showOnQsHeader);
        intent.putExtra(KEY_COLOR_MODE, colorMode);
        intent.putExtra(KEY_CHARGE_COLOR_ENABLED, chargeColorEnabled);
        intent.putExtra(KEY_POWER_SAVE_COLOR_ENABLED, powerSaveColorEnabled);
        intent.putExtra(KEY_CUSTOM_CHARGE_COLOR, customChargeColor);
        intent.putExtra(KEY_CUSTOM_LOW_BATT_COLOR, customLowBattColor);
        intent.putExtra(KEY_CUSTOM_POWER_SAVE_COLOR, customPowerSaveColor);
        intent.putExtra(KEY_CUSTOM_VPN_COLOR, customVpnColor);
        intent.putExtra(KEY_INNER_GAP_DP, clampInnerGap(innerGapDp));
        intent.putExtra(KEY_CELL_DISPLAY_MODE, cellDisplayMode);
        intent.putExtra(KEY_SINGLE_DATA_SIM, singleDataSim);
        intent.putExtra(KEY_CAPSULE_FILL_ENABLED, capsuleFillEnabled);
        intent.putExtra(KEY_CAPSULE_FILL_COLOR, capsuleFillColor);
        intent.putExtra(KEY_CAPSULE_FILL_ALPHA, clampFillAlpha(capsuleFillAlpha));
    }

    public static int clampThreshold(int v) { return Math.max(0, Math.min(50, v)); }
    public static int clampOffsetX(int v) { return Math.max(-24, Math.min(24, v)); }
    public static int clampOffsetY(int v) { return Math.max(-12, Math.min(12, v)); }
    public static int clampScale(int v) { return Math.max(60, Math.min(150, v)); }
    public static int clampInnerGap(int v) { return Math.max(-8, Math.min(8, v)); }
    public static int clampFillAlpha(int v) { return Math.max(0, Math.min(100, v)); }

    private static String nonNull(String s, String fallback) {
        return s != null ? s : fallback;
    }
}
