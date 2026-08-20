package com.antier.pc.ui;

import com.antier.pc.AppServices;
import com.antier.pc.easytier.BinaryManager;
import com.antier.pc.model.VersionInfo;
import com.antier.pc.util.Log;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.nio.file.Path;
import java.util.List;

/** 安装引导：探测 / 下载 / 安装 / PATH / 版本选择。 */
public final class SetupView extends BorderPane {

    private final Runnable onDone;
    private final Label statusCore = new Label();
    private final Label statusCli = new Label();
    private final Label statusPath = new Label();
    private final ComboBox<String> versionBox = new ComboBox<>();
    private final ComboBox<String> sourceBox = new ComboBox<>();
    private final TextArea logArea = new TextArea();
    private final ProgressBar progress = new ProgressBar(0);
    private final Button installBtn = new Button("安装并加入 PATH");
    private final Button nextBtn = new Button("下一步");
    private List<BinaryManager.Release> releases = List.of();

    public SetupView(Runnable onDone) {
        this.onDone = onDone;
        setPadding(new Insets(24));

        Label title = new Label("AnTierPC - easytier 环境");
        title.setStyle("-fx-font-size: 22px; -fx-font-weight: bold;");
        Label subtitle = new Label("检测、下载并安装 easytier 到本机，之后即可管理网络。");
        subtitle.setStyle("-fx-text-fill: #8b93a1;");

        VBox statusCard = card(
                statusRow("easytier-core", statusCore),
                statusRow("easytier-cli", statusCli),
                statusRow("PATH 状态", statusPath));

        versionBox.setPromptText("选择版本…");
        sourceBox.getItems().addAll("从 GitHub 下载", "应用内置包");
        sourceBox.setValue("从 GitHub 下载");
        HBox versionRow = new HBox(10, new Label("版本："), versionBox, new Label("来源："), sourceBox);
        versionRow.setAlignment(Pos.CENTER_LEFT);

        Button probeBtn = new Button("重新探测");
        Button refreshBtn = new Button("刷新版本列表");
        installBtn.setDisable(true);
        nextBtn.setDisable(true);
        nextBtn.setDefaultButton(true);
        HBox actions = new HBox(10, probeBtn, refreshBtn, installBtn, nextBtn);

        logArea.setEditable(false);
        logArea.setPrefRowCount(10);
        logArea.setPrefHeight(180);
        progress.setPrefWidth(Double.MAX_VALUE);

        VBox root = new VBox(14, title, subtitle, statusCard, versionRow, actions,
                progress, logArea);
        root.setMaxWidth(760);
        setLeft(root);

        probeBtn.setOnAction(e -> probe());
        refreshBtn.setOnAction(e -> loadReleases());
        installBtn.setOnAction(e -> installSelected());
        nextBtn.setOnAction(e -> onDone.run());

        Log.setListener(() -> Platform.runLater(() -> {
            List<String> buf = Log.buffer();
            logArea.setText(String.join("\n", buf.subList(
                    Math.max(0, buf.size() - 200), buf.size())));
            logArea.setScrollTop(Double.MAX_VALUE);
        }));
        probe();
        loadReleases();
    }

    private static VBox statusRow(String label, Label value) {
        Label l = new Label(label);
        l.setMinWidth(110);
        HBox row = new HBox(10, l, value);
        row.setAlignment(Pos.CENTER_LEFT);
        VBox box = new VBox(4, row);
        return box;
    }

    private static VBox card(javafx.scene.Node... children) {
        VBox box = new VBox(8, children);
        box.setPadding(new Insets(14));
        box.setStyle("-fx-background-color: #f2f3f5; -fx-background-radius: 12;");
        return box;
    }

    private void probe() {
        AppServices.get().workers().execute(() -> {
            VersionInfo info = AppServices.get().binary().probe();
            Platform.runLater(() -> {
                statusCore.setText(info.getCorePath().isEmpty()
                        ? "✗ 未找到" : "✓ " + info.getCorePath());
                statusCli.setText(info.getCliPath().isEmpty()
                        ? "✗ 未找到" : "✓ " + info.getCliPath());
                statusPath.setText(info.isInPath() ? "✓ 已在 PATH" : "⚠ 不在 PATH");
                installBtn.setDisable(info.isAvailable());
                nextBtn.setDisable(!info.isAvailable());
                if (info.isAvailable()) {
                    Log.info("探测到 easytier " + info.getVersion() + "（" + info.getSource() + "）");
                }
            });
        });
    }

    private void loadReleases() {
        AppServices.get().workers().execute(() -> {
            List<BinaryManager.Release> list = AppServices.get().binary().listReleases();
            Platform.runLater(() -> {
                releases = list;
                versionBox.getItems().clear();
                for (BinaryManager.Release r : list) {
                    String assets = r.assets.isEmpty() ? "" : "（" + r.assets.get(0).name + "）";
                    versionBox.getItems().add(r.tag + " " + assets);
                }
                if (!list.isEmpty()) {
                    versionBox.setValue(versionBox.getItems().get(0));
                }
                installBtn.setDisable(false);
            });
        });
    }

    private void installSelected() {
        int idx = versionBox.getSelectionModel().getSelectedIndex();
        if (idx < 0 || idx >= releases.size()) {
            Dialogs.error("安装", "请先选择版本", "版本列表为空或未选择。");
            return;
        }
        BinaryManager.Release rel = releases.get(idx);
        if (rel.assets.isEmpty()) {
            Dialogs.error("安装", "无匹配资产",
                    "该版本没有匹配当前平台（" + AppServices.get().binary().os() + "-"
                            + AppServices.get().binary().arch() + "）的 zip/tar.gz 资产。");
            return;
        }
        installBtn.setDisable(true);
        nextBtn.setDisable(true);
        BinaryManager.ReleaseAsset asset = rel.assets.get(0);
        Path installDir = Path.of(AppServices.get().binary().defaultBinDir());
        AppServices.get().workers().execute(() -> {
            Log.info("开始安装 " + rel.tag + " → " + installDir);
            boolean ok = AppServices.get().binary().install(asset, rel.tag, installDir);
            if (ok) {
                boolean pathOk = AppServices.get().binary().addToPath(installDir);
                Log.info("PATH 写入" + (pathOk ? "成功" : "失败"));
            }
            Platform.runLater(() -> {
                if (ok) {
                    AppServices.get().reinstallServices();
                    probe();
                    Dialogs.info("安装完成", "easytier 已安装",
                            "已安装到 " + installDir + "。当前会话可能需重启终端使 PATH 生效。");
                } else {
                    installBtn.setDisable(false);
                }
            });
        });
    }
}
