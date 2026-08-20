package com.antier.pc.easytier;

import com.antier.pc.model.CoreInstance;
import com.antier.pc.util.Log;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 发现本机运行中的 easytier-core：端口扫描 15888-15899 + 进程命令行解析 + 手动指定。
 */
public final class CoreDiscovery {

    private static final Pattern RPC_PORTAL =
            Pattern.compile("--rpc-portal\\s+([0-9.:]+)");

    private final Map<String, CoreInstance> external = new LinkedHashMap<>();

    /** 扫描本机 15888-15899 与进程命令行，返回外部 core 列表（去重）。 */
    public synchronized List<CoreInstance> scan() {
        List<CoreInstance> found = new ArrayList<>();
        for (int port = 15888; port <= 15899; port++) {
            if (portOpen(port)) {
                found.add(external("127.0.0.1:" + port, "core-" + port));
            }
        }
        for (String line : processLines()) {
            Matcher m = RPC_PORTAL.matcher(line);
            if (m.find() && line.contains("easytier-core")) {
                String addr = normalize(m.group(1));
                if (addr != null && !external.containsKey(addr)) {
                    found.add(external(addr, "core-" + addr.replace(':', '-')));
                }
            }
        }
        return new ArrayList<>(external.values());
    }

    public synchronized CoreInstance manual(String address, String name) {
        String key = address.contains("://")
                ? address.substring(address.indexOf("://") + 3) : address;
        if (!key.contains(":")) {
            key = key + ":15888";
        }
        return external(key, name == null || name.isBlank() ? "core-" + key.replace(':', '-') : name);
    }

    public synchronized void forgetExternal() {
        external.clear();
    }

    private CoreInstance external(String address, String name) {
        CoreInstance inst = external.get(address);
        if (inst == null) {
            inst = new CoreInstance();
            inst.setId("ext-" + address.replace('.', '-').replace(':', '-'));
            inst.setName(name);
            inst.setManaged(false);
            inst.setPortalAddress(address);
            inst.setStatus(CoreInstance.Status.EXTERNAL);
            external.put(address, inst);
        }
        return inst;
    }

    private static boolean portOpen(int port) {
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress("127.0.0.1", port), 250);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    private static List<String> processLines() {
        List<String> out = new ArrayList<>();
        String os = System.getProperty("os.name", "").toLowerCase();
        try {
            Process p;
            if (os.contains("win")) {
                p = new ProcessBuilder("wmic", "process", "where",
                        "name like '%easytier%'", "get", "commandline")
                        .redirectErrorStream(true).start();
            } else {
                p = new ProcessBuilder("sh", "-c",
                        "ps -eo args | grep easytier-core | grep -v grep")
                        .redirectErrorStream(true).start();
            }
            String text = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            p.waitFor(5, java.util.concurrent.TimeUnit.SECONDS);
            for (String line : text.split("\\R")) {
                if (!line.isBlank()) {
                    out.add(line);
                }
            }
        } catch (Exception e) {
            Log.debug("进程扫描失败: " + e.getMessage());
        }
        return out;
    }

    private static String normalize(String addr) {
        if (addr == null || addr.isBlank()) {
            return null;
        }
        String a = addr.trim();
        if (!a.contains(":")) {
            return "127.0.0.1:" + a;
        }
        return a;
    }
}
