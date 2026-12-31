package com.circular.evox;

import android.content.Intent;
import android.graphics.Color;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 共享手势、样式、布局缩放、覆盖范围、自定义显示项、防烧屏与颜色配置及跨进程广播协议。
 */
public final class GestureConfig {

    public static final String MODULE_PKG = "com.circular.evox";
    public static final String PREFS_NAME = "circular_evox_prefs";

    public static final String ACTION_CONFIG_CHANGED = "com.circular.evox.ACTION_CONFIG_CHANGED";
    public static final String ACTION_REQUEST_TILES = "com.circular.evox.ACTION_REQUEST_TILES";
    public static final String ACTION_TILES_RESULT = "com.circular.evox.ACTION_TILES_RESULT";
    public static final String ACTION_REQUEST_DIAG_LOG = "com.circular.evox.ACTION_REQUEST_DIAG_LOG";
    public static final String ACTION_DIAG_LOG_RESULT = "com.circular.evox.ACTION_DIAG_LOG_RESULT";

    public static final String EXTRA_TILE_SPECS = "tile_specs";
    public static final String EXTRA_TILE_LABELS = "tile_labels";
    public static final String EXTRA_DIAG_LOG_TEXT = "diag_log_text";

    // 手势 Preference Keys
    public static final String KEY_TAP_ACTION = "tap_action";
    public static final String KEY_TAP_TILE_SPEC = "tap_tile_spec";
    public static final String KEY_TAP_TILE_LABEL = "tap_tile_label";
    public static final String KEY_DOUBLE_TAP_ACTION = "double_tap_action";
    public static final String KEY_DOUBLE_TAP_TILE_SPEC = "double_tap_tile_spec";
    public static final String KEY_DOUBLE_TAP_TILE_LABEL = "double_tap_tile_label";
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
    public static final String KEY_CUSTOM_CHARGE_COLOR = "custom_charge_color";
    public static final String KEY_CUSTOM_FAST_CHARGE_COLOR = "custom_fast_charge_color";
    public static final String KEY_CUSTOM_LOW_BATT_COLOR = "custom_low_batt_color";
    public static final String KEY_CUSTOM_POWER_SAVE_COLOR = "custom_power_save_color";
    public static final String KEY_CUSTOM_VPN_COLOR = "custom_vpn_color";
    public static final String KEY_INNER_GAP_DP = "inner_gap_dp";
    public static final String KEY_CELL_DISPLAY_MODE = "cell_display_mode";
    public static final String KEY_CAPSULE_FILL_ENABLED = "capsule_fill_enabled";
    public static final String KEY_CAPSULE_FILL_COLOR = "capsule_fill_color";
    public static final String KEY_CAPSULE_FILL_ALPHA = "capsule_fill_alpha";

    // 新增：自适应宽度、自定义显示项、防烧屏与桌面图标开关
    public static final String KEY_ADAPTIVE_WIDTH = "adaptive_width";
    public static final String KEY_CAPSULE_ITEMS = "capsule_items";
    public static final String KEY_CAPSULE_MAX_ITEMS = "capsule_max_items";
    public static final String KEY_RING_CENTER_ITEM = "ring_center_item";
    public static final String KEY_ANTI_BURN_IN = "anti_burn_in";
    public static final String KEY_CHARGING_WAVY_PROGRESS = "charging_wavy_progress";
    public static final String KEY_CAPSULE_SEPARATOR_DOT = "capsule_separator_dot";
    public static final String KEY_SHADE_GLIDE_ANIM = "shade_glide_anim";
    public static final String KEY_DUAL_CELL_BATTERY = "dual_cell_battery";
    public static final String KEY_SINGLE_DATA_SIM = "single_data_sim";
    public static final String KEY_CONTENT_SCALE_PCT = "content_scale_pct";
    public static final String KEY_ICON_SCALE_PCT = "icon_scale_pct";
    public static final String KEY_FONT_WEIGHT = "font_weight";
    public static final String KEY_RING_SHAPE_MODE = "ring_shape_mode";
    public static final String KEY_HIDE_LAUNCHER_ICON = "hide_launcher_icon";
    public static final String KEY_SHOW_WIFI_ICON = "show_wifi_icon";
    public static final String KEY_SHOW_SIGNAL_DOTS = "show_signal_dots";
    public static final String KEY_NO_SIM_BOTTOM_BATTERY = "no_sim_bottom_battery";
    public static final String KEY_CHRISTMAS_SNOW_BADGE = "christmas_snow_badge";
    public static final String KEY_RING_CHARGE_LIGHTNING = "ring_charge_lightning";
    public static final String KEY_RING_BOLT_POS = "ring_bolt_pos";
    public static final String KEY_RING_OUTER_INFO = "ring_outer_info";
    public static final String KEY_RING_OUTER_SIDE = "ring_outer_side";

