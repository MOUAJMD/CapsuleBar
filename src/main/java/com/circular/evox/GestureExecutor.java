package com.circular.evox;

import android.annotation.SuppressLint;
import android.app.NotificationManager;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.content.Context;
import android.content.Intent;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.net.wifi.WifiManager;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;
import android.view.KeyEvent;
import android.widget.Toast;
import de.robv.android.xposed.XposedBridge;

import java.lang.reflect.Method;

/**
 * SystemUI 进程内的胶囊手势动作执行器（不含 VPN 直接开关；自定义开关请走快捷磁贴）。
 */
public final class GestureExecutor {

    private static volatile boolean sTorchEnabled = false;
    private static volatile boolean sTorchCallbackRegistered = false;

    public interface TileToggleHandler {
        String toggleTile(Context context, String specOrLabel);
    }

    public static void execute(Context context, String action, String tileSpec,
                               boolean showToast, TileToggleHandler tileHandler) {
        if (context == null || action == null || GestureConfig.ACTION_NONE.equals(action)) return;
        String msg = null;
        try {
            switch (action) {
                case GestureConfig.ACTION_MOBILE_DATA:
                    msg = toggleMobileData(context);
                    break;
                case GestureConfig.ACTION_POWER_SAVE:
                    msg = togglePowerSave(context);
                    break;
                case GestureConfig.ACTION_WIFI:
                    msg = toggleWifi(context);
                    break;
                case GestureConfig.ACTION_BLUETOOTH:
                    msg = toggleBluetooth(context);
                    break;
                case GestureConfig.ACTION_FLASHLIGHT:
                    msg = toggleFlashlight(context);
                    break;
                case GestureConfig.ACTION_AUTO_ROTATE:
                    msg = toggleAutoRotate(context);
                    break;
                case GestureConfig.ACTION_DND:
                    msg = toggleDnd(context);
                    break;
                case GestureConfig.ACTION_RINGER_MODE:
                    msg = cycleRingerMode(context);
                    break;
                case GestureConfig.ACTION_AIRPLANE:
                    msg = toggleAirplaneMode(context);
                    break;
                case GestureConfig.ACTION_LOCK_SCREEN:
                    msg = lockScreen(context);
                    break;
                case GestureConfig.ACTION_SCREENSHOT:
                    msg = takeScreenshot(context);
                    break;
                case GestureConfig.ACTION_EXPAND_NOTIF:
                    expandStatusBar(context, false);
                    break;
                case GestureConfig.ACTION_EXPAND_QS:
                    expandStatusBar(context, true);
                    break;
                case GestureConfig.ACTION_QS_TILE:
                    if (tileHandler != null) {
                        msg = tileHandler.toggleTile(context, tileSpec);
                    } else {
                        msg = "快捷磁贴控制器未就绪";
                    }
                    break;
                default:
                    break;
            }
        } catch (Throwable t) {
            XposedBridge.log("CircularEvoX GestureExecutor fail action=" + action + ": " + t);
            msg = "手势执行失败";
        }

        if (showToast && msg != null && !msg.isEmpty()) {
            final String fMsg = msg;
            new Handler(Looper.getMainLooper()).post(() -> {
                try {
                    Toast.makeText(context, fMsg, Toast.LENGTH_SHORT).show();
                } catch (Throwable ignored) {}
            });
        }
    }

    @SuppressLint("MissingPermission")
    private static String toggleMobileData(Context context) {
        TelephonyManager tm = (TelephonyManager) context.getSystemService(Context.TELEPHONY_SERVICE);
        if (tm == null) return "无法访问移动网络服务";

        try {
            Method getDef = SubscriptionManager.class.getMethod("getDefaultDataSubscriptionId");
            int subId = (Integer) getDef.invoke(null);
            if (subId > 0) {
                tm = tm.createForSubscriptionId(subId);
            }
        } catch (Throwable ignored) {}

        boolean enabled = false;
        try {
            enabled = (Boolean) TelephonyManager.class.getMethod("isDataEnabled").invoke(tm);
        } catch (Throwable t) {
            try {
                enabled = Settings.Global.getInt(context.getContentResolver(), "mobile_data", 0) != 0;
            } catch (Throwable ignored) {}
        }

        boolean target = !enabled;
        boolean ok = false;
        try {
            // Android 12+ 首选：setDataEnabledForReason(DATA_ENABLED_REASON_USER=0, target)
            Method m = TelephonyManager.class.getMethod("setDataEnabledForReason", int.class, boolean.class);
            m.invoke(tm, 0, target);
            ok = true;
        } catch (Throwable ignored) {}

        if (!ok) {
            try {
                Method m = TelephonyManager.class.getMethod("setDataEnabled", boolean.class);
                m.invoke(tm, target);
                ok = true;
            } catch (Throwable t) {
                XposedBridge.log("CircularEvoX mobile_data fail: " + t);
            }
        }
        return ok ? (target ? "移动数据已开启" : "移动数据已关闭") : "切换移动数据失败";
    }

    private static String togglePowerSave(Context context) {
        PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        if (pm == null) return "无法访问电源服务";
        boolean target = !pm.isPowerSaveMode();
        boolean ok = false;
        try {
            Method m = PowerManager.class.getMethod("setPowerSaveModeEnabled", boolean.class);
            Object r = m.invoke(pm, target);
            ok = (r instanceof Boolean) ? (Boolean) r : true;
        } catch (Throwable t) {
            XposedBridge.log("CircularEvoX power_save reflect fail: " + t);
        }
        if (!ok) {
            try {
                Settings.Global.putInt(context.getContentResolver(), "low_power", target ? 1 : 0);
                ok = true;
            } catch (Throwable ignored) {}
        }
        return ok ? (target ? "省电模式已开启" : "省电模式已关闭") : "切换省电模式失败";
    }

    @SuppressWarnings("deprecation")
    private static String toggleWifi(Context context) {
        WifiManager wm = (WifiManager) context.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        if (wm == null) return "无法访问 Wi-Fi 服务";
        boolean target = !wm.isWifiEnabled();
        boolean ok = wm.setWifiEnabled(target);
        return ok ? (target ? "Wi-Fi 已开启" : "Wi-Fi 已关闭") : "切换 Wi-Fi 失败";
    }

    @SuppressLint("MissingPermission")
    @SuppressWarnings("deprecation")
    private static String toggleBluetooth(Context context) {
        BluetoothManager bm = (BluetoothManager) context.getSystemService(Context.BLUETOOTH_SERVICE);
        BluetoothAdapter adapter = (bm != null) ? bm.getAdapter() : BluetoothAdapter.getDefaultAdapter();
        if (adapter == null) return "设备不支持蓝牙";
        boolean target = !adapter.isEnabled();
        boolean ok = target ? adapter.enable() : adapter.disable();
        return ok ? (target ? "蓝牙已开启" : "蓝牙已关闭") : "切换蓝牙失败";
    }

    private static String toggleFlashlight(Context context) {
        CameraManager cm = (CameraManager) context.getSystemService(Context.CAMERA_SERVICE);
        if (cm == null) return "无法访问相机服务";

        if (!sTorchCallbackRegistered) {
            sTorchCallbackRegistered = true;
            try {
                cm.registerTorchCallback(new CameraManager.TorchCallback() {
                    @Override
                    public void onTorchModeChanged(String cameraId, boolean enabled) {
                        sTorchEnabled = enabled;
                    }
                }, new Handler(Looper.getMainLooper()));
            } catch (Throwable ignored) {}
        }

        try {
            String backCamId = null;
            for (String id : cm.getCameraIdList()) {
                CameraCharacteristics cc = cm.getCameraCharacteristics(id);
                Boolean hasFlash = cc.get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                Integer facing = cc.get(CameraCharacteristics.LENS_FACING);
                if (Boolean.TRUE.equals(hasFlash)) {
                    if (facing != null && facing == CameraCharacteristics.LENS_FACING_BACK) {
                        backCamId = id;
                        break;
                    }
                    if (backCamId == null) backCamId = id;
                }
            }
            if (backCamId == null) return "未找到闪光灯";
            boolean target = !sTorchEnabled;
            cm.setTorchMode(backCamId, target);
            sTorchEnabled = target;
            return target ? "手电筒已开启" : "手电筒已关闭";
        } catch (Throwable t) {
            XposedBridge.log("CircularEvoX flashlight fail: " + t);
            return "切换手电筒失败";
        }
    }

    private static String toggleAutoRotate(Context context) {
        try {
            int cur = Settings.System.getInt(context.getContentResolver(),
                    Settings.System.ACCELEROMETER_ROTATION, 0);
            int target = (cur == 0) ? 1 : 0;
            Settings.System.putInt(context.getContentResolver(),
                    Settings.System.ACCELEROMETER_ROTATION, target);
            return (target == 1) ? "自动旋转已开启" : "自动旋转已关闭";
        } catch (Throwable t) {
            XposedBridge.log("CircularEvoX auto_rotate fail: " + t);
            return "切换自动旋转失败";
        }
    }

    private static String toggleDnd(Context context) {
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return "无法访问通知服务";
        try {
            int cur = nm.getCurrentInterruptionFilter();
            boolean enableDnd = (cur == NotificationManager.INTERRUPTION_FILTER_ALL
                    || cur == NotificationManager.INTERRUPTION_FILTER_UNKNOWN);
            nm.setInterruptionFilter(enableDnd
                    ? NotificationManager.INTERRUPTION_FILTER_PRIORITY
                    : NotificationManager.INTERRUPTION_FILTER_ALL);
            return enableDnd ? "勿扰模式已开启" : "勿扰模式已关闭";
        } catch (Throwable t) {
            XposedBridge.log("CircularEvoX dnd fail: " + t);
            return "切换勿扰模式失败";
        }
    }

