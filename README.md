# CapsuleBar（v47）

通用 Android 状态栏聚合胶囊 LSPosed 模块（适配 OxygenOS 16 / ColorOS / Evolution X / AOSP Android 12–16），将电量环、双卡信号点阵与 Wi-Fi 聚合为一枚 `50dp × 22.5dp` 胶囊图标，作用域仅 `com.android.systemui`。

## v47 更新亮点

- **更名 `CapsuleBar`**：不再限定单一 ROM（保持包名 `com.circular.evox` 不变，支持同签名平滑升级）。
- **4G / 5G 信号点阵**：取消制式小数字，改为 5G 显示 5 颗点（兼容 SA/NSA）、4G 及其他显示 4 颗点，点距放宽更舒展；无卡时底边保留 4 颗变暗的点。
- **电量条与数字优化**：电量数字仅随状态栏深浅背景黑白反色，不再变色，并修复右缘墨迹锚定与左侧 Wi-Fi 对称；新增设置页「低电量红条阈值」（默认 20%），低于阈值未充电时电量条变为符合莫奈规范的红色。
- **虚拟专用网络指示**：调整为较充电条略深的柔和莫奈取色（深底 `accent1_300` / 浅底 `accent1_500`），并隐藏状态栏原生钥匙图标。
- **快捷磁贴三重捕获修复**：直接 Hook `QSTileImpl` + `QSHostAdapter` / `QSTileHost` / `OplusQSTileHost` / `CurrentTilesInteractorImpl` + `sysui_qs_tiles` 兜底，解决 OOS16 / Android 15–16 拉取磁贴列表为空的问题。

## Termux 一键编译

```bash
rm -rf ~/CapsuleBar-v47
cp -r /你的解压路径/CapsuleBar-src-v47 ~/CapsuleBar-v47
cd ~/CapsuleBar-v47 && bash BUILD.sh
```

编译完成后会自动签名并输出到 `/storage/emulated/0/Download/CapsuleBar-v47.apk`。
