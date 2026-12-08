# CapsuleBar

通用 Android 状态栏聚合胶囊 LSPosed 模块（**Modern Xposed API 101+**）。  
将状态栏原生电池、Wi-Fi、单/双卡信号点阵与虚拟专用网络状态聚合为一枚极简可交互图标，支持双样式切换、实时缩放微调、莫奈/自定义取色、锁屏状态栏覆盖与可自定义触摸手势。

> 当前版本：`v3.2`（`versionCode: 60` · `libxposed API 101`）  
> 作用域：`系统界面`（`com.android.systemui`）

---

## ✨ 核心特性

- **双样式实时切换**
  - **经典胶囊（Capsule）**：横向圆角胶囊进度条，左侧动态网络图标、右侧单色居中电量数字，上下边缘嵌入信号点阵。
  - **开放圆环（Ring）**：244° 底部开口极细圆环电量弧，中心展示动态网络图标，底部展开信号点阵。
- **大小缩放与位置微调**
  - 支持 `60% – 150%` 实时缩放，`X`（`-24dp ~ +24dp`）与 `Y`（`-12dp ~ +12dp`）平移微调，所见即所得。
- **单/双卡点阵与动态网络图标**
  - 5G（SA/NSA）显示 5 颗点，4G/其他网络显示 4 颗点；无 4G/5G 冗余文字标签。
  - 双卡时上方为 SIM1、下方为 SIM2；单卡时（无论 SIM1 还是 SIM2）统一居中显示在底边；无卡时底边保留 4 颗暗点。
  - 左侧网络图标自动切换：连接 Wi-Fi 时显示 Wi-Fi 图标，使用移动数据时切换为流量上下箭头（`↑↓`），离线时显示低透明度 Wi-Fi 图标。
- **颜色系统（莫奈取色 / 自定义颜色）**
  - 默认跟随系统莫奈取色，也可切换为完全自定义颜色（内置预设色板与 `#RRGGBB` 十六进制输入）。
  - 电量进度支持 4 级优先级配色：**充电色 > 低电量阈值红 > 省电模式黄 > 自动黑白反色**；虚拟专用网络连接时网络图标自动高亮（电量数字保持纯黑白高对比度）。
- **锁屏状态栏覆盖（可选）**
  - 可在设置页按需开启「覆盖锁屏状态栏」，在锁屏顶部显示胶囊并隐藏锁屏原生电池（含 AOSP 16 / Evolution X 的 Compose 电池）、信号与 Wi-Fi 图标。
  - 为确保系统界面稳定性，下拉控制中心头部保持原生显示。
- **交互手势与快捷磁贴联动**
  - 支持自定义 **单击** 与 **长按** 手势（支持触觉震动反馈与提示开关），内置切换移动数据、省电模式、Wi-Fi、蓝牙、手电筒、自动旋转、勿扰、响铃模式、飞行模式、锁屏、截屏、展开通知栏/快捷设置等动作。
  - 支持直接绑定任意 **系统快捷磁贴（QS Tile）**，如需快捷开关虚拟专用网络或第三方工具，直接选择对应磁贴即可。
- **Modern Xposed API 101+ 与无桌面图标设计**
  - 全面迁移至 `io.github.libxposed.api`（API 101），移除全部旧版 Xposed 接口与 `MODE_WORLD_READABLE` 依赖。
  - 隐藏桌面图标，直接从 **LSPosed 管理器 → 模块 → CapsuleBar** 进入设置页；顶部内置 **「重启 SystemUI」** 按钮（需 Root 权限），方便调试与即时生效。

---

## 📱 兼容性

- **框架要求**：支持 **Modern Xposed API 101+** 的 LSPosed 分支（如 LSPosed API 101/102）
- **系统版本**：Android 12 – Android 17
- **已适配 ROM**：
  - Evolution X / AOSP 类原生（Android 12–17）
  - LineageOS 17（含双卡合并信号 `StackedMobile` 隐藏适配）
  - Pixel Android 17（含 Compose 状态栏 `StatusBarRoot` / `UnifiedBattery` 适配）
  - OxygenOS 16 / ColorOS
  - MIUI 14 / HyperOS

---

## 🚀 使用方式

1. 安装 `CapsuleBar` APK。
2. 打开 **LSPosed 管理器**，启用 **CapsuleBar**，仅勾选作用域 **系统界面（`com.android.systemui`）**。
3. 重启系统界面（或重启设备）。
4. 在 LSPosed 管理器中点击 **CapsuleBar** 进入设置页，按需调整样式、缩放、偏移、颜色、锁屏覆盖及触摸手势。若部分自定义项未立即刷新，可点击设置页右上角 **「重启 SystemUI」**。

---

## 🛠️ Termux 本地编译

本项目支持在手机端 **Termux（ARM64）** 中直接编译，无需电脑与 Gradle：

### 环境依赖
- JDK 17+（`javac`）
- `aapt2`、`zipalign`、`apksigner`
- Android SDK `android.jar`（如 `~/android-sdk/platforms/android-35/android.jar`）与 `r8.jar` / `d8`

### 编译命令

```bash
cd /path/to/CapsuleBar-src
bash BUILD.sh
```

> **提示**：如自行签名，请将签名密钥放在本地 `signing/` 目录中，**切勿将 `.keystore` / `.jks` 私钥文件提交到公开仓库**；同时请完整保留 `src/main/META-INF/xposed/` 目录，否则 LSPosed 无法识别为 API 101 模块。

