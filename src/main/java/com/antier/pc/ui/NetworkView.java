package com.antier.pc.ui;

import com.antier.pc.AppServices;
import com.antier.pc.easytier.ConfigGenerator;
import com.antier.pc.model.CliResult;
import com.antier.pc.model.CoreInstance;
import com.antier.pc.model.NetworkConfig;
import com.antier.pc.model.RuntimeSnapshot;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TitledPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.List;
import java.util.concurrent.TimeUnit;

/** 网络管理页：状态 / 配置表单 / TOML / 运行期工具。 */
public final class NetworkView extends BorderPane {

    private final String networkId;
    private final Runnable onBack;

    private final TextField nameField = new TextField();
    private final TextField secretField = new TextField();
    private final TextField ipv4Field = new TextField();
    private final TextField listenersField = new TextField();
    private final TextField peersField = new TextField();
    private final TextField proxyField = new TextField();
    private final CheckBox noTunBox = new CheckBox("NO-TUN");
    private final CheckBox exitNodeBox = new CheckBox("Exit Node");
    private final CheckBox smoltcpBox = new CheckBox("use_smoltcp");
    private final CheckBox disableIpv6Box = new CheckBox("disable_ipv6");
    private final TextField devNameField = new TextField();
    private final TextArea tomlArea = new TextArea();
    private final TextArea statusArea = new TextArea();
    private final TextArea logArea = new TextArea();
    private final Label statusBadge = new Label();
    private final Button connectBtn = new Button("连接");

    public NetworkView(String networkId, Runnable onBack) {
        this.networkId = networkId;
        this.onBack = onBack;

        Button back = new Button("← 返回");
        back.setOnAction(e -> onBack.run());
        Label title = new Label("网络管理");
        title.setStyle("-fx-font-size: 17px; -fx-font-weight: bold;");
        statusBadge.setStyle("-fx-font-weight: bold;");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        Button saveRestart = new Button("保存并重启");
        Button delete = new Button("删除");
        connectBtn.setStyle("-fx-background-color: #2E7D32; -fx-text-fill: white;");
        HBox bar = new HBox(10, back, title, spacer, connectBtn, saveRestart, delete);
        bar.setPadding(new Insets(10, 12, 10, 12));
        bar.setStyle("-fx-background-color: #f2f3f5;");
        setTop(bar);

        VBox sections = new VBox(10);
        sections.setPadding(new Insets(12));

        // 状态
        statusArea.setEditable(false);
        statusArea.setPrefRowCount(6);
        Button refreshStatus = new Button("刷新状态");
        refreshStatus.setOnAction(e -> refreshStatus());
        TitledPane statusPane = new TitledPane("运行状态", new VBox(6, statusArea, refreshStatus));
        statusPane.setExpanded(true);

        // 配置表单
        VBox form = new VBox(8,
                row("网络名", nameField),
                row("网络密钥", secretField),
                row("虚拟 IP", ipv4Field),
                row("监听 URL（逗号分隔）", listenersField),
                row("对端 URL（逗号分隔）", peersField),
                row("代理 CIDR（逗号分隔）", proxyField),
                row("dev_name", devNameField),
                new HBox(14, noTunBox, exitNodeBox, smoltcpBox, disableIpv6Box));
        TitledPane formPane = new TitledPane("配置", form);
        formPane.setExpanded(true);

        // TOML
        tomlArea.setPrefRowCount(10);
        Button syncFromForm = new Button("表单 → TOML");
        Button syncToForm = new Button("TOML → 表单");
        Button validateBtn = new Button("校验");
        syncFromForm.setOnAction(e -> tomlArea.setText(ConfigGenerator.toToml(collectForm())));
        syncToForm.setOnAction(e -> applyToml(tomlArea.getText()));
        validateBtn.setOnAction(e -> validate());
        TitledPane tomlPane = new TitledPane("编辑 TOML",
                new VBox(6, tomlArea, new HBox(10, syncFromForm, syncToForm, validateBtn)));
        tomlPane.setExpanded(false);

        // 运行期工具
        TextField connectorField = new TextField();
        connectorField.setPromptText("connector URL，如 tcp://1.2.3.4:11010");
        Button addConnector = new Button("添加 Connector");
        addConnector.setOnAction(e -> run("connector add",
                AppServices.get().runtime().addConnector(portal(), connectorField.getText())));
        TextField pfProto = new TextField("tcp");
        TextField pfBind = new TextField("0.0.0.0:8080");
        TextField pfDst = new TextField("10.144.144.2:80");
        Button addPf = new Button("添加端口转发");
        addPf.setOnAction(e -> run("port-forward add",
                AppServices.get().runtime().addPortForward(portal(),
                        pfProto.getText(), pfBind.getText(), pfDst.getText())));
        TextField levelField = new TextField("info");
        Button setLevel = new Button("设置日志级别");
        setLevel.setOnAction(e -> run("logger set",
                AppServices.get().runtime().setLogLevel(portal(), levelField.getText())));
        TitledPane toolsPane = new TitledPane("运行期工具",
                new VBox(8,
                        new HBox(8, new Label("Connector："), connectorField, addConnector),
                        new HBox(8, new Label("端口转发："), pfProto, pfBind, pfDst, addPf),
                        new HBox(8, new Label("日志级别："), levelField, setLevel)));
        toolsPane.setExpanded(false);

        // 日志
        logArea.setEditable(false);
        logArea.setPrefRowCount(6);
        TitledPane logPane = new TitledPane("core 日志", logArea);
        logPane.setExpanded(false);

        sections.getChildren().addAll(statusPane, formPane, tomlPane, toolsPane, logPane);
        ScrollPane scroll = new ScrollPane(sections);
        scroll.setFitToWidth(true);
        setCenter(scroll);

        connectBtn.setOnAction(e -> toggleConnect());
        saveRestart.setOnAction(e -> saveAndRestart());
        delete.setOnAction(e -> deleteNetwork());

        loadForm();
        refreshStatus();
        schedulePoll();
    }

