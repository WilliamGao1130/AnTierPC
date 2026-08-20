package com.antier.pc.ui;

import com.antier.pc.AppServices;
import com.antier.pc.model.CoreInstance;
import com.antier.pc.model.NetworkConfig;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

/** 主目录：网络/进程卡片列表 + 发现 + 新建。 */
public final class DashboardView extends BorderPane {

    private final Consumer<String> onOpenNetwork;
    private final Runnable onSettings;
    private final VBox list = new VBox(10);
    private final ToggleButton scanBtn = new ToggleButton("自动扫描");
    private String selectedId;

    public DashboardView(Consumer<String> onOpenNetwork, Runnable onSettings) {
        this.onOpenNetwork = onOpenNetwork;
        this.onSettings = onSettings;

        Label title = new Label("AnTierPC");
        title.setStyle("-fx-font-size: 20px; -fx-font-weight: bold;");
        Button settings = new Button("设置");
        settings.setOnAction(e -> onSettings.run());
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox titleBar = new HBox(10, title, spacer, settings);
        titleBar.setPadding(new Insets(12, 16, 12, 16));
        titleBar.setStyle("-fx-background-color: #f2f3f5;");
        setTop(titleBar);

        Button refresh = new Button("刷新");
        refresh.setOnAction(e -> refresh());
        Button stopAll = new Button("全部停止");
        stopAll.setOnAction(e -> {
            if (Dialogs.confirm("全部停止", "停止全部本应用管理的 core？", "运行中的网络将断开。")) {
                AppServices.get().processes().stopAll();
                refresh();
            }
        });
        scanBtn.setSelected(AppServices.get().settings().isAutoDiscover());
        scanBtn.setOnAction(e -> refresh());
        HBox toolbar = new HBox(10, scanBtn, refresh, stopAll);
        toolbar.setPadding(new Insets(8, 16, 8, 16));
        toolbar.setAlignment(Pos.CENTER_LEFT);

        list.setPadding(new Insets(12, 16, 80, 16));
        list.setAlignment(Pos.TOP_CENTER);
        ScrollPane scroll = new ScrollPane(list);
        scroll.setFitToWidth(true);
        setCenter(scroll);

        Button fab = new Button("＋ 新建网络");
        fab.setStyle("-fx-background-color: #2E7D32; -fx-text-fill: white;"
                + "-fx-background-radius: 28; -fx-font-size: 15px;");
        fab.setPrefSize(140, 48);
        fab.setOnAction(e -> NewNetworkWizard.show());
        setBottom(new HBox(fab) {{
            setAlignment(Pos.CENTER_RIGHT);
            setPadding(new Insets(0, 24, 24, 0));
        }});

        setCenter(new VBox(scroll) {{
            getChildren().add(0, toolbar);
        }});
        refresh();
        AppServices.get().onRefresh(this::refresh);
    }

    private void refresh() {
        List<CoreInstance> all = new ArrayList<>(AppServices.get().processes().list());
        if (scanBtn.isSelected()) {
            all.addAll(AppServices.get().discovery().scan());
        }
        all.sort(Comparator.comparing(CoreInstance::getName));
        list.getChildren().clear();
        for (CoreInstance inst : all) {
            list.getChildren().add(buildCard(inst));
        }
        if (all.isEmpty()) {
            Label empty = new Label("暂无网络。点击右下角“新建网络”，或开启自动扫描发现运行中的 core。");
            empty.setStyle("-fx-text-fill: #8b93a1;");
            empty.setPadding(new Insets(40, 0, 0, 0));
            list.getChildren().add(empty);
        }
    }

    private VBox buildCard(CoreInstance inst) {
        VBox card = new VBox(6);
        card.setPadding(new Insets(14));
        card.setStyle("-fx-background-color: #ffffff; -fx-background-radius: 12;"
                + "-fx-border-color: #e0e0e0; -fx-border-radius: 12;");
        card.setMaxWidth(860);
        card.setPrefWidth(760);

        Label name = new Label(inst.getName());
        name.setStyle("-fx-font-size: 16px; -fx-font-weight: bold;");
        Label badge = new Label(statusText(inst));
        badge.setStyle("-fx-text-fill: " + statusColor(inst) + "; -fx-font-weight: bold;");
        HBox.setHgrow(name, Priority.ALWAYS);
        HBox head = new HBox(10, name, badge);

        Label meta = new Label("RPC " + nz(inst.getPortalAddress())
                + (inst.getLogPath() != null ? " · 日志 " + inst.getLogPath() : "")
                + (inst.isManaged() ? " · 本应用管理" : " · 外部 core"));
        meta.setStyle("-fx-text-fill: #8b93a1; -fx-font-size: 12px;");

        Button open = new Button("打开");
        Button restart = new Button("重启");
        Button stop = new Button("停止");
        open.setOnAction(e -> {
            selectedId = inst.getId();
            onOpenNetwork.accept(inst.getId());
        });
        restart.setDisable(!inst.isManaged());
        stop.setDisable(!inst.isManaged());
        restart.setOnAction(e -> restartNetwork(inst));
        stop.setOnAction(e -> stopNetwork(inst));
        HBox ops = new HBox(10, open, restart, stop);
        ops.setAlignment(Pos.CENTER_RIGHT);

        card.getChildren().addAll(head, meta, ops);
        card.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2) {
                selectedId = inst.getId();
                onOpenNetwork.accept(inst.getId());
            }
        });

        ContextMenu menu = new ContextMenu();
        MenuItem openItem = new MenuItem("打开");
        openItem.setOnAction(e -> {
            selectedId = inst.getId();
            onOpenNetwork.accept(inst.getId());
        });
        MenuItem copy = new MenuItem("复制 RPC 地址");
        copy.setOnAction(e -> {
            javafx.scene.input.ClipboardContent c = new javafx.scene.input.ClipboardContent();
            c.putString(nz(inst.getPortalAddress()));
            javafx.scene.input.Clipboard.getSystemClipboard().setContent(c);
        });
        menu.getItems().addAll(openItem, copy);
        card.setOnContextMenuRequested(e -> menu.show(card, e.getScreenX(), e.getScreenY()));
        return card;
    }

    private void restartNetwork(CoreInstance inst) {
        NetworkConfig cfg = AppServices.get().network(inst.getId());
        if (cfg == null) {
            Dialogs.error("重启", "缺少配置", "该网络没有本地配置，无法由本应用重启。");
            return;
        }
        AppServices.get().processes().restart(inst.getId(), inst.getName(),
                cfg, inst.getPortalAddress());
        refresh();
    }

    private void stopNetwork(CoreInstance inst) {
        AppServices.get().processes().stop(inst.getId());
        refresh();
    }

    private static String statusText(CoreInstance inst) {
        switch (inst.getStatus()) {
            case RUNNING:
                return "● 运行中";
            case STOPPED:
                return "○ 已停止";
            case ERROR:
                return "✗ 错误";
            default:
                return "◌ 外部";
        }
    }

    private static String statusColor(CoreInstance inst) {
        switch (inst.getStatus()) {
            case RUNNING:
                return "#2E7D32";
            case STOPPED:
                return "#8b93a1";
            case ERROR:
                return "#C62828";
            default:
                return "#1565C0";
        }
    }

    private static String nz(String s) {
        return s == null || s.isBlank() ? "-" : s;
    }
}
