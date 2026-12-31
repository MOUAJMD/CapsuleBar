package com.circular.evox.core;

import android.annotation.SuppressLint;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.database.ContentObserver;
import android.provider.Settings;
import android.telephony.CellSignalStrength;
import android.telephony.ServiceState;
import android.telephony.SignalStrength;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyCallback;
import android.telephony.TelephonyDisplayInfo;
import android.telephony.TelephonyManager;

import com.circular.evox.CircularStatusView;
import com.circular.evox.HookBridge;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 跨厂商公共层：系统实时状态快照与监听（电量、省电模式、Wi-Fi、移动数据、VPN、双卡信号与 4G/5G 制式）。
 * 所有已挂载的胶囊视图（主状态栏 / 锁屏 / 下拉顶栏）共享此单一数据源。
 */
public final class CapsuleState {

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private volatile CapsuleViewManager viewManager;
    private volatile boolean systemDataBound = false;

    private volatile int snapBattery = 100;
    private volatile boolean snapCharging = false;
    private volatile boolean snapPowerSave = false;
    private volatile boolean snapWifiConn = false;
    private volatile int snapWifiLevel = 0;
    private volatile boolean snapCellActive = false;
    private volatile boolean snapVpnWifi = false;
    private volatile int snapVpnCellSlot = -1;
    private volatile int snapSim1Level = -1;
    private volatile int snapSim1MaxLevel = 4;
    private volatile int snapSim1Dbm = 0;
    private volatile boolean snapSim1Is5G = false;
    private volatile boolean snapSim1Roam = false;
    private volatile int snapSim2Level = -1;
    private volatile int snapSim2MaxLevel = 4;
    private volatile int snapSim2Dbm = 0;
    private volatile boolean snapSim2Is5G = false;
    private volatile boolean snapSim2Roam = false;
    private volatile String snapSim1NetGen = "4G";
    private volatile String snapSim2NetGen = "4G";
    private volatile int snapDataSlot = -1;
    private volatile boolean snapBtOn = false;
    private volatile boolean snapBtConnected = false;
    private volatile boolean snapNfcOn = false;
    private volatile int snapRingerMode = android.media.AudioManager.RINGER_MODE_NORMAL;
    private volatile float snapPowerWatts = -1f;
    private volatile boolean dualCellBattery = false;
    private volatile boolean snapAlarmOn = false;
    private volatile boolean snapLocationOn = false;
    private volatile boolean snapDndOn = false;
    private volatile boolean snapHotspotOn = false;
    private volatile float snapBatteryTempC = 0f;
    private volatile boolean snapAirplaneOn = false;
    private volatile long snapRxBps = 0L;
    private volatile long snapTxBps = 0L;
    private volatile int lastVoltageMv = 0;
    private volatile long lastRawCurrent = 0L;
    // 设备级电流单位锁存：Boolean.TRUE=µA，Boolean.FALSE=mA，null=未锁存动态识别；Google Pixel 等规范设备初始化即锁存为 µA
    private volatile Boolean currentIsMicroAmps =
            "google".equalsIgnoreCase(android.os.Build.BRAND) ? Boolean.TRUE : null;
    private volatile boolean currentNowSupported =
            "google".equalsIgnoreCase(android.os.Build.BRAND);

    public void attachViewManager(CapsuleViewManager vm) {
        this.viewManager = vm;
    }

    public String formatDiagSummary() {
        String curUnit = Boolean.TRUE.equals(currentIsMicroAmps) ? "uA"
                : (Boolean.FALSE.equals(currentIsMicroAmps) ? "mA" : "mA(auto)");
        String pwrStr = (snapPowerWatts >= 0f)
                ? String.format(java.util.Locale.US, "%.2fW", snapPowerWatts)
                : "N/A";
        return "bat=" + snapBattery + "% chg=" + snapCharging
                + " pwr=" + pwrStr
                + " rawCur=" + lastRawCurrent + " unit=" + curUnit
                + " volt=" + lastVoltageMv + "mV dualCell=" + dualCellBattery
                + " wifi=" + snapWifiConn + "(" + snapWifiLevel + ")"
                + " cell=" + snapCellActive + " dataSlot=" + snapDataSlot
                + " sim1=" + snapSim1Level + "/" + snapSim1MaxLevel + "(" + snapSim1NetGen + (snapSim1Dbm < 0 ? "," + snapSim1Dbm + "dBm" : "") + ")"
                + " sim2=" + snapSim2Level + "/" + snapSim2MaxLevel + "(" + snapSim2NetGen + (snapSim2Dbm < 0 ? "," + snapSim2Dbm + "dBm" : "") + ")"
                + " tunWifi=" + snapVpnWifi + " tunSlot=" + snapVpnCellSlot + " bt=" + (snapBtOn ? (snapBtConnected ? "conn" : "on") : "off");
    }

