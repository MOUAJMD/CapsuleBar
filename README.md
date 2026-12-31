# CapsuleBar

<p align="center">
  <strong>Android 状态栏聚合胶囊 & 圆环 Xposed 模块 · Modern Xposed API 101+</strong><br>
  <em>An all-in-one Android status bar capsule & ring Xposed module built on Modern Xposed API 101+ (libxposed)</em>
</p>

<p align="center">
  <img alt="Version" src="https://img.shields.io/badge/Version-v9.0-blue?style=flat-square">
  <img alt="Android" src="https://img.shields.io/badge/Android-12--17-green?style=flat-square">
  <img alt="Xposed API" src="https://img.shields.io/badge/Xposed-API%20101%2B-purple?style=flat-square">
  <img alt="UI" src="https://img.shields.io/badge/UI-Material%203%20Expressive-teal?style=flat-square">
  <img alt="License" src="https://img.shields.io/badge/License-MIT-orange?style=flat-square">
</p>

<p align="center">
  <a href="#简体中文">简体中文</a> · <a href="#english">English</a>
</p>

---

## 简体中文

**CapsuleBar** 是一款基于 **Modern Xposed API 101+（`libxposed`）** 开发的开源 Android 状态栏聚合模块。它可以将状态栏右侧零散的电量、信号、网络与系统状态图标，收束为一枚简洁克制、支持高度自定义的**胶囊**或**圆环**组件。

整个项目采用纯 Android Framework 原生绘制与 **Material 3 Expressive** 设置界面（四栏悬浮导航、实时双形态预览沙盒、AGSL 渐进式顶栏高斯模糊与预测性返回动画），零 Jetpack / MaterialX 第三方大依赖，APK 体积小巧、配置实时热同步，适配 **Android 12–17** 及主流定制系统。

### 核心特性

- **双形态布局自由切换**
  - **经典胶囊（Classic Capsule）**：外圈显示实时电量进度（支持分段式充电波浪动画与平滑未充满底轨），按真实内容宽度自适应伸缩，并锁定功率/网速槽位宽度防止跳动；内部支持自由勾选与排序多项状态（网络制式、Wi-Fi、电量百分比、充放电功率含双电芯/大功率快充与 Pixel µA 电流锁存适配、实时上下行网速、蓝牙、NFC、响铃/静音/震动、闹钟、定位、勿扰、热点、电池温度、飞行模式等）；上下边提供单卡/双卡信号点阵，支持区分主数据卡、独立开关 Wi-Fi/信号点阵以及无 SIM 卡时底部显示电量。
  - **圆环样式（Ring Style）**：支持开放弧形与完整闭合正圆两种轮廓，顶部为电量进度环（支持**充电四层平滑流光动效**与可自定义上/左/右位置的**圆角充电闪电**），底部为信号点阵，中央可自定义大号电量数字或任意状态图标；并支持**环外扩展信息**（功率、温度或功率+温度双行堆叠，可自定义显示在圆环左侧或右侧）。未收纳进圆环的原生系统图标自动释放还原，不丢失状态信息。
- **精细视觉、排版与防烧屏**
  - **多套配色方案**：内置莫奈动态取色、Pixel 经典电量莫奈配色、自由 HEX 自定义（含透明度与高对比预设）以及系统原生反色，自动跟随状态栏与锁屏明暗切换。
  - **字体同步与精细缩放**：自动捕获系统状态栏时钟字体，提供 **6 档文字与图标统一粗细调节（`400–900`）**（跨 ROM 一致渲染，不受系统字体字重轴差异影响）、整体缩放（`60%–150%`）、**内部图标与文字/数字独立缩放（`70%–130%`）** 以及 X/Y 坐标微调。
  - **OLED 防烧屏保护**：内置绘制级微小轨道偏移，降低状态栏常亮线条的局部烧屏风险。
  - **全新原生 M3E 设置页**：四栏悬浮胶囊导航（样式 / 内容 / 交互 / 设置）、支持常规/充电/低电量及浅深底切换的实时预览沙盒、Android 12+ GPU / AGSL 渐进式顶栏磨砂模糊、独立「关于」页面与 Android 13+ 预测性返回手势。
- **快捷手势与实时磁贴联动**
  - 支持单击、双击、长按、滑动等交互手势，既可绑定常用系统操作，也能直接调用设备下拉控制中心中已有的任意快捷磁贴。
  - 支持独立开关锁屏状态栏与下拉控制中心顶栏显示，息屏显示（AOD）自动豁免。
- **内置诊断日志与一键导出**
  - 设置页「设置 → 关于」内置 **诊断日志与导出**，可直接查看设备信息、Xposed 框架版本、命中的 ROM 派系与 Hook 点、实时状态快照（含电池电流单位与蓝牙状态）及 SystemUI 运行日志，支持一键复制、分享或导出 `.txt` 文件，方便高效排查适配问题。

