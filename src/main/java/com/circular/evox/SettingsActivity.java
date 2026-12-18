package com.circular.evox;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * CapsuleBar 图形化设置界面（v6.0 · API 101，隐藏桌面图标，仅从 LSPosed 进入）。
 */
public class SettingsActivity extends Activity {

    private static final String COOLAPK_HANDLE = "@C_AJMD_W";
    private static final String GITHUB_URL_1 = "https://github.com/MOUAJMD";
    private static final String GITHUB_URL_2 = "https://github.com/uuuddddl";

    private static final int[] PRESET_COLORS = new int[]{
            Color.parseColor("#60A5FA"),
            Color.parseColor("#4285F4"),
            Color.parseColor("#34D399"),
            Color.parseColor("#A78BFA"),
            Color.parseColor("#F472B6"),
            Color.parseColor("#FF897D"),
            Color.parseColor("#EF4444"),
            Color.parseColor("#FDD663"),
            Color.parseColor("#F59E0B"),
            Color.parseColor("#FFFFFF")
    };

    private static final int[] PRESET_FILL_COLORS = new int[]{
            Color.parseColor("#55000000"),
            Color.parseColor("#88000000"),
            Color.parseColor("#CC000000"),
            Color.parseColor("#40FFFFFF"),
            Color.parseColor("#80FFFFFF"),
            Color.parseColor("#5560A5FA"),
            Color.parseColor("#5534D399"),
            Color.parseColor("#55A78BFA"),
            Color.parseColor("#55F59E0B"),
            Color.parseColor("#55EF4444")
    };

    private SharedPreferences prefs;
    private final GestureConfig config = new GestureConfig();

    private final List<String> liveTileSpecs = new ArrayList<>();
    private final List<String> liveTileLabels = new ArrayList<>();
    private boolean tilesLoaded = false;

    // UI 引用
    private TextView statusBanner;
    private Button styleCapsuleBtn;
    private Button styleRingBtn;
    private TextView scaleValue;
    private SeekBar scaleSeekBar;
    private TextView offsetXValue;
    private SeekBar offsetXSeekBar;
    private TextView offsetYValue;
    private SeekBar offsetYSeekBar;
    private TextView innerGapValue;
    private SeekBar innerGapSeekBar;
    private Button cellModeIconBtn;
    private Button cellModeGenBtn;
    private Switch singleDataSimSwitch;

    private Switch lockscreenSwitch;
    private Switch qsHeaderSwitch;

    private TextView colorModeValue;
    private Switch chargeColorSwitch;
    private Switch powerSaveColorSwitch;
    private LinearLayout customColorBox;
    private View chargeSwatch;
    private View lowBattSwatch;
    private View powerSaveSwatch;
    private View vpnSwatch;
    private Switch capsuleFillSwitch;
    private LinearLayout capsuleFillColorBox;
    private View capsuleFillSwatch;
    private TextView fillAlphaValue;
    private SeekBar fillAlphaSeekBar;

    private TextView tapActionValue;
    private LinearLayout tapTileContainer;
    private TextView tapTileValue;

    private TextView longActionValue;
    private LinearLayout longTileContainer;
    private TextView longTileValue;

    private TextView lowBattValue;
    private SeekBar lowBattSeekBar;

    private Switch hapticSwitch;
    private Switch toastSwitch;

    private int colorBg;
    private int colorCard;
    private int colorTextPrimary;
    private int colorTextSecondary;
    private int colorAccent;
    private int colorAccentContainer;
    private int colorDivider;

