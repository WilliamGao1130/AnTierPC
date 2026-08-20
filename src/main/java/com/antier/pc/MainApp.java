package com.antier.pc;

import com.antier.pc.model.VersionInfo;
import com.antier.pc.ui.DashboardView;
import com.antier.pc.ui.NetworkView;
import com.antier.pc.ui.SettingsView;
import com.antier.pc.ui.SetupView;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;

/** AnTierPC 入口：单 Stage 多 Scene 导航。 */
public final class MainApp extends Application {

    private Scene scene;
    private final Deque<Parent> backStack = new ArrayDeque<>();
    private Parent current;

    @Override
    public void start(Stage stage) {
        Path dataDir = Path.of(System.getProperty("user.home", "."), ".antierpc");
        AppServices.init(dataDir);

        VersionInfo info = AppServices.get().binary().probe();
        current = info.isAvailable() ? dashboard() : setup();
        scene = new Scene(current, 1100, 760);
        stage.setTitle("AnTierPC");
        stage.setScene(scene);
        stage.setOnCloseRequest(e -> {
            AppServices.get().shutdown();
            Platform.exit();
        });
        stage.show();
    }

    private Parent setup() {
        return new SetupView(() -> push(dashboard()));
    }

    private Parent dashboard() {
        return new DashboardView(id -> push(new NetworkView(id, this::back)),
                () -> push(new SettingsView(this::back)));
    }

    private void push(Parent node) {
        backStack.push(current);
        current = node;
        scene.setRoot(node);
    }

    private void back() {
        if (!backStack.isEmpty()) {
            current = backStack.pop();
            scene.setRoot(current);
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}
