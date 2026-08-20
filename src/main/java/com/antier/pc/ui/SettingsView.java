package com.antier.pc.ui;

import com.antier.pc.AppServices;
import com.antier.pc.easytier.BinaryManager;
import com.antier.pc.model.VersionInfo;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.nio.file.Path;
import java.util.List;

/** 设置页：主题 / easytier 管理（探测、更新、PATH）/ 服务 / 关于。 */
public final class SettingsView extends BorderPane {

    private final Runnable onBack;
    private final ComboBox<String> themeBox = new ComboBox<>();
    private final CheckBox trayBox = new CheckBox("关闭窗口时最小化到托盘");
    private final TextField portalBase = new TextField();
    private final Label binaryInfo = new Label();
    private final Label pathInfo = new Label();

    public SettingsView(Runnable onBack) {
        this.onBack = onBack;

        Button back = new Button("← 返回");
        back.setOnAction(e -> onBack.run());
        Label title = new Label("设置");
        title.setStyle("-fx-font-size: 17px; -fx-font-weight: bold;");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        Button save = new Button("保存");
        HBox bar = new HBox(10, back, title, spacer, save);
        bar.setPadding(new Insets(10, 12, 10, 12));
        bar.setStyle("-fx-background-color: #f2f3f5;");
        setTop(bar);

        themeBox.getItems().addAll("跟随系统", "浅色", "深色");
        String theme = AppServices.get().settings().getTheme();
        themeBox.setValue("SYSTEM".equals(theme) ? "跟随系统"
                : "LIGHT".equals(theme) ? "浅色" : "深色");
        trayBox.setSelected(AppServices.get().settings().isCloseToTray());
        portalBase.setText(String.valueOf(AppServices.get().settings().getPortalBasePort()));

        Button probe = new Button("重新探测");
        Button checkUpdate = new Button("检查更新");
        Button openLogDir = new Button("打开日志目录");
        probe.setOnAction(e -> probe());
        checkUpdate.setOnAction(e -> checkUpdate());
        openLogDir.setOnAction(e -> openDir(AppServices.get().storage().logFile().getParent()));

        VBox common = section("通用",
                row("主题", themeBox),
                row("RPC 基础端口", portalBase),
                trayBox);
        VBox binary = section("easytier 管理",
                binaryInfo,
                pathInfo,
                new HBox(10, probe, checkUpdate));
        VBox logs = section("日志",
                new HBox(10, openLogDir),
                new Label("应用日志：" + AppServices.get().storage().logFile()));
        VBox about = section("关于",
                new Label("AnTierPC 0.1.0 · JavaFX + easytier-cli"),
                new Label("easytier: https://github.com/EasyTier/EasyTier"));

        VBox root = new VBox(12, common, binary, logs, about);
        root.setPadding(new Insets(16));
        root.setMaxWidth(720);
        ScrollPane scroll = new ScrollPane(root);
        scroll.setFitToWidth(true);
        setCenter(scroll);

        save.setOnAction(e -> {
            AppServices.get().settings().setTheme(
                    switch (themeBox.getValue()) {
                        case "浅色" -> "LIGHT";
                        case "深色" -> "DARK";
                        default -> "SYSTEM";
                    });
            AppServices.get().settings().setCloseToTray(trayBox.isSelected());
            try {
                AppServices.get().settings().setPortalBasePort(
                        Integer.parseInt(portalBase.getText().trim()));
            } catch (NumberFormatException ignored) {
                // 忽略非法输入
            }
            AppServices.get().saveSettings();
            Dialogs.info("已保存", "设置", "设置已保存。");
        });

        probe();
    }

    private void probe() {
        AppServices.get().workers().execute(() -> {
            VersionInfo info = AppServices.get().binary().probe();
            Platform.runLater(() -> {
                binaryInfo.setText(info.isAvailable()
                        ? "已安装：" + info.getVersion() + "\ncore: " + info.getCorePath()
                        + "\ncli: " + info.getCliPath() + "\n来源：" + info.getSource()
                        : "未检测到 easytier（可回到安装引导）");
                pathInfo.setText("PATH：" + (info.isInPath() ? "已在 PATH" : "不在 PATH"));
            });
        });
    }

    private void checkUpdate() {
        AppServices.get().workers().execute(() -> {
            BinaryManager.Release latest = AppServices.get().binary().latestRelease();
            VersionInfo info = AppServices.get().binary().probe();
            Platform.runLater(() -> {
                if (latest == null) {
                    Dialogs.error("检查更新", "获取失败", "无法访问 GitHub Releases。");
                    return;
                }
                String current = info.getVersion().isBlank() ? "未安装" : info.getVersion();
                boolean newer = !current.contains(latest.tag);
                if (!newer) {
                    Dialogs.info("已是最新", "当前 " + current, "最新发布：" + latest.tag);
                    return;
                }
                if (Dialogs.confirm("发现新版本", latest.tag, "当前 " + current
                        + "，是否下载并更新？")) {
                    doUpdate(latest);
                }
            });
        });
    }

    private void doUpdate(BinaryManager.Release release) {
        if (release.assets.isEmpty()) {
            Dialogs.error("更新", "无匹配资产",
                    "该版本没有当前平台（" + AppServices.get().binary().os() + "-"
                            + AppServices.get().binary().arch() + "）的资产。");
            return;
        }
        Path dir = Path.of(AppServices.get().binary().defaultBinDir());
        AppServices.get().workers().execute(() -> {
            boolean ok = AppServices.get().binary().install(
                    release.assets.get(0), release.tag, dir);
            Platform.runLater(() -> {
                if (ok) {
                    AppServices.get().reinstallServices();
                    probe();
                    Dialogs.info("更新完成", release.tag, "已更新到 " + dir);
                } else {
                    Dialogs.error("更新失败", "", "请查看日志。");
                }
            });
        });
    }

    private static void openDir(Path dir) {
        try {
            String os = System.getProperty("os.name", "").toLowerCase();
            if (os.contains("win")) {
                new ProcessBuilder("explorer", dir.toString()).start();
            } else if (os.contains("mac")) {
                new ProcessBuilder("open", dir.toString()).start();
            } else {
                new ProcessBuilder("xdg-open", dir.toString()).start();
            }
        } catch (Exception e) {
            Dialogs.error("打开目录", "无法打开", e.getMessage());
        }
    }

    private static VBox section(String title, javafx.scene.Node... children) {
        Label t = new Label(title);
        t.setStyle("-fx-font-weight: bold; -fx-font-size: 14px;");
        VBox box = new VBox(8, t);
        box.getChildren().addAll(children);
        box.setPadding(new Insets(10));
        box.setStyle("-fx-background-color: #f7f8fa; -fx-background-radius: 10;");
        return box;
    }

    private static HBox row(String label, javafx.scene.Node field) {
        Label l = new Label(label);
        l.setMinWidth(120);
        HBox.setHgrow(field, Priority.ALWAYS);
        HBox box = new HBox(10, l, field);
        box.setAlignment(Pos.CENTER_LEFT);
        return box;
    }
}