    public void applySnapshotToView(CircularStatusView v) {
        if (v == null) return;
        boolean changed = false;
        if (v.batteryLevel != snapBattery) { v.batteryLevel = snapBattery; changed = true; }
        if (v.isCharging != snapCharging) { v.setChargingState(snapCharging); changed = true; }
        if (v.isPowerSaveMode != snapPowerSave) { v.isPowerSaveMode = snapPowerSave; changed = true; }
        if (v.wifiConnected != snapWifiConn) { v.wifiConnected = snapWifiConn; changed = true; }
        if (v.wifiLevel != snapWifiLevel) { v.wifiLevel = snapWifiLevel; changed = true; }
        if (v.cellularDataActive != snapCellActive) { v.cellularDataActive = snapCellActive; changed = true; }
        if (v.vpnOnWifi != snapVpnWifi) { v.vpnOnWifi = snapVpnWifi; changed = true; }
        if (v.vpnCellularSlot != snapVpnCellSlot) { v.vpnCellularSlot = snapVpnCellSlot; changed = true; }
        if (v.sim1Level != snapSim1Level) { v.sim1Level = snapSim1Level; changed = true; }
        if (v.sim1MaxLevel != snapSim1MaxLevel) { v.sim1MaxLevel = snapSim1MaxLevel; changed = true; }
        if (v.sim1Is5G != snapSim1Is5G) { v.sim1Is5G = snapSim1Is5G; changed = true; }
        if (v.sim1Roam != snapSim1Roam) { v.sim1Roam = snapSim1Roam; changed = true; }
        if (v.sim2Level != snapSim2Level) { v.sim2Level = snapSim2Level; changed = true; }
        if (v.sim2MaxLevel != snapSim2MaxLevel) { v.sim2MaxLevel = snapSim2MaxLevel; changed = true; }
        if (v.sim2Is5G != snapSim2Is5G) { v.sim2Is5G = snapSim2Is5G; changed = true; }
        if (v.sim2Roam != snapSim2Roam) { v.sim2Roam = snapSim2Roam; changed = true; }
        if (!snapSim1NetGen.equals(v.sim1NetGen)) { v.sim1NetGen = snapSim1NetGen; changed = true; }
        if (!snapSim2NetGen.equals(v.sim2NetGen)) { v.sim2NetGen = snapSim2NetGen; changed = true; }
        if (v.dataSlot != snapDataSlot) { v.dataSlot = snapDataSlot; changed = true; }
        if (v.btOn != snapBtOn) { v.btOn = snapBtOn; changed = true; }
        if (v.btConnected != snapBtConnected) { v.btConnected = snapBtConnected; changed = true; }
        if (v.nfcOn != snapNfcOn) { v.nfcOn = snapNfcOn; changed = true; }
        if (v.ringerMode != snapRingerMode) { v.ringerMode = snapRingerMode; changed = true; }
        if (Math.abs(v.powerWatts - snapPowerWatts) > 0.05f || (snapPowerWatts == 0f && v.powerWatts != 0f)) { v.powerWatts = snapPowerWatts; changed = true; }
        if (v.alarmOn != snapAlarmOn) { v.alarmOn = snapAlarmOn; changed = true; }
        if (v.locationOn != snapLocationOn) { v.locationOn = snapLocationOn; changed = true; }
        if (v.dndOn != snapDndOn) { v.dndOn = snapDndOn; changed = true; }
        if (v.hotspotOn != snapHotspotOn) { v.hotspotOn = snapHotspotOn; changed = true; }
        if (Math.abs(v.batteryTempC - snapBatteryTempC) > 0.1f) { v.batteryTempC = snapBatteryTempC; changed = true; }
        if (v.airplaneOn != snapAirplaneOn) { v.airplaneOn = snapAirplaneOn; changed = true; }
        if (v.rxBps != snapRxBps) { v.rxBps = snapRxBps; changed = true; }
        if (v.txBps != snapTxBps) { v.txBps = snapTxBps; changed = true; }
        if (changed) {
            v.postInvalidate();
        }
    }

    public void syncSnapshotToAllActiveViews() {
        mainHandler.post(() -> {
            CapsuleViewManager vm = viewManager;
            if (vm == null) return;
            for (CircularStatusView v : vm.getActiveViewsSnapshot()) {
                applySnapshotToView(v);
            }
        });
    }

    public void ensureSystemDataBound(Context context) {
        if (systemDataBound || context == null) return;
        synchronized (this) {
            if (systemDataBound) return;
            systemDataBound = true;
        }
        Context appCtx = context.getApplicationContext() != null ? context.getApplicationContext() : context;
        bindSystemDataOnce(appCtx);
    }

    private int resolveGlobalDataSlot() {
        try {
            int activeSub = SubscriptionManager.getActiveDataSubscriptionId();
            if (SubscriptionManager.isValidSubscriptionId(activeSub)) {
                int slot = SubscriptionManager.getSlotIndex(activeSub);
                if (slot == 0 || slot == 1) return slot;
            }
        } catch (Throwable ignored) {}
        try {
            int defSub = SubscriptionManager.getDefaultDataSubscriptionId();
            if (SubscriptionManager.isValidSubscriptionId(defSub)) {
                int slot = SubscriptionManager.getSlotIndex(defSub);
                if (slot == 0 || slot == 1) return slot;
            }
        } catch (Throwable ignored) {}
        if (snapSim1Level >= 0 && snapSim2Level < 0) return 0;
        if (snapSim2Level >= 0 && snapSim1Level < 0) return 1;
        if (snapSim1Level < 0 && snapSim2Level < 0) return -1;
        return 0;
    }

    /**
     * 精确判定是否正在真实充电：
     * - 仅 BATTERY_STATUS_CHARGING 且已接通电源（EXTRA_PLUGGED != 0）才视为充电中；
     * - 达到 80%/85% 充电上限停充（系统报 FULL / NOT_CHARGING 或内核 BatteryManager 实时状态不再为 CHARGING）时返回 false，
     *   与 Scene 等底层检测保持一致。
     */
    private static boolean isSystemPowerSaveOn(Context ctx, PowerManager pm) {
        boolean aosp = false;
        try {
            if (pm != null) aosp = pm.isPowerSaveMode();
        } catch (Throwable ignored) {}
        if (aosp) return true;
        try {
            if (ctx != null && Settings.System.getInt(ctx.getContentResolver(), "POWER_SAVE_MODE_OPEN", 0) == 1) {
                return true;
            }
        } catch (Throwable ignored) {}
        return false;
    }


    public void setDualCellBattery(boolean enabled) {
        if (this.dualCellBattery == enabled) return;
        this.dualCellBattery = enabled;
        if (snapPowerWatts > 0.05f) {
            snapPowerWatts = enabled ? (snapPowerWatts * 2f) : (snapPowerWatts * 0.5f);
            syncSnapshotToAllActiveViews();
        }
    }

    private static long readSysfsLong(String path) {
        java.io.BufferedReader br = null;
        try {
            br = new java.io.BufferedReader(new java.io.FileReader(path));
            String line = br.readLine();
            if (line != null) {
                return Long.parseLong(line.trim());
            }
        } catch (Throwable ignored) {
        } finally {
            if (br != null) {
                try { br.close(); } catch (Throwable ignored) {}
            }
        }
        return Long.MIN_VALUE;
    }

    private static int normalizeVoltageMv(long rawV) {
        if (rawV <= 0 || rawV == Long.MIN_VALUE) return 0;
        if (rawV > 100000L) return (int) (rawV / 1000L);
        if (rawV < 100L) return (int) (rawV * 1000L);
        return (int) rawV;
    }