    // 样式常量
    public static final String STYLE_CAPSULE = "capsule";
    public static final String STYLE_RING = "ring";

    // 圆环造型模式
    public static final String RING_SHAPE_OPEN = "open";
    public static final String RING_SHAPE_ROUND = "round";
    public static final int DEFAULT_FONT_WEIGHT = 700;

    // 圆环外侧信息显示模式（单行 / 双行）
    public static final String RING_OUTER_INFO_NONE = "none";
    public static final String RING_OUTER_INFO_POWER_TEMP = "power_temp";
    public static final String RING_OUTER_INFO_BATT_POWER = "batt_power";
    public static final String RING_OUTER_INFO_POWER = "power";
    public static final String RING_OUTER_INFO_TEMP = "temp";

    public static final String[] RING_OUTER_INFO_VALUES = new String[]{
            RING_OUTER_INFO_NONE,
            RING_OUTER_INFO_POWER_TEMP,
            RING_OUTER_INFO_BATT_POWER,
            RING_OUTER_INFO_POWER,
            RING_OUTER_INFO_TEMP
    };

    public static final String[] RING_OUTER_INFO_LABELS = new String[]{
            "关闭",
            "功率 + 温度（双行）",
            "电量 + 功率（双行）",
            "仅显示功率（单行）",
            "仅显示温度（单行）"
    };

    // 圆环外侧信息位置
    public static final String RING_OUTER_SIDE_LEFT = "left";
    public static final String RING_OUTER_SIDE_RIGHT = "right";

    // 圆环充电闪电位置
    public static final String RING_BOLT_TOP = "top";
    public static final String RING_BOLT_LEFT = "left";
    public static final String RING_BOLT_RIGHT = "right";

    public static final String[] RING_BOLT_POS_VALUES = new String[]{
            RING_BOLT_TOP,
            RING_BOLT_LEFT,
            RING_BOLT_RIGHT
    };

    public static final String[] RING_BOLT_POS_LABELS = new String[]{
            "圆环顶部",
            "圆环左侧",
            "圆环右侧"
    };

    // 蜂窝数据显示模式
    public static final String CELL_DISPLAY_ICON = "icon";
    public static final String CELL_DISPLAY_GEN = "gen";

    // 颜色模式
    public static final String COLOR_MODE_MONET = "monet";
    public static final String COLOR_MODE_PIXEL_MONET = "pixel_monet";
    public static final String COLOR_MODE_CUSTOM = "custom";
    public static final String COLOR_MODE_OFF = "off";

    public static final int DEFAULT_CAPSULE_FILL_ALPHA = 30;
    public static final int DEFAULT_CAPSULE_MAX_ITEMS = 5;
    public static final int MIN_CAPSULE_ITEMS = 2;
    public static final int MAX_CAPSULE_ITEMS_LIMIT = 8;

    // 默认自定义色值
    public static final int DEFAULT_CUSTOM_CHARGE_COLOR = Color.parseColor("#60A5FA");
    public static final int DEFAULT_CUSTOM_FAST_CHARGE_COLOR = Color.parseColor("#2563EB");
    public static final int DEFAULT_CUSTOM_LOW_BATT_COLOR = Color.parseColor("#FF897D");
    public static final int DEFAULT_CUSTOM_POWER_SAVE_COLOR = Color.parseColor("#FDD663");
    public static final int DEFAULT_CUSTOM_VPN_COLOR = Color.parseColor("#4285F4");
    public static final int DEFAULT_CAPSULE_FILL_COLOR = Color.parseColor("#55000000");

