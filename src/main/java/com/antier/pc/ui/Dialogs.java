package com.antier.pc.ui;

import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.TextInputDialog;

import java.util.Optional;
import java.util.function.Consumer;

/** 通用对话框。 */
public final class Dialogs {

    private Dialogs() {
    }

    public static void prompt(String title, String header, String initial,
                              Consumer<String> onOk) {
        TextInputDialog dlg = new TextInputDialog(initial == null ? "" : initial);
        dlg.setTitle(title);
        dlg.setHeaderText(header);
        dlg.setContentText("输入：");
        Optional<String> r = dlg.showAndWait();
        r.filter(s -> !s.isBlank()).ifPresent(onOk);
    }

    public static boolean confirm(String title, String header, String content) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setTitle(title);
        alert.setHeaderText(header);
        alert.setContentText(content);
        return alert.showAndWait().filter(b -> b == ButtonType.OK).isPresent();
    }

    public static void info(String title, String header, String content) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle(title);
        alert.setHeaderText(header);
        alert.setContentText(content);
        alert.showAndWait();
    }

    public static void error(String title, String header, String content) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle(title);
        alert.setHeaderText(header);
        alert.setContentText(content);
        alert.showAndWait();
    }
}
