package com.antier.pc.easytier;

import com.antier.pc.model.CoreInstance;
import com.antier.pc.model.NetworkConfig;
import com.antier.pc.util.Log;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * 每网络一个 easytier-core 进程：启动/停止/重启/日志管道/退出监听。
 * RPC portal 端口由调用方固定分配（避免自动端口漂移）。
 */
public final class CoreProcessManager {

    private final String corePath;
    private final Map<String, CoreInstance> instances = new LinkedHashMap<>();
    private final Path dataDir;

    public CoreProcessManager(String corePath, Path dataDir) {
        this.corePath = corePath;
        this.dataDir = dataDir;
    }

    public synchronized List<CoreInstance> list() {
        return new ArrayList<>(instances.values());
    }

    public synchronized CoreInstance get(String id) {
        return instances.get(id);
    }

    /** 写入 TOML 并启动进程。 */
    public synchronized CoreInstance start(String id, String name, NetworkConfig cfg,
                                           String portalAddress) {
        CoreInstance existing = instances.get(id);
        if (existing != null && existing.getStatus() == CoreInstance.Status.RUNNING) {
            return existing;
        }
        try {
            Path netDir = dataDir.resolve("networks").resolve(id);
            Files.createDirectories(netDir);
            Path toml = netDir.resolve("network.toml");
            Path log = netDir.resolve("core.log");
            Files.writeString(toml, ConfigGenerator.toToml(cfg), StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);

            List<String> cmd = new ArrayList<>();
            cmd.add(corePath);
            cmd.add("-c");
            cmd.add(toml.toString());
            if (portalAddress != null && !portalAddress.isBlank()) {
                cmd.add("--rpc-portal");
                cmd.add(portalAddress);
            }
            Log.info("启动 core: " + String.join(" ", cmd));
            ProcessBuilder pb = new ProcessBuilder(cmd);
            pb.redirectErrorStream(true);
            pb.redirectOutput(ProcessBuilder.Redirect.appendTo(log.toFile()));
            Process p = pb.start();

            CoreInstance inst = new CoreInstance();
            inst.setId(id);
            inst.setName(name);
            inst.setTomlPath(toml);
            inst.setLogPath(log);
            inst.setManaged(true);
            inst.setProcess(p);
            inst.setPid(p.pid());
            inst.setPortalAddress(portalAddress);
            inst.setStatus(CoreInstance.Status.RUNNING);
            inst.setStartedAt(System.currentTimeMillis());
            instances.put(id, inst);

            p.onExit().thenRun(() -> {
                synchronized (CoreProcessManager.this) {
                    CoreInstance cur = instances.get(id);
                    if (cur != null && cur.getProcess() == p) {
                        cur.setStatus(CoreInstance.Status.STOPPED);
                        cur.setProcess(null);
                        cur.setLastError("进程退出 exit=" + p.exitValue());
                        Log.info("core 退出: " + id + " exit=" + p.exitValue());
                    }
                }
            });
            return inst;
        } catch (IOException e) {
            throw new IllegalStateException("启动 core 失败: " + e.getMessage(), e);
        }
    }

    public synchronized void stop(String id) {
        CoreInstance inst = instances.get(id);
        if (inst == null) {
            return;
        }
        Process p = inst.getProcess();
        inst.setStatus(CoreInstance.Status.STOPPED);
        if (p == null) {
            return;
        }
        Log.info("停止 core: " + id);
        p.destroy();
        try {
            if (!p.waitFor(5, TimeUnit.SECONDS)) {
                p.destroyForcibly();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            p.destroyForcibly();
        }
        inst.setProcess(null);
    }

    public synchronized void restart(String id, String name, NetworkConfig cfg,
                                     String portalAddress) {
        stop(id);
        start(id, name, cfg, portalAddress);
    }

    public synchronized void remove(String id) {
        stop(id);
        instances.remove(id);
    }

    public synchronized void stopAll() {
        for (String id : new ArrayList<>(instances.keySet())) {
            stop(id);
        }
    }

    public synchronized void shutdown() {
        stopAll();
    }
}