    // 自定义显示项目 ID（胶囊模式最少 2 项、最多 capsuleMaxItems 项；圆环中心最多 1 项）
    public static final String SLOT_NET = "net";
    public static final String SLOT_BATTERY = "battery";
    public static final String SLOT_BLUETOOTH = "bluetooth";
    public static final String SLOT_NFC = "nfc";
    public static final String SLOT_WATTAGE = "wattage";
    public static final String SLOT_RINGER = "ringer";
    public static final String SLOT_ALARM = "alarm";
    public static final String SLOT_LOCATION = "location";
    public static final String SLOT_DND = "dnd";
    public static final String SLOT_HOTSPOT = "hotspot";
    public static final String SLOT_TEMP = "temp";
    public static final String SLOT_AIRPLANE = "airplane";
    public static final String SLOT_NET_SPEED = "net_speed";
    public static final String SLOT_NONE = "none";

    public static final String DEFAULT_CAPSULE_ITEMS = SLOT_NET + "," + SLOT_BATTERY;
    public static final String DEFAULT_RING_CENTER_ITEM = SLOT_NET;

    public static final String[] SLOT_VALUES = new String[]{
            SLOT_NET,
            SLOT_BATTERY,
            SLOT_BLUETOOTH,
            SLOT_NFC,
            SLOT_WATTAGE,
            SLOT_RINGER,
            SLOT_ALARM,
            SLOT_LOCATION,
            SLOT_DND,
            SLOT_HOTSPOT,
            SLOT_TEMP,
            SLOT_AIRPLANE,
            SLOT_NET_SPEED
    };

    public static final String[] SLOT_LABELS = new String[]{
            "Wi-Fi / 移动数据",
            "电量数字",
            "蓝牙连接",
            "NFC 状态",
            "功耗 / 充电功率",
            "响铃模式（响铃 / 震动 / 静音）",
            "闹钟",
            "定位（GPS）",
            "勿扰模式",
            "移动热点",
            "电池温度",
            "飞行模式",
            "上下行网速"
    };

    // 手势动作 ID
    public static final String ACTION_NONE = "none";
    public static final String ACTION_MOBILE_DATA = "mobile_data";
    public static final String ACTION_POWER_SAVE = "power_save";
    public static final String ACTION_WIFI = "wifi";
    public static final String ACTION_BLUETOOTH = "bluetooth";
    public static final String ACTION_LOCATION = "location";
    public static final String ACTION_FLASHLIGHT = "flashlight";
    public static final String ACTION_AUTO_ROTATE = "auto_rotate";
    public static final String ACTION_DND = "dnd";
    public static final String ACTION_RINGER_MODE = "ringer_mode";
    public static final String ACTION_AIRPLANE = "airplane";
    public static final String ACTION_LOCK_SCREEN = "lock_screen";
    public static final String ACTION_SCREENSHOT = "screenshot";
    public static final String ACTION_MEDIA_PLAY_PAUSE = "media_play_pause";
    public static final String ACTION_EXPAND_NOTIF = "expand_notif";
    public static final String ACTION_EXPAND_QS = "expand_qs";
    public static final String ACTION_QS_TILE = "qs_tile";

    public static final String DEFAULT_TAP_ACTION = ACTION_MOBILE_DATA;
    public static final String DEFAULT_DOUBLE_TAP_ACTION = ACTION_MEDIA_PLAY_PAUSE;
    public static final String DEFAULT_LONG_ACTION = ACTION_POWER_SAVE;
    public static final int DEFAULT_LOW_BATT_THRESHOLD = 20;

    public static final String[] ACTION_VALUES = new String[]{
            ACTION_NONE,
            ACTION_MOBILE_DATA,
            ACTION_POWER_SAVE,
            ACTION_WIFI,
            ACTION_BLUETOOTH,
            ACTION_LOCATION,
            ACTION_FLASHLIGHT,
            ACTION_AUTO_ROTATE,
            ACTION_DND,
            ACTION_RINGER_MODE,
            ACTION_AIRPLANE,
            ACTION_LOCK_SCREEN,
            ACTION_SCREENSHOT,
            ACTION_MEDIA_PLAY_PAUSE,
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
            "开关定位（GPS）",
            "开关手电筒",
            "开关自动旋转",
            "开关勿扰模式",
            "切换响铃 / 震动 / 静音",
            "开关飞行模式",
            "息屏锁屏",
            "截取屏幕",
            "暂停 / 继续播放",
            "展开通知栏",
            "展开快捷设置面板",
            "改变指定快捷磁贴状态"
    };