---

## 👤 关于作者

- 酷安：`@C_AJMD_W`
- GitHub：[MOUAJMD](https://github.com/MOUAJMD) / [uuuddddl](https://github.com/uuuddddl)

---

## ⚠️ 免责声明

玩机有风险，作者仅保证软件不会故意留下后门或恶性 Bug，使用后因机型、系统版本或环境差异造成的问题作者概不负责。

---

# CapsuleBar (English)

A universal Android status bar capsule LSPosed module built on **Modern Xposed API 101+**.  
CapsuleBar consolidates native battery, Wi-Fi, single/dual-SIM signal dots, and VPN status into one minimalist interactive indicator, featuring dual styles, real-time scaling and positioning, Monet/custom theming, optional lockscreen coverage, and customizable touch gestures.

> Current Version: `v3.2` (`versionCode: 60` · `libxposed API 101`)  
> Scope: `System UI` (`com.android.systemui`)

---

## ✨ Key Features

- **Dual Visual Styles**
  - **Classic Capsule**: Horizontal pill-shaped battery gauge with dynamic network icon on the left, monochrome centered battery digits on the right, and signal dot rows along the top/bottom edges.
  - **Open Ring**: Minimalist 244° bottom-open thin battery arc with a centered dynamic network icon and spaced signal dots along the bottom.
- **Real-Time Scale & Position Offset**
  - Live icon scaling (`60% – 150%`) and fine-grained `X` (`-24dp` to `+24dp`) / `Y` (`-12dp` to `+12dp`) translation offsets.
- **Smart Signal Dots & Dynamic Network Icon**
  - 5 dots for 5G (SA/NSA), 4 dots for 4G/other networks, with no cluttered text labels.
  - Dual SIM displays SIM1 on top and SIM2 on bottom; single active SIM (either SIM1 or SIM2) always aligns on the bottom row; no-SIM state shows 4 dimmed dots.
  - Left network icon switches automatically: Wi-Fi when on Wi-Fi, cellular data arrows (`↑↓`) when on mobile data, and dimmed Wi-Fi when offline.
- **Monet & Custom Colors**
  - Follows system Material You / Monet colors by default, or switches to full custom `#RRGGBB` colors with presets.
  - 4-tier battery bar priority: **Charging > Low-Battery Threshold Red > Battery Saver Yellow > Auto B/W Tint**, plus accent highlighting when a VPN is active.
- **Optional Lockscreen Coverage**
  - Toggleable lockscreen status bar coverage hides native lockscreen battery (including AOSP 16 / Evolution X Compose battery), Wi-Fi, and mobile icons.
  - Quick Settings / expanded shade header is intentionally kept native for maximum SystemUI stability.
- **Touch Gestures & Quick Settings Tile Integration**
  - Configurable **Tap** and **Long Press** actions (with optional haptic feedback and toast notifications): Mobile Data, Battery Saver, Wi-Fi, Bluetooth, Flashlight, Auto-Rotate, DND, Ringer Mode, Airplane Mode, Lock Screen, Screenshot, Expand Notifications/QS, and any **Quick Settings Tile (QS Tile)**.
- **Modern Xposed API 101+ & Clean UX**
  - Fully migrated to `io.github.libxposed.api` (API 101) with zero legacy Xposed API or `MODE_WORLD_READABLE` dependencies.
  - No launcher icon clutter—open settings directly from **LSPosed Manager**, with a built-in **"Restart SystemUI"** button (requires Root) in the top-right corner.

---

## 📱 Compatibility

- **Framework**: LSPosed builds supporting **Modern Xposed API 101+**
- **Android Versions**: Android 12 – Android 17
- **Supported ROMs**:
  - Evolution X / AOSP (Android 12–17)
  - LineageOS 17 (including dual-SIM `StackedMobile` icon hiding)
  - Pixel Android 17 (Compose `StatusBarRoot` / `UnifiedBattery` support)
  - OxygenOS 16 / ColorOS
  - MIUI 14 / HyperOS

---

## 🚀 Usage

1. Install the `CapsuleBar` APK.
2. Open **LSPosed Manager**, enable **CapsuleBar**, and select **System UI (`com.android.systemui`)** as the only scope.
3. Restart SystemUI (or reboot your device).
4. Open **CapsuleBar** from LSPosed Manager to configure styles, scale, offsets, colors, lockscreen coverage, and gestures. Tap **"Restart SystemUI"** in the top-right corner if any change needs a fresh reload.

---

## 🛠️ Building in Termux (ARM64)

You can compile the APK directly on-device in Termux without Gradle:

```bash
cd /path/to/CapsuleBar-src
bash BUILD.sh
```

> **Note**: Never commit private `.keystore` / `.jks` files in `signing/` to a public repository, and always keep `src/main/META-INF/xposed/` intact for API 101 module discovery.

---

## 👤 Author & Links

- CoolApk: `@C_AJMD_W`
- GitHub: [MOUAJMD](https://github.com/MOUAJMD) / [uuuddddl](https://github.com/uuuddddl)

---

## ⚠️ Disclaimer

Modifying system components carries inherent risks. The author only guarantees that the software contains no intentional backdoors or malicious bugs, and is not responsible for issues caused by device, ROM, or environment differences.
