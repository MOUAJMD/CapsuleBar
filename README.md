# Circular EvoX

适用于 **Evolution X** 及类原生系统（Android 13–16）的 Xposed 状态栏三合一胶囊聚合图标模块，将电量、Wi-Fi 与单/双卡信号精简整合进单个圆角胶囊指示器中。

An Xposed module for **Evolution X** and AOSP-based ROMs (Android 13–16) that merges battery, Wi-Fi, and cellular signal into a single compact capsule status bar indicator.

---

## ✨ 特性 | Features

- **三合一胶囊聚合设计 (3-in-1 Capsule Design)**
  - 将实时电量百分比、逆时针电量进度轨道、Wi-Fi 信号强度与蜂窝网络信号整合进单个紧凑胶囊控件（`45dp × 22.5dp`）。
  - 完美对接系统 `DarkIconDispatcher`，自动随壁纸与应用界面进行深浅色反色适配。
- **智能单/双卡信号点阵 (Smart Single/Dual-SIM Dot Matrix)**
  - 4 颗信号圆点直接嵌入胶囊上下边框轨道缺口中，实时反映 `0–4` 格信号强度。
  - **单卡模式**：仅启用底部 4 颗信号点，顶边保持完整连续圆弧。
  - **双卡模式**：自动启用顶部与底部双排信号点阵，支持热插拔、设置内停用 SIM 卡及飞行模式的即时响应。
- **莫奈取色充电延伸动画 (Monet Charging Animation)**
  - 接入电源时动态提取系统莫奈强调色（Monet Accent Color），高亮进度条从左下端点单次平滑延伸至当前电量位置，随后随实际充电进度实时增长；电量数字保持正常前景色不变。
- **无痕接管状态栏 (Clean Native Icon Replacement)**
  - 同时兼容 Android 14–16 新版状态栏管线（`ModernStatusBarView`）与传统组件，彻底隐藏原生电池、Wi-Fi 与移动信号图标并折叠空白槽位间距，同时完整保留下拉快捷面板（Quick Settings）顶部的原生电量显示。

---

## 📱 系统兼容性 | Compatibility

| 系统类型 / ROM Type | 支持状态 / Status | 说明 / Notes |
| :--- | :---: | :--- |
| **Evolution X** (Android 13 – 16) | ✅ 完美支持 | 原生针对 Evolution X 状态栏容器优化 |
| **AOSP / Pixel / LineageOS / crDroid** | ✅ 兼容支持 | 适配标准 AOSP 新旧状态栏图标管线 |
| **HyperOS / MIUI / ColorOS / OriginOS / OneUI** | ❌ 不支持 | 深度定制 OEM 系统重构了 SystemUI 视图树 |

---

## 📦 安装与使用 | Installation & Usage

1. 前往 [Releases](../../releases) 页面下载最新版本的 `CircularEvoX.apk` 并安装。
2. 打开 **LSPosed 管理器** → 进入 **模块** → 启用 **Circular EvoX**。
3. 确认作用域中已勾选 **系统界面 (`com.android.systemui`)**。
4. 重启系统界面（SystemUI）即可生效（可在 LSPosed 模块页右上角点击重启系统界面，或使用 Root 执行 `killall com.android.systemui`）。

---

## 🛠️ 源码编译 | Build from Source

本项目不依赖 Gradle 或外部第三方原生库，可直接在手机端 **Termux**（需安装 `aapt2`、`openjdk-17`、`d8`、`apksigner`）中一键编译并签名打包：

```bash
chmod +x build.sh
./build.sh
