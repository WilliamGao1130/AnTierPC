package com.antier.pc.ui;

import com.antier.pc.AppServices;
import com.antier.pc.easytier.ConfigGenerator;
import com.antier.pc.model.NetworkConfig;
import javafx.geometry.Insets;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;

/** 新建网络向导（简化版：常用字段）。 */
public final class NewNetworkWizard {

    private NewNetworkWizard() {
    }

    public static void show() {
        Dialog<NetworkConfig> dialog = new Dialog<>();
        dialog.setTitle("新建网络");
        dialog.setHeaderText("填写网络基本配置");
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(8);
        grid.setPadding(new Insets(12));

        TextField name = new TextField();
        name.setPromptText("网络名，如 my-net");
        TextField secret = new TextField();
        secret.setPromptText("网络密钥");
        TextField ipv4 = new TextField("10.144.144.1");
        TextField peer = new TextField();
        peer.setPromptText("对端 URL，如 tcp://public.easytier.top:11010（可留空）");
        TextField listener = new TextField();
        listener.setPromptText("监听 URL，如 tcp://0.0.0.0:11010（可留空）");
        CheckBox noTun = new CheckBox("NO-TUN（不创建虚拟网卡，配合 SOCKS5/代理使用）");
        CheckBox exitNode = new CheckBox("Exit Node（作为出口节点）");

        grid.addRow(0, new Label("网络名 *"), name);
        grid.addRow(1, new Label("密钥"), secret);
        grid.addRow(2, new Label("虚拟 IP"), ipv4);
        grid.addRow(3, new Label("对端"), peer);
        grid.addRow(4, new Label("监听"), listener);
        grid.addRow(5, noTun);
        grid.addRow(6, exitNode);
        dialog.getDialogPane().setContent(grid);

        dialog.setResultConverter(btn -> {
            if (btn != ButtonType.OK || name.getText().isBlank()) {
                return null;
            }
            NetworkConfig cfg = new NetworkConfig();
            cfg.setNetworkName(name.getText().trim());
            cfg.setNetworkSecret(secret.getText().trim());
            cfg.setIpv4(ipv4.getText().trim().isEmpty() ? "10.144.144.1" : ipv4.getText().trim());
            cfg.setNoTun(noTun.isSelected());
            cfg.setEnableExitNode(exitNode.isSelected());
            if (!peer.getText().trim().isEmpty()) {
                cfg.getPeers().add(peer.getText().trim());
            }
            if (!listener.getText().trim().isEmpty()) {
                cfg.getListeners().add(listener.getText().trim());
            }
            return cfg;
        });

        dialog.showAndWait().ifPresent(cfg -> {
            String err = ConfigGenerator.validate(
                    AppServices.get().binary().probe().getCorePath(),
                    ConfigGenerator.toToml(cfg));
            if (err != null) {
                Dialogs.error("配置校验失败", "easytier 拒绝了该配置", err);
                return;
            }
            AppServices.get().createNetwork(cfg);
            String portal = AppServices.get().allocatePortal(cfg);
            AppServices.get().processes().start(cfg.getId(), cfg.getNetworkName(), cfg, portal);
        });
    }
}