    public String tapAction = DEFAULT_TAP_ACTION;
    public String tapTileSpec = "";
    public String tapTileLabel = "";

    public String doubleTapAction = DEFAULT_DOUBLE_TAP_ACTION;
    public String doubleTapTileSpec = "";
    public String doubleTapTileLabel = "";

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
    public int customChargeColor = DEFAULT_CUSTOM_CHARGE_COLOR;
    public int customFastChargeColor = DEFAULT_CUSTOM_FAST_CHARGE_COLOR;
    public int customLowBattColor = DEFAULT_CUSTOM_LOW_BATT_COLOR;
    public int customPowerSaveColor = DEFAULT_CUSTOM_POWER_SAVE_COLOR;
    public int customVpnColor = DEFAULT_CUSTOM_VPN_COLOR;

    public int innerGapDp = 0;
    public String cellDisplayMode = CELL_DISPLAY_ICON;
    public boolean capsuleFillEnabled = false;
    public int capsuleFillColor = DEFAULT_CAPSULE_FILL_COLOR;
    public int capsuleFillAlpha = DEFAULT_CAPSULE_FILL_ALPHA;

    public boolean adaptiveWidth = true;
    public String capsuleItems = DEFAULT_CAPSULE_ITEMS;
    public int capsuleMaxItems = DEFAULT_CAPSULE_MAX_ITEMS;
    public String ringCenterItem = DEFAULT_RING_CENTER_ITEM;
    public boolean antiBurnIn = true;
    public boolean chargingWavyProgress = false;
    public boolean capsuleSeparatorDot = true;
    public boolean shadeGlideAnim = true;
    public boolean dualCellBattery = false;
    public boolean singleDataSim = false;
    public int contentScalePercent = 100;
    public int iconScalePercent = 100;
    public int fontWeight = DEFAULT_FONT_WEIGHT;
    public String ringShapeMode = RING_SHAPE_OPEN;
    public boolean showWifiIcon = true;
    public boolean showSignalDots = true;
    public boolean noSimBottomBattery = false;
    public boolean christmasSnowBadge = false;
    public boolean ringChargeLightning = true;
    public String ringBoltPos = RING_BOLT_TOP;
    public String ringOuterInfo = RING_OUTER_INFO_NONE;
    public String ringOuterSide = RING_OUTER_SIDE_LEFT;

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

    public static String getSlotLabel(String slotId) {
        if (slotId == null || slotId.isEmpty() || SLOT_NONE.equals(slotId)) return "不显示";
        for (int i = 0; i < SLOT_VALUES.length; i++) {
            if (SLOT_VALUES[i].equals(slotId)) return SLOT_LABELS[i];
        }
        return slotId;
    }

    public static String getRingOuterInfoLabel(String mode) {
        if (mode == null) return RING_OUTER_INFO_LABELS[0];
        for (int i = 0; i < RING_OUTER_INFO_VALUES.length; i++) {
            if (RING_OUTER_INFO_VALUES[i].equals(mode)) return RING_OUTER_INFO_LABELS[i];
        }
        return RING_OUTER_INFO_LABELS[0];
    }

    public static String getRingBoltPosLabel(String pos) {
        if (pos == null) return RING_BOLT_POS_LABELS[0];
        for (int i = 0; i < RING_BOLT_POS_VALUES.length; i++) {
            if (RING_BOLT_POS_VALUES[i].equals(pos)) return RING_BOLT_POS_LABELS[i];
        }
        return RING_BOLT_POS_LABELS[0];
    }

    public static int getRingBoltPosIndex(String pos) {
        if (pos == null) return 0;
        for (int i = 0; i < RING_BOLT_POS_VALUES.length; i++) {
            if (RING_BOLT_POS_VALUES[i].equals(pos)) return i;
        }
        return 0;
    }

