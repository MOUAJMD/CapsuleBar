package com.circular.evox.family;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 声明式 Hook 清单：描述某一派系（或魔改类原生）在 SystemUI 中的类名与特征规则。
 *
 * 新增魔改类原生类名时，通常只需在对应派系的 buildDescriptor() 中向下列集合追加条目，
 * 无需修改通用引擎代码，也不会影响其他派系。
 */
public final class HookDescriptor {

    // 1. 信号 / Wi-Fi 槽位视图类（会 Hook 可见性链与构造函数）
    public final Set<String> signalWifiClasses = new LinkedHashSet<>();

    // 2. 通用状态栏图标槽位类（按 slot 名称过滤 wifi / mobile / vpn / nosim / stacked）
    public final Set<String> statusIconClasses = new LinkedHashSet<>();

    // 3. 图标容器类（onViewAdded 动态拦截 + 挂载点定位）
    public final Set<String> iconContainerClasses = new LinkedHashSet<>();

    // 4. 原生电池视图类（构造函数延迟隐藏）
    public final Set<String> batteryClasses = new LinkedHashSet<>();

    // 5. 状态栏主容器类（onFinishInflate）、控制器（onViewAttached）与 Fragment（onViewCreated）
    public final Set<String> statusBarViewClasses = new LinkedHashSet<>();
    public final Set<String> statusBarControllerClasses = new LinkedHashSet<>();
    public final Set<String> statusBarFragmentClasses = new LinkedHashSet<>();

    // 6. 锁屏状态栏容器类（onFinishInflate + updateVisibilities）与控制器（onViewAttached）
    public final Set<String> keyguardViewClasses = new LinkedHashSet<>();
    public final Set<String> keyguardControllerClasses = new LinkedHashSet<>();

    // 7. 反色分发器类与方法名
    public final Set<String> darkDispatcherClasses = new LinkedHashSet<>();
    public final Set<String> darkTintMethodNames = new LinkedHashSet<>();

    // 8. 快捷设置磁贴与宿主类
    public final Set<String> qsTileClasses = new LinkedHashSet<>();
    public final Set<String> qsHostClasses = new LinkedHashSet<>();

    // 9. 容器挂载候选 ID 名称与数字兜底 ID（如部分 OOS/ColorOS 混淆资源）
    public final Set<String> candidateContainerIds = new LinkedHashSet<>();
    public final List<Integer> fallbackContainerResIds = new ArrayList<>();

    // 10. 特征关键字规则（用于 View.setVisibility 拦截与区域豁免判断）
    public final Set<String> signalClassKeywords = new LinkedHashSet<>();
    public final Set<String> batteryClassKeywords = new LinkedHashSet<>();
    public final Set<String> batteryClassExclusions = new LinkedHashSet<>();
    public final Set<String> batteryIdKeywords = new LinkedHashSet<>();
    public final Set<String> slotIconClassKeywords = new LinkedHashSet<>();
    public final Set<String> excludedLinearLayoutKeywords = new LinkedHashSet<>();

    // 11. 锁屏 / 下拉快捷栏区域识别特征（用于开关控制豁免）
    public final Set<String> qsHeaderClassKeywords = new LinkedHashSet<>();
    public final Set<String> qsHeaderIdKeywords = new LinkedHashSet<>();
    public final Set<String> keyguardClassKeywords = new LinkedHashSet<>();
    public final Set<String> keyguardIdKeywords = new LinkedHashSet<>();

    // 12. 锁屏电池字段名与容器 ID 名
    public final Set<String> keyguardBatteryFieldNames = new LinkedHashSet<>();
    public final Set<String> keyguardBatteryIdNames = new LinkedHashSet<>();

    public HookDescriptor addSignalWifiClasses(String... names) {
        signalWifiClasses.addAll(Arrays.asList(names));
        return this;
    }

    public HookDescriptor addStatusIconClasses(String... names) {
        statusIconClasses.addAll(Arrays.asList(names));
        return this;
    }

