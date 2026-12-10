package com.circular.evox.family;

import com.circular.evox.HookBridge;

/**
 * vivo / iQOO 派系：OriginOS（以 com.vivo.systemui.* 为特征）。
 *
 * 已基于 OriginOS SystemUI 实机 classes.dex~classes4.dex（15,190 个非内部类）完成验证：
 * - 电池：VivoBatteryMeterView（继承 BatteryMeterView）及 VivoBatteryIconBaseView 子类（Cir/Hor/Ver）
 * - 信号 / Wi-Fi / 槽位图标：VivoMobileSignal、VivoStatusBarDeputyWifiView、ColoredStatusBarIconView
 * - 锁屏状态栏：VivoKeyguardStatusBarView（含 mStatusIcons / mStatusBarEndSide）
 * - 控制中心顶栏豁免：VivoQsStatusContainer、VivoSplitQsStatusBarContainer
 * - 主状态栏 / 反色 / 磁贴：沿用 AOSP View 体系（PhoneStatusBarView / DarkIconDispatcherImpl / IconManager / CurrentTilesInteractorImpl）
 */
public final class OriginOsFamily extends BaseViewFamily {

    private static final String[] PROBE_CLASSES = new String[]{
            "com.vivo.systemui.battery.VivoBatteryMeterView",
            "com.vivo.systemui.battery.VivoBatteryIconBaseView",
            "com.vivo.systemui.statusbar.phone.VivoKeyguardStatusBarView",
            "com.vivo.systemui.statusbar.network.VivoMobileSignal",
            "com.vivo.systemui.vivoqscenter.VivoQsStatusContainer",
            "com.vivo.systemui.splitQsStatusBar.VivoSplitQsStatusBarContainer"
    };

    @Override
    public String getId() {
        return "OriginOsFamily";
    }

    @Override
    public String getDisplayName() {
        return "OriginOS (vivo / iQOO)";
    }

    @Override
    public int getPriority() {
        return 30;
    }

    @Override
    public boolean matches(ClassLoader cl) {
        for (String cls : PROBE_CLASSES) {
            if (HookBridge.findClassIfExists(cls, cl) != null) return true;
        }
        return false;
    }

    @Override
    public HookDescriptor buildDescriptor() {
        return HookDescriptor.createAospBaseline()
                // 1. OriginOS 专属信号 / 副 Wi-Fi 视图类
                .addSignalWifiClasses(
                        "com.vivo.systemui.statusbar.network.VivoMobileSignal",
                        "com.vivo.systemui.statusbar.pipeline.deputywifi.VivoStatusBarDeputyWifiView"
                )
                .addSignalClassKeywords(
                        "VivoMobileSignal",
                        "VivoStatusBarDeputyWifiView"
                )
                // 2. OriginOS 专属状态栏图标槽位类（继承 StatusBarIconView）
                .addStatusIconClasses(
                        "com.vivo.systemui.statusbar.policy.ColoredStatusBarIconView"
                )
                .addSlotIconClassKeywords("ColoredStatusBarIconView")
                // 3. OriginOS 专属电池视图类
                .addBatteryClasses(
                        "com.vivo.systemui.battery.VivoBatteryMeterView",
                        "com.vivo.systemui.battery.VivoBatteryIconBaseView",
                        "com.vivo.systemui.battery.VivoCirBatteryIconView",
                        "com.vivo.systemui.battery.VivoHorBatteryIconView",
                        "com.vivo.systemui.battery.VivoVerBatteryIconView"
                )
                // 4. OriginOS 锁屏状态栏容器类
                .addKeyguardViewClasses(
                        "com.vivo.systemui.statusbar.phone.VivoKeyguardStatusBarView"
                )
                .addKeyguardClassKeywords("VivoKeyguardStatusBarView")
                // 5. OriginOS 控制中心 / 分栏控制中心顶栏区域豁免关键字
                .addQsHeaderClassKeywords(
                        "VivoQsStatusContainer",
                        "VivoSplitQsStatusBarContainer"
                );
    }
}