    public static int getRingOuterInfoIndex(String mode) {
        if (mode == null) return 0;
        for (int i = 0; i < RING_OUTER_INFO_VALUES.length; i++) {
            if (RING_OUTER_INFO_VALUES[i].equals(mode)) return i;
        }
        return 0;
    }

    public static int getSlotIndex(String slotId) {
        if (slotId == null) return -1;
        for (int i = 0; i < SLOT_VALUES.length; i++) {
            if (SLOT_VALUES[i].equals(slotId)) return i;
        }
        return -1;
    }

    public static List<String> parseCapsuleItems(String raw, int maxItems) {
        int limit = clampMaxItems(maxItems);
        List<String> out = new ArrayList<>();
        if (raw != null && !raw.trim().isEmpty()) {
            String[] parts = raw.split(",");
            for (String p : parts) {
                String id = p.trim();
                if (getSlotIndex(id) >= 0 && !out.contains(id)) {
                    out.add(id);
                    if (out.size() >= limit) break;
                }
            }
        }
        if (out.size() < MIN_CAPSULE_ITEMS) {
            for (String def : Arrays.asList(SLOT_NET, SLOT_BATTERY)) {
                if (!out.contains(def)) {
                    out.add(def);
                    if (out.size() >= MIN_CAPSULE_ITEMS) break;
                }
            }
        }
        return out;
    }