### 适配的 ROM 派系（Android 12–17）

CapsuleBar 采用模块化派系分流架构，按系统状态栏实现自动识别并隔离适配：

| 派系类 | 适配系统 / 场景 |
| --- | --- |
| `AospComposeFamily` | Pixel / 类原生 Android 16–17 Compose 状态栏 |
| `AospViewFamily` | AOSP / PixelOS 17 混合状态栏（含 `UnifiedBattery` 隐藏）/ LineageOS / Evolution X |
| `OplusFamily` | ColorOS / OxygenOS / Realme UI（含锁屏反色与经典/分栏控制中心适配） |
| `HyperOsFamily` | Xiaomi HyperOS 3 / 4（含 `MiuiStatusBatteryContainer` 与插件顶栏适配） |
| `MiuiFamily` | Xiaomi MIUI 13 / 14 及早期 HyperOS |
| `OriginOsFamily` | vivo OriginOS（含锁屏插件电池隐藏适配） |
| `OneUiFamily` | Samsung One UI |
| `FlymeFamily` | Meizu Flyme 12.7+ |
| `NubiaFamily` | Nubia / MyOS |

### 安装与使用

1. 安装 `CapsuleBar` APK，并在 LSPosed 等支持 **Modern Xposed API 101+** 的框架中启用模块。
2. 在模块作用域中勾选 **系统界面（`com.android.systemui`）**。
3. 打开 CapsuleBar 设置页，按需调整形态、显示项、配色、粗细、独立缩放与手势；点击右上角 **「重启 SystemUI」** 或重启设备即可生效。
4. 若开启「隐藏桌面图标」，后续仍可直接从 LSPosed 模块列表打开设置页。

### 本地编译

项目无需 Android Studio 或 Gradle，仅依赖 `aapt2` + `javac` + `d8`/`r8`，在 **Termux、Linux 或 macOS** 下即可一键完成编译与签名打包：

```bash
git clone https://github.com/MOUAJMD/CapsuleBar.git
cd CapsuleBar
bash BUILD.sh
```

### 反馈与交流