    // ---------------------------------------------------------------- 表单

    private NetworkConfig current() {
        NetworkConfig cfg = AppServices.get().network(networkId);
        return cfg == null ? new NetworkConfig() : cfg;
    }

    private String portal() {
        CoreInstance inst = AppServices.get().processes().get(networkId);
        return inst == null ? "" : inst.getPortalAddress();
    }

    private void loadForm() {
        NetworkConfig cfg = current();
        nameField.setText(cfg.getNetworkName());
        secretField.setText(cfg.getNetworkSecret());
        ipv4Field.setText(cfg.getIpv4());
        listenersField.setText(String.join(",", cfg.getListeners()));
        peersField.setText(String.join(",", cfg.getPeers()));
        proxyField.setText(String.join(",", cfg.getProxyCidrs()));
        noTunBox.setSelected(cfg.isNoTun());
        exitNodeBox.setSelected(cfg.isEnableExitNode());
        smoltcpBox.setSelected(cfg.isUseSmoltcp());
        disableIpv6Box.setSelected(cfg.isDisableIpv6());
        devNameField.setText(cfg.getDevName());
        tomlArea.setText(ConfigGenerator.toToml(cfg));
    }

    private NetworkConfig collectForm() {
        NetworkConfig cfg = current().copy();
        cfg.setNetworkName(nameField.getText().trim());
        cfg.setNetworkSecret(secretField.getText().trim());
        cfg.setIpv4(ipv4Field.getText().trim());
        cfg.getListeners().clear();
        splitInto(cfg.getListeners(), listenersField.getText());
        cfg.getPeers().clear();
        splitInto(cfg.getPeers(), peersField.getText());
        cfg.getProxyCidrs().clear();
        splitInto(cfg.getProxyCidrs(), proxyField.getText());
        cfg.setNoTun(noTunBox.isSelected());
        cfg.setEnableExitNode(exitNodeBox.isSelected());
        cfg.setUseSmoltcp(smoltcpBox.isSelected());
        cfg.setDisableIpv6(disableIpv6Box.isSelected());
        cfg.setDevName(devNameField.getText().trim());
        return cfg;
    }

    private void applyToml(String toml) {
        // v0.1 简化：TOML → 表单仅同步几个常用字段；完整解析留给后续。
        NetworkConfig cfg = current().copy();
        cfg.setNetworkName(fieldFromToml(toml, "network_name", cfg.getNetworkName()));
        cfg.setNetworkSecret(fieldFromToml(toml, "network_secret", cfg.getNetworkSecret()));
        cfg.setIpv4(fieldFromToml(toml, "ipv4", cfg.getIpv4()));
        cfg.setNoTun(Boolean.parseBoolean(fieldFromToml(toml, "no_tun", "false")));
        AppServices.get().updateNetwork(cfg);
        loadForm();
        Dialogs.info("已同步", "TOML → 表单", "已回填常用字段（完整解析待后续版本）。");
    }

    private static String fieldFromToml(String toml, String key, String fallback) {
        for (String line : toml.split("\\R")) {
            String t = line.trim();
            if (t.startsWith(key + " = ")) {
                return t.substring(key.length() + 3).replace("\"", "").trim();
            }
        }
        return fallback;
    }

    private static void splitInto(List<String> out, String text) {
        if (text == null || text.isBlank()) {
            return;
        }
        for (String s : text.split("[,，]")) {
            if (!s.isBlank()) {
                out.add(s.trim());
            }
        }
    }

    private static HBox row(String label, javafx.scene.Node field) {
        Label l = new Label(label);
        l.setMinWidth(150);
        HBox.setHgrow(field, Priority.ALWAYS);
        HBox box = new HBox(10, l, field);
        box.setAlignment(Pos.CENTER_LEFT);
        return box;
    }

    // ---------------------------------------------------------------- 动作

