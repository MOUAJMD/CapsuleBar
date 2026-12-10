# CapsuleBar

通用 Android 状态栏聚合胶囊 Xposed 模块（**v6.0 / Modern Xposed API 101+**），将状态栏原生电量、Wi-Fi、移动数据与单/双卡信号聚合为紧凑的胶囊或开放圆环组件，支持多厂商系统深度适配与自定义交互手势。

[English](#english)

---

## 核心特性

- **双视觉样式**：支持「经典胶囊」与「开放圆环」（约 256° 电量弧 + 居中网络图标 + 单/双卡信号点阵）两种风格，支持自定义胶囊背景填充颜色与透明度。
- **精细排版控制**：支持图标大小缩放（`60%–150%`）、水平/垂直微调（X/Y）、电量与网络图标间距调节，以及移动数据「流量图标 / 4G·5G 制式」切换。
- **动态色彩与反色**：支持跟随系统 Monet 莫奈取色或自定义 `#RRGGBB` 颜色（充电、低电量阈值、省电模式），自动同步浅色/深色状态栏反色。
- **多区域独立覆盖**：支持分别开关「覆盖锁屏状态栏」与「覆盖下拉通知栏 / 控制中心顶栏」，自动隐藏对应区域的原生电池、Wi-Fi 与移动信号图标。
- **自定义快捷手势**：支持单击、长按触发系统操作或直接联动系统快捷设置（QS）磁贴；配置采用 Device-Protected Storage 持久化，重启后不丢配置。
- **高性能低开销**：全局视图拦截内置类类型与资源 ID 极速缓存路径，大幅降低下拉通知栏与展开控制中心动画期间的主线程开销。
- **纯净轻量**：基于 Modern Xposed API 101+（`libxposed`），默认隐藏桌面图标（从 LSPosed 模块列表直接打开设置页），右上角内置一键重启 SystemUI。

## 派系化 ROM 适配

采用「跨厂商公共核心 + ROM 派系隔离」模块化架构（详见 [`ARCHITECTURE.md`](ARCHITECTURE.md)），运行时自动探测并匹配对应派系：

- **类原生 / AOSP（Android 12–17）**：Evolution X、LineageOS、crDroid、PixelOS 等，涵盖传统 View 状态栏与 Android 17 Compose 状态栏。
- **ColorOS / OxygenOS / RealmeUI**：深度适配 ColorOS 17 分离式通知中心与控制中心双顶栏、宽度预算防溢出及下拉过渡防重叠。
- **MIUI / HyperOS**：适配 MIUI 14 及 HyperOS 3 / 4，覆盖主状态栏、锁屏、下拉通知栏与控制中心顶栏。
- **OriginOS**：支持 vivo / iQOO OriginOS 状态栏、锁屏与顶栏适配。

## 使用方法

1. 安装 `CapsuleBar` APK。
2. 在 **LSPosed** 中启用模块，作用域仅勾选 **系统界面（`com.android.systemui`）**。
3. 重启系统界面（或重启设备）。
4. 从 LSPosed 模块列表中点击本模块打开设置页；修改开关或覆盖区域后，点击右上角「重启 SystemUI」即可生效。

## 从源码构建（Termux / Linux）

仓库不包含签名密钥与构建产物。构建前需准备好 Android SDK（`aapt2`、`r8.jar` / `d8`、`zipalign`、`apksigner` 及 `android-35/android.jar`），并生成本地调试证书：

```bash
mkdir -p signing
keytool -genkeypair -v \
  -keystore signing/debug_statusbar.keystore \
  -alias androiddebugkey \
  -keyalg RSA -keysize 2048 -validity 10000 \
  -storepass android -keypass android \
  -dname "CN=Android Debug,O=Android,C=US"
```

执行一键编译脚本：

```bash
bash BUILD.sh
```

编译完成后会在 `build/` 目录生成已签名的 `CapsuleBar-v6.0.apk`。

## 作者与致谢

- 酷安：`@C_AJMD_W`
- GitHub：`@MOUAJMD`

## 免责声明

本模块通过 Xposed 框架修改 `com.android.systemui` 行为，仅供学习与个人折腾使用。使用前请做好数据备份并了解系统界面异常时的恢复方式（如在 Recovery 或模块管理器中禁用模块）。

---

<a id="english"></a>

# CapsuleBar (English)

A universal Android status bar capsule module built on **Modern Xposed API 101+** (`libxposed`). It consolidates the native battery, Wi-Fi, mobile data, and single/dual-SIM signal indicators into a compact capsule or open-ring indicator, with modular multi-ROM support and customizable gestures.

## Highlights

- **Two Visual Styles**: Switch between **Classic Capsule** and **Open Ring** (~256° battery arc with centered network icon and single/dual-SIM signal dots), with optional capsule background fill color and opacity.
- **Fine-Grained Layout Control**: Icon scaling (`60%–150%`), X/Y offset tuning, inner spacing adjustment, and toggleable mobile data display (traffic arrows or `4G`/`5G` text).
- **Dynamic Theming & Auto Tint**: Supports System Monet or custom `#RRGGBB` colors for charging, low battery (custom threshold), and power-save states, with automatic light/dark status bar tint syncing.
- **Per-Surface Coverage Toggles**: Independently enable or disable replacement on the **Lockscreen status bar** and **Notification Shade / Control Center header**, hiding native battery, Wi-Fi, and mobile icons accordingly.
- **Custom Gestures & Reboot Persistence**: Bind tap and long-press actions to system shortcuts or live Quick Settings (QS) tiles. Preferences are cached in Device-Protected Storage so settings survive reboots cleanly during Direct Boot.
- **Low-Overhead Hooking**: Fast-path class and resource-ID caching eliminates unnecessary view-tree traversals during shade pull-down and expansion animations.
- **Clean & Self-Contained**: Hidden launcher icon (open settings directly from LSPosed Manager) with a built-in top-right **Restart SystemUI** button.

## Supported ROM Families

Built on a modular ROM-family architecture (see [`ARCHITECTURE.md`](ARCHITECTURE.md)) with automatic runtime detection:

- **AOSP / Custom ROMs (Android 12–17)**: Evolution X, LineageOS, crDroid, PixelOS, including both legacy View-based and Android 17 Compose status bars.
- **ColorOS / OxygenOS / RealmeUI**: Includes ColorOS 17 split Notification Center & Control Center header support, width budgeting, and smooth shade transition handling.
- **MIUI / HyperOS**: Supports MIUI 14 and HyperOS 3 / 4 across home status bar, lockscreen, notification shade, and Control Center headers.
- **OriginOS**: Supports vivo / iQOO OriginOS status bar, lockscreen, and header layouts.

## Usage

1. Install the `CapsuleBar` APK.
2. Enable the module in **LSPosed** and select **System UI (`com.android.systemui`)** as its scope.
3. Restart SystemUI (or reboot the device).
4. Open module settings from LSPosed Manager. After changing coverage toggles, tap **Restart SystemUI** in the top-right corner.

## Building from Source (Termux / Linux)

Keystores and build artifacts are excluded from this repository. Ensure Android SDK tools (`aapt2`, `r8.jar`, `zipalign`, `apksigner`, `android-35/android.jar`) are available, then generate a local debug keystore:

```bash
mkdir -p signing
keytool -genkeypair -v \
  -keystore signing/debug_statusbar.keystore \
  -alias androiddebugkey \
  -keyalg RSA -keysize 2048 -validity 10000 \
  -storepass android -keypass android \
  -dname "CN=Android Debug,O=Android,C=US"
```

Run the build script:

```bash
bash BUILD.sh
```

The signed APK (`CapsuleBar-v6.0.apk`) will be output to `build/`.

## Author

- CoolApk: `@C_AJMD_W`
- GitHub: `@MOUAJMD`

## Disclaimer

This module modifies `com.android.systemui` via Xposed for educational and personal customization purposes. Back up your data and know how to disable Xposed modules if SystemUI behaves unexpectedly on untested ROM builds.