    public static String joinCapsuleItems(List<String> items) {
        if (items == null || items.isEmpty()) return DEFAULT_CAPSULE_ITEMS;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(items.get(i));
        }
        return sb.toString();
    }

    public static String formatCapsuleItemsSummary(String raw, int maxItems) {
        List<String> list = parseCapsuleItems(raw, maxItems);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) sb.append(" · ");
            String id = list.get(i);
            if (SLOT_NET.equals(id)) sb.append("网络");
            else if (SLOT_BATTERY.equals(id)) sb.append("电量");
            else if (SLOT_BLUETOOTH.equals(id)) sb.append("蓝牙");
            else if (SLOT_NFC.equals(id)) sb.append("NFC");
            else if (SLOT_WATTAGE.equals(id)) sb.append("功率");
            else if (SLOT_RINGER.equals(id)) sb.append("响铃");
            else if (SLOT_ALARM.equals(id)) sb.append("闹钟");
            else if (SLOT_LOCATION.equals(id)) sb.append("定位");
            else if (SLOT_DND.equals(id)) sb.append("勿扰");
            else if (SLOT_HOTSPOT.equals(id)) sb.append("热点");
            else if (SLOT_TEMP.equals(id)) sb.append("温度");
            else if (SLOT_AIRPLANE.equals(id)) sb.append("飞行");
            else if (SLOT_NET_SPEED.equals(id)) sb.append("网速");
            else sb.append(id);
        }
        return sb.toString() + " (" + list.size() + "/" + clampMaxItems(maxItems) + ")";
    }

    public boolean hasAnyGesture() {
        return !ACTION_NONE.equals(tapAction)
                || !ACTION_NONE.equals(doubleTapAction)
                || !ACTION_NONE.equals(longAction);
    }

    public void readFromIntent(Intent intent) {
        if (intent == null) return;
        if (intent.hasExtra(KEY_TAP_ACTION)) tapAction = nonNull(intent.getStringExtra(KEY_TAP_ACTION), DEFAULT_TAP_ACTION);
        if (intent.hasExtra(KEY_TAP_TILE_SPEC)) tapTileSpec = nonNull(intent.getStringExtra(KEY_TAP_TILE_SPEC), "");
        if (intent.hasExtra(KEY_TAP_TILE_LABEL)) tapTileLabel = nonNull(intent.getStringExtra(KEY_TAP_TILE_LABEL), "");
        if (intent.hasExtra(KEY_DOUBLE_TAP_ACTION)) doubleTapAction = nonNull(intent.getStringExtra(KEY_DOUBLE_TAP_ACTION), DEFAULT_DOUBLE_TAP_ACTION);
        if (intent.hasExtra(KEY_DOUBLE_TAP_TILE_SPEC)) doubleTapTileSpec = nonNull(intent.getStringExtra(KEY_DOUBLE_TAP_TILE_SPEC), "");
        if (intent.hasExtra(KEY_DOUBLE_TAP_TILE_LABEL)) doubleTapTileLabel = nonNull(intent.getStringExtra(KEY_DOUBLE_TAP_TILE_LABEL), "");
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
        if (intent.hasExtra(KEY_CUSTOM_CHARGE_COLOR)) customChargeColor = intent.getIntExtra(KEY_CUSTOM_CHARGE_COLOR, DEFAULT_CUSTOM_CHARGE_COLOR);
        if (intent.hasExtra(KEY_CUSTOM_FAST_CHARGE_COLOR)) customFastChargeColor = intent.getIntExtra(KEY_CUSTOM_FAST_CHARGE_COLOR, DEFAULT_CUSTOM_FAST_CHARGE_COLOR);
        if (intent.hasExtra(KEY_CUSTOM_LOW_BATT_COLOR)) customLowBattColor = intent.getIntExtra(KEY_CUSTOM_LOW_BATT_COLOR, DEFAULT_CUSTOM_LOW_BATT_COLOR);
        if (intent.hasExtra(KEY_CUSTOM_POWER_SAVE_COLOR)) customPowerSaveColor = intent.getIntExtra(KEY_CUSTOM_POWER_SAVE_COLOR, DEFAULT_CUSTOM_POWER_SAVE_COLOR);
        if (intent.hasExtra(KEY_CUSTOM_VPN_COLOR)) customVpnColor = intent.getIntExtra(KEY_CUSTOM_VPN_COLOR, DEFAULT_CUSTOM_VPN_COLOR);
        if (intent.hasExtra(KEY_INNER_GAP_DP)) innerGapDp = clampInnerGap(intent.getIntExtra(KEY_INNER_GAP_DP, 0));
        if (intent.hasExtra(KEY_CELL_DISPLAY_MODE)) cellDisplayMode = nonNull(intent.getStringExtra(KEY_CELL_DISPLAY_MODE), CELL_DISPLAY_ICON);
        if (intent.hasExtra(KEY_CAPSULE_FILL_ENABLED)) capsuleFillEnabled = intent.getBooleanExtra(KEY_CAPSULE_FILL_ENABLED, false);
        if (intent.hasExtra(KEY_CAPSULE_FILL_COLOR)) capsuleFillColor = intent.getIntExtra(KEY_CAPSULE_FILL_COLOR, DEFAULT_CAPSULE_FILL_COLOR);
        if (intent.hasExtra(KEY_CAPSULE_FILL_ALPHA)) capsuleFillAlpha = clampFillAlpha(intent.getIntExtra(KEY_CAPSULE_FILL_ALPHA, DEFAULT_CAPSULE_FILL_ALPHA));

        if (intent.hasExtra(KEY_ADAPTIVE_WIDTH)) adaptiveWidth = intent.getBooleanExtra(KEY_ADAPTIVE_WIDTH, true);
        if (intent.hasExtra(KEY_CAPSULE_MAX_ITEMS)) capsuleMaxItems = clampMaxItems(intent.getIntExtra(KEY_CAPSULE_MAX_ITEMS, DEFAULT_CAPSULE_MAX_ITEMS));
        if (intent.hasExtra(KEY_CAPSULE_ITEMS)) capsuleItems = joinCapsuleItems(parseCapsuleItems(intent.getStringExtra(KEY_CAPSULE_ITEMS), capsuleMaxItems));
        if (intent.hasExtra(KEY_RING_CENTER_ITEM)) ringCenterItem = nonNull(intent.getStringExtra(KEY_RING_CENTER_ITEM), DEFAULT_RING_CENTER_ITEM);
        if (intent.hasExtra(KEY_ANTI_BURN_IN)) antiBurnIn = intent.getBooleanExtra(KEY_ANTI_BURN_IN, true);
        if (intent.hasExtra(KEY_CHARGING_WAVY_PROGRESS)) chargingWavyProgress = intent.getBooleanExtra(KEY_CHARGING_WAVY_PROGRESS, false);
        if (intent.hasExtra(KEY_CAPSULE_SEPARATOR_DOT)) capsuleSeparatorDot = intent.getBooleanExtra(KEY_CAPSULE_SEPARATOR_DOT, true);
        if (intent.hasExtra(KEY_SHADE_GLIDE_ANIM)) shadeGlideAnim = intent.getBooleanExtra(KEY_SHADE_GLIDE_ANIM, true);
        if (intent.hasExtra(KEY_DUAL_CELL_BATTERY)) dualCellBattery = intent.getBooleanExtra(KEY_DUAL_CELL_BATTERY, false);
        if (intent.hasExtra(KEY_SINGLE_DATA_SIM)) singleDataSim = intent.getBooleanExtra(KEY_SINGLE_DATA_SIM, false);
        if (intent.hasExtra(KEY_CONTENT_SCALE_PCT)) contentScalePercent = clampContentScale(intent.getIntExtra(KEY_CONTENT_SCALE_PCT, 100));
        if (intent.hasExtra(KEY_ICON_SCALE_PCT)) iconScalePercent = clampContentScale(intent.getIntExtra(KEY_ICON_SCALE_PCT, contentScalePercent));
        if (intent.hasExtra(KEY_FONT_WEIGHT)) fontWeight = clampFontWeight(intent.getIntExtra(KEY_FONT_WEIGHT, DEFAULT_FONT_WEIGHT));
        if (intent.hasExtra(KEY_RING_SHAPE_MODE)) ringShapeMode = nonNull(intent.getStringExtra(KEY_RING_SHAPE_MODE), RING_SHAPE_OPEN);
        if (intent.hasExtra(KEY_SHOW_WIFI_ICON)) showWifiIcon = intent.getBooleanExtra(KEY_SHOW_WIFI_ICON, true);
        if (intent.hasExtra(KEY_SHOW_SIGNAL_DOTS)) showSignalDots = intent.getBooleanExtra(KEY_SHOW_SIGNAL_DOTS, true);
        if (intent.hasExtra(KEY_NO_SIM_BOTTOM_BATTERY)) noSimBottomBattery = intent.getBooleanExtra(KEY_NO_SIM_BOTTOM_BATTERY, false);
        if (intent.hasExtra(KEY_CHRISTMAS_SNOW_BADGE)) christmasSnowBadge = intent.getBooleanExtra(KEY_CHRISTMAS_SNOW_BADGE, false);
        if (intent.hasExtra(KEY_RING_CHARGE_LIGHTNING)) ringChargeLightning = intent.getBooleanExtra(KEY_RING_CHARGE_LIGHTNING, true);
        if (intent.hasExtra(KEY_RING_BOLT_POS)) ringBoltPos = nonNull(intent.getStringExtra(KEY_RING_BOLT_POS), RING_BOLT_TOP);
        if (intent.hasExtra(KEY_RING_OUTER_INFO)) ringOuterInfo = nonNull(intent.getStringExtra(KEY_RING_OUTER_INFO), RING_OUTER_INFO_NONE);
        if (intent.hasExtra(KEY_RING_OUTER_SIDE)) ringOuterSide = nonNull(intent.getStringExtra(KEY_RING_OUTER_SIDE), RING_OUTER_SIDE_LEFT);
    }

    public void writeToIntent(Intent intent) {
        intent.putExtra(KEY_TAP_ACTION, tapAction);
        intent.putExtra(KEY_TAP_TILE_SPEC, tapTileSpec);
        intent.putExtra(KEY_TAP_TILE_LABEL, tapTileLabel);
        intent.putExtra(KEY_DOUBLE_TAP_ACTION, doubleTapAction);
        intent.putExtra(KEY_DOUBLE_TAP_TILE_SPEC, doubleTapTileSpec);
        intent.putExtra(KEY_DOUBLE_TAP_TILE_LABEL, doubleTapTileLabel);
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
        intent.putExtra(KEY_CUSTOM_CHARGE_COLOR, customChargeColor);
        intent.putExtra(KEY_CUSTOM_FAST_CHARGE_COLOR, customFastChargeColor);
        intent.putExtra(KEY_CUSTOM_LOW_BATT_COLOR, customLowBattColor);
        intent.putExtra(KEY_CUSTOM_POWER_SAVE_COLOR, customPowerSaveColor);
        intent.putExtra(KEY_CUSTOM_VPN_COLOR, customVpnColor);
        intent.putExtra(KEY_INNER_GAP_DP, clampInnerGap(innerGapDp));
        intent.putExtra(KEY_CELL_DISPLAY_MODE, cellDisplayMode);
        intent.putExtra(KEY_CAPSULE_FILL_ENABLED, capsuleFillEnabled);
        intent.putExtra(KEY_CAPSULE_FILL_COLOR, capsuleFillColor);
        intent.putExtra(KEY_CAPSULE_FILL_ALPHA, clampFillAlpha(capsuleFillAlpha));

        intent.putExtra(KEY_ADAPTIVE_WIDTH, adaptiveWidth);
        intent.putExtra(KEY_CAPSULE_MAX_ITEMS, clampMaxItems(capsuleMaxItems));
        intent.putExtra(KEY_CAPSULE_ITEMS, joinCapsuleItems(parseCapsuleItems(capsuleItems, capsuleMaxItems)));
        intent.putExtra(KEY_RING_CENTER_ITEM, ringCenterItem);
        intent.putExtra(KEY_ANTI_BURN_IN, antiBurnIn);
        intent.putExtra(KEY_CHARGING_WAVY_PROGRESS, chargingWavyProgress);
        intent.putExtra(KEY_CAPSULE_SEPARATOR_DOT, capsuleSeparatorDot);
        intent.putExtra(KEY_SHADE_GLIDE_ANIM, shadeGlideAnim);
        intent.putExtra(KEY_DUAL_CELL_BATTERY, dualCellBattery);
        intent.putExtra(KEY_SINGLE_DATA_SIM, singleDataSim);
        intent.putExtra(KEY_CONTENT_SCALE_PCT, clampContentScale(contentScalePercent));
        intent.putExtra(KEY_ICON_SCALE_PCT, clampContentScale(iconScalePercent));
        intent.putExtra(KEY_FONT_WEIGHT, clampFontWeight(fontWeight));
        intent.putExtra(KEY_RING_SHAPE_MODE, ringShapeMode);
        intent.putExtra(KEY_SHOW_WIFI_ICON, showWifiIcon);
        intent.putExtra(KEY_SHOW_SIGNAL_DOTS, showSignalDots);
        intent.putExtra(KEY_NO_SIM_BOTTOM_BATTERY, noSimBottomBattery);
        intent.putExtra(KEY_CHRISTMAS_SNOW_BADGE, christmasSnowBadge);
        intent.putExtra(KEY_RING_CHARGE_LIGHTNING, ringChargeLightning);
        intent.putExtra(KEY_RING_BOLT_POS, nonNull(ringBoltPos, RING_BOLT_TOP));
        intent.putExtra(KEY_RING_OUTER_INFO, nonNull(ringOuterInfo, RING_OUTER_INFO_NONE));
        intent.putExtra(KEY_RING_OUTER_SIDE, nonNull(ringOuterSide, RING_OUTER_SIDE_LEFT));
    }

    public static int clampThreshold(int v) { return Math.max(0, Math.min(50, v)); }
    public static int clampOffsetX(int v) { return Math.max(-36, Math.min(36, v)); }
    public static int clampOffsetY(int v) { return Math.max(-12, Math.min(12, v)); }
    public static int clampScale(int v) { return Math.max(60, Math.min(150, v)); }
    public static int clampContentScale(int v) { return Math.max(70, Math.min(130, v)); }
    public static int clampFontWeight(int v) { return Math.max(400, Math.min(900, ((v + 50) / 100) * 100)); }
    public static int clampInnerGap(int v) { return Math.max(-8, Math.min(8, v)); }
    public static int clampFillAlpha(int v) { return Math.max(0, Math.min(100, v)); }
    public static int clampMaxItems(int v) { return Math.max(MIN_CAPSULE_ITEMS, Math.min(MAX_CAPSULE_ITEMS_LIMIT, v)); }

    private static String nonNull(String s, String fallback) {
        return s != null ? s : fallback;
    }
}