    private void validate() {
        AppServices.get().workers().execute(() -> {
            String core = AppServices.get().binary().probe().getCorePath();
            String err = core.isEmpty() ? "未找到 easytier-core"
                    : ConfigGenerator.validate(core, tomlArea.getText());
            Platform.runLater(() -> {
                if (err == null) {
                    Dialogs.info("校验通过", "配置校验", "easytier-core --check-config 通过。");
                } else {
                    Dialogs.error("校验失败", "easytier-core 拒绝该配置", err);
                }
            });
        });
    }

    private void saveAndRestart() {
        NetworkConfig cfg = collectForm();
        String err = ConfigGenerator.validate(
                AppServices.get().binary().probe().getCorePath(),
                ConfigGenerator.toToml(cfg));
        if (err != null) {
            Dialogs.error("保存失败", "配置校验未通过", err);
            return;
        }
        AppServices.get().updateNetwork(cfg);
        String portal = AppServices.get().allocatePortal(cfg);
        AppServices.get().processes().restart(networkId, cfg.getNetworkName(), cfg, portal);
        Dialogs.info("已保存并重启", "网络 " + cfg.getNetworkName(),
                "配置已写入并重启 core（RPC " + portal + "）。");
        refreshStatus();
    }

    private void toggleConnect() {
        NetworkConfig cfg = collectForm();
        CoreInstance inst = AppServices.get().processes().get(networkId);
        if (inst != null && inst.getStatus() == CoreInstance.Status.RUNNING) {
            AppServices.get().processes().stop(networkId);
        } else {
            AppServices.get().processes().start(networkId, cfg.getNetworkName(), cfg,
                    AppServices.get().allocatePortal(cfg));
        }
        refreshStatus();
    }

    private void deleteNetwork() {
        if (Dialogs.confirm("删除网络", "删除 " + current().getNetworkName() + "？",
                "将停止进程并移除本地配置（网络目录不会被删除）。")) {
            AppServices.get().deleteNetwork(networkId);
            onBack.run();
        }
    }

    private void run(String label, CliResult result) {
        if (result.ok()) {
            Dialogs.info(label + " 成功", "", result.getRawOut().trim());
        } else {
            Dialogs.error(label + " 失败", "", result.errorText());
        }
        refreshStatus();
    }

    // ---------------------------------------------------------------- 状态

    private void refreshStatus() {
        CoreInstance inst = AppServices.get().processes().get(networkId);
        boolean running = inst != null && inst.getStatus() == CoreInstance.Status.RUNNING;
        statusBadge.setText(running ? "● 运行中" : "○ 已停止");
        statusBadge.setStyle("-fx-text-fill: " + (running ? "#2E7D32" : "#8b93a1")
                + "; -fx-font-weight: bold;");
        connectBtn.setText(running ? "断开" : "连接");
        connectBtn.setStyle("-fx-background-color: " + (running ? "#C62828" : "#2E7D32")
                + "; -fx-text-fill: white;");

        if (!running || portal().isEmpty()) {
            statusArea.setText("网络未运行。点击“连接”启动。");
            return;
        }
        AppServices.get().workers().execute(() -> {
            RuntimeSnapshot snap = AppServices.get().runtime().snapshot(portal());
            Platform.runLater(() -> statusArea.setText(snapshotText(snap)));
        });
    }

    private static String snapshotText(RuntimeSnapshot snap) {
        StringBuilder sb = new StringBuilder();
        sb.append("虚拟 IP：").append(snap.getVirtualIp().isBlank() ? "-" : snap.getVirtualIp())
                .append("  节点 ID：").append(snap.getNodeId().isBlank() ? "-" : snap.getNodeId())
                .append("  对端：").append(snap.getPeerCount())
                .append("  路由：").append(snap.getRouteCount()).append('\n');
        if (!snap.getPeerNames().isEmpty()) {
            sb.append("对端列表：").append(String.join(", ", snap.getPeerNames())).append('\n');
        }
        for (String r : snap.getRoutes()) {
            sb.append("路由：").append(r).append('\n');
        }
        return sb.toString();
    }

    private void schedulePoll() {
        AppServices.get().scheduler().scheduleAtFixedRate(() -> {
            CoreInstance inst = AppServices.get().processes().get(networkId);
            if (inst == null || inst.getStatus() != CoreInstance.Status.RUNNING) {
                return;
            }
            refreshStatus();
            if (inst.getLogPath() != null && java.nio.file.Files.exists(inst.getLogPath())) {
                try {
                    String tail = tail(inst.getLogPath(), 3000);
                    Platform.runLater(() -> logArea.setText(tail));
                } catch (Exception ignored) {
                    // ignore
                }
            }
        }, 2, 2, TimeUnit.SECONDS);
    }

    private static String tail(java.nio.file.Path p, int maxBytes) throws Exception {
        byte[] all = java.nio.file.Files.readAllBytes(p);
        if (all.length <= maxBytes) {
            return new String(all, java.nio.charset.StandardCharsets.UTF_8);
        }
        return new String(all, all.length - maxBytes, maxBytes,
                java.nio.charset.StandardCharsets.UTF_8);
    }
}
