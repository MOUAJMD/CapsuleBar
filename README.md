# CapsuleBar

**Android 状态栏三合一聚合胶囊 LSPosed 模块（Modern Xposed API 101+）**  
**All-in-One Status Bar Capsule LSPosed Module for Android 12–17 (Modern Xposed API 101+)**

将状态栏右侧的 **Wi-Fi / 移动数据制式、单/双卡信号点阵、电量数字与环形进度条** 融合为一枚极简胶囊或开放圆环，支持热更新自定义外观、颜色、透明填充与触摸手势。

---

## ✨ 核心特性 | Key Features

- **双形态外观 | Dual Styles**
  - **经典胶囊（Classic Capsule）**：左侧 Wi-Fi / 移动数据指示、右侧电量数字、上下单/双卡信号点阵与环绕电量进度条。
  - **开放圆环（Open Ring）**：244° 开放底口电量进度圆环 + 中央网络指示 + 底部单/双卡信号点阵。
- **精细排版与缩放 | Layout & Typography**
  - 支持 **60%–150%** 整体缩放、**X / Y 轴位置微调**（`-24dp ~ +24dp` / `-12dp ~ +12dp`）。
  - 支持 **电量与网络图标对称间距微调**（`-8dp ~ +8dp`），左右元素相对胶囊中心严格等距。
  - 移动数据下可自由切换 **流量箭头图标** 或 **网络制式文字（5G / 4G / 3G / 2G）**。
- **分区域覆盖与独立反色 | Multi-Surface Coverage**
  - 独立开关控制 **覆盖锁屏状态栏** 与 **覆盖下拉状态栏（QS Header）**。
  - 主状态栏、锁屏、下拉顶栏三区域独立着色隔离，浅色/深色背景自动精准反色。
- **灵活配色与背景填充 | Color & Interior Fill**
  - 强调色支持三档模式：**跟随系统莫奈取色**、**自定义颜色**、**关闭强调色（纯单色自动反色）**。
  - 支持 **胶囊内背景填充**，可自定义任意颜色并搭配 **0%–100% 不透明度滑块**。
  - 支持自定义 **低电量警告阈值（0%–50%）**。
- **胶囊触摸手势 | Touch Gestures**
  - 支持 **单击 / 长按** 自定义动作：开关移动数据、省电模式、Wi-Fi、蓝牙、手电筒、自动旋转、勿扰、响铃模式、飞行模式、锁屏、截屏、展开通知栏/快捷面板，或直接触发 **系统实时快捷磁贴（QS Tile）**。
  - 内置下拉防劫持穿透机制，触摸胶囊处下滑可顺畅拉出通知栏。
- **纯现代架构 | Modern Xposed API 101+**
  - 基于 `libxposed` API 101+ 构建，配置位于 `META-INF/xposed/`，隐藏桌面图标，直接从 LSPosed 管理器进入设置页；内置一键 **重启 SystemUI** 按钮。

---

## 📱 兼容性 | Compatibility

- **系统版本**：Android 12 – Android 17（API 31–37）
- **已适配 ROM**：AOSP、Evolution X、LineageOS、Pixel（含 Android 17 Compose 状态栏）、ColorOS / OxygenOS、MIUI / HyperOS
- **依赖环境**：LSPosed（支持 Modern Xposed API 101+），作用域勾选 **系统界面（`com.android.systemui`）**

---

## 🚀 安装与使用 | Installation

1. 从 [Releases](https://github.com/MOUAJMD) 下载最新 `CapsuleBar-v5.0.apk` 并安装。
2. 打开 **LSPosed 管理器 → 模块 → CapsuleBar**，启用模块并勾选 **系统界面（`com.android.systemui`）**。
3. 在 LSPosed 模块页点击设置图标打开 CapsuleBar，点击右上角 **重启 SystemUI** 生效（外观、配色与手势修改均支持热更新）。

---

## 🛠️ 本地构建 | Build from Source

支持在 Termux（ARM64）或 Linux 环境使用 Android SDK + JDK 17+ 一键构建：

```bash
bash BUILD.sh