- **Bug 反馈 / 机型适配**：提交 [Tally 反馈表单](https://tally.so/r/9N1BlK) 或 [GitHub Issues](https://github.com/MOUAJMD/CapsuleBar/issues)（建议附上设置页导出的诊断日志 `.txt`）
- **酷安动态**：`@C_AJMD_W`

### 维护者与贡献者

- **[@MOUAJMD](https://github.com/MOUAJMD)**（酷安 `@C_AJMD_W`）— 项目作者与核心维护
- **[@uuuddddl](https://github.com/uuuddddl)** — OxygenOS / ColorOS 适配维护
- **[@LntanoMinecraft](https://github.com/LntanoMinecraft)**（Lntano N_Station）— Android 17 / Pixel 适配维护与视觉优化
- **[@xbebhxx3](https://github.com/xbebhxx3)** — HyperOS 适配维护

### 自愿赞助

CapsuleBar 永久免费开源，无任何付费墙或功能限制。如果这个模块对你有帮助，欢迎自愿请作者喝一杯冰美式：

- **爱发电**：[https://afdian.com/a/MOUAJMD](https://afdian.com/a/MOUAJMD)

### 免责声明

玩机有风险，作者仅保证软件不会故意留下后门或恶性 Bug；使用后因为机型不同、系统版本差异等造成的问题，作者概不负责。使用前请做好数据备份并了解救砖方式。

### 开源协议

本项目基于 [MIT License](LICENSE) 开源。

---

## English

**CapsuleBar** is an open-source Android status bar Xposed module built on **Modern Xposed API 101+ (`libxposed`)**. It consolidates scattered system status indicators—battery, cellular signal, network state, and everyday toggles—into a single, minimalist **Capsule** or **Ring** indicator.

Built entirely on native Android Framework rendering with a zero-dependency **Material 3 Expressive** settings UI (4-tab floating pill navigation, live dual-mode preview sandbox, AGSL progressive top-bar blur, and Predictive Back), CapsuleBar avoids Jetpack and MaterialX bloat to stay lightweight while supporting **Android 12–17** across stock and OEM ROMs.

### Key Features

- **Dual Styles: Classic Capsule & Ring**
  - **Classic Capsule**: Outer battery progress track (with optional segmented charging wave animation and smooth unfilled track), content-driven adaptive width with hierarchy relayout, and stabilized power/speed slot widths to prevent jitter. Freely pick and reorder internal slots (cellular generation, Wi-Fi, battery percentage, charging/discharging wattage with dual-cell, high-power & Pixel µA current-latch support, real-time upload/download speed, Bluetooth, NFC, ringer mode, alarm, location, DND, hotspot, battery temperature, airplane mode, etc.) alongside dual-SIM signal dots, independent Wi-Fi/signal toggles, and an optional no-SIM bottom battery readout.
  - **Ring Style**: Switch between an open-arc ring or a closed full circle with a customizable center slot (battery percentage or status icon), **4-layer smooth charging flow glow**, a customizable **rounded charging lightning bolt** (top / left / right), and **outer ring info** (wattage, temperature, or stacked wattage + temperature on either side). Native system icons not folded into the ring are automatically restored.
- **Visuals, Typography & Burn-In Protection**
  - **Flexible Color Modes**: Dynamic Monet theming, Pixel-style battery Monet colors, custom HEX colors with opacity presets, and native system tinting with automatic light/dark contrast adaptation on both the status bar and lockscreen.
  - **Font Sync & Independent Scaling**: Mirrors your ROM's status bar clock typeface with **unified 6-level text & icon stroke thickness (`400–900`)** rendered consistently across all ROMs, overall scale (`60%–150%`), **separate internal icon & text/number scaling (`70%–130%`)**, and X/Y offset micro-tuning.
  - **OLED Burn-In Protection**: Subtle `onDraw`-level orbital pixel shifting to minimize static outline burn-in.
  - **Redesigned Native M3E Settings UI**: 4-tab floating pill navigation (Style / Content / Gestures / Settings), interactive live preview sandbox (normal / charging / low-battery & light/dark backdrop), Android 12+ GPU / AGSL progressive frosted top-bar blur, dedicated About page, and Android 13+ Predictive Back.
- **Gestures & Quick Settings Tile Integration**
  - Bind single-tap, double-tap, long-press, or swipe gestures on the capsule/ring to system actions or any existing Quick Settings tile on your device.
  - Independent toggles for lockscreen and Quick Settings header coverage, with automatic Always-On Display (AOD) exclusion.
- **Built-In Diagnostic Logging & Export**
  - Inspect device info, Xposed framework details, active ROM family & hook hits, live state snapshot (including current unit & Bluetooth state), and SystemUI runtime logs directly from **Settings → About → Diagnostic Log**, with one-tap Copy, Share, or `.txt` export for streamlined troubleshooting.

### Supported ROM Families (Android 12–17)

CapsuleBar uses a modular family router to isolate OEM-specific SystemUI differences:

| Family Class | Target ROMs / Status Bar Stack |
| --- | --- |
| `AospComposeFamily` | Pixel / AOSP Android 16–17 Compose status bar |
| `AospViewFamily` | AOSP / PixelOS 17 hybrid status bar (incl. `UnifiedBattery` hiding) / LineageOS / Evolution X |
| `OplusFamily` | ColorOS / OxygenOS / Realme UI |
| `HyperOsFamily` | Xiaomi HyperOS 3 / 4 (including `MiuiStatusBatteryContainer` & plugin header support) |
| `MiuiFamily` | Xiaomi MIUI 13 / 14 & early HyperOS |
| `OriginOsFamily` | vivo OriginOS (including lockscreen plugin battery hiding) |
| `OneUiFamily` | Samsung One UI |
| `FlymeFamily` | Meizu Flyme 12.7+ |
| `NubiaFamily` | Nubia / MyOS |

### Quick Start

1. Install the `CapsuleBar` APK and enable it in LSPosed (or any framework supporting **Modern Xposed API 101+**).
2. Enable scope for **System UI (`com.android.systemui`)**.
3. Open CapsuleBar to configure style, slots, colors, thickness, scaling, and gestures, then tap **Restart SystemUI** (or reboot).

### Building Locally

No Android Studio or Gradle required—build and sign directly on **Termux, Linux, or macOS** using `aapt2`, `javac`, and `d8`/`r8`:

```bash
git clone https://github.com/MOUAJMD/CapsuleBar.git
cd CapsuleBar
bash BUILD.sh
```

### Contributors & Support

- **[@MOUAJMD](https://github.com/MOUAJMD)** — Project Author & Core Maintainer
- **[@uuuddddl](https://github.com/uuuddddl)** — OxygenOS / ColorOS Maintainer
- **[@LntanoMinecraft](https://github.com/LntanoMinecraft)** (Lntano N_Station) — Android 17 / Pixel Maintainer & Visual Polish
- **[@xbebhxx3](https://github.com/xbebhxx3)** — HyperOS Maintainer
- **Bug Reports & Device Feedback**: [Tally Feedback Form](https://tally.so/r/9N1BlK) / [GitHub Issues](https://github.com/MOUAJMD/CapsuleBar/issues) (attaching the exported `.txt` diagnostic log is recommended)
- **Voluntary Support**: CapsuleBar is permanently free and open-source with no paywalls. Voluntary tips are welcome on [Afdian](https://afdian.com/a/MOUAJMD).

### Disclaimer

System modification carries inherent risks. The authors only guarantee that no intentional backdoors or malicious bugs are included and assume no responsibility for issues caused by specific devices, custom ROMs, or system updates.

### License

Licensed under the [MIT License](LICENSE).