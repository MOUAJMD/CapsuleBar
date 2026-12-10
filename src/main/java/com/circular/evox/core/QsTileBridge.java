package com.circular.evox.core;

import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;

import com.circular.evox.GestureConfig;
import com.circular.evox.HookBridge;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 跨厂商公共层：快捷设置磁贴（QS Tile）活体捕获、列表拉取回复与手势触发执行器。
 * 具体要 Hook 哪些 Tile / Host 类，由当前命中的派系通过 HookDescriptor 传入。
 */
public final class QsTileBridge {

    private final List<WeakReference<Object>> qsHostRefs = Collections.synchronizedList(new ArrayList<>());
    private final ConcurrentHashMap<String, WeakReference<Object>> discoveredTiles = new ConcurrentHashMap<>();

    public void recordHost(Object host) {
        if (host == null) return;
        synchronized (qsHostRefs) {
            qsHostRefs.removeIf(r -> r.get() == null);
            for (WeakReference<Object> r : qsHostRefs) {
                if (r.get() == host) return;
            }
            qsHostRefs.add(new WeakReference<>(host));
        }
    }

    public void recordTile(Object tile) {
        if (tile == null) return;
        String spec = readTileSpec(tile);
        if (spec != null && !spec.isEmpty()) {
            discoveredTiles.put(spec, new WeakReference<>(tile));
        }
    }

    /**
     * 按传入的 Tile 与 Host 类清单安装捕获 Hook，返回实际命中的类数。
     */
    public int hookTilesAndHosts(ClassLoader cl, Collection<String> tileBaseClasses, Collection<String> hostClasses) {
        int hits = 0;
        if (tileBaseClasses != null) {
            for (String clsName : tileBaseClasses) {
                Class<?> c = HookBridge.findClassIfExists(clsName, cl);
                if (c == null) continue;
                hits++;
                HookBridge.hookAllConstructors(c, new HookBridge.HookCallback() {
                    @Override
                    protected void after(HookBridge.HookParam cb) {
                        recordTile(cb.thisObject);
                    }
                });
                for (String mName : new String[]{"setTileSpec", "refreshState", "handleStateUpdate", "getState"}) {
                    HookBridge.hookAllMethods(c, mName, new HookBridge.HookCallback() {
                        @Override
                        protected void after(HookBridge.HookParam cb) {
                            recordTile(cb.thisObject);
                        }
                    });
                }
            }
        }

        if (hostClasses != null) {
            for (String clsName : hostClasses) {
                Class<?> c = HookBridge.findClassIfExists(clsName, cl);
                if (c == null) continue;
                hits++;
                HookBridge.hookAllConstructors(c, new HookBridge.HookCallback() {
                    @Override
                    protected void after(HookBridge.HookParam cb) {
                        recordHost(cb.thisObject);
                    }
                });
                for (String mName : new String[]{"getTiles", "onTuningChanged", "recreateTiles", "getCurrentTiles", "setTiles", "addTile"}) {
                    HookBridge.hookAllMethods(c, mName, new HookBridge.HookCallback() {
                        @Override
                        protected void after(HookBridge.HookParam cb) {
                            recordHost(cb.thisObject);
                        }
                    });
                }
            }
        }
        return hits;
    }

    public Map<String, Object> collectLiveTileMap() {
        Map<String, Object> map = new LinkedHashMap<>();

        List<Object> hosts = new ArrayList<>();
        synchronized (qsHostRefs) {
            qsHostRefs.removeIf(r -> r.get() == null);
            for (WeakReference<Object> r : qsHostRefs) {
                Object h = r.get();
                if (h != null) hosts.add(h);
            }
        }
        for (Object host : hosts) {
            extractTilesFromHost(host, map);
        }

        for (Map.Entry<String, WeakReference<Object>> e : discoveredTiles.entrySet()) {
            Object tile = e.getValue().get();
            if (tile == null) {
                discoveredTiles.remove(e.getKey());
                continue;
            }
            String spec = readTileSpec(tile);
            if (spec != null && !spec.isEmpty() && !map.containsKey(spec)) {
                map.put(spec, tile);
            }
        }
        return map;
    }

    private void extractTilesFromHost(Object host, Map<String, Object> out) {
        if (host == null) return;
        for (String mName : new String[]{"getTiles", "getCurrentTiles"}) {
            try {
                Object res = host.getClass().getMethod(mName).invoke(host);
                if (res instanceof Collection<?>) {
                    for (Object item : (Collection<?>) res) {
                        Object tile = unwrapTileModel(item);
                        String spec = readTileSpec(tile);
                        if (tile != null && spec != null && !spec.isEmpty()) {
                            out.put(spec, tile);
                        }
                    }
                }
            } catch (Throwable ignored) {}
        }
        try {
            Class<?> c = host.getClass();
            while (c != null && c != Object.class) {
                for (Field f : c.getDeclaredFields()) {
                    if (("mTiles".equals(f.getName()) || "specsToTiles".equals(f.getName())) && Map.class.isAssignableFrom(f.getType())) {
                        f.setAccessible(true);
                        Object mapObj = f.get(host);
                        if (mapObj instanceof Map<?, ?>) {
                            for (Object tile : ((Map<?, ?>) mapObj).values()) {
                                String spec = readTileSpec(tile);
                                if (tile != null && spec != null && !spec.isEmpty()) {
                                    out.put(spec, tile);
                                }
                            }
                        }
                    }
                }
                c = c.getSuperclass();
            }
        } catch (Throwable ignored) {}
    }

    private Object unwrapTileModel(Object item) {
        if (item == null) return null;
        try {
            Method m = item.getClass().getMethod("getTile");
            Object inner = m.invoke(item);
            if (inner != null) return inner;
        } catch (Throwable ignored) {}
        return item;
    }

    private String readTileSpec(Object tile) {
        if (tile == null) return "";
        try {
            Object s = tile.getClass().getMethod("getTileSpec").invoke(tile);
            if (s != null) return s.toString();
        } catch (Throwable ignored) {}
        Object s = HookBridge.getObjectField(tile, "mTileSpec");
        return s != null ? s.toString() : "";
    }

    private String readTileLabel(Object tile) {
        if (tile == null) return "";
        try {
            Object state = tile.getClass().getMethod("getState").invoke(tile);
            if (state != null) {
                Object label = HookBridge.getObjectField(state, "label");
                if (label != null && label.toString().trim().length() > 0) {
                    return label.toString().trim();
                }
            }
        } catch (Throwable ignored) {}
        try {
            Object label = tile.getClass().getMethod("getTileLabel").invoke(tile);
            if (label != null && label.toString().trim().length() > 0) {
                return label.toString().trim();
            }
        } catch (Throwable ignored) {}
        return readTileSpec(tile);
    }

    public void sendLiveTilesReply(Context context) {
        ArrayList<String> specs = new ArrayList<>();
        ArrayList<String> labels = new ArrayList<>();
        Set<String> seen = new HashSet<>();

        try {
            Map<String, Object> liveMap = collectLiveTileMap();
            for (Map.Entry<String, Object> e : liveMap.entrySet()) {
                String spec = e.getKey();
                if (spec == null || spec.isEmpty() || !seen.add(spec)) continue;
                String label = readTileLabel(e.getValue());
                specs.add(spec);
                labels.add(label != null && !label.isEmpty() ? label : spec);
            }
        } catch (Throwable t) {
            HookBridge.log("CapsuleBar collect tiles fail: " + t);
        }

        try {
            String raw = Settings.Secure.getString(context.getContentResolver(), "sysui_qs_tiles");
            if (raw != null && !raw.trim().isEmpty()) {
                for (String token : raw.split(",")) {
                    String s = token.trim();
                    if (!s.isEmpty() && seen.add(s)) {
                        specs.add(s);
                        labels.add(prettySpecFallback(s));
                    }
                }
            }
        } catch (Throwable ignored) {}

        Intent reply = new Intent(GestureConfig.ACTION_TILES_RESULT);
        reply.setPackage(GestureConfig.MODULE_PKG);
        reply.putStringArrayListExtra(GestureConfig.EXTRA_TILE_SPECS, specs);
        reply.putStringArrayListExtra(GestureConfig.EXTRA_TILE_LABELS, labels);
        try {
            context.sendBroadcast(reply);
        } catch (Throwable t) {
            HookBridge.log("CapsuleBar send tiles reply fail: " + t);
        }
    }

