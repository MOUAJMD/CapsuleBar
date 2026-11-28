package com.circular.evox;

import android.annotation.SuppressLint;
import android.content.*;
import android.net.*;
import android.net.wifi.WifiManager;
import android.os.BatteryManager;
import android.os.Bundle;
import android.provider.Settings;
import android.telephony.*;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import de.robv.android.xposed.*;
import de.robv.android.xposed.callbacks.XC_LoadPackage;
import java.lang.ref.WeakReference;
import java.util.*;

public class MainHook implements IXposedHookLoadPackage {

    private static WeakReference<CircularStatusView> sActiveView = new WeakReference<>(null);
    private static final Set<Class<?>> sHookedClasses = new HashSet<>();

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (!"com.android.systemui".equals(lpparam.packageName)) return;

        try {
            collapseModernSignalSlots(lpparam.classLoader);
            hideNativeBatteryViews(lpparam.classLoader);
            hookDarkColorChange(lpparam.classLoader);
            hookStatusBarContainers(lpparam.classLoader);
        } catch (Throwable t) {
            XposedBridge.log("CircularEvoX 异常: " + t.getMessage());
        }
    }

    private boolean isSignalOrWifiView(Object obj) {
        if (!(obj instanceof View)) return false;
        View v = (View) obj;
        if ("circular_status_view".equals(v.getTag())) return false;
        if (isInsideQuickStatusBar(v)) return false;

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
                XposedBridge.hookAllMethods(curr, "isIconVisible", new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (isSignalOrWifiView(param.thisObject)) {
                            param.setResult(false);
                        }
                    }
                });
                XposedBridge.hookAllMethods(curr, "getVisibleState", new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (isSignalOrWifiView(param.thisObject)) {
                            param.setResult(2);
                        }
                    }
                });
                XposedBridge.hookAllMethods(curr, "setVisibleState", new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (isSignalOrWifiView(param.thisObject) && param.args != null && param.args.length > 0) {
                            param.args[0] = 2;
                        }
                    }
                });
            }
            curr = curr.getSuperclass();
        }
    }

    private void collapseModernSignalSlots(ClassLoader cl) {
        String[] slotClasses = new String[]{
            "com.android.systemui.statusbar.pipeline.wifi.ui.view.ModernStatusBarWifiView",
            "com.android.systemui.statusbar.pipeline.mobile.ui.view.ModernStatusBarMobileView",
            "com.android.systemui.statusbar.StatusBarWifiView",
            "com.android.systemui.statusbar.StatusBarMobileView"
        };
        for (String clsName : slotClasses) {
            Class<?> c = XposedHelpers.findClassIfExists(clsName, cl);
            if (c == null) continue;
            hookHierarchyVisibility(c);
            XposedBridge.hookAllConstructors(c, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    View v = (View) param.thisObject;
                    if (!isInsideQuickStatusBar(v)) {
                        v.setVisibility(View.GONE);
                    }
                }
            });
        }

        Class<?> iconContainerClass = XposedHelpers.findClassIfExists(
                "com.android.systemui.statusbar.phone.StatusIconContainer", cl);
        if (iconContainerClass != null) {
            XposedBridge.hookAllMethods(iconContainerClass, "onViewAdded", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.args != null && param.args.length > 0 && isSignalOrWifiView(param.args[0])) {
                        ((View) param.args[0]).setVisibility(View.GONE);
                    }
                }
            });
        }
    }

    private boolean isBatteryRelatedView(View v) {
        if (v == null || "circular_status_view".equals(v.getTag())) return false;
        if (isInsideQuickStatusBar(v)) return false;

        String cls = v.getClass().getName().toLowerCase();
        if (cls.contains("battery")) return true;

        int id = v.getId();
        if (id != View.NO_ID && id > 0) {
            try {
                String entry = v.getResources().getResourceEntryName(id).toLowerCase();
                if (entry.contains("battery")) return true;
            } catch (Throwable ignored) {}
        }
        return false;
    }

    private boolean isInsideQuickStatusBar(View v) {
        View p = v;
        while (p != null) {
            int id = p.getId();
            if (id != View.NO_ID && id > 0) {
                try {
                    String name = p.getResources().getResourceEntryName(id);
                    if (name.contains("quick_status_bar") || name.contains("qs_header")) {
                        return true;
                    }
                } catch (Throwable ignored) {}
            }
            if (p.getParent() instanceof View) p = (View) p.getParent();
            else break;
        }
        return false;
    }

    private void hideNativeBatteryViews(ClassLoader cl) {
        XposedHelpers.findAndHookMethod(View.class, "setVisibility", int.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if ((int) param.args[0] == View.GONE) return;
                Object obj = param.thisObject;
                if (isSignalOrWifiView(obj) || (obj instanceof View && isBatteryRelatedView((View) obj))) {
                    param.args[0] = View.GONE;
                }
            }
        });

        String[] batClasses = new String[]{
            "com.android.systemui.battery.BatteryMeterView",
            "com.android.systemui.statusbar.pipeline.battery.ui.view.ModernStatusBarBatteryView"
        };
        for (String clsName : batClasses) {
            Class<?> c = XposedHelpers.findClassIfExists(clsName, cl);
            if (c != null) {
                XposedBridge.hookAllConstructors(c, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        View v = (View) param.thisObject;
                        if (!isInsideQuickStatusBar(v)) {
                            v.setVisibility(View.GONE);
                        }
                    }
                });
            }
        }
    }

    private void hookDarkColorChange(ClassLoader cl) {
        Class<?> darkImpl = XposedHelpers.findClassIfExists(
                "com.android.systemui.statusbar.phone.DarkIconDispatcherImpl", cl);
        if (darkImpl != null) {
            XposedBridge.hookAllMethods(darkImpl, "applyIconTint", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        int tint = (int) XposedHelpers.getObjectField(param.thisObject, "mIconTint");
                        CircularStatusView v = sActiveView.get();
                        if (v != null && v.tintColor != tint) {
                            v.tintColor = tint;
                            v.postInvalidate();
                        }
                    } catch (Throwable ignored) {}
                }
            });
        }
    }

    private void hookStatusBarContainers(ClassLoader cl) {
        Class<?> phoneSbClass = XposedHelpers.findClassIfExists(
                "com.android.systemui.statusbar.phone.PhoneStatusBarView", cl);
        if (phoneSbClass != null) {
            XposedHelpers.findAndHookMethod(phoneSbClass, "onFinishInflate", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    tryAttachToRoot((View) param.thisObject);
                }
            });
        }

        Class<?> fragClass = XposedHelpers.findClassIfExists(
                "com.android.systemui.statusbar.phone.fragment.CollapsedStatusBarFragment", cl);
        if (fragClass != null) {
            XposedHelpers.findAndHookMethod(fragClass, "onViewCreated", View.class, Bundle.class, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    tryAttachToRoot((View) param.args[0]);
                }
            });
        }
    }

    private void purgeNativeChildrenRecursive(ViewGroup vg) {
        if (vg == null) return;
        for (int i = 0; i < vg.getChildCount(); i++) {
            View child = vg.getChildAt(i);
            if ("circular_status_view".equals(child.getTag())) continue;
            if (isBatteryRelatedView(child) || isSignalOrWifiView(child)) {
                child.setVisibility(View.GONE);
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

    private void tryAttachToRoot(View rootView) {
        if (rootView == null) return;
        Context context = rootView.getContext();

        if (rootView instanceof ViewGroup) {
            purgeNativeChildrenRecursive((ViewGroup) rootView);
        }

        String[] candidateIds = new String[]{
            "system_icons", "status_bar_end_side_content", "statusIcons", "batteryRemainingIcon"
        };
        ViewGroup targetContainer = null;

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

        if (targetContainer == null || targetContainer.findViewWithTag("circular_status_view") != null) return;

        targetContainer.setClipChildren(false);
        targetContainer.setClipToPadding(false);

        targetContainer.setOnHierarchyChangeListener(new ViewGroup.OnHierarchyChangeListener() {
            @Override
            public void onChildViewAdded(View parent, View child) {
                if (!"circular_status_view".equals(child.getTag())
                        && (isBatteryRelatedView(child) || isSignalOrWifiView(child))) {
                    child.setVisibility(View.GONE);
                }
            }
            @Override
            public void onChildViewRemoved(View parent, View child) {}
        });

        CircularStatusView circularView = new CircularStatusView(context);
        circularView.setTag("circular_status_view");

        float density = context.getResources().getDisplayMetrics().density;
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lp.gravity = Gravity.CENTER_VERTICAL;
        lp.setMarginStart((int) (2 * density));
        lp.setMarginEnd((int) (2 * density));

        targetContainer.addView(circularView, lp);
        sActiveView = new WeakReference<>(circularView);
        bindSystemData(context, circularView);
    }

    @SuppressLint("MissingPermission")
    private void bindSystemData(Context context, final CircularStatusView view) {
        try {
            // 1. 电池电量与充电状态监听
            context.registerReceiver(new BroadcastReceiver() {
                @Override
                public void onReceive(Context ctx, Intent intent) {
                    int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                    int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
                    int status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
                    if (level >= 0 && scale > 0) view.batteryLevel = (level * 100) / scale;
                    boolean charging = (status == BatteryManager.BATTERY_STATUS_CHARGING ||
                                        status == BatteryManager.BATTERY_STATUS_FULL);
                    view.post(() -> view.setChargingState(charging));
                }
            }, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));

            // 2. Wi-Fi 连接与强度监听
            ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            WifiManager wm = (WifiManager) context.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            NetworkRequest req = new NetworkRequest.Builder()
                    .addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build();
            cm.registerNetworkCallback(req, new ConnectivityManager.NetworkCallback() {
                @Override
                public void onAvailable(Network network) {
                    view.post(() -> { view.wifiConnected = true; view.invalidate(); });
                }
                @Override
                public void onCapabilitiesChanged(Network network, NetworkCapabilities caps) {
                    int rssi = caps.getSignalStrength();
                    int lvl = (rssi != SignalStrength.INVALID) ? wm.calculateSignalLevel(rssi) : 4;
                    view.post(() -> { view.wifiConnected = true; view.wifiLevel = lvl; view.invalidate(); });
                }
                @Override
                public void onLost(Network network) {
                    view.post(() -> { view.wifiConnected = false; view.wifiLevel = 0; view.invalidate(); });
                }
            });

            // 3. 动态 SIM 卡与实时信号/服务状态追踪
            SubscriptionManager sm = (SubscriptionManager) context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE);
            TelephonyManager tm = (TelephonyManager) context.getSystemService(Context.TELEPHONY_SERVICE);
            SignalTracker tracker = new SignalTracker(context, sm, tm, view);
            tracker.register();
        } catch (Throwable t) {
            XposedBridge.log("CircularEvoX 数据绑定异常: " + t.getMessage());
        }
    }

    private static class SignalTracker {
        private final Context context;
        private final SubscriptionManager sm;
        private final TelephonyManager tm;
        private final CircularStatusView view;
        private final List<ActiveSubBinding> activeBindings = new ArrayList<>();

        private static class ActiveSubBinding {
            final TelephonyManager subTm;
            final MySignalCallback callback;
            ActiveSubBinding(TelephonyManager subTm, MySignalCallback callback) {
                this.subTm = subTm;
                this.callback = callback;
            }
        }

        SignalTracker(Context context, SubscriptionManager sm, TelephonyManager tm, CircularStatusView view) {
            this.context = context;
            this.sm = sm;
            this.tm = tm;
            this.view = view;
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
                    view.postDelayed(() -> refreshSubscriptions(), 300);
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
                XposedBridge.log("CircularEvoX 获取 SIM 列表异常: " + t.getMessage());
            }

            if (subs == null || subs.isEmpty()) {
                view.post(() -> {
                    view.sim1Level = 0;
                    view.sim2Level = -1;
                    view.invalidate();
                });
                return;
            }

            Collections.sort(subs, (a, b) -> Integer.compare(a.getSimSlotIndex(), b.getSimSlotIndex()));

            int count = Math.min(2, subs.size());
            final int initSim1 = 0;
            final int initSim2 = (count >= 2) ? 0 : -1;
            view.post(() -> {
                view.sim1Level = initSim1;
                view.sim2Level = initSim2;
                view.invalidate();
            });

            for (int i = 0; i < count; i++) {
                final int slotIdx = i;
                int subId = subs.get(i).getSubscriptionId();
                TelephonyManager subTm = tm.createForSubscriptionId(subId);
                MySignalCallback cb = new MySignalCallback(view, slotIdx, airplaneOn);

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
            implements TelephonyCallback.SignalStrengthsListener, TelephonyCallback.ServiceStateListener {
        private final CircularStatusView view;
        private final int slotIdx;
        private boolean inService;
        private int lastLevel = 0;

        MySignalCallback(CircularStatusView view, int slotIdx, boolean airplaneOn) {
            this.view = view;
            this.slotIdx = slotIdx;
            this.inService = !airplaneOn;
        }

        void updateImmediate(ServiceState ss, SignalStrength sig) {
            if (ss != null) {
                inService = (ss.getState() == ServiceState.STATE_IN_SERVICE);
            }
            if (sig != null) {
                lastLevel = Math.max(0, Math.min(4, sig.getLevel()));
            }
            dispatchLevel();
        }

        @Override
        public void onServiceStateChanged(ServiceState serviceState) {
            inService = (serviceState != null && serviceState.getState() == ServiceState.STATE_IN_SERVICE);
            dispatchLevel();
        }

        @Override
        public void onSignalStrengthsChanged(SignalStrength signalStrength) {
            if (signalStrength != null) {
                lastLevel = Math.max(0, Math.min(4, signalStrength.getLevel()));
            }
            dispatchLevel();
        }

        private void dispatchLevel() {
            final int effectiveLevel = inService ? lastLevel : 0;
            view.post(() -> {
                if (slotIdx == 0) {
                    view.sim1Level = effectiveLevel;
                } else if (view.sim2Level >= 0) {
                    view.sim2Level = effectiveLevel;
                }
                view.invalidate();
            });
        }
    }
}
