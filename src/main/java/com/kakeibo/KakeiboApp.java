package com.kakeibo;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

import java.io.IOException;

public class KakeiboApp extends Application {

    public static final String VERSION = "1.1.0";

    @Override
    public void start(Stage stage) throws IOException {
        DatabasePaths.ensureDataDirectory();

        FXMLLoader loader = new FXMLLoader(KakeiboApp.class.getResource("/fxml/MainView.fxml"));
        Parent root = loader.load();

        MainController controller = loader.getController();
        controller.setDatabasePath(DatabasePaths.databaseFile());
        controller.initializeAfterInject();

        Scene scene = new Scene(root, 1020, 720);
        scene.getStylesheets().add(KakeiboApp.class.getResource("/styles.css").toExternalForm());
        stage.setTitle("家計簿 — Kakeibo v" + VERSION);
        stage.setScene(scene);
        stage.setMinWidth(860);
        stage.setMinHeight(520);
        stage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