    private String prettySpecFallback(String spec) {
        if (spec.startsWith("custom(") && spec.endsWith(")")) {
            String inner = spec.substring(7, spec.length() - 1);
            int slash = inner.lastIndexOf('/');
            if (slash >= 0 && slash + 1 < inner.length()) {
                return inner.substring(slash + 1).replace(".", "");
            }
        }
        return spec;
    }

    public String toggleQsTile(Context context, String targetSpecOrLabel) {
        if (targetSpecOrLabel == null || targetSpecOrLabel.trim().isEmpty()) {
            return "尚未设置目标快捷磁贴";
        }
        String query = targetSpecOrLabel.trim();
        Map<String, Object> tileMap = collectLiveTileMap();
        if (tileMap.isEmpty()) {
            return "未捕获到活体磁贴（请先下拉一次控制中心）";
        }

        Object matched = tileMap.get(query);
        if (matched == null) {
            for (Map.Entry<String, Object> e : tileMap.entrySet()) {
                String spec = e.getKey();
                String label = readTileLabel(e.getValue());
                if (query.equalsIgnoreCase(spec) || query.equalsIgnoreCase(label)) {
                    matched = e.getValue();
                    break;
                }
            }
        }
        if (matched == null) {
            String lowerQ = query.toLowerCase(Locale.US);
            for (Map.Entry<String, Object> e : tileMap.entrySet()) {
                String spec = e.getKey().toLowerCase(Locale.US);
                String label = readTileLabel(e.getValue()).toLowerCase(Locale.US);
                String cls = e.getValue().getClass().getName().toLowerCase(Locale.US);
                if (spec.contains(lowerQ) || label.contains(lowerQ) || cls.contains(lowerQ)) {
                    matched = e.getValue();
                    break;
                }
            }
        }

        if (matched == null) {
            return "未找到磁贴：" + query;
        }

        final Object targetTile = matched;
        final String displayLabel = readTileLabel(targetTile);
        boolean invoked = invokeTileClick(targetTile);
        return invoked ? ("已切换磁贴：" + displayLabel) : ("磁贴触发失败：" + displayLabel);
    }

    private boolean invokeTileClick(Object tile) {
        try {
            Method clickOne = null;
            Method clickZero = null;
            for (Method m : tile.getClass().getMethods()) {
                if (!"click".equals(m.getName())) continue;
                if (m.getParameterTypes().length == 1) {
                    clickOne = m;
                    break;
                } else if (m.getParameterTypes().length == 0) {
                    clickZero = m;
                }
            }
            if (clickOne != null) {
                final Method fM = clickOne;
                new Handler(Looper.getMainLooper()).post(() -> {
                    try { fM.invoke(tile, new Object[]{null}); }
                    catch (Throwable t) { HookBridge.log("CapsuleBar click(1) err: " + t); }
                });
                return true;
            }
            if (clickZero != null) {
                final Method fM = clickZero;
                new Handler(Looper.getMainLooper()).post(() -> {
                    try { fM.invoke(tile); }
                    catch (Throwable t) { HookBridge.log("CapsuleBar click(0) err: " + t); }
                });
                return true;
            }
            Class<?> c = tile.getClass();
            while (c != null && c != Object.class) {
                for (Method m : c.getDeclaredMethods()) {
                    if ("handleClick".equals(m.getName()) && m.getParameterTypes().length <= 1) {
                        m.setAccessible(true);
                        final Method fM = m;
                        new Handler(Looper.getMainLooper()).post(() -> {
                            try {
                                if (fM.getParameterTypes().length == 1) fM.invoke(tile, new Object[]{null});
                                else fM.invoke(tile);
                            } catch (Throwable t) {
                                HookBridge.log("CapsuleBar handleClick err: " + t);
                            }
                        });
                        return true;
                    }
                }
                c = c.getSuperclass();
            }
        } catch (Throwable t) {
            HookBridge.log("CapsuleBar invokeTileClick fail: " + t);
        }
        return false;
    }
}
