package com.circular.evox.family;

import com.circular.evox.HookBridge;

/**
 * Android 17+ Jetpack Compose 状态栏派系（PixelOS / 完整 Compose 状态栏）。
 *
 * 精确判定规则：仅当 SystemUI 真正启用了 Compose 状态栏/锁屏/顶栏组件
 * （如 StatusBarElementProviderKt / ShadeHeaderKt / SystemStatusIconsKt，
 * 或 StatusBarRootKt 声明了 SystemStatusIconsContainer）时才命中；
 * 仅携带代码壳但主状态栏仍走 View 的 EvoX 16 / LineageOS 会精准落入 AospViewFamily。
 */
public final class AospComposeFamily extends BaseViewFamily {

    public static volatile boolean isActive = false;

    private static final String[] STRICT_COMPOSE_CLASSES = new String[]{
            "com.android.systemui.keyguard.ui.composable.elements.StatusBarElementProviderKt",
            "com.android.systemui.shade.ui.composable.ShadeHeaderKt",
            "com.android.systemui.statusbar.systemstatusicons.ui.compose.SystemStatusIconsKt"
    };

    private final ThreadLocal<Boolean> inStatusBarCompose = new ThreadLocal<>();
    private final ThreadLocal<Boolean> inHomeStatusIcons = new ThreadLocal<>();
    private final ThreadLocal<Boolean> inKeyguardStatusBarCompose = new ThreadLocal<>();
    private final java.util.Set<Object> keyguardBatteryVms = java.util.Collections.synchronizedSet(
            java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>()));
    private final java.util.Set<Object> homeBatteryVms = java.util.Collections.synchronizedSet(
            java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>()));

    @Override
    public String getId() {
        return "AospComposeFamily";
    }

    @Override
    public String getDisplayName() {
        return "Android 17+ Compose StatusBar";
    }

    @Override
    public int getPriority() {
        return 40;
    }

    @Override
    public boolean matches(ClassLoader cl) {
        for (String cls : STRICT_COMPOSE_CLASSES) {
            if (HookBridge.findClassIfExists(cls, cl) != null) return true;
        }
        Class<?> rootKt = HookBridge.findClassIfExists(
                "com.android.systemui.statusbar.pipeline.shared.ui.composable.StatusBarRootKt", cl);
        return rootKt != null && hasDeclaredMethod(rootKt, "SystemStatusIconsContainer");
    }

    @Override
    public HookDescriptor buildDescriptor() {
        isActive = true;
        return HookDescriptor.createAospBaseline();
    }

    @Override
    protected void hookStatusBarContainers(ClassLoader cl, HookContext ctx) {
        // Android 17 Compose 状态栏跳过旧版 PhoneStatusBarView / KeyguardStatusBarView 容器钩子，
        // 避免 purgeNativeChildrenRecursive 误将 Compose 电池宿主容器置为 GONE/0x0
    }

    @Override
    protected void hookExtraOverlay(ClassLoader cl, HookContext ctx) {
        final ComposeBridge bridge = new ComposeBridge(ctx);
        final boolean bridgeReady = bridge.init(cl);

        // 1. StatusBarRootKt
        Class<?> rootKt = HookBridge.findClassIfExists(
                "com.android.systemui.statusbar.pipeline.shared.ui.composable.StatusBarRootKt", cl);
        if (rootKt != null) {
            ctx.recordHit("compose");
            HookBridge.log("CapsuleBar: HOOK Android17 StatusBarRootKt");
            HookBridge.hookAllMethods(rootKt, "SystemStatusIconsContainer", new HookBridge.HookCallback() {
                @Override
                protected void before(HookBridge.HookParam cb) {
                    inStatusBarCompose.set(Boolean.TRUE);
                    if (cb.args != null) {
                        for (Object arg : cb.args) {
                            if (arg != null && arg.getClass().getName().contains("BatteryViewModel")) {
                                homeBatteryVms.add(arg);
                            }
                        }
                    }
                }

                @Override
                protected void after(HookBridge.HookParam cb) {
                    inStatusBarCompose.set(Boolean.FALSE);
                }
            });

            HookBridge.hookAllMethods(rootKt, "StatusBarRoot", new HookBridge.HookCallback() {
                @Override
                protected void after(HookBridge.HookParam cb) {
                    Object[] args = cb.args;
                    if (args != null && args.length > 0 && args[0] instanceof android.view.ViewGroup) {
                        final android.view.ViewGroup rootVg = (android.view.ViewGroup) args[0];
                        ctx.viewManager.loadSysuiCacheIfNeeded(rootVg.getContext());
                        if (!isActive) {
                            rootVg.postDelayed(() -> {
                                if (ctx.viewManager.isComposeHomeSlotMounted()) return;
                                ctx.mountHelper.attachToComposeRoot(rootVg);
                            }, 300);
                        }
                    }
                }
            });
        }

        // 2. SceneContainer 锁屏状态栏 Compose 容器
        Class<?> kgElemKt = HookBridge.findClassIfExists(
                "com.android.systemui.keyguard.ui.composable.elements.StatusBarElementProviderKt", cl);
        if (kgElemKt != null) {
            ctx.recordHit("compose");
            HookBridge.log("CapsuleBar: HOOK Android17 Keyguard StatusBarElementProviderKt");
            HookBridge.hookAllMethods(kgElemKt, "SystemStatusIconsContainer", new HookBridge.HookCallback() {
                @Override
                protected void before(HookBridge.HookParam cb) {
                    inKeyguardStatusBarCompose.set(Boolean.TRUE);
                }

                @Override
                protected void after(HookBridge.HookParam cb) {
                    inKeyguardStatusBarCompose.set(Boolean.FALSE);
                }
            });
        }

        // 3. UnifiedBatteryKt.UnifiedBattery 原位替换
        Class<?> unifiedBatKt = HookBridge.findClassIfExists(
                "com.android.systemui.statusbar.pipeline.battery.ui.composable.UnifiedBatteryKt", cl);
        if (unifiedBatKt != null) {
            ctx.recordHit("compose");
            final boolean useComposeSlot = bridgeReady && bridge.isReady();
            HookBridge.log("CapsuleBar: HOOK Android17 UnifiedBatteryKt composeSlot=" + useComposeSlot);
            HookBridge.hookAllMethods(unifiedBatKt, "UnifiedBattery", new HookBridge.HookCallback() {
                @Override
                protected void before(HookBridge.HookParam cb) {
                    Object[] args = cb.args;
                    boolean inKg = Boolean.TRUE.equals(inKeyguardStatusBarCompose.get());
                    if (inKg && args != null && args.length > 0 && args[0] != null) {
                        keyguardBatteryVms.add(args[0]);
                    }
                    boolean isKg = inKg || (args != null && args.length > 0 && args[0] != null
                            && keyguardBatteryVms.contains(args[0]));
                    boolean inHome = Boolean.TRUE.equals(inStatusBarCompose.get());
                    if (inHome && args != null && args.length > 0 && args[0] != null) {
                        homeBatteryVms.add(args[0]);
                    }
                    boolean isHome = inHome || (args != null && args.length > 0 && args[0] != null
                            && homeBatteryVms.contains(args[0]));

                    if (isKg) {
                        if (!ctx.viewManager.getConfig().showOnLockscreen) return;
                    } else if (!isHome) {
                        if (ctx.viewManager.isKeyguardShowing() && ctx.viewManager.getConfig().showOnLockscreen) {
                            cb.returnAndSkip(null);
                        }
                        return;
                    }

                    if (useComposeSlot && args != null) {
                        if (isKg) {
                            bridge.updateKeyguardTintFromArgs(args);
                        } else {
                            bridge.updateHomeTintFromArgs(args);
                        }
                        Object composer = bridge.findComposerArg(args);
                        if (composer != null && bridge.invokeBatterySlot(composer, isKg)) {
                            cb.returnAndSkip(null);
                            return;
                        }
                    }
                    cb.returnAndSkip(null);
                }
            });
        }

        // 4. Compose SystemStatusIconsKt + Wi-Fi / Mobile / VPN Icon ViewModels
        Class<?> sysIconsKt = HookBridge.findClassIfExists(
                "com.android.systemui.statusbar.systemstatusicons.ui.compose.SystemStatusIconsKt", cl);
        if (sysIconsKt != null) {
            for (java.lang.reflect.Method m : sysIconsKt.getDeclaredMethods()) {
                if (m.getName().startsWith("SystemStatusIcons")
                        && !java.lang.reflect.Modifier.isAbstract(m.getModifiers())) {
                    ctx.recordHit("compose");
                    HookBridge.hookExecutable(m, new HookBridge.HookCallback() {
                        @Override
                        protected void before(HookBridge.HookParam cb) {
                            boolean inKg = Boolean.TRUE.equals(inKeyguardStatusBarCompose.get());
                            if (inKg) {
                                if (ctx.viewManager.getConfig().showOnLockscreen) {
                                    inHomeStatusIcons.set(Boolean.TRUE);
                                }
                                return;
                            }
                            boolean shouldHide = Boolean.TRUE.equals(inStatusBarCompose.get());
                            if (!shouldHide && cb.args != null) {
                                for (Object arg : cb.args) {
                                    if (arg == null) continue;
                                    String cn = arg.getClass().getName();
                                    if (cn.contains("HomeStatusBarIconBlockListInteractor")) {
                                        shouldHide = true;
                                        break;
                                    }
                                    if (ctx.viewManager.getConfig().showOnQsHeader
                                            && cn.contains("ShadeHeaderStatusIconBlocklistInteractor")) {
                                        shouldHide = true;
                                        break;
                                    }
                                }
                            }
                            if (shouldHide) {
                                inHomeStatusIcons.set(Boolean.TRUE);
                            }
                        }

                        @Override
                        protected void after(HookBridge.HookParam cb) {
                            inHomeStatusIcons.set(Boolean.FALSE);
                        }
                    });
                }
            }
        }

        String[][] composeIconVms = new String[][]{
                {"com.android.systemui.statusbar.systemstatusicons.wifi.ui.viewmodel.WifiIconViewModel", "wifi"},
                {"com.android.systemui.statusbar.systemstatusicons.vpn.ui.viewmodel.VpnIconViewModel", "vpn"},
                {"com.android.systemui.statusbar.systemstatusicons.mobile.ui.viewmodel.MobileSystemStatusIconsViewModel", "mobile"},
                {"com.android.systemui.statusbar.systemstatusicons.bluetooth.ui.viewmodel.BluetoothIconViewModel", "bluetooth"},
                {"com.android.systemui.statusbar.systemstatusicons.headset.ui.viewmodel.HeadsetIconViewModel", "headset"},
                {"com.android.systemui.statusbar.systemstatusicons.heaset.ui.viewmodel.HeadsetIconViewModel", "headset"},
                {"com.android.systemui.statusbar.systemstatusicons.alarm.ui.viewmodel.NextAlarmIconViewModel", "alarm_clock"},
                {"com.android.systemui.statusbar.systemstatusicons.airplane.ui.viewmodel.AirplaneModeIconViewModel", "airplane"},
                {"com.android.systemui.statusbar.systemstatusicons.hotspot.ui.viewmodel.HotspotIconViewModel", "hotspot"},
                {"com.android.systemui.statusbar.systemstatusicons.ringer.ui.viewmodel.MuteIconViewModel", "mute"},
                {"com.android.systemui.statusbar.systemstatusicons.ringer.ui.viewmodel.VibrateIconViewModel", "vibrate"},
                {"com.android.systemui.statusbar.systemstatusicons.zen.ui.viewmodel.ZenModeIconViewModel", "zen"},
                {"com.android.systemui.statusbar.systemstatusicons.external.ui.viewmodel.ExternalIconViewModel", ""},
                {"com.android.systemui.statusbar.systemstatusicons.ui.viewmodel.SystemStatusIconsViewModelImpl$ExternalIconViewModel", ""}
        };
        for (String[] entry : composeIconVms) {
            final String vmName = entry[0];
            final String fallbackSlot = entry[1];
            Class<?> vmCls = HookBridge.findClassIfExists(vmName, cl);
            if (vmCls != null) {
                ctx.recordHit("compose");
                HookBridge.hookAllMethods(vmCls, "getVisible", new HookBridge.HookCallback() {
                    @Override
                    protected void before(HookBridge.HookParam cb) {
                        if (Boolean.TRUE.equals(inKeyguardStatusBarCompose.get())
                                && !ctx.viewManager.getConfig().showOnLockscreen) {
                            return;
                        }
                        if (!isActive && !Boolean.TRUE.equals(inHomeStatusIcons.get())
                                && !Boolean.TRUE.equals(inStatusBarCompose.get())) {
                            return;
                        }
                        String slot = fallbackSlot;
                        if (cb.thisObject != null) {
                            try {
                                Object s = cb.thisObject.getClass().getMethod("getSlotName").invoke(cb.thisObject);
                                if (s instanceof String && !((String) s).isEmpty()) {
                                    slot = (String) s;
                                }
                            } catch (Throwable ignored) {}
                        }
                        if (slot != null && !slot.isEmpty() && ctx.mountHelper.isTargetHiddenSlot(slot)) {
                            cb.returnAndSkip(Boolean.FALSE);
                        }
                    }
                });
            }
        }

        // 5. Android 17 下拉顶栏 ShadeHeaderKt
        hookShadeHeader(cl, ctx, bridge);

        // 6. 旧版 Android 17 SystemStatusIconsViewModelImpl 兜底
        Class<?> sysIconsVm = HookBridge.findClassIfExists(
                "com.android.systemui.statusbar.systemstatusicons.ui.viewmodel.SystemStatusIconsViewModelImpl", cl);
        if (sysIconsVm != null) {
            ctx.recordHit("compose");
            HookBridge.hookAllMethods(sysIconsVm, "getBlockedSlots", new HookBridge.HookCallback() {
                @Override
                protected void after(HookBridge.HookParam cb) {
                    if (!isActive && !Boolean.TRUE.equals(inStatusBarCompose.get())) return;
                    if (Boolean.TRUE.equals(inKeyguardStatusBarCompose.get())
                            && !ctx.viewManager.getConfig().showOnLockscreen) {
                        return;
                    }
                    java.util.Set<String> merged = new java.util.HashSet<>();
                    if (cb.result instanceof java.util.Collection<?>) {
                        for (Object o : (java.util.Collection<?>) cb.result) {
                            if (o instanceof String) merged.add((String) o);
                        }
                    }
                    if (ctx.mountHelper.isTargetHiddenSlot("wifi")) merged.add("wifi");
                    merged.add("mobile");
                    merged.add("vpn");
                    merged.add("nosim");
                    String[] optionalSlots = new String[]{
                            "bluetooth", "bluetooth_handsfree_battery", "headset",
                            "alarm_clock", "airplane", "hotspot",
                            "mute", "vibrate", "volume", "zen", "nfc", "location"
                    };
                    for (String optSlot : optionalSlots) {
                        if (ctx.mountHelper.isTargetHiddenSlot(optSlot)) {
                            merged.add(optSlot);
                        }
                    }
                    cb.result = merged;
                }
            });
            HookBridge.hookAllMethods(sysIconsVm, "getSlotNames", new HookBridge.HookCallback() {
                @Override
                protected void after(HookBridge.HookParam cb) {
                    if (!isActive && !Boolean.TRUE.equals(inStatusBarCompose.get())) return;
                    if (Boolean.TRUE.equals(inKeyguardStatusBarCompose.get())
                            && !ctx.viewManager.getConfig().showOnLockscreen) {
                        return;
                    }
                    if (cb.result instanceof java.util.List<?>) {
                        java.util.List<String> filtered = new java.util.ArrayList<>();
                        for (Object o : (java.util.List<?>) cb.result) {
                            if (o instanceof String && !ctx.mountHelper.isTargetHiddenSlot((String) o)) {
                                filtered.add((String) o);
                            }
                        }
                        cb.result = filtered;
                    }
                }
            });
        }
    }

    private void hookShadeHeader(ClassLoader cl, HookContext ctx, ComposeBridge bridge) {
        try {
            Class<?> shadeKt = HookBridge.findClassIfExists(
                    "com.android.systemui.shade.ui.composable.ShadeHeaderKt", cl);
            if (shadeKt != null && bridge.isShadeReady()) {
                for (java.lang.reflect.Method m : shadeKt.getDeclaredMethods()) {
                    if (m.getName().startsWith("BatteryInfo")
                            && !java.lang.reflect.Modifier.isAbstract(m.getModifiers())) {
                        ctx.recordHit("composeShade");
                        HookBridge.log("CapsuleBar: HOOK ShadeHeaderKt." + m.getName());
                        HookBridge.hookExecutable(m, new HookBridge.HookCallback() {
                            @Override
                            protected void before(HookBridge.HookParam cb) {
                                if (!ctx.viewManager.getConfig().showOnQsHeader) return;
                                Object[] args = cb.args;
                                if (args == null) return;
                                bridge.updateShadeTintFromArgs(args);
                                Object composer = bridge.findComposerArg(args);
                                if (composer != null && bridge.invokeShadeSlot(composer)) {
                                    cb.returnAndSkip(null);
                                }
                            }
                        });
                    }
                }
            }
        } catch (Throwable t) {
            HookBridge.log("CapsuleBar hookAndroid17ShadeHeader fail: " + t);
        }
    }
}