    public HookDescriptor addIconContainerClasses(String... names) {
        iconContainerClasses.addAll(Arrays.asList(names));
        return this;
    }

    public HookDescriptor addBatteryClasses(String... names) {
        batteryClasses.addAll(Arrays.asList(names));
        return this;
    }

    public HookDescriptor addStatusBarViewClasses(String... names) {
        statusBarViewClasses.addAll(Arrays.asList(names));
        return this;
    }

    public HookDescriptor addStatusBarControllerClasses(String... names) {
        statusBarControllerClasses.addAll(Arrays.asList(names));
        return this;
    }

    public HookDescriptor addStatusBarFragmentClasses(String... names) {
        statusBarFragmentClasses.addAll(Arrays.asList(names));
        return this;
    }

    public HookDescriptor addKeyguardViewClasses(String... names) {
        keyguardViewClasses.addAll(Arrays.asList(names));
        return this;
    }

    public HookDescriptor addKeyguardControllerClasses(String... names) {
        keyguardControllerClasses.addAll(Arrays.asList(names));
        return this;
    }

    public HookDescriptor addDarkDispatcherClasses(String... names) {
        darkDispatcherClasses.addAll(Arrays.asList(names));
        return this;
    }

    public HookDescriptor addDarkTintMethodNames(String... names) {
        darkTintMethodNames.addAll(Arrays.asList(names));
        return this;
    }

    public HookDescriptor addQsTileClasses(String... names) {
        qsTileClasses.addAll(Arrays.asList(names));
        return this;
    }

    public HookDescriptor addQsHostClasses(String... names) {
        qsHostClasses.addAll(Arrays.asList(names));
        return this;
    }

    public HookDescriptor addCandidateContainerIds(String... names) {
        candidateContainerIds.addAll(Arrays.asList(names));
        return this;
    }

    public HookDescriptor addFallbackContainerResIds(int... ids) {
        for (int id : ids) {
            if (!fallbackContainerResIds.contains(id)) {
                fallbackContainerResIds.add(id);
            }
        }
        return this;
    }

    public HookDescriptor addSignalClassKeywords(String... keywords) {
        signalClassKeywords.addAll(Arrays.asList(keywords));
        return this;
    }

    public HookDescriptor addBatteryClassKeywords(String... keywords) {
        batteryClassKeywords.addAll(Arrays.asList(keywords));
        return this;
    }

    public HookDescriptor addBatteryClassExclusions(String... keywords) {
        batteryClassExclusions.addAll(Arrays.asList(keywords));
        return this;
    }

    public HookDescriptor addBatteryIdKeywords(String... keywords) {
        batteryIdKeywords.addAll(Arrays.asList(keywords));
        return this;
    }

    public HookDescriptor addSlotIconClassKeywords(String... keywords) {
        slotIconClassKeywords.addAll(Arrays.asList(keywords));
        return this;
    }

    public HookDescriptor addExcludedLinearLayoutKeywords(String... keywords) {
        excludedLinearLayoutKeywords.addAll(Arrays.asList(keywords));
        return this;
    }

    public HookDescriptor addQsHeaderClassKeywords(String... keywords) {
        qsHeaderClassKeywords.addAll(Arrays.asList(keywords));
        return this;
    }

    public HookDescriptor addQsHeaderIdKeywords(String... keywords) {
        qsHeaderIdKeywords.addAll(Arrays.asList(keywords));
        return this;
    }

    public HookDescriptor addKeyguardClassKeywords(String... keywords) {
        keyguardClassKeywords.addAll(Arrays.asList(keywords));
        return this;
    }

    public HookDescriptor addKeyguardIdKeywords(String... keywords) {
        keyguardIdKeywords.addAll(Arrays.asList(keywords));
        return this;
    }

    public HookDescriptor addKeyguardBatteryFieldNames(String... names) {
        keyguardBatteryFieldNames.addAll(Arrays.asList(names));
        return this;
    }

    public HookDescriptor addKeyguardBatteryIdNames(String... names) {
        keyguardBatteryIdNames.addAll(Arrays.asList(names));
        return this;
    }