    private float normalizeCurrentMa(long rawCurrent, boolean charging, int voltageMv) {
        if (rawCurrent == Long.MIN_VALUE || rawCurrent == Integer.MIN_VALUE || rawCurrent == 0L) return 0f;
        long absRaw = Math.abs(rawCurrent);
        float absCurrent = (float) absRaw;

        // 1. 已锁存为 µA：后续无论电流多小（如满电涓流 312 µA / 8000 µA），均强制除以 1000 换算为 mA
        if (Boolean.TRUE.equals(currentIsMicroAmps)) {
            return absCurrent / 1000f;
        }

        // 2. 运行期自动锁存：任意一次读数 > 50000 即永久锁存为 µA
        // （兼容部分 OEM 67W–120W 快充以 mA 上报时可达 15000–30000 mA）
        if (absRaw > 50000L) {
            currentIsMicroAmps = Boolean.TRUE;
            return absCurrent / 1000f;
        }

        // 3. 未锁存冷启动兜底（防重启 SystemUI 时恰好 100% 满电涓流）：
        // 非充电状态下若按 mA 估算功率 > 20W 或绝对值 > 5000，按 µA 换算并锁存
        if (!charging) {
            float estWattsAsMa = (voltageMv > 0) ? ((absCurrent * voltageMv) / 1_000_000f) : 0f;
            if (dualCellBattery) estWattsAsMa *= 2f;
            if (estWattsAsMa > 20f || absCurrent > 5000f) {
                currentIsMicroAmps = Boolean.TRUE;
                return absCurrent / 1000f;
            }
        }

        return absCurrent;
    }