    private static String cycleRingerMode(Context context) {
        AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        if (am == null) return "无法访问音频服务";
        int cur = am.getRingerMode();
        int next;
        String label;
        if (cur == AudioManager.RINGER_MODE_NORMAL) {
            next = AudioManager.RINGER_MODE_VIBRATE;
            label = "已切换为震动模式";
        } else if (cur == AudioManager.RINGER_MODE_VIBRATE) {
            next = AudioManager.RINGER_MODE_SILENT;
            label = "已切换为静音模式";
        } else {
            next = AudioManager.RINGER_MODE_NORMAL;
            label = "已切换为响铃模式";
        }
        am.setRingerMode(next);
        return label;
    }

    private static String toggleAirplaneMode(Context context) {
        boolean cur = Settings.Global.getInt(context.getContentResolver(),
                Settings.Global.AIRPLANE_MODE_ON, 0) != 0;
        boolean target = !cur;
        try {
            ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm != null) {
                Method m = ConnectivityManager.class.getMethod("setAirplaneMode", boolean.class);
                m.invoke(cm, target);
                return target ? "飞行模式已开启" : "飞行模式已关闭";
            }
        } catch (Throwable ignored) {}

        try {
            Settings.Global.putInt(context.getContentResolver(),
                    Settings.Global.AIRPLANE_MODE_ON, target ? 1 : 0);
            Intent intent = new Intent(Intent.ACTION_AIRPLANE_MODE_CHANGED);
            intent.putExtra("state", target);
            context.sendBroadcast(intent);
            return target ? "飞行模式已开启" : "飞行模式已关闭";
        } catch (Throwable t) {
            XposedBridge.log("CircularEvoX airplane fail: " + t);
            return "切换飞行模式失败";
        }
    }

    private static String lockScreen(Context context) {
        try {
            PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
            if (pm != null) {
                Method m = PowerManager.class.getMethod("goToSleep", long.class);
                m.invoke(pm, SystemClock.uptimeMillis());
                return null;
            }
        } catch (Throwable t) {
            XposedBridge.log("CircularEvoX lock_screen fail: " + t);
        }
        return "锁屏失败";
    }

    private static String takeScreenshot(Context context) {
        // 优先使用系统内部 ScreenshotHelper
        try {
            Class<?> helperCls = Class.forName("com.android.internal.util.ScreenshotHelper");
            Object helper = helperCls.getConstructor(Context.class).newInstance(context);
            Handler h = new Handler(Looper.getMainLooper());
            for (Method m : helperCls.getMethods()) {
                if (!"takeScreenshot".equals(m.getName())) continue;
                Class<?>[] pt = m.getParameterTypes();
                if (pt.length == 3 && pt[0] == int.class && pt[1] == Handler.class) {
                    // takeScreenshot(int source, Handler handler, Consumer<Uri> completionConsumer)
                    m.invoke(helper, 0, h, null);
                    return null;
                } else if (pt.length == 4 && pt[0] == int.class && pt[1] == int.class && pt[2] == Handler.class) {
                    // takeScreenshot(int type, int source, Handler handler, Consumer<Uri> completionConsumer)
                    m.invoke(helper, 1, 0, h, null);
                    return null;
                }
            }
        } catch (Throwable t) {
            XposedBridge.log("CircularEvoX ScreenshotHelper miss: " + t);
        }

        // 兜底：注入 SYSRQ 截屏键事件
        try {
            Class<?> imCls = Class.forName("android.hardware.input.InputManager");
            Object im = imCls.getMethod("getInstance").invoke(null);
            Method inject = imCls.getMethod("injectInputEvent", android.view.InputEvent.class, int.class);
            long now = SystemClock.uptimeMillis();
            inject.invoke(im, new KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_SYSRQ, 0), 0);
            inject.invoke(im, new KeyEvent(now, now, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_SYSRQ, 0), 0);
            return null;
        } catch (Throwable t) {
            XposedBridge.log("CircularEvoX screenshot fallback fail: " + t);
        }
        return "截屏触发失败";
    }

    private static void expandStatusBar(Context context, boolean quickSettings) {
        try {
            Object sb = context.getSystemService("statusbar");
            if (sb == null) return;
            Class<?> sbCls = Class.forName("android.app.StatusBarManager");
            if (quickSettings) {
                try {
                    sbCls.getMethod("expandSettingsPanel").invoke(sb);
                } catch (Throwable t) {
                    sbCls.getMethod("expandSettingsPanel", String.class).invoke(sb, (Object) null);
                }
            } else {
                sbCls.getMethod("expandNotificationsPanel").invoke(sb);
            }
        } catch (Throwable t) {
            XposedBridge.log("CircularEvoX expandStatusBar fail: " + t);
        }
    }
}