    private final BroadcastReceiver tilesReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (!GestureConfig.ACTION_TILES_RESULT.equals(intent.getAction())) return;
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
            updateStatusBanner();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);

        initThemePalette();
        prefs = getSharedPreferences(GestureConfig.PREFS_NAME, Context.MODE_PRIVATE);
        loadConfig();
        setContentView(buildContentView());
        refreshUi();

        registerTilesReceiver();
        requestLiveTiles();
    }

    @Override
    protected void onDestroy() {
        try {
            unregisterReceiver(tilesReceiver);
        } catch (Throwable ignored) {}
        super.onDestroy();
    }

    private void initThemePalette() {
        int uiMode = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        boolean dark = (uiMode == Configuration.UI_MODE_NIGHT_YES);

        if (dark) {
            colorBg = lookupColor("system_neutral1_900", Color.parseColor("#121316"));
            colorCard = lookupColor("system_neutral1_800", Color.parseColor("#1E2025"));
            colorTextPrimary = Color.parseColor("#F1F3F4");
            colorTextSecondary = Color.parseColor("#9AA0A6");
            colorAccent = lookupColor("system_accent1_200", Color.parseColor("#8AB4F8"));
            colorAccentContainer = lookupColor("system_accent1_700", Color.parseColor("#2A3B54"));
            colorDivider = Color.parseColor("#2E3138");
        } else {
            colorBg = lookupColor("system_neutral1_50", Color.parseColor("#F6F7FA"));
            colorCard = Color.WHITE;
            colorTextPrimary = Color.parseColor("#1A1C1E");
            colorTextSecondary = Color.parseColor("#5F6368");
            colorAccent = lookupColor("system_accent1_600", Color.parseColor("#1A73E8"));
            colorAccentContainer = lookupColor("system_accent1_100", Color.parseColor("#D3E3FD"));
            colorDivider = Color.parseColor("#E3E6EC");
        }

        try {
            Window w = getWindow();
            w.setStatusBarColor(colorBg);
            w.setNavigationBarColor(colorBg);
            if (!dark && Build.VERSION.SDK_INT >= 23) {
                View decor = w.getDecorView();
                decor.setSystemUiVisibility(decor.getSystemUiVisibility()
                        | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
            }
        } catch (Throwable ignored) {}
    }

    private int lookupColor(String name, int fallback) {
        try {
            Resources res = getResources();
            int id = res.getIdentifier(name, "color", "android");
            if (id != 0) return res.getColor(id, getTheme());
        } catch (Throwable ignored) {}
        return fallback;
    }

    private int getStatusBarHeightPx() {
        int resId = getResources().getIdentifier("status_bar_height", "dimen", "android");
        return resId > 0 ? getResources().getDimensionPixelSize(resId) : dp(28);
    }

    private void loadConfig() {
        config.tapAction = prefs.getString(GestureConfig.KEY_TAP_ACTION, GestureConfig.DEFAULT_TAP_ACTION);
        config.tapTileSpec = prefs.getString(GestureConfig.KEY_TAP_TILE_SPEC, "");
        config.tapTileLabel = prefs.getString(GestureConfig.KEY_TAP_TILE_LABEL, "");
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
        config.chargeColorEnabled = prefs.getBoolean(GestureConfig.KEY_CHARGE_COLOR_ENABLED, GestureConfig.DEFAULT_BATTERY_STATE_COLOR_ENABLED);
        config.powerSaveColorEnabled = prefs.getBoolean(GestureConfig.KEY_POWER_SAVE_COLOR_ENABLED, GestureConfig.DEFAULT_BATTERY_STATE_COLOR_ENABLED);
        config.customChargeColor = prefs.getInt(GestureConfig.KEY_CUSTOM_CHARGE_COLOR, GestureConfig.DEFAULT_CUSTOM_CHARGE_COLOR);
        config.customLowBattColor = prefs.getInt(GestureConfig.KEY_CUSTOM_LOW_BATT_COLOR, GestureConfig.DEFAULT_CUSTOM_LOW_BATT_COLOR);
        config.customPowerSaveColor = prefs.getInt(GestureConfig.KEY_CUSTOM_POWER_SAVE_COLOR, GestureConfig.DEFAULT_CUSTOM_POWER_SAVE_COLOR);
        config.customVpnColor = prefs.getInt(GestureConfig.KEY_CUSTOM_VPN_COLOR, GestureConfig.DEFAULT_CUSTOM_VPN_COLOR);
        config.innerGapDp = GestureConfig.clampInnerGap(prefs.getInt(GestureConfig.KEY_INNER_GAP_DP, 0));
        config.cellDisplayMode = prefs.getString(GestureConfig.KEY_CELL_DISPLAY_MODE, GestureConfig.CELL_DISPLAY_ICON);
        config.singleDataSim = prefs.getBoolean(GestureConfig.KEY_SINGLE_DATA_SIM, false);
        config.capsuleFillEnabled = prefs.getBoolean(GestureConfig.KEY_CAPSULE_FILL_ENABLED, false);
        config.capsuleFillColor = prefs.getInt(GestureConfig.KEY_CAPSULE_FILL_COLOR, GestureConfig.DEFAULT_CAPSULE_FILL_COLOR);
        config.capsuleFillAlpha = GestureConfig.clampFillAlpha(prefs.getInt(GestureConfig.KEY_CAPSULE_FILL_ALPHA, GestureConfig.DEFAULT_CAPSULE_FILL_ALPHA));
    }

    private void saveAndBroadcast() {
        prefs.edit()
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

        Intent intent = new Intent(GestureConfig.ACTION_CONFIG_CHANGED);
        intent.setPackage("com.android.systemui");
        config.writeToIntent(intent);
        try {
            sendBroadcast(intent);
        } catch (Throwable ignored) {}
        refreshUi();
    }

    /**
     * 右上角「重启 SystemUI」：尝试通过 su 重启系统界面，无 Root 权限时弹窗提醒。
     */
    private void restartSystemUiWithRootCheck() {
        new Thread(() -> {
            boolean ok = false;
            try {
                Process p = Runtime.getRuntime().exec(new String[]{
                        "su", "-c", "pid=$(pidof com.android.systemui); if [ -n \"$pid\" ]; then kill $pid; else killall com.android.systemui; fi"
                });
                int code = p.waitFor();
                ok = (code == 0);
            } catch (Throwable ignored) {
                ok = false;
            }
            final boolean success = ok;
            runOnUiThread(() -> {
                if (success) {
                    Toast.makeText(this, "正在重启 SystemUI...", Toast.LENGTH_SHORT).show();
                } else {
                    new AlertDialog.Builder(this)
                            .setTitle("未获取超级用户权限")
                            .setMessage("重启 SystemUI 需要超级用户（Root）权限。\n\n请在 Magisk / KernelSU / APatch 等 Root 管理器中为 CapsuleBar 授予超级用户权限，或手动重启系统界面 / 重启手机。")
                            .setPositiveButton("知道了", null)
                            .show();
                }
            });
        }).start();
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    private void registerTilesReceiver() {
        IntentFilter filter = new IntentFilter(GestureConfig.ACTION_TILES_RESULT);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(tilesReceiver, filter, Context.RECEIVER_EXPORTED);
        } else {
            registerReceiver(tilesReceiver, filter);
        }
    }

    private void requestLiveTiles() {
        Intent req = new Intent(GestureConfig.ACTION_REQUEST_TILES);
        req.setPackage("com.android.systemui");
        try {
            sendBroadcast(req);
        } catch (Throwable ignored) {}
    }

    private View buildContentView() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(colorBg);
        scroll.setFillViewport(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(18);
        // 标题下移，留出充足顶部安全间距
        int topPad = Math.max(dp(44), getStatusBarHeightPx() + dp(18));
        root.setPadding(pad, topPad, pad, dp(36));
        scroll.addView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 顶部标题栏（左侧 CapsuleBar + 右上角重启 SystemUI 按钮）
        LinearLayout headerRow = new LinearLayout(this);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);

        TextView title = new TextView(this);
        title.setText("CapsuleBar");
        title.setTextColor(colorTextPrimary);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        titleCol.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("状态栏聚合胶囊 · v6.0 (API 101)");
        subtitle.setTextColor(colorTextSecondary);
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        LinearLayout.LayoutParams subLp = matchWrap();
        subLp.topMargin = dp(3);
        titleCol.addView(subtitle, subLp);

        headerRow.addView(titleCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button restartBtn = createPillButton("重启 SystemUI");
        restartBtn.setOnClickListener(v -> restartSystemUiWithRootCheck());
        headerRow.addView(restartBtn);

        LinearLayout.LayoutParams headerLp = matchWrap();
        headerLp.bottomMargin = dp(16);
        root.addView(headerRow, headerLp);

        // 状态与未生效提示卡片
        LinearLayout statusCard = createCard();
        LinearLayout statusRow = new LinearLayout(this);
        statusRow.setOrientation(LinearLayout.HORIZONTAL);
        statusRow.setGravity(Gravity.CENTER_VERTICAL);

        statusBanner = new TextView(this);
        statusBanner.setTextColor(colorTextPrimary);
        statusBanner.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        statusRow.addView(statusBanner, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button refreshBtn = createPillButton("刷新磁贴");
        refreshBtn.setOnClickListener(v -> {
            requestLiveTiles();
            Toast.makeText(this, "正在向系统界面请求快捷磁贴列表...", Toast.LENGTH_SHORT).show();
        });
        statusRow.addView(refreshBtn);
        statusCard.addView(statusRow);
        root.addView(statusCard, cardLp());

        // 外观、样式与位置缩放分组
        root.addView(createSectionHeader("样式与位置缩放"), sectionLp());
        LinearLayout visualCard = createCard();

        TextView stTitle = new TextView(this);
        stTitle.setText("图标显示样式");
        stTitle.setTextColor(colorTextPrimary);
        stTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        stTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        visualCard.addView(stTitle);

        LinearLayout styleBtnRow = new LinearLayout(this);
        styleBtnRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams sbrLp = matchWrap();
        sbrLp.topMargin = dp(8);
        sbrLp.bottomMargin = dp(4);

        styleCapsuleBtn = createPillButton("经典胶囊");
        styleCapsuleBtn.setOnClickListener(v -> {
            config.style = GestureConfig.STYLE_CAPSULE;
            saveAndBroadcast();
        });
        LinearLayout.LayoutParams scLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        scLp.rightMargin = dp(8);
        styleBtnRow.addView(styleCapsuleBtn, scLp);

        styleRingBtn = createPillButton("开放圆环");
        styleRingBtn.setOnClickListener(v -> {
            config.style = GestureConfig.STYLE_RING;
            saveAndBroadcast();
        });
        styleBtnRow.addView(styleRingBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        visualCard.addView(styleBtnRow, sbrLp);
        visualCard.addView(createDivider());

        // 大小缩放 60% ~ 150%
        scaleValue = addSliderRow(visualCard, "图标大小缩放", 90, progress -> {
            config.scalePercent = 60 + progress;
            scaleValue.setText(config.scalePercent + "%");
        }, this::saveAndBroadcast);
        scaleSeekBar = (SeekBar) visualCard.getChildAt(visualCard.getChildCount() - 1);
        visualCard.addView(createDivider());

        // 水平位置微调 -24dp ~ +24dp
        offsetXValue = addSliderRow(visualCard, "水平位置微调 (X)", 48, progress -> {
            config.offsetXdp = progress - 24;
            offsetXValue.setText(formatDpOffset(config.offsetXdp));
        }, this::saveAndBroadcast);
        offsetXSeekBar = (SeekBar) visualCard.getChildAt(visualCard.getChildCount() - 1);
        visualCard.addView(createDivider());

        // 垂直位置微调 -12dp ~ +12dp
        offsetYValue = addSliderRow(visualCard, "垂直位置微调 (Y)", 24, progress -> {
            config.offsetYdp = progress - 12;
            offsetYValue.setText(formatDpOffset(config.offsetYdp));
        }, this::saveAndBroadcast);
        offsetYSeekBar = (SeekBar) visualCard.getChildAt(visualCard.getChildCount() - 1);
        visualCard.addView(createDivider());

        // 胶囊内元素对称间距 -8dp ~ +8dp
        innerGapValue = addSliderRow(visualCard, "电量与网络图标间距（相对中心对称）", 16, progress -> {
            config.innerGapDp = progress - 8;
            innerGapValue.setText(formatDpOffset(config.innerGapDp));
        }, this::saveAndBroadcast);
        innerGapSeekBar = (SeekBar) visualCard.getChildAt(visualCard.getChildCount() - 1);
        visualCard.addView(createDivider());

        // 蜂窝数据显示方式
        TextView cellTitle = new TextView(this);
        cellTitle.setText("移动数据显示样式");
        cellTitle.setTextColor(colorTextPrimary);
        cellTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        cellTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        visualCard.addView(cellTitle);

        TextView cellDesc = new TextView(this);
        cellDesc.setText("使用蜂窝数据时，可选择一律显示流量图标，或显示具体网络制式（4G / 5G）");
        cellDesc.setTextColor(colorTextSecondary);
        cellDesc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        LinearLayout.LayoutParams cdLp = matchWrap();
        cdLp.topMargin = dp(2);
        visualCard.addView(cellDesc, cdLp);

        LinearLayout cellBtnRow = new LinearLayout(this);
        cellBtnRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams cbrLp = matchWrap();
        cbrLp.topMargin = dp(8);

        cellModeIconBtn = createPillButton("流量图标");
        cellModeIconBtn.setOnClickListener(v -> {
            config.cellDisplayMode = GestureConfig.CELL_DISPLAY_ICON;
            saveAndBroadcast();
        });
        LinearLayout.LayoutParams cmLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        cmLp.rightMargin = dp(8);
        cellBtnRow.addView(cellModeIconBtn, cmLp);

        cellModeGenBtn = createPillButton("显示 4G / 5G");
        cellModeGenBtn.setOnClickListener(v -> {
            config.cellDisplayMode = GestureConfig.CELL_DISPLAY_GEN;
            saveAndBroadcast();
        });
        cellBtnRow.addView(cellModeGenBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        visualCard.addView(cellBtnRow, cbrLp);
        visualCard.addView(createDivider());
        singleDataSimSwitch = addSwitchRow(visualCard, "仅显示上网卡信号", "双卡时只显示当前移动数据卡，胶囊上方用于电量进度", checked -> {
            config.singleDataSim = checked;
            saveAndBroadcast();
        });

        root.addView(visualCard, cardLp());

        // 覆盖范围分组
        root.addView(createSectionHeader("覆盖区域（修改后可点右上角重启 SystemUI）"), sectionLp());
        LinearLayout scopeCard = createCard();
        lockscreenSwitch = addSwitchRow(scopeCard, "覆盖锁屏状态栏", "在锁屏显示胶囊并隐藏锁屏原生电池/信号/Wi-Fi 图标", checked -> {
            config.showOnLockscreen = checked;
            saveAndBroadcast();
            Toast.makeText(this, "若锁屏未立即生效，请点击右上角重启 SystemUI", Toast.LENGTH_SHORT).show();
        });
        scopeCard.addView(createDivider());
        qsHeaderSwitch = addSwitchRow(scopeCard, "覆盖下拉状态栏", "在下拉通知栏/快捷设置顶栏显示胶囊并隐藏原生图标（支持 Android 17 与主流系统）", checked -> {
            config.showOnQsHeader = checked;
            saveAndBroadcast();
            Toast.makeText(this, "若下拉顶栏未立即生效，请点击右上角重启 SystemUI", Toast.LENGTH_SHORT).show();
        });

        root.addView(scopeCard, cardLp());

        // 颜色自定义分组
        root.addView(createSectionHeader("颜色设置"), sectionLp());
        LinearLayout colorCard = createCard();
        colorModeValue = addGestureRow(colorCard, "强调色模式", "控制低电量与隧道网络强调色，充电和省电模式颜色独立设置", this::showColorModePicker);

        colorCard.addView(createDivider());
        chargeColorSwitch = addSwitchRow(colorCard, "充电强调色", "充电时电量线条变色，默认绿色，独立于强调色模式", checked -> {
            config.chargeColorEnabled = checked;
            saveAndBroadcast();
        });
        colorCard.addView(createDivider());
        chargeSwatch = addColorRow(colorCard, "充电进度条颜色", () -> showColorPicker("充电进度条颜色", config.customChargeColor, c -> {
            config.customChargeColor = c; saveAndBroadcast();
        }));
        colorCard.addView(createDivider());
        powerSaveColorSwitch = addSwitchRow(colorCard, "省电模式强调色", "省电模式时电量线条变色，默认黄色，充电优先", checked -> {
            config.powerSaveColorEnabled = checked;
            saveAndBroadcast();
        });

        colorCard.addView(createDivider());
        powerSaveSwatch = addColorRow(colorCard, "省电模式进度条颜色", () -> showColorPicker("省电模式进度条颜色", config.customPowerSaveColor, c -> {
            config.customPowerSaveColor = c; saveAndBroadcast();
        }));

        customColorBox = new LinearLayout(this);
        customColorBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams ccbLp = matchWrap();
        ccbLp.topMargin = dp(8);
        customColorBox.addView(createDivider());
        lowBattSwatch = addColorRow(customColorBox, "低电量警告条颜色", () -> showColorPicker("低电量警告条颜色", config.customLowBattColor, c -> {
            config.customLowBattColor = c; saveAndBroadcast();
        }));
        customColorBox.addView(createDivider());
        vpnSwatch = addColorRow(customColorBox, "隧道网络指示颜色", () -> showColorPicker("隧道网络指示颜色", config.customVpnColor, c -> {
            config.customVpnColor = c; saveAndBroadcast();
        }));
        colorCard.addView(customColorBox, ccbLp);

        colorCard.addView(createDivider());
        capsuleFillSwitch = addSwitchRow(colorCard, "胶囊内背景填充", "为胶囊/圆环内部填充自定义颜色，可自由调节不透明度", checked -> {
            config.capsuleFillEnabled = checked;
            saveAndBroadcast();
        });
        capsuleFillColorBox = new LinearLayout(this);
        capsuleFillColorBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams fcbLp = matchWrap();
        fcbLp.topMargin = dp(4);
        capsuleFillColorBox.addView(createDivider());

        fillAlphaValue = addSliderRow(capsuleFillColorBox, "填充不透明度", 100, progress -> {
            config.capsuleFillAlpha = progress;
            fillAlphaValue.setText(progress + "%");
        }, this::saveAndBroadcast);
        fillAlphaSeekBar = (SeekBar) capsuleFillColorBox.getChildAt(capsuleFillColorBox.getChildCount() - 1);
        capsuleFillColorBox.addView(createDivider());

        capsuleFillSwatch = addColorRow(capsuleFillColorBox, "胶囊填充颜色", () -> showFillColorPicker("胶囊填充颜色", config.capsuleFillColor, c -> {
            config.capsuleFillColor = c;
            saveAndBroadcast();
        }));
        colorCard.addView(capsuleFillColorBox, fcbLp);

        root.addView(colorCard, cardLp());

        // 手势设置分组
        root.addView(createSectionHeader("胶囊触摸手势"), sectionLp());

        LinearLayout tapCard = createCard();
        tapActionValue = addGestureRow(tapCard, "单击胶囊", "默认：开关移动数据流量",
                () -> showActionPicker(true));
        tapTileContainer = addTileSelectorBlock(tapCard, true);
        tapTileValue = (TextView) tapTileContainer.getTag();
        root.addView(tapCard, cardLp());

        LinearLayout longCard = createCard();
        longActionValue = addGestureRow(longCard, "长按胶囊", "默认：开关省电模式",
                () -> showActionPicker(false));
        longTileContainer = addTileSelectorBlock(longCard, false);
        longTileValue = (TextView) longTileContainer.getTag();
        root.addView(longCard, cardLp());

        // 交互与低电阈值分组
        root.addView(createSectionHeader("低电阈值与交互反馈"), sectionLp());
        LinearLayout prefCard = createCard();

        LinearLayout lowBattHeader = new LinearLayout(this);
        lowBattHeader.setOrientation(LinearLayout.HORIZONTAL);
        lowBattHeader.setGravity(Gravity.CENTER_VERTICAL);

        TextView lbTitle = new TextView(this);
        lbTitle.setText("低电量红条阈值");
        lbTitle.setTextColor(colorTextPrimary);
        lbTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        lowBattHeader.addView(lbTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        lowBattValue = new TextView(this);
        lowBattValue.setTextColor(colorAccent);
        lowBattValue.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        lowBattValue.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        lowBattValue.setOnClickListener(v -> showManualThresholdDialog());
        lowBattHeader.addView(lowBattValue);
        prefCard.addView(lowBattHeader, matchWrap());

        TextView lbDesc = new TextView(this);
        lbDesc.setText("电量低于或等于该值（未充电）时外框变为警告色；设为 0% 可关闭（点击右侧数值可精确输入）");
        lbDesc.setTextColor(colorTextSecondary);
        lbDesc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        LinearLayout.LayoutParams lbDescLp = matchWrap();
        lbDescLp.topMargin = dp(2);
        lbDescLp.bottomMargin = dp(8);
        prefCard.addView(lbDesc, lbDescLp);

        lowBattSeekBar = new SeekBar(this);
        lowBattSeekBar.setMax(50);
        lowBattSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    config.lowBattThreshold = progress;
                    lowBattValue.setText(formatThreshold(progress));
                }
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                saveAndBroadcast();
            }
        });
        prefCard.addView(lowBattSeekBar, matchWrap());

        prefCard.addView(createDivider());

        hapticSwitch = addSwitchRow(prefCard, "触感反馈", "触发单击或长按时提供轻震动反馈", checked -> {
            config.hapticEnabled = checked;
            saveAndBroadcast();
        });
        prefCard.addView(createDivider());
        toastSwitch = addSwitchRow(prefCard, "操作提示 Toast", "执行手势动作后弹出简短状态提示", checked -> {
            config.toastEnabled = checked;
            saveAndBroadcast();
        });
        root.addView(prefCard, cardLp());

        // 视觉说明分组
        root.addView(createSectionHeader("视觉行为说明"), sectionLp());
        LinearLayout infoCard = createCard();
        TextView infoText = new TextView(this);
        infoText.setText("• 样式与点阵：支持经典胶囊与开放圆环两种样式；5G 显示 5 颗点，4G 及其他显示 4 颗点；单卡单行点，双卡双行（上 SIM1 下 SIM2），无卡保留 4 颗暗点。\n"
                + "• 网络图标：使用 Wi-Fi 时显示 Wi-Fi 图标，使用移动数据时切换为流量双箭头，均未连接时显示暗 Wi-Fi。\n"
                + "• 电量条与颜色：充电与省电模式颜色独立设置；低电量颜色可跟随系统或自定义；电量数字始终随背景黑白反色。\n"
                + "• 虚拟专用网络指示：在线时自动着色对应通道图标与信号点，并隐藏状态栏原生钥匙图标。\n"
                + "• 若修改自定义功能后未立即生效，请点击页面右上角「重启 SystemUI」按钮。");
        infoText.setTextColor(colorTextSecondary);
        infoText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        infoText.setLineSpacing(dp(4), 1f);
        infoCard.addView(infoText);
        root.addView(infoCard, cardLp());

        // 关于分组
        root.addView(createSectionHeader("关于"), sectionLp());
        LinearLayout aboutCard = createCard();
        addAboutRow(aboutCard, "酷安", COOLAPK_HANDLE, () -> {
            try {
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) {
                    cm.setPrimaryClip(ClipData.newPlainText("CoolApk", COOLAPK_HANDLE));
                    Toast.makeText(this, "已复制酷安账号：" + COOLAPK_HANDLE, Toast.LENGTH_SHORT).show();
                }
            } catch (Throwable ignored) {}
        });
        aboutCard.addView(createDivider());
        addAboutRow(aboutCard, "GitHub", GITHUB_URL_1, () -> openUrl(GITHUB_URL_1));
        aboutCard.addView(createDivider());
        addAboutRow(aboutCard, "GitHub", GITHUB_URL_2, () -> openUrl(GITHUB_URL_2));
        root.addView(aboutCard, cardLp());

        // 底部恢复默认按钮
        Button resetBtn = createPillButton("恢复默认设置");
        LinearLayout.LayoutParams resetLp = matchWrap();
        resetLp.topMargin = dp(8);
        resetBtn.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("恢复默认设置")
                .setMessage("将重置样式、缩放、微调、颜色与手势为默认值。")
                .setPositiveButton("确定", (d, w) -> {
                    config.tapAction = GestureConfig.DEFAULT_TAP_ACTION;
                    config.tapTileSpec = "";
                    config.tapTileLabel = "";
                    config.longAction = GestureConfig.DEFAULT_LONG_ACTION;
                    config.longTileSpec = "";
                    config.longTileLabel = "";
                    config.lowBattThreshold = GestureConfig.DEFAULT_LOW_BATT_THRESHOLD;
                    config.hapticEnabled = true;
                    config.toastEnabled = true;
                    config.style = GestureConfig.STYLE_CAPSULE;
                    config.offsetXdp = 0;
                    config.offsetYdp = 0;
                    config.scalePercent = 100;
                    config.showOnLockscreen = false;
                    config.showOnQsHeader = false;
                    config.colorMode = GestureConfig.COLOR_MODE_MONET;
                    config.chargeColorEnabled = GestureConfig.DEFAULT_BATTERY_STATE_COLOR_ENABLED;
                    config.powerSaveColorEnabled = GestureConfig.DEFAULT_BATTERY_STATE_COLOR_ENABLED;
                    config.customChargeColor = GestureConfig.DEFAULT_CUSTOM_CHARGE_COLOR;
                    config.customLowBattColor = GestureConfig.DEFAULT_CUSTOM_LOW_BATT_COLOR;
                    config.customPowerSaveColor = GestureConfig.DEFAULT_CUSTOM_POWER_SAVE_COLOR;
                    config.customVpnColor = GestureConfig.DEFAULT_CUSTOM_VPN_COLOR;
                    config.innerGapDp = 0;
                    config.cellDisplayMode = GestureConfig.CELL_DISPLAY_ICON;
                    config.singleDataSim = false;
                    config.capsuleFillEnabled = false;
                    config.capsuleFillColor = GestureConfig.DEFAULT_CAPSULE_FILL_COLOR;
                    config.capsuleFillAlpha = GestureConfig.DEFAULT_CAPSULE_FILL_ALPHA;
                    saveAndBroadcast();
                    Toast.makeText(this, "已恢复默认（如未立即生效请点右上角重启 SystemUI）", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("取消", null)
                .show());
        root.addView(resetBtn, resetLp);

        return scroll;
    }

    private interface IntConsumer { void accept(int val); }

    private TextView addSliderRow(LinearLayout parent, String title, int max,
                                  IntConsumer onProgress, Runnable onStop) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        TextView tvTitle = new TextView(this);
        tvTitle.setText(title);
        tvTitle.setTextColor(colorTextPrimary);
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        row.addView(tvTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvVal = new TextView(this);
        tvVal.setTextColor(colorAccent);
        tvVal.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        tvVal.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        row.addView(tvVal);
        parent.addView(row, matchWrap());

        SeekBar sb = new SeekBar(this);
        sb.setMax(max);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) onProgress.accept(progress);
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) { onStop.run(); }
        });
        LinearLayout.LayoutParams sbLp = matchWrap();
        sbLp.topMargin = dp(4);
        parent.addView(sb, sbLp);
        return tvVal;
    }

    private View addColorRow(LinearLayout parent, String label, Runnable onClick) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(4), 0, dp(4));
        row.setClickable(true);
        row.setFocusable(true);
        row.setOnClickListener(v -> onClick.run());

        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextColor(colorTextPrimary);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        row.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        View swatch = new View(this);
        int sz = dp(24);
        row.addView(swatch, new LinearLayout.LayoutParams(sz, sz));
        parent.addView(row, matchWrap());
        return swatch;
    }

    private void setSwatchColor(View swatch, int color) {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.OVAL);
        gd.setColor(color);
        gd.setStroke(dp(1), colorDivider);
        swatch.setBackground(gd);
    }

    private void showStylePicker() {
        String[] labels = new String[]{"经典胶囊（外框电量环 + 居中图标与电量数字）", "开放圆环（上方圆环 + 居中网络图标 + 底部单/双行信号点）"};
        int cur = GestureConfig.STYLE_RING.equals(config.style) ? 1 : 0;
        new AlertDialog.Builder(this)
                .setTitle("选择显示样式")
                .setSingleChoiceItems(labels, cur, (d, w) -> {
                    config.style = (w == 1) ? GestureConfig.STYLE_RING : GestureConfig.STYLE_CAPSULE;
                    saveAndBroadcast();
                    d.dismiss();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void showColorModePicker() {
        String[] labels = new String[]{"跟随系统莫奈取色（推荐）", "自定义颜色", "关闭其他强调色"};
        int cur = GestureConfig.COLOR_MODE_CUSTOM.equals(config.colorMode) ? 1
                : (GestureConfig.COLOR_MODE_OFF.equals(config.colorMode) ? 2 : 0);
        new AlertDialog.Builder(this)
                .setTitle("选择强调色模式")
                .setSingleChoiceItems(labels, cur, (d, w) -> {
                    config.colorMode = (w == 1) ? GestureConfig.COLOR_MODE_CUSTOM
                            : (w == 2 ? GestureConfig.COLOR_MODE_OFF : GestureConfig.COLOR_MODE_MONET);
                    saveAndBroadcast();
                    d.dismiss();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void showColorPicker(String title, int currentColor, IntConsumer onPicked) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(18), dp(12), dp(18), dp(6));

        // 2 行预设色板
        for (int rowIdx = 0; rowIdx < 2; rowIdx++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_HORIZONTAL);
            LinearLayout.LayoutParams rLp = matchWrap();
            rLp.bottomMargin = dp(10);
            for (int j = 0; j < 5; j++) {
                final int col = PRESET_COLORS[rowIdx * 5 + j];
                View dot = new View(this);
                setSwatchColor(dot, col);
                LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(dp(34), dp(34));
                dLp.leftMargin = dp(6);
                dLp.rightMargin = dp(6);
                row.addView(dot, dLp);
                dot.setTag(col);
            }
            wrap.addView(row, rLp);
        }

        EditText hexInput = new EditText(this);
        hexInput.setHint("#RRGGBB，例如 #4285F4");
        hexInput.setSingleLine(true);
        hexInput.setText(String.format("#%06X", (0xFFFFFF & currentColor)));
        wrap.addView(hexInput, matchWrap());

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(wrap)
                .setPositiveButton("确定", (d, w) -> {
                    try {
                        String raw = hexInput.getText().toString().trim();
                        if (!raw.startsWith("#")) raw = "#" + raw;
                        int parsed = Color.parseColor(raw);
                        onPicked.accept(parsed);
                    } catch (Throwable t) {
                        Toast.makeText(this, "颜色格式无效，请输入 #RRGGBB", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("取消", null)
                .create();

        // 给预设圆点绑点击事件直接选色并关闭
        for (int rowIdx = 0; rowIdx < 2; rowIdx++) {
            LinearLayout row = (LinearLayout) wrap.getChildAt(rowIdx);
            for (int j = 0; j < row.getChildCount(); j++) {
                View dot = row.getChildAt(j);
                final int col = (Integer) dot.getTag();
                dot.setOnClickListener(v -> {
                    onPicked.accept(col);
                    dialog.dismiss();
                });
            }
        }
        dialog.show();
    }

    private void showFillColorPicker(String title, int currentColor, IntConsumer onPicked) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(18), dp(12), dp(18), dp(6));

        for (int rowIdx = 0; rowIdx < 2; rowIdx++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_HORIZONTAL);
            LinearLayout.LayoutParams rLp = matchWrap();
            rLp.bottomMargin = dp(10);
            for (int j = 0; j < 5; j++) {
                final int col = PRESET_FILL_COLORS[rowIdx * 5 + j];
                View dot = new View(this);
                setSwatchColor(dot, col);
                LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(dp(34), dp(34));
                dLp.leftMargin = dp(6);
                dLp.rightMargin = dp(6);
                row.addView(dot, dLp);
                dot.setTag(col);
            }
            wrap.addView(row, rLp);
        }

        EditText hexInput = new EditText(this);
        hexInput.setHint("#AARRGGBB 或 #RRGGBB，例如 #55000000");
        hexInput.setSingleLine(true);
        hexInput.setText(String.format("#%08X", currentColor));
        wrap.addView(hexInput, matchWrap());

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(wrap)
                .setPositiveButton("确定", (d, w) -> {
                    try {
                        String raw = hexInput.getText().toString().trim();
                        if (!raw.startsWith("#")) raw = "#" + raw;
                        int parsed = Color.parseColor(raw);
                        onPicked.accept(parsed);
                    } catch (Throwable t) {
                        Toast.makeText(this, "颜色格式无效，请输入 #AARRGGBB 或 #RRGGBB", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("取消", null)
                .create();

        for (int rowIdx = 0; rowIdx < 2; rowIdx++) {
            LinearLayout row = (LinearLayout) wrap.getChildAt(rowIdx);
            for (int j = 0; j < row.getChildCount(); j++) {
                View dot = row.getChildAt(j);
                final int col = (Integer) dot.getTag();
                dot.setOnClickListener(v -> {
                    onPicked.accept(col);
                    dialog.dismiss();
                });
            }
        }
        dialog.show();
    }

    private String formatDpOffset(int v) {
        return (v > 0 ? "+" : "") + v + " dp";
    }

    private void addAboutRow(LinearLayout parent, String label, String value, Runnable onClick) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(4), 0, dp(4));
        row.setClickable(true);
        row.setFocusable(true);
        row.setOnClickListener(v -> onClick.run());

        TextView tvLabel = new TextView(this);
        tvLabel.setText(label);
        tvLabel.setTextColor(colorTextPrimary);
        tvLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        tvLabel.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        LinearLayout.LayoutParams lLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lLp.rightMargin = dp(12);
        row.addView(tvLabel, lLp);

        TextView tvVal = new TextView(this);
        tvVal.setText(value);
        tvVal.setTextColor(colorAccent);
        tvVal.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        tvVal.setGravity(Gravity.END);
        row.addView(tvVal, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        parent.addView(row, matchWrap());
    }

    private void openUrl(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Throwable t) {
            Toast.makeText(this, "无法打开链接：" + url, Toast.LENGTH_SHORT).show();
        }
    }

    private void showManualThresholdDialog() {
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setHint("0 ~ 50（0 表示关闭）");
        input.setText(String.valueOf(config.lowBattThreshold));
        input.setSingleLine(true);

        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(20), dp(10), dp(20), dp(4));
        wrap.addView(input, matchWrap());

        new AlertDialog.Builder(this)
                .setTitle("自定义低电量红条阈值 (%)")
                .setView(wrap)
                .setPositiveButton("确定", (d, w) -> {
                    try {
                        int val = Integer.parseInt(input.getText().toString().trim());
                        config.lowBattThreshold = GestureConfig.clampThreshold(val);
                        saveAndBroadcast();
                    } catch (Throwable ignored) {}
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private String formatThreshold(int v) {
        return v <= 0 ? "已关闭" : (v + "%");
    }

    private TextView addGestureRow(LinearLayout parent, String title, String hint, Runnable onClick) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setClickable(true);
        row.setFocusable(true);
        row.setOnClickListener(v -> onClick.run());

        TextView tvTitle = new TextView(this);
        tvTitle.setText(title);
        tvTitle.setTextColor(colorTextPrimary);
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        tvTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        row.addView(tvTitle);

        TextView tvValue = new TextView(this);
        tvValue.setTextColor(colorAccent);
        tvValue.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        LinearLayout.LayoutParams valLp = matchWrap();
        valLp.topMargin = dp(4);
        row.addView(tvValue, valLp);

        TextView tvHint = new TextView(this);
        tvHint.setText(hint + "（点击更改）");
        tvHint.setTextColor(colorTextSecondary);
        tvHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        LinearLayout.LayoutParams hintLp = matchWrap();
        hintLp.topMargin = dp(2);
        row.addView(tvHint, hintLp);

        parent.addView(row, matchWrap());
        return tvValue;
    }

    private LinearLayout addTileSelectorBlock(LinearLayout parent, boolean isTap) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams boxLp = matchWrap();
        boxLp.topMargin = dp(12);

        box.addView(createDivider());

        TextView tvTile = new TextView(this);
        tvTile.setTextColor(colorTextSecondary);
        tvTile.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        LinearLayout.LayoutParams tvLp = matchWrap();
        tvLp.topMargin = dp(10);
        tvLp.bottomMargin = dp(8);
        box.addView(tvTile, tvLp);

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);

        Button pickBtn = createPillButton("从快捷面板选择");
        pickBtn.setOnClickListener(v -> showLiveTilePicker(isTap));
        LinearLayout.LayoutParams b1Lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        b1Lp.rightMargin = dp(8);
        btnRow.addView(pickBtn, b1Lp);

        Button manualBtn = createPillButton("手动填 Spec/类名");
        manualBtn.setOnClickListener(v -> showManualTileDialog(isTap));
        LinearLayout.LayoutParams b2Lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        btnRow.addView(manualBtn, b2Lp);

        box.addView(btnRow, matchWrap());
        box.setTag(tvTile);
        parent.addView(box, boxLp);
        return box;
    }

    private interface OnSwitchChange { void onChanged(boolean checked); }

    private Switch addSwitchRow(LinearLayout parent, String title, String desc, OnSwitchChange listener) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(4), 0, dp(4));

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);

        TextView tvTitle = new TextView(this);
        tvTitle.setText(title);
        tvTitle.setTextColor(colorTextPrimary);
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        textCol.addView(tvTitle);

        TextView tvDesc = new TextView(this);
        tvDesc.setText(desc);
        tvDesc.setTextColor(colorTextSecondary);
        tvDesc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        LinearLayout.LayoutParams dLp = matchWrap();
        dLp.topMargin = dp(2);
        textCol.addView(tvDesc, dLp);

        row.addView(textCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Switch sw = new Switch(this);
        sw.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (buttonView.isPressed()) {
                listener.onChanged(isChecked);
            }
        });
        row.addView(sw);

        row.setOnClickListener(v -> {
            boolean next = !sw.isChecked();
            sw.setChecked(next);
            listener.onChanged(next);
        });
        parent.addView(row, matchWrap());
        return sw;
    }

    private void showActionPicker(boolean isTap) {
        String current = isTap ? config.tapAction : config.longAction;
        int checked = GestureConfig.getActionIndex(current);
        new AlertDialog.Builder(this)
                .setTitle(isTap ? "选择单击胶囊动作" : "选择长按胶囊动作")
                .setSingleChoiceItems(GestureConfig.ACTION_LABELS, checked, (dialog, which) -> {
                    String selected = GestureConfig.ACTION_VALUES[which];
                    if (isTap) {
                        config.tapAction = selected;
                    } else {
                        config.longAction = selected;
                    }
                    saveAndBroadcast();
                    dialog.dismiss();
                    if (GestureConfig.ACTION_QS_TILE.equals(selected)) {
                        requestLiveTiles();
                        String curSpec = isTap ? config.tapTileSpec : config.longTileSpec;
                        if (TextUtils.isEmpty(curSpec)) {
                            showLiveTilePicker(isTap);
                        }
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void showLiveTilePicker(boolean isTap) {
        if (liveTileSpecs.isEmpty()) {
            requestLiveTiles();
            new AlertDialog.Builder(this)
                    .setTitle("暂未拉取到快捷磁贴")
                    .setMessage("请确认模块已在 LSPosed 中勾选「系统界面」，点击右上角「重启 SystemUI」并下拉一次控制中心。\n\n你也可以先手动输入磁贴 Spec 或类名。")
                    .setPositiveButton("手动输入", (d, w) -> showManualTileDialog(isTap))
                    .setNeutralButton("重试拉取", (d, w) -> requestLiveTiles())
                    .setNegativeButton("取消", null)
                    .show();
            return;
        }

        String[] items = new String[liveTileSpecs.size() + 1];
        for (int i = 0; i < liveTileSpecs.size(); i++) {
            items[i] = liveTileLabels.get(i) + "\n(" + liveTileSpecs.get(i) + ")";
        }
        items[liveTileSpecs.size()] = "手动输入磁贴 Spec / 类名...";

        new AlertDialog.Builder(this)
                .setTitle("选择要触发的快捷磁贴（共 " + liveTileSpecs.size() + " 个）")
                .setItems(items, (dialog, which) -> {
                    if (which == liveTileSpecs.size()) {
                        showManualTileDialog(isTap);
                        return;
                    }
                    String spec = liveTileSpecs.get(which);
                    String label = liveTileLabels.get(which);
                    if (isTap) {
                        config.tapTileSpec = spec;
                        config.tapTileLabel = label;
                    } else {
                        config.longTileSpec = spec;
                        config.longTileLabel = label;
                    }
                    saveAndBroadcast();
                    Toast.makeText(this, "已绑定磁贴：" + label, Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void showManualTileDialog(boolean isTap) {
        EditText input = new EditText(this);
        input.setHint("如 wifi、flashlight 或 custom(包名/.服务名)");
        input.setText(isTap ? config.tapTileSpec : config.longTileSpec);
        input.setSingleLine(true);

        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(20), dp(10), dp(20), dp(4));
        wrap.addView(input, matchWrap());

        TextView tip = new TextView(this);
        tip.setText("支持填写：系统磁贴 spec（如 wifi / cell / bt / dnd）、第三方磁贴 custom(包名/.TileService)、类名关键字或磁贴显示名称。");
        tip.setTextColor(colorTextSecondary);
        tip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        LinearLayout.LayoutParams tLp = matchWrap();
        tLp.topMargin = dp(8);
        wrap.addView(tip, tLp);

        new AlertDialog.Builder(this)
                .setTitle("手动填写磁贴标识")
                .setView(wrap)
                .setPositiveButton("保存", (d, w) -> {
                    String spec = input.getText().toString().trim();
                    if (isTap) {
                        config.tapTileSpec = spec;
                        config.tapTileLabel = spec;
                    } else {
                        config.longTileSpec = spec;
                        config.longTileLabel = spec;
                    }
                    saveAndBroadcast();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void refreshUi() {
        boolean isRing = GestureConfig.STYLE_RING.equals(config.style);
        styleCapsuleBtn.setText(isRing ? "经典胶囊" : "✓ 经典胶囊");
        styleRingBtn.setText(isRing ? "✓ 开放圆环" : "开放圆环");
        styleCapsuleBtn.setAlpha(isRing ? 0.55f : 1.0f);
        styleRingBtn.setAlpha(isRing ? 1.0f : 0.55f);
        scaleSeekBar.setProgress(config.scalePercent - 60);
        scaleValue.setText(config.scalePercent + "%");
        offsetXSeekBar.setProgress(config.offsetXdp + 24);
        offsetXValue.setText(formatDpOffset(config.offsetXdp));
        offsetYSeekBar.setProgress(config.offsetYdp + 12);
        offsetYValue.setText(formatDpOffset(config.offsetYdp));
        innerGapSeekBar.setProgress(config.innerGapDp + 8);
        innerGapValue.setText(formatDpOffset(config.innerGapDp));

        boolean useGen = GestureConfig.CELL_DISPLAY_GEN.equals(config.cellDisplayMode);
        cellModeIconBtn.setText(useGen ? "流量图标" : "✓ 流量图标");
        cellModeGenBtn.setText(useGen ? "✓ 显示 4G / 5G" : "显示 4G / 5G");
        cellModeIconBtn.setAlpha(useGen ? 0.55f : 1.0f);
        cellModeGenBtn.setAlpha(useGen ? 1.0f : 0.55f);
        singleDataSimSwitch.setChecked(config.singleDataSim);

        lockscreenSwitch.setChecked(config.showOnLockscreen);
        qsHeaderSwitch.setChecked(config.showOnQsHeader);

        boolean customCol = GestureConfig.COLOR_MODE_CUSTOM.equals(config.colorMode);
        boolean offCol = GestureConfig.COLOR_MODE_OFF.equals(config.colorMode);
        colorModeValue.setText(customCol ? "自定义颜色" : (offCol ? "已关闭其他强调色" : "跟随系统莫奈取色"));
        chargeColorSwitch.setChecked(config.chargeColorEnabled);
        powerSaveColorSwitch.setChecked(config.powerSaveColorEnabled);
        customColorBox.setVisibility(customCol ? View.VISIBLE : View.GONE);
        setSwatchColor(chargeSwatch, config.customChargeColor);
        capsuleFillSwitch.setChecked(config.capsuleFillEnabled);
        capsuleFillColorBox.setVisibility(config.capsuleFillEnabled ? View.VISIBLE : View.GONE);

        fillAlphaSeekBar.setProgress(config.capsuleFillAlpha);
        fillAlphaValue.setText(config.capsuleFillAlpha + "%");
        int previewFill = Color.argb(
                Math.max(40, Math.round(255f * (config.capsuleFillAlpha / 100f))),
                Color.red(config.capsuleFillColor),
                Color.green(config.capsuleFillColor),
                Color.blue(config.capsuleFillColor)
        );
        setSwatchColor(capsuleFillSwatch, previewFill);
        setSwatchColor(lowBattSwatch, config.customLowBattColor);
        setSwatchColor(powerSaveSwatch, config.customPowerSaveColor);
        setSwatchColor(vpnSwatch, config.customVpnColor);

        tapActionValue.setText(GestureConfig.getActionLabel(config.tapAction));
        boolean tapIsTile = GestureConfig.ACTION_QS_TILE.equals(config.tapAction);
        tapTileContainer.setVisibility(tapIsTile ? View.VISIBLE : View.GONE);
        tapTileValue.setText(formatTileDisplay(config.tapTileLabel, config.tapTileSpec));

        longActionValue.setText(GestureConfig.getActionLabel(config.longAction));
        boolean longIsTile = GestureConfig.ACTION_QS_TILE.equals(config.longAction);
        longTileContainer.setVisibility(longIsTile ? View.VISIBLE : View.GONE);
        longTileValue.setText(formatTileDisplay(config.longTileLabel, config.longTileSpec));

        lowBattSeekBar.setProgress(config.lowBattThreshold);
        lowBattValue.setText(formatThreshold(config.lowBattThreshold));

        hapticSwitch.setChecked(config.hapticEnabled);
        toastSwitch.setChecked(config.toastEnabled);
        updateStatusBanner();
    }

    private void updateStatusBanner() {
        if (tilesLoaded && !liveTileSpecs.isEmpty()) {
            statusBanner.setText("已连接系统界面 · 获取到 " + liveTileSpecs.size() + " 个磁贴（若自定义项未生效请点右上角重启 SystemUI）");
        } else if (tilesLoaded) {
            statusBanner.setText("已连接系统界面 · 磁贴为空（请下拉一次控制中心，或点右上角重启 SystemUI）");
        } else {
            statusBanner.setText("等待系统界面响应… 若自定义功能未生效，请点右上角重启 SystemUI");
        }
    }

    private String formatTileDisplay(String label, String spec) {
        if (TextUtils.isEmpty(spec)) return "当前磁贴：未设置（请点击下方选择或填写）";
        if (!TextUtils.isEmpty(label) && !label.equals(spec)) return "当前磁贴：" + label + "  [" + spec + "]";
        return "当前磁贴：" + spec;
    }

    private LinearLayout createCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(colorCard);
        bg.setCornerRadius(dp(18));
        card.setBackground(bg);
        int p = dp(16);
        card.setPadding(p, p, p, p);
        return card;
    }

    private TextView createSectionHeader(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(colorAccent);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        return tv;
    }

    private Button createPillButton(String text) {
        Button btn = new Button(this);
        btn.setText(text);
        btn.setAllCaps(false);
        btn.setTextColor(colorAccent);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(colorAccentContainer);
        bg.setCornerRadius(dp(14));
        btn.setBackground(bg);
        btn.setPadding(dp(14), dp(8), dp(14), dp(8));
        btn.setMinHeight(dp(36));
        btn.setMinimumHeight(dp(36));
        return btn;
    }

    private View createDivider() {
        View v = new View(this);
        v.setBackgroundColor(colorDivider);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
        lp.topMargin = dp(8);
        lp.bottomMargin = dp(8);
        v.setLayoutParams(lp);
        return v;
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private LinearLayout.LayoutParams cardLp() {
        LinearLayout.LayoutParams lp = matchWrap();
        lp.bottomMargin = dp(12);
        return lp;
    }

    private LinearLayout.LayoutParams sectionLp() {
        LinearLayout.LayoutParams lp = matchWrap();
        lp.topMargin = dp(8);
        lp.bottomMargin = dp(8);
        lp.leftMargin = dp(4);
        return lp;
    }

    private int dp(int value) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics());
    }
}