    private float readCurrentMaWithFallback(Context ctx, boolean charging, int voltageMv) {
        boolean sawValidZero = false;
        if (ctx != null) {
            try {
                BatteryManager bm = (BatteryManager) ctx.getSystemService(Context.BATTERY_SERVICE);
                if (bm != null) {
                    int now = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
                    if (now != Integer.MIN_VALUE) {
                        if (now != 0) {
                            currentNowSupported = true;
                            lastRawCurrent = now;
                            return normalizeCurrentMa(now, charging, voltageMv);
                        }
                        sawValidZero = true;
                        if (currentNowSupported) {
                            lastRawCurrent = 0L;
                            return 0f;
                        }
                    }
                    int avg = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE);
                    if (avg != Integer.MIN_VALUE) {
                        if (avg != 0) {
                            lastRawCurrent = avg;
                            return normalizeCurrentMa(avg, charging, voltageMv);
                        }
                        sawValidZero = true;
                    }
                }
            } catch (Throwable ignored) {}
        }
        for (String p : new String[]{
                "/sys/class/power_supply/battery/current_now",
                "/sys/class/power_supply/bms/current_now",
                "/sys/class/power_supply/battery/current_avg"
        }) {
            long raw = readSysfsLong(p);
            if (raw != Long.MIN_VALUE) {
                if (raw != 0L) {
                    lastRawCurrent = raw;
                    return normalizeCurrentMa(raw, charging, voltageMv);
                }
                sawValidZero = true;
            }
        }
        if (sawValidZero) {
            lastRawCurrent = 0L;
            return 0f;
        }
        return -1f;
    }

    private static int resolveVoltageMvWithFallback(int intentVoltage) {
        int mv = normalizeVoltageMv(intentVoltage);
        if (mv >= 2500 && mv <= 20000) return mv;
        for (String p : new String[]{
                "/sys/class/power_supply/battery/voltage_now",
                "/sys/class/power_supply/bms/voltage_now"
        }) {
            mv = normalizeVoltageMv(readSysfsLong(p));
            if (mv >= 2500 && mv <= 20000) return mv;
        }
        return 0;
    }

    private float readBatteryPowerWatts(Context ctx, Intent batteryIntent) {
        if (ctx == null || batteryIntent == null) return snapPowerWatts;
        try {
            int voltageMv = resolveVoltageMvWithFallback(batteryIntent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0));
            if (voltageMv <= 0) return snapPowerWatts;
            boolean charging = resolveIsCharging(ctx, batteryIntent);
            float currentMa = readCurrentMaWithFallback(ctx, charging, voltageMv);
            if (currentMa < 0f) return snapPowerWatts;
            if (currentMa == 0f) return 0f;
            float watts = (currentMa * voltageMv) / 1_000_000f;
            if (dualCellBattery) watts *= 2f;
            if (watts >= 360f) return snapPowerWatts;
            return (watts > 0.05f) ? watts : 0f;
        } catch (Throwable ignored) {
            return snapPowerWatts;
        }
    }

    private float readLivePowerWatts(Context ctx) {
        if (ctx == null) return snapPowerWatts;
        try {
            int voltageMv = resolveVoltageMvWithFallback(lastVoltageMv);
            if (voltageMv <= 0) return snapPowerWatts;
            float currentMa = readCurrentMaWithFallback(ctx, snapCharging, voltageMv);
            if (currentMa < 0f) return snapPowerWatts;
            if (currentMa == 0f) return 0f;
            float watts = (currentMa * voltageMv) / 1_000_000f;
            if (dualCellBattery) watts *= 2f;
            if (watts >= 360f) return snapPowerWatts;
            return (watts > 0.05f) ? watts : 0f;
        } catch (Throwable ignored) {
            return snapPowerWatts;
        }
    }

    private static boolean resolveIsCharging(Context ctx, Intent intent) {
        if (intent == null) return false;
        int status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        int plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
        // 仅 BATTERY_STATUS_CHARGING 且已插电时视为充电中：
        // - 80%/85% 充电上限停充时系统报 FULL / NOT_CHARGING / DISCHARGING，自然返回 false；
        // - 不再二次校验 BatteryManager HAL 属性，避免各厂商 HAL 返回值滞后/非标导致全机型充电强调色丢失。
        return status == BatteryManager.BATTERY_STATUS_CHARGING && plugged != 0;
    }

    /**
     * 校验是否为真正连接外部 AP 的 Wi-Fi 客户端网络，过滤移动热点（SoftAP）/ Wi-Fi P2P / 未关联 AP 的本地接口。
     */
    @SuppressLint("MissingPermission")
    private static boolean isRealWifiClientNetwork(NetworkCapabilities caps, WifiManager wm) {
        if (caps == null) return false;
        if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return false;
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return false;
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)) return false;
        // Android 12+ 的默认 NetworkCallback 会脱敏 WifiInfo（networkId=-1, rssi=-127），
        // 绝不能据此拒绝真实已连 Wi-Fi；仅在 Wi-Fi 开关已关闭（纯热点 SoftAP 模式）时过滤
        if (wm != null) {
            try {
                if (!wm.isWifiEnabled()) return false;
            } catch (Throwable ignored) {}
        }
        return true;
    }

    /**
     * 跨厂商 Wi-Fi 信号格数归一化到 0..4（修复 OriginOS 等系统 getMaxSignalLevel() != 4 导致满格映射异常）。
     */
    private static int normalizeWifiLevel(WifiManager wm, int rssi) {
        if (wm == null) return 4;
        try {
            int raw = wm.calculateSignalLevel(rssi);
            int maxLvl = 4;
            try {
                maxLvl = wm.getMaxSignalLevel();
            } catch (Throwable ignored) {}
            if (maxLvl > 0 && maxLvl != 4) {
                raw = Math.round(raw * 4f / Math.max(1, maxLvl));
            }
            return Math.max(0, Math.min(4, raw));
        } catch (Throwable ignored) {
            return 4;
        }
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
                    if (level >= 0 && scale > 0) {
                        snapBattery = (level * 100) / scale;
                    }
                    snapCharging = resolveIsCharging(ctx, intent);
                    lastVoltageMv = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, lastVoltageMv);
                    snapPowerWatts = readBatteryPowerWatts(ctx, intent);
                    int rawTemp = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0);
                    if (rawTemp > 0) snapBatteryTempC = rawTemp / 10f;
                    syncSnapshotToAllActiveViews();
                }
            }, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (stickyBat != null) {
                int level = stickyBat.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int scale = stickyBat.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
                if (level >= 0 && scale > 0) snapBattery = (level * 100) / scale;
                snapCharging = resolveIsCharging(context, stickyBat);
                lastVoltageMv = stickyBat.getIntExtra(BatteryManager.EXTRA_VOLTAGE, lastVoltageMv);
                snapPowerWatts = readBatteryPowerWatts(context, stickyBat);
                int rawTemp = stickyBat.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0);
                if (rawTemp > 0) snapBatteryTempC = rawTemp / 10f;
                syncSnapshotToAllActiveViews();
            }

            // 1.5 省电模式监听（同时兼容 AOSP PowerManager 与小米 MIUI/HyperOS POWER_SAVE_MODE_OPEN）
            final PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
            final Runnable refreshPowerSave = () -> {
                boolean ps = isSystemPowerSaveOn(context, pm);
                if (snapPowerSave != ps) {
                    snapPowerSave = ps;
                    syncSnapshotToAllActiveViews();
                }
            };
            snapPowerSave = isSystemPowerSaveOn(context, pm);
            syncSnapshotToAllActiveViews();
            try {
                BroadcastReceiver psReceiver = new BroadcastReceiver() {
                    @Override
                    public void onReceive(Context ctx, Intent intent) {
                        refreshPowerSave.run();
                    }
                };
                IntentFilter psFilter = new IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED);
                psFilter.addAction("miui.intent.action.POWER_SAVE_MODE_CHANGED");
                // Android 14+ 对非系统受保护广播（如非小米 ROM 上的 miui.intent.action.*）强制要求 RECEIVER_EXPORTED，
                // 否则会抛 SecurityException 导致后续 Wi-Fi/蜂窝/VPN/信号监听全部中断
                if (android.os.Build.VERSION.SDK_INT >= 33) {
                    context.registerReceiver(psReceiver, psFilter, Context.RECEIVER_EXPORTED);
                } else {
                    context.registerReceiver(psReceiver, psFilter);
                }
            } catch (Throwable ignored) {
                try {
                    context.registerReceiver(new BroadcastReceiver() {
                        @Override
                        public void onReceive(Context ctx, Intent intent) {
                            refreshPowerSave.run();
                        }
                    }, new IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED));
                } catch (Throwable ignored2) {}
            }
            try {
                context.getContentResolver().registerContentObserver(
                        Settings.System.getUriFor("POWER_SAVE_MODE_OPEN"),
                        false,
                        new ContentObserver(mainHandler) {
                            @Override
                            public void onChange(boolean selfChange) {
                                refreshPowerSave.run();
                            }
                        });
            } catch (Throwable ignored) {}

            // 2. 独立监听 Wi-Fi 与移动数据（排除热点 SoftAP / P2P / 本地无互联网 Wi-Fi 接口）
            ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            WifiManager wm = (WifiManager) context.getSystemService(Context.WIFI_SERVICE);
            final Set<Network> activeWifiNets = Collections.synchronizedSet(new HashSet<>());
            final int[] wifiLvl = {4};
            final Set<Network> activeCellNets = Collections.synchronizedSet(new HashSet<>());

            final Runnable applyNetIcon = () -> {
                boolean wifiEnabled = true;
                if (wm != null) {
                    try { wifiEnabled = wm.isWifiEnabled(); } catch (Throwable ignored) {}
                }
                boolean onWifi = wifiEnabled && !activeWifiNets.isEmpty();
                boolean onCell = !activeCellNets.isEmpty();
                boolean decidedByDefault = false;
                if (cm != null) {
                    try {
                        Network defNet = cm.getActiveNetwork();
                        NetworkCapabilities defCaps = defNet != null ? cm.getNetworkCapabilities(defNet) : null;
                        if (defCaps != null) {
                            boolean defVpn = defCaps.hasTransport(NetworkCapabilities.TRANSPORT_VPN);
                            boolean defWifi = defCaps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
                            boolean defCell = defCaps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR);
                            if (!defVpn) {
                                if (defWifi && wifiEnabled) {
                                    onWifi = true;
                                    onCell = false;
                                    decidedByDefault = true;
                                    int rssi = defCaps.getSignalStrength();
                                    if ((rssi == SignalStrength.INVALID || rssi <= -127) && wm != null) {
                                        try {
                                            WifiInfo wi = wm.getConnectionInfo();
                                            if (wi != null && wi.getRssi() > -127 && wi.getRssi() < 0) {
                                                rssi = wi.getRssi();
                                            }
                                        } catch (Throwable ignored) {}
                                    }
                                    if (rssi != SignalStrength.INVALID && rssi > -127 && wm != null) {
                                        wifiLvl[0] = normalizeWifiLevel(wm, rssi);
                                    } else if (wifiLvl[0] <= 0) {
                                        wifiLvl[0] = 4;
                                    }
                                } else if (defCell && !defWifi) {
                                    // 明确处于蜂窝数据路由时，同步置 onCell=true，避免 cellReq 回调漏触发导致误显示 Wi-Fi 未连接
                                    onWifi = false;
                                    onCell = true;
                                    if (defNet != null) activeCellNets.add(defNet);
                                    decidedByDefault = true;
                                }
                            }
                        }
                    } catch (Throwable ignored) {}
                }
                if (!decidedByDefault) {
                    onCell = !onWifi && !activeCellNets.isEmpty();
                }
                int lvl = onWifi ? Math.max(1, wifiLvl[0]) : 0;
                snapWifiConn = onWifi;
                snapCellActive = onCell;
                snapWifiLevel = lvl;
                syncSnapshotToAllActiveViews();
            };

            NetworkRequest wifiReq = new NetworkRequest.Builder()
                    .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                    .build();
            cm.registerNetworkCallback(wifiReq, new ConnectivityManager.NetworkCallback() {
                @Override
                public void onAvailable(Network network) {
                    NetworkCapabilities caps = cm != null ? cm.getNetworkCapabilities(network) : null;
                    if (isRealWifiClientNetwork(caps, wm)) {
                        activeWifiNets.add(network);
                    } else {
                        activeWifiNets.remove(network);
                    }
                    applyNetIcon.run();
                    // ColorOS 15/17 从数据切回已保存 Wi-Fi 时默认路由可能滞后数百毫秒，补两次延迟复核避免信标卡死
                    mainHandler.postDelayed(applyNetIcon, 400);
                    mainHandler.postDelayed(applyNetIcon, 1000);
                }

                @Override
                public void onCapabilitiesChanged(Network network, NetworkCapabilities caps) {
                    if (isRealWifiClientNetwork(caps, wm)) {
                        activeWifiNets.add(network);
                        int rssi = caps.getSignalStrength();
                        if ((rssi == SignalStrength.INVALID || rssi <= -127) && wm != null) {
                            try {
                                WifiInfo wi = wm.getConnectionInfo();
                                if (wi != null && wi.getRssi() > -127 && wi.getRssi() < 0) {
                                    rssi = wi.getRssi();
                                }
                            } catch (Throwable ignored) {}
                        }
                        wifiLvl[0] = (rssi != SignalStrength.INVALID && rssi > -127 && wm != null)
                                ? normalizeWifiLevel(wm, rssi) : 4;
                    } else {
                        activeWifiNets.remove(network);
                    }
                    applyNetIcon.run();
                }

                @Override
                public void onLost(Network network) {
                    activeWifiNets.remove(network);
                    if (activeWifiNets.isEmpty()) wifiLvl[0] = 0;
                    applyNetIcon.run();
                }
            });

            try {
                context.registerReceiver(new BroadcastReceiver() {
                    @Override
                    public void onReceive(Context ctx, Intent intent) {
                        int state = intent.getIntExtra(WifiManager.EXTRA_WIFI_STATE, WifiManager.WIFI_STATE_UNKNOWN);
                        if (state == WifiManager.WIFI_STATE_DISABLED || state == WifiManager.WIFI_STATE_DISABLING) {
                            activeWifiNets.clear();
                            wifiLvl[0] = 0;
                            applyNetIcon.run();
                        } else if (state == WifiManager.WIFI_STATE_ENABLED) {
                            mainHandler.postDelayed(applyNetIcon, 300);
                            mainHandler.postDelayed(applyNetIcon, 900);
                        }
                    }
                }, new IntentFilter(WifiManager.WIFI_STATE_CHANGED_ACTION));
            } catch (Throwable ignored) {}

            try {
                NetworkRequest cellReq = new NetworkRequest.Builder()
                        .addTransportType(NetworkCapabilities.TRANSPORT_CELLULAR)
                        .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build();
                cm.registerNetworkCallback(cellReq, new ConnectivityManager.NetworkCallback() {
                    @Override
                    public void onAvailable(Network network) {
                        activeCellNets.add(network);
                        snapDataSlot = resolveGlobalDataSlot();
                        applyNetIcon.run();
                    }

                    @Override
                    public void onLost(Network network) {
                        activeCellNets.remove(network);
                        applyNetIcon.run();
                    }
                });
            } catch (Throwable t) {
                HookBridge.log("CapsuleBar cell-listener FAIL: " + t);
            }

            try {
                cm.registerDefaultNetworkCallback(new ConnectivityManager.NetworkCallback() {
                    @Override
                    public void onAvailable(Network network) {
                        snapDataSlot = resolveGlobalDataSlot();
                        applyNetIcon.run();
                    }

                    @Override
                    public void onCapabilitiesChanged(Network network, NetworkCapabilities caps) {
                        applyNetIcon.run();
                    }

                    @Override
                    public void onLost(Network network) {
                        mainHandler.postDelayed(applyNetIcon, 150);
                    }
                });
            } catch (Throwable t) {
                HookBridge.log("CapsuleBar defaultNet-listener FAIL: " + t);
            }
            applyNetIcon.run();

            // 2.5 蓝牙、NFC 与响铃模式监听（供自定义胶囊/圆环显示项使用）
            final Runnable refreshBt = () -> {
                try {
                    android.bluetooth.BluetoothManager bm = (android.bluetooth.BluetoothManager) context.getSystemService(Context.BLUETOOTH_SERVICE);
                    android.bluetooth.BluetoothAdapter ba = (bm != null) ? bm.getAdapter() : android.bluetooth.BluetoothAdapter.getDefaultAdapter();
                    boolean on = ba != null && ba.isEnabled();
                    boolean conn = false;
                    if (on) {
                        try {
                            int[] profiles = new int[]{
                                    android.bluetooth.BluetoothProfile.A2DP,
                                    android.bluetooth.BluetoothProfile.HEADSET,
                                    4,  // HID_HOST
                                    android.bluetooth.BluetoothProfile.GATT,
                                    21, // HEARING_AID
                                    22  // LE_AUDIO
                            };
                            for (int pf : profiles) {
                                try {
                                    if (ba.getProfileConnectionState(pf) == android.bluetooth.BluetoothProfile.STATE_CONNECTED) {
                                        conn = true;
                                        break;
                                    }
                                } catch (Throwable ignored) {}
                            }
                            if (!conn) {
                                try {
                                    java.lang.reflect.Method m = ba.getClass().getMethod("getConnectionState");
                                    Object st = m.invoke(ba);
                                    if (st instanceof Integer && ((Integer) st) == android.bluetooth.BluetoothAdapter.STATE_CONNECTED) {
                                        conn = true;
                                    }
                                } catch (Throwable ignored) {}
                            }
                            if (!conn && bm != null) {
                                int[] gattProfiles = new int[]{
                                        android.bluetooth.BluetoothProfile.GATT,
                                        android.bluetooth.BluetoothProfile.GATT_SERVER
                                };
                                for (int gp : gattProfiles) {
                                    try {
                                        java.util.List<android.bluetooth.BluetoothDevice> gattDevs =
                                                bm.getConnectedDevices(gp);
                                        if (gattDevs != null && !gattDevs.isEmpty()) {
                                            conn = true;
                                            break;
                                        }
                                    } catch (Throwable ignored) {}
                                }
                            }
                            if (!conn) {
                                try {
                                    java.util.Set<android.bluetooth.BluetoothDevice> bonded = ba.getBondedDevices();
                                    if (bonded != null && !bonded.isEmpty()) {
                                        java.lang.reflect.Method isConnM =
                                                android.bluetooth.BluetoothDevice.class.getMethod("isConnected");
                                        for (android.bluetooth.BluetoothDevice dev : bonded) {
                                            if (dev == null) continue;
                                            try {
                                                Object r = isConnM.invoke(dev);
                                                if (Boolean.TRUE.equals(r)) {
                                                    conn = true;
                                                    break;
                                                }
                                            } catch (Throwable ignored) {}
                                        }
                                    }
                                } catch (Throwable ignored) {}
                            }
                        } catch (Throwable ignored) {}
                    }
                    snapBtOn = on;
                    snapBtConnected = conn;
                } catch (Throwable ignored) {}
                syncSnapshotToAllActiveViews();
            };
            refreshBt.run();
            try {
                IntentFilter btFilter = new IntentFilter();
                btFilter.addAction(android.bluetooth.BluetoothAdapter.ACTION_STATE_CHANGED);
                btFilter.addAction(android.bluetooth.BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED);
                btFilter.addAction(android.bluetooth.BluetoothDevice.ACTION_ACL_CONNECTED);
                btFilter.addAction(android.bluetooth.BluetoothDevice.ACTION_ACL_DISCONNECTED);
                BroadcastReceiver btRx = new BroadcastReceiver() {
                    @Override
                    public void onReceive(Context ctx, Intent intent) {
                        refreshBt.run();
                    }
                };
                if (android.os.Build.VERSION.SDK_INT >= 33) {
                    context.registerReceiver(btRx, btFilter, Context.RECEIVER_EXPORTED);
                } else {
                    context.registerReceiver(btRx, btFilter);
                }
            } catch (Throwable ignored) {}

            final Runnable refreshNfc = () -> {
                try {
                    android.nfc.NfcAdapter nfc = android.nfc.NfcAdapter.getDefaultAdapter(context);
                    snapNfcOn = (nfc != null && nfc.isEnabled());
                } catch (Throwable ignored) {
                    snapNfcOn = false;
                }
                syncSnapshotToAllActiveViews();
            };
            refreshNfc.run();
            try {
                IntentFilter nfcFilter = new IntentFilter(android.nfc.NfcAdapter.ACTION_ADAPTER_STATE_CHANGED);
                BroadcastReceiver nfcRx = new BroadcastReceiver() {
                    @Override
                    public void onReceive(Context ctx, Intent intent) {
                        refreshNfc.run();
                    }
                };
                if (android.os.Build.VERSION.SDK_INT >= 33) {
                    context.registerReceiver(nfcRx, nfcFilter, Context.RECEIVER_EXPORTED);
                } else {
                    context.registerReceiver(nfcRx, nfcFilter);
                }
            } catch (Throwable ignored) {}

            final android.media.AudioManager am = (android.media.AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
            final Runnable refreshRinger = () -> {
                try {
                    if (am != null) snapRingerMode = am.getRingerMode();
                } catch (Throwable ignored) {}
                syncSnapshotToAllActiveViews();
            };
            refreshRinger.run();

            final Runnable refreshExtraStatus = () -> {
                try {
                    android.app.AlarmManager alm = (android.app.AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
                    snapAlarmOn = (alm != null && alm.getNextAlarmClock() != null);
                } catch (Throwable ignored) { snapAlarmOn = false; }
                try {
                    android.location.LocationManager lm = (android.location.LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
                    snapLocationOn = (lm != null && lm.isLocationEnabled());
                } catch (Throwable ignored) { snapLocationOn = false; }
                try {
                    android.app.NotificationManager nm = (android.app.NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
                    int f = nm != null ? nm.getCurrentInterruptionFilter() : android.app.NotificationManager.INTERRUPTION_FILTER_ALL;
                    snapDndOn = (f != android.app.NotificationManager.INTERRUPTION_FILTER_ALL
                            && f != android.app.NotificationManager.INTERRUPTION_FILTER_UNKNOWN);
                } catch (Throwable ignored) { snapDndOn = false; }
                try {
                    snapAirplaneOn = Settings.Global.getInt(context.getContentResolver(), Settings.Global.AIRPLANE_MODE_ON, 0) != 0;
                } catch (Throwable ignored) { snapAirplaneOn = false; }
                try {
                    boolean ap = false;
                    if (wm != null) {
                        try {
                            Object r = wm.getClass().getMethod("isWifiApEnabled").invoke(wm);
                            if (r instanceof Boolean) ap = (Boolean) r;
                        } catch (Throwable ignored) {
                            Object r = wm.getClass().getMethod("getWifiApState").invoke(wm);
                            if (r instanceof Integer) ap = ((Integer) r == 13);
                        }
                    }
                    snapHotspotOn = ap;
                } catch (Throwable ignored) { snapHotspotOn = false; }
                syncSnapshotToAllActiveViews();
            };
            refreshExtraStatus.run();
            try {
                IntentFilter extraFilter = new IntentFilter();
                extraFilter.addAction(android.app.AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED);
                extraFilter.addAction(android.location.LocationManager.PROVIDERS_CHANGED_ACTION);
                extraFilter.addAction(android.location.LocationManager.MODE_CHANGED_ACTION);
                extraFilter.addAction(android.app.NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED);
                extraFilter.addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED);
                extraFilter.addAction("android.net.wifi.WIFI_AP_STATE_CHANGED");
                BroadcastReceiver extraRx = new BroadcastReceiver() {
                    @Override
                    public void onReceive(Context ctx, Intent intent) {
                        refreshExtraStatus.run();
                    }
                };
                if (android.os.Build.VERSION.SDK_INT >= 33) {
                    context.registerReceiver(extraRx, extraFilter, Context.RECEIVER_EXPORTED);
                } else {
                    context.registerReceiver(extraRx, extraFilter);
                }
            } catch (Throwable ignored) {}
            try {
                IntentFilter rFilter = new IntentFilter(android.media.AudioManager.RINGER_MODE_CHANGED_ACTION);
                BroadcastReceiver rRx = new BroadcastReceiver() {
                    @Override
                    public void onReceive(Context ctx, Intent intent) {
                        refreshRinger.run();
                    }
                };
                if (android.os.Build.VERSION.SDK_INT >= 33) {
                    context.registerReceiver(rRx, rFilter, Context.RECEIVER_EXPORTED);
                } else {
                    context.registerReceiver(rRx, rFilter);
                }
            } catch (Throwable ignored) {}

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
                    if (mWifi[0] || mCell[0]) {
                        vpnOnWifi = mWifi[0] && !mCell[0];
                        vpnSlot = mCell[0] ? (mSlot[0] >= 0 ? mSlot[0] : resolveGlobalDataSlot()) : -1;
                    } else {
                        vpnOnWifi = snapWifiConn;
                        vpnSlot = snapWifiConn ? -1 : resolveGlobalDataSlot();
                    }
                } else if (legacyUp[0] || tunUp[0]) {
                    vpnOnWifi = snapWifiConn;
                    vpnSlot = snapWifiConn ? -1 : resolveGlobalDataSlot();
                } else {
                    vpnOnWifi = false;
                    vpnSlot = -1;
                }
                snapVpnWifi = vpnOnWifi;
                snapVpnCellSlot = vpnSlot;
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
                        mainHandler.post(() -> {
                            mUp[0] = true;
                            mWifi[0] = w;
                            mCell[0] = c;
                            mSlot[0] = s;
                            applyVpnVisual.run();
                        });
                    }

                    @Override
                    public void onLost(Network network) {
                        if (vpnNetStr[0] == null || !vpnNetStr[0].equals(String.valueOf(network))) return;
                        mainHandler.post(() -> {
                            mUp[0] = false;
                            mWifi[0] = false;
                            mCell[0] = false;
                            mSlot[0] = -1;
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
                                if (nif.isUp()) {
                                    tun = true;
                                    break;
                                }
                            } catch (Throwable ignored) {}
                        }
                    } catch (Throwable ignored) {}
                    legacyUp[0] = up;
                    tunUp[0] = tun;
                    applyVpnVisual.run();
                    mainHandler.postDelayed(this, 2000);
                }
            };
            mainHandler.postDelayed(pollLegacy, 1500);

            // 3.5 实时网速与功耗采样（每 1.5s 更新，供「上下行网速」与「功耗 / 充电功率」实时刷新）
            final long[] prevRx = {android.net.TrafficStats.getTotalRxBytes()};
            final long[] prevTx = {android.net.TrafficStats.getTotalTxBytes()};
            final long[] prevTimeMs = {android.os.SystemClock.elapsedRealtime()};
            final Runnable pollTelemetry = new Runnable() {
                @Override
                public void run() {
                    long nowMs = android.os.SystemClock.elapsedRealtime();
                    long dtMs = Math.max(1L, nowMs - prevTimeMs[0]);
                    long curRx = android.net.TrafficStats.getTotalRxBytes();
                    long curTx = android.net.TrafficStats.getTotalTxBytes();
                    boolean changed = false;
                    if (curRx >= 0 && prevRx[0] >= 0 && curRx >= prevRx[0]) {
                        long rxBps = ((curRx - prevRx[0]) * 1000L) / dtMs;
                        if (rxBps != snapRxBps) { snapRxBps = rxBps; changed = true; }
                    }
                    if (curTx >= 0 && prevTx[0] >= 0 && curTx >= prevTx[0]) {
                        long txBps = ((curTx - prevTx[0]) * 1000L) / dtMs;
                        if (txBps != snapTxBps) { snapTxBps = txBps; changed = true; }
                    }
                    prevRx[0] = curRx;
                    prevTx[0] = curTx;
                    prevTimeMs[0] = nowMs;

                    float liveW = readLivePowerWatts(context);
                    if (Math.abs(liveW - snapPowerWatts) > 0.05f || (liveW == 0f && snapPowerWatts != 0f)) {
                        snapPowerWatts = liveW;
                        changed = true;
                    }
                    if (changed) {
                        syncSnapshotToAllActiveViews();
                    }
                    mainHandler.postDelayed(this, 1500);
                }
            };
            mainHandler.postDelayed(pollTelemetry, 1500);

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
    private static int[] extractSignalInfo(SignalStrength sig) {
        if (sig == null) return new int[]{0, 4, 0};
        int best = sig.getLevel();
        int bestDbm = 0;
        try {
            List<CellSignalStrength> list = sig.getCellSignalStrengths();
            if (list != null) {
                for (CellSignalStrength cs : list) {
                    if (cs == null) continue;
                    int lvl = cs.getLevel();
                    if (lvl > best) best = lvl;
                    int dbm = cs.getDbm();
                    if (dbm < 0 && dbm > -140) {
                        if (bestDbm == 0 || dbm > bestDbm) bestDbm = dbm;
                    }
                }
            }
        } catch (Throwable ignored) {}

        // 小米 HyperOS / MIUI 的 getMiuiLevel() 满格值通常为 4（0..4，系统 UI 在 5 格图标下再映射到 5 格）；
        // 仅当返回值本身达到 5 时按 5 格上限处理，否则按 4 格上限与通用 dBm 阈值共同校准，避免 -74dBm 满信号被当成 4/5。
        int miuiLvl = readMiuiSignalLevel(sig);
        if (miuiLvl == 5) {
            return new int[]{5, 5, bestDbm};
        }
        if (miuiLvl >= 0 && miuiLvl > best) {
            best = miuiLvl;
        }

        // 通用 AOSP / OEM（0..4）：当 5G NR / LTE 上报格数低于实测 dBm 时按国内常见阈值兜底校正
        if (bestDbm < 0 && bestDbm > -140) {
            if (bestDbm >= -92) best = Math.max(best, 4);
            else if (bestDbm >= -102) best = Math.max(best, 3);
            else if (bestDbm >= -112) best = Math.max(best, 2);
            else if (bestDbm >= -122) best = Math.max(best, 1);
        }
        return new int[]{Math.max(0, Math.min(4, best)), 4, bestDbm};
    }

    private static int readMiuiSignalLevel(SignalStrength sig) {
        try {
            Method m = sig.getClass().getMethod("getMiuiLevel");
            Object v = m.invoke(sig);
            if (v instanceof Integer) {
                int lv = (Integer) v;
                if (lv >= 0 && lv <= 5) return lv;
            }
        } catch (Throwable ignored) {}
        try {
            java.lang.reflect.Field f = sig.getClass().getDeclaredField("mMiuiLevel");
            f.setAccessible(true);
            Object v = f.get(sig);
            if (v instanceof Integer) {
                int lv = (Integer) v;
                if (lv >= 0 && lv <= 5) return lv;
            }
        } catch (Throwable ignored) {}
        return -1;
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

    private final class SignalTracker {
        private final Context context;
        private final SubscriptionManager sm;
        private final TelephonyManager tm;
        private final List<ActiveSubBinding> activeBindings = new ArrayList<>();

        private final class ActiveSubBinding {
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

            try {
                tm.registerTelephonyCallback(context.getMainExecutor(), new ActiveDataCallback());
            } catch (Throwable t) {
                HookBridge.log("CapsuleBar ActiveDataCallback FAIL: " + t);
            }

            IntentFilter filter = new IntentFilter();
            filter.addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED);
            filter.addAction("android.intent.action.SIM_STATE_CHANGED");
            filter.addAction("android.intent.action.ACTION_DEFAULT_DATA_SUBSCRIPTION_CHANGED");
            context.registerReceiver(new BroadcastReceiver() {
                @Override
                public void onReceive(Context ctx, Intent intent) {
                    String act = intent != null ? intent.getAction() : null;
                    if ("android.intent.action.ACTION_DEFAULT_DATA_SUBSCRIPTION_CHANGED".equals(act)) {
                        snapDataSlot = resolveGlobalDataSlot();
                        syncSnapshotToAllActiveViews();
                        mainHandler.postDelayed(() -> {
                            snapDataSlot = resolveGlobalDataSlot();
                            syncSnapshotToAllActiveViews();
                        }, 300);
                    } else {
                        mainHandler.postDelayed(() -> refreshSubscriptions(), 300);
                    }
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
                snapSim1Level = -1;
                snapSim2Level = -1;
                snapSim1Is5G = false;
                snapSim2Is5G = false;
                snapSim1Roam = false;
                snapSim2Roam = false;
                snapDataSlot = -1;
                syncSnapshotToAllActiveViews();
                return;
            }

            boolean hasSlot0 = false, hasSlot1 = false;
            for (SubscriptionInfo si : subs) {
                int slot = si.getSimSlotIndex();
                if (slot == 0) hasSlot0 = true;
                else if (slot == 1) hasSlot1 = true;
            }
            snapSim1Level = hasSlot0 ? 0 : -1;
            snapSim2Level = hasSlot1 ? 0 : -1;
            if (!hasSlot0) { snapSim1Is5G = false; snapSim1Roam = false; }
            if (!hasSlot1) { snapSim2Is5G = false; snapSim2Roam = false; }
            snapDataSlot = resolveGlobalDataSlot();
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
                } catch (Throwable t) {
                    HookBridge.log("CapsuleBar registerTelephonyCallback FAIL (slot=" + realSlot + "): " + t);
                }
            }
        }
    }

    private final class ActiveDataCallback extends TelephonyCallback
            implements TelephonyCallback.ActiveDataSubscriptionIdListener {
        @Override
        public void onActiveDataSubscriptionIdChanged(int subId) {
            snapDataSlot = resolveGlobalDataSlot();
            syncSnapshotToAllActiveViews();
        }
    }

    private final class MySignalCallback extends TelephonyCallback
            implements TelephonyCallback.SignalStrengthsListener,
            TelephonyCallback.ServiceStateListener,
            TelephonyCallback.DisplayInfoListener {
        private final int slotIdx;
        private boolean inService;
        private int lastLevel = 0;
        private int lastMaxLevel = 4;
        private int lastDbm = 0;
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
                int[] info = extractSignalInfo(sig);
                lastLevel = info[0];
                lastMaxLevel = info[1];
                lastDbm = info[2];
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
                int[] info = extractSignalInfo(signalStrength);
                lastLevel = info[0];
                lastMaxLevel = info[1];
                lastDbm = info[2];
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

        private String resolveNetGen(int nt, int ov, boolean nr) {
            if (ov == TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_ADVANCED) return "5GA";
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
                snapSim1Is5G = is5G;
                snapSim1Roam = roaming;
                snapSim1NetGen = netGen;
            } else {
                snapSim2Is5G = is5G;
                snapSim2Roam = roaming;
                snapSim2NetGen = netGen;
            }
            snapDataSlot = resolveGlobalDataSlot();
            syncSnapshotToAllActiveViews();
        }

        private void dispatchLevel() {
            int effectiveLevel = inService ? lastLevel : 0;
            if (slotIdx == 0) {
                snapSim1Level = effectiveLevel;
                snapSim1MaxLevel = lastMaxLevel;
                snapSim1Dbm = lastDbm;
            } else if (snapSim2Level >= 0) {
                snapSim2Level = effectiveLevel;
                snapSim2MaxLevel = lastMaxLevel;
                snapSim2Dbm = lastDbm;
            }
            syncSnapshotToAllActiveViews();
        }
    }
}
