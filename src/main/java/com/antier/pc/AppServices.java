package com.antier.pc;

import com.antier.pc.easytier.BinaryManager;
import com.antier.pc.easytier.CliRunner;
import com.antier.pc.easytier.ConfigGenerator;
import com.antier.pc.easytier.CoreDiscovery;
import com.antier.pc.easytier.CoreProcessManager;
import com.antier.pc.easytier.RuntimeService;
import com.antier.pc.model.AppSettings;
import com.antier.pc.model.CoreInstance;
import com.antier.pc.model.NetworkConfig;
import com.antier.pc.model.VersionInfo;
import com.antier.pc.storage.AppStorage;
import com.antier.pc.util.Log;
import javafx.application.Platform;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;

/** 服务容器（单例）：装配、事件分发、后台线程池。 */
public final class AppServices {

    private static AppServices instance;

    private final AppStorage storage;
    private final BinaryManager binary = new BinaryManager();
    private final ExecutorService workers = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "antierpc-worker");
        t.setDaemon(true);
        return t;
    });
    private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(1, r -> {
        Thread t = new Thread(r, "antierpc-poller");
        t.setDaemon(true);
        return t;
    });

    private AppSettings settings;
    private CoreProcessManager processes;
    private CoreDiscovery discovery;
    private CliRunner cli;
    private RuntimeService runtime;
    private Map<String, NetworkConfig> networks = new LinkedHashMap<>();
    private final List<Runnable> refreshListeners = new ArrayList<>();

    private AppServices(Path dataDir) {
        this.storage = new AppStorage(dataDir);
        this.settings = storage.loadSettings();
        this.networks = storage.loadNetworkMap();
        Log.setFile(storage.logFile());
        binary.setBundledDir(Path.of("bin"));
        probeAndRebuild();
    }

    public static void init(Path dataDir) {
        if (instance == null) {
            instance = new AppServices(dataDir);
        }
    }

    public static AppServices get() {
        if (instance == null) {
            throw new IllegalStateException("AppServices 未初始化");
        }
        return instance;
    }

    // ---------------------------------------------------------------- 装配

    private void probeAndRebuild() {
        VersionInfo info = binary.probe();
        String core = info.getCorePath();
        String cliPath = info.getCliPath();
        if (cliPath.isEmpty() && !core.isEmpty()) {
            cliPath = core.replace("easytier-core", "easytier-cli");
        }
        processes = new CoreProcessManager(core, storage.dataDir());
        cli = cliPath.isEmpty() ? new CliRunner("easytier-cli") : new CliRunner(cliPath);
        runtime = new RuntimeService(cli);
        discovery = new CoreDiscovery();
    }

    public void reinstallServices() {
        probeAndRebuild();
    }

    // ---------------------------------------------------------------- 访问器

    public AppStorage storage() {
        return storage;
    }

    public AppSettings settings() {
        return settings;
    }

    public void saveSettings() {
        storage.saveSettings(settings);
    }

    public BinaryManager binary() {
        return binary;
    }

    public CoreProcessManager processes() {
        return processes;
    }

    public CoreDiscovery discovery() {
        return discovery;
    }

    public CliRunner cli() {
        return cli;
    }

    public RuntimeService runtime() {
        return runtime;
    }

    public ExecutorService workers() {
        return workers;
    }

    public ScheduledExecutorService scheduler() {
        return scheduler;
    }

    public synchronized Map<String, NetworkConfig> networks() {
        return networks;
    }

    public synchronized void saveNetworks() {
        storage.saveNetworkMap(networks);
    }

    public synchronized NetworkConfig network(String id) {
        return networks.get(id);
    }

    /** 生成新网络 id（时间戳），保存清单并通知刷新。 */
    public synchronized NetworkConfig createNetwork(NetworkConfig cfg) {
        String id = "net-" + System.currentTimeMillis();
        cfg.setId(id);
        if (cfg.getInstanceName().isBlank()) {
            cfg.setInstanceName(id);
        }
        networks.put(id, cfg);
        saveNetworks();
        notifyRefresh();
        return cfg;
    }

    public synchronized void updateNetwork(NetworkConfig cfg) {
        if (cfg.getId() == null || cfg.getId().isEmpty()) {
            return;
        }
        networks.put(cfg.getId(), cfg);
        saveNetworks();
        notifyRefresh();
    }

    public synchronized void deleteNetwork(String id) {
        processes().remove(id);
        networks.remove(id);
        saveNetworks();
        notifyRefresh();
    }

    /** 分配 RPC 端口：base + 已占用偏移（尽量稳定）。 */
    public synchronized String allocatePortal(NetworkConfig cfg) {
        int base = Math.max(1024, settings.getPortalBasePort());
        int offset = 0;
        List<String> used = new ArrayList<>();
        for (CoreInstance inst : processes.list()) {
            if (inst.getPortalAddress() != null) {
                used.add(inst.getPortalAddress());
            }
        }
        for (int i = 0; i < 64; i++) {
            String addr = "127.0.0.1:" + (base + i);
            if (!used.contains(addr)) {
                return addr;
            }
        }
        return "127.0.0.1:" + (base + offset);
    }

    // ---------------------------------------------------------------- 事件

    public void onRefresh(Runnable r) {
        refreshListeners.add(r);
    }

    public void notifyRefresh() {
        for (Runnable r : new ArrayList<>(refreshListeners)) {
            Platform.runLater(r);
        }
    }

    public void ui(Runnable r) {
        Platform.runLater(r);
    }

    public void shutdown() {
        processes().shutdown();
        workers.shutdownNow();
        scheduler.shutdownNow();
    }
}
