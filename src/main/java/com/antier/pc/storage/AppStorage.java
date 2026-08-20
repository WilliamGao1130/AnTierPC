package com.antier.pc.storage;

import com.antier.pc.model.AppSettings;
import com.antier.pc.model.NetworkConfig;
import com.antier.pc.util.Log;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 配置持久化：settings.json + networks.json（网络清单与 TOML 路径）。 */
public final class AppStorage {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final Path dataDir;
    private final Path settingsFile;
    private final Path networksFile;

    public AppStorage(Path dataDir) {
        this.dataDir = dataDir;
        this.settingsFile = dataDir.resolve("settings.json");
        this.networksFile = dataDir.resolve("networks.json");
    }

    public Path dataDir() {
        return dataDir;
    }

    public AppSettings loadSettings() {
        try {
            if (Files.isRegularFile(settingsFile)) {
                AppSettings s = JSON.readValue(settingsFile.toFile(), AppSettings.class);
                return s == null ? new AppSettings() : s;
            }
        } catch (IOException e) {
            Log.warn("读取设置失败，使用默认值: " + e.getMessage());
        }
        return new AppSettings();
    }

    public void saveSettings(AppSettings settings) {
        try {
            Files.createDirectories(dataDir);
            JSON.writerWithDefaultPrettyPrinter().writeValue(settingsFile.toFile(), settings);
        } catch (IOException e) {
            Log.error("保存设置失败", e);
        }
    }

    public List<NetworkConfig> loadNetworks() {
        try {
            if (Files.isRegularFile(networksFile)) {
                List<NetworkConfig> list = JSON.readValue(networksFile.toFile(),
                        new TypeReference<List<NetworkConfig>>() {
                        });
                return list == null ? new ArrayList<>() : list;
            }
        } catch (IOException e) {
            Log.warn("读取网络清单失败: " + e.getMessage());
        }
        return new ArrayList<>();
    }

    public void saveNetworks(List<NetworkConfig> networks) {
        try {
            Files.createDirectories(dataDir);
            JSON.writerWithDefaultPrettyPrinter().writeValue(networksFile.toFile(), networks);
        } catch (IOException e) {
            Log.error("保存网络清单失败", e);
        }
    }

    public Map<String, NetworkConfig> loadNetworkMap() {
        Map<String, NetworkConfig> map = new LinkedHashMap<>();
        for (NetworkConfig c : loadNetworks()) {
            if (c.getId() != null && !c.getId().isEmpty()) {
                map.put(c.getId(), c);
            }
        }
        return map;
    }

    public void saveNetworkMap(Map<String, NetworkConfig> map) {
        saveNetworks(new ArrayList<>(map.values()));
    }

    public Path logFile() {
        return dataDir.resolve("logs/app.log");
    }
}
