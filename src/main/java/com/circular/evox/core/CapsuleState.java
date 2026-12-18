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
import android.net.wifi.WifiManager;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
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
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.List;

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
    private volatile boolean snapSim1Is5G = false;
    private volatile boolean snapSim1Roam = false;
    private volatile int snapSim2Level = -1;
    private volatile boolean snapSim2Is5G = false;
    private volatile boolean snapSim2Roam = false;
    private volatile String snapSim1NetGen = "4G";
    private volatile String snapSim2NetGen = "4G";
    private volatile int snapDataSlot = -1;
    private ActiveDataCallback activeDataCallback;

    public void attachViewManager(CapsuleViewManager vm) {
        this.viewManager = vm;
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
        if (v.sim1Is5G != snapSim1Is5G) { v.sim1Is5G = snapSim1Is5G; changed = true; }
        if (v.sim1Roam != snapSim1Roam) { v.sim1Roam = snapSim1Roam; changed = true; }
        if (v.sim2Level != snapSim2Level) { v.sim2Level = snapSim2Level; changed = true; }
        if (v.sim2Is5G != snapSim2Is5G) { v.sim2Is5G = snapSim2Is5G; changed = true; }
        if (v.sim2Roam != snapSim2Roam) { v.sim2Roam = snapSim2Roam; changed = true; }
        if (!snapSim1NetGen.equals(v.sim1NetGen)) { v.sim1NetGen = snapSim1NetGen; changed = true; }
        if (!snapSim2NetGen.equals(v.sim2NetGen)) { v.sim2NetGen = snapSim2NetGen; changed = true; }
        if (v.dataSlot != snapDataSlot) { v.dataSlot = snapDataSlot; changed = true; }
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
        int slot = SubscriptionManager.INVALID_SIM_SLOT_INDEX;
        try {
            int activeSub = SubscriptionManager.getActiveDataSubscriptionId();
            slot = SubscriptionManager.getSlotIndex(activeSub);
        } catch (Throwable ignored) {}
        if (slot == 0 || slot == 1) return slot;
        try {
            slot = SubscriptionManager.getSlotIndex(SubscriptionManager.getDefaultDataSubscriptionId());
        } catch (Throwable ignored) {}
        if (slot == 0 || slot == 1) return slot;
        if (snapSim1Level >= 0 && snapSim2Level < 0) return 0;
        if (snapSim2Level >= 0 && snapSim1Level < 0) return 1;
        return -1;
    }

    private final class ActiveDataCallback extends TelephonyCallback
            implements TelephonyCallback.ActiveDataSubscriptionIdListener {
        @Override
        public void onActiveDataSubscriptionIdChanged(int subId) {
            int slot = SubscriptionManager.getSlotIndex(subId);
            snapDataSlot = (slot == 0 || slot == 1) ? slot : resolveGlobalDataSlot();
            syncSnapshotToAllActiveViews();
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
                    int status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
                    if (level >= 0 && scale > 0) {
                        snapBattery = (level * 100) / scale;
                    }
                    snapCharging = (status == BatteryManager.BATTERY_STATUS_CHARGING
                            || status == BatteryManager.BATTERY_STATUS_FULL);
                    syncSnapshotToAllActiveViews();
                }
            }, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (stickyBat != null) {
                int level = stickyBat.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int scale = stickyBat.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
                int status = stickyBat.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
                if (level >= 0 && scale > 0) snapBattery = (level * 100) / scale;
                snapCharging = (status == BatteryManager.BATTERY_STATUS_CHARGING
                        || status == BatteryManager.BATTERY_STATUS_FULL);
                syncSnapshotToAllActiveViews();
            }

            // 1.5 省电模式监听
            final PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
            if (pm != null) {
                snapPowerSave = pm.isPowerSaveMode();
                syncSnapshotToAllActiveViews();
                context.registerReceiver(new BroadcastReceiver() {
                    @Override
                    public void onReceive(Context ctx, Intent intent) {
                        snapPowerSave = pm.isPowerSaveMode();
                        syncSnapshotToAllActiveViews();
                    }
                }, new IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED));
            }

            // 2. 独立监听 Wi-Fi 与移动数据
            ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            WifiManager wm = (WifiManager) context.getSystemService(Context.WIFI_SERVICE);
            // 网络切换期间可能同时存在多个网络；按 Network 分别记录，避免旧网络的
            // onLost 清空新网络的状态。所有这些回调都在主线程串行处理。
            final Map<Network, Integer> wifiNetworks = new HashMap<>();
            final Set<Network> cellNetworks = new HashSet<>();
            final Network[] defaultNetwork = {null};
            final NetworkCapabilities[] defaultCaps = {null};

            final Runnable applyNetIcon = () -> {
                NetworkCapabilities caps = defaultCaps[0];
                boolean onWifi = caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
                boolean onCell = caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR);
                if (!onWifi && !onCell) {
                    onWifi = !wifiNetworks.isEmpty();
                    onCell = !cellNetworks.isEmpty();
                }
                int level = 0;
                if (onWifi) {
                    Integer defaultLevel = wifiNetworks.get(defaultNetwork[0]);
                    if (defaultLevel != null) {
                        level = defaultLevel;
                    } else {
                        for (int networkLevel : wifiNetworks.values()) level = Math.max(level, networkLevel);
                        if (wifiNetworks.isEmpty()) level = 4;
                    }
                }
                snapWifiConn = onWifi;
                snapCellActive = !onWifi && onCell;
                snapWifiLevel = level;
                snapDataSlot = resolveGlobalDataSlot();
                syncSnapshotToAllActiveViews();
            };

            NetworkRequest wifiReq = new NetworkRequest.Builder()
                    .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build();
            try {
                cm.registerNetworkCallback(wifiReq, new ConnectivityManager.NetworkCallback() {
                    @Override
                    public void onCapabilitiesChanged(Network network, NetworkCapabilities caps) {
                        int rssi = caps.getSignalStrength();
                        int level = (rssi != SignalStrength.INVALID && wm != null) ? wm.calculateSignalLevel(rssi) : 4;
                        wifiNetworks.put(network, Math.max(1, level));
                        applyNetIcon.run();
                    }

                    @Override
                    public void onLost(Network network) {
                        wifiNetworks.remove(network);
                        applyNetIcon.run();
                    }
                }, mainHandler);
            } catch (Throwable t) {
                HookBridge.log("CapsuleBar Wi-Fi listener failed: " + t);
            }

            NetworkRequest cellReq = new NetworkRequest.Builder()
                    .addTransportType(NetworkCapabilities.TRANSPORT_CELLULAR)
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build();
            try {
                cm.registerNetworkCallback(cellReq, new ConnectivityManager.NetworkCallback() {
                    @Override
                    public void onAvailable(Network network) {
                        cellNetworks.add(network);
                        applyNetIcon.run();
                    }

                    @Override
                    public void onLost(Network network) {
                        cellNetworks.remove(network);
                        applyNetIcon.run();
                    }
                }, mainHandler);
            } catch (Throwable t) {
                HookBridge.log("CapsuleBar cellular listener failed: " + t);
            }

            try {
                cm.registerDefaultNetworkCallback(new ConnectivityManager.NetworkCallback() {
                    @Override
                    public void onAvailable(Network network) {
                        defaultNetwork[0] = network;
                        defaultCaps[0] = null;
                    }

                    @Override
                    public void onCapabilitiesChanged(Network network, NetworkCapabilities caps) {
                        if (!network.equals(defaultNetwork[0])) return;
                        defaultCaps[0] = caps;
                        applyNetIcon.run();
                    }

                    @Override
                    public void onLost(Network network) {
                        if (!network.equals(defaultNetwork[0])) return;
                        defaultNetwork[0] = null;
                        defaultCaps[0] = null;
                        applyNetIcon.run();
                    }
                }, mainHandler);
            } catch (Throwable t) {
                HookBridge.log("CapsuleBar default network listener failed: " + t);
            }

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

            // 4. 动态 SIM 卡与实时信号/制式追踪（全局单实例）
            SubscriptionManager sm = (SubscriptionManager) context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE);
            TelephonyManager tm = (TelephonyManager) context.getSystemService(Context.TELEPHONY_SERVICE);
            snapDataSlot = resolveGlobalDataSlot();
            if (tm != null) {
                try {
                    activeDataCallback = new ActiveDataCallback();
                    tm.registerTelephonyCallback(context.getMainExecutor(), activeDataCallback);
                } catch (Throwable t) {
                    HookBridge.log("CapsuleBar active data subscription listener failed: " + t);
                }
            }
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

            IntentFilter filter = new IntentFilter();
            filter.addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED);
            filter.addAction("android.intent.action.SIM_STATE_CHANGED");
            filter.addAction("android.intent.action.ACTION_DEFAULT_DATA_SUBSCRIPTION_CHANGED");
            context.registerReceiver(new BroadcastReceiver() {
                @Override
                public void onReceive(Context ctx, Intent intent) {
                    mainHandler.postDelayed(() -> refreshSubscriptions(), 300);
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
                snapDataSlot = -1;
                snapSim1Level = -1;
                snapSim2Level = -1;
                snapSim1Is5G = false;
                snapSim2Is5G = false;
                snapSim1Roam = false;
                snapSim2Roam = false;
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
            snapDataSlot = resolveGlobalDataSlot();
            if (!hasSlot0) { snapSim1Is5G = false; snapSim1Roam = false; }
            if (!hasSlot1) { snapSim2Is5G = false; snapSim2Roam = false; }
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

    private final class MySignalCallback extends TelephonyCallback
            implements TelephonyCallback.SignalStrengthsListener,
            TelephonyCallback.ServiceStateListener,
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

        private String resolveNetGen(int nt, int ov, boolean nr) {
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
            } else if (snapSim2Level >= 0) {
                snapSim2Level = effectiveLevel;
            }
            syncSnapshotToAllActiveViews();
        }
    }
}