    /**
     * 构造一份标准 AOSP 12–17（含 EvoX / LineageOS 验证项）基础清单，各厂商派系可在此基础上增量追加或删改。
     */
    public static HookDescriptor createAospBaseline() {
        return new HookDescriptor()
                .addSignalWifiClasses(
                        "com.android.systemui.statusbar.pipeline.wifi.ui.view.ModernStatusBarWifiView",
                        "com.android.systemui.statusbar.pipeline.mobile.ui.view.ModernStatusBarMobileView",
                        "com.android.systemui.statusbar.StatusBarWifiView",
                        "com.android.systemui.statusbar.StatusBarMobileView"
                )
                .addStatusIconClasses(
                        "com.android.systemui.statusbar.StatusBarIconView"
                )
                .addIconContainerClasses(
                        "com.android.systemui.statusbar.phone.StatusIconContainer"
                )
                .addBatteryClasses(
                        "com.android.systemui.battery.BatteryMeterView",
                        "com.android.systemui.statusbar.pipeline.battery.ui.view.ModernStatusBarBatteryView"
                )
                .addStatusBarViewClasses(
                        "com.android.systemui.statusbar.phone.PhoneStatusBarView"
                )
                .addStatusBarControllerClasses(
                        "com.android.systemui.statusbar.phone.PhoneStatusBarViewController"
                )
                .addStatusBarFragmentClasses(
                        "com.android.systemui.statusbar.phone.fragment.CollapsedStatusBarFragment"
                )
                .addKeyguardViewClasses(
                        "com.android.systemui.statusbar.phone.KeyguardStatusBarView"
                )
                .addKeyguardControllerClasses(
                        "com.android.systemui.statusbar.phone.KeyguardStatusBarViewController"
                )
                .addDarkDispatcherClasses(
                        "com.android.systemui.statusbar.phone.DarkIconDispatcherImpl"
                )
                .addDarkTintMethodNames(
                        "applyIconTint", "applyIconTint$3", "applyDarkIntensity", "setIconsDarkArea"
                )
                .addQsTileClasses(
                        "com.android.systemui.qs.tileimpl.QSTileImpl"
                )
                .addQsHostClasses(
                        "com.android.systemui.qs.QSTileHost",
                        "com.android.systemui.qs.QSHostAdapter",
                        "com.android.systemui.qs.pipeline.domain.interactor.CurrentTilesInteractorImpl"
                )
                .addCandidateContainerIds(
                        "system_icons", "status_bar_end_side_content", "system_icons_container",
                        "statusIcons", "batteryRemainingIcon", "status_icon_area", "qs_status_icons"
                )
                .addSignalClassKeywords(
                        "ModernStatusBarWifiView", "ModernStatusBarMobileView",
                        "StatusBarWifiView", "StatusBarMobileView"
                )
                .addBatteryClassKeywords("battery")
                // 避免误伤 Evolution X 等类原生自带的顶部线性电量条（BatteryBar）
                .addBatteryClassExclusions("batterybar")
                .addBatteryIdKeywords("battery")
                .addSlotIconClassKeywords(
                        "StatusBarIconView", "SingleBindableStatusBarIconView"
                )
                .addExcludedLinearLayoutKeywords("StatusIconContainer")
                .addQsHeaderClassKeywords(
                        "QuickStatusBarHeader", "ShadeHeader", "ControlCenterHeaderView"
                )
                .addQsHeaderIdKeywords(
                        "quick_status_bar", "qs_header", "shade_header", "split_shade_status_bar"
                )
                .addKeyguardClassKeywords("KeyguardStatusBarView")
                .addKeyguardIdKeywords("keyguard_header", "keyguard_status_bar")
                .addKeyguardBatteryFieldNames("mBatteryView", "batteryView", "mBattery", "mBatteryComposeView")
                .addKeyguardBatteryIdNames("battery", "battery_container", "unified_battery", "batteryRemainingIcon");
    }
}
