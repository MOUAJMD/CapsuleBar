# CapsuleBar v3.1（Modern Xposed API 100+）

通用 Android 状态栏聚合胶囊模块，已全面迁移至 **Modern Xposed API 100+**（`libxposed`），适配 OxygenOS 16 / ColorOS、LineageOS 17、Pixel Android 17 及 Android 12–17 类原生系统。

## v3.1 更新亮点

- **迁移 Modern Xposed API 100+**：移除全部旧版 `legacy` Xposed 接口与 `MODE_WORLD_READABLE` 依赖，采用 `META-INF/xposed/` 标准元数据，消除 LSPosed 弃用警告。
- **Android 17 专项适配**：
  - 修复 **LineageOS 17 双卡**无法隐藏系统合并信号/5G 图标的问题（精准拦截 `SingleBindableStatusBarIconView` / `StackedMobile`）；
  - 新增 **Pixel 17 Compose 状态栏**分支（Hook `StatusBarRootKt.StatusBarRoot`、`SystemStatusIconsContainer` 与 `UnifiedBatteryKt.UnifiedBattery`，仅隐藏状态栏电池而不影响下拉控制中心）。
- **单/双卡点阵与动态网络图标**：
  - 仅启用单卡时，无论 SIM1 还是 SIM2 均统一显示在底边（顶边闭合）；双卡为上方 SIM1、下方 SIM2；无卡时底边保留 4 颗暗点；
  - 实际使用移动数据流量时，左侧自动切换为流量双箭头图标（虚拟专用网络变色逻辑一致）；流量与 Wi-Fi 均未连接时显示变暗的 Wi-Fi 图标。
- **新增「关于」页面**：展示酷安 `@C_AJMD_W` 与两个 GitHub 主页链接。

## Termux 一键编译

```bash
rm -rf ~/CapsuleBar-v48 && cp -r /你的解压路径/CapsuleBar-src-v48 ~/CapsuleBar-v48 && cd ~/CapsuleBar-v48 && bash BUILD.sh
```
