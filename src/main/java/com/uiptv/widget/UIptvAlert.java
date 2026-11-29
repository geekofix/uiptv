package com.uiptv.widget;

import com.uiptv.ui.RootApplication;
import com.uiptv.util.I18n;
import javafx.geometry.NodeOrientation;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.stage.Modality;
import javafx.stage.Screen;

import java.util.Optional;

public class UIptvAlert {
    private UIptvAlert() {
    }

    public static ButtonType okButtonType() {
        return new ButtonType(I18n.tr("commonOk"), ButtonBar.ButtonData.OK_DONE);
    }

    public static ButtonType closeButtonType() {
        return new ButtonType(I18n.tr("commonClose"), ButtonBar.ButtonData.CANCEL_CLOSE);
    }

    private static final double ALERT_MAX_CONTENT_WIDTH = 540;
    private static final double ALERT_MAX_CONTENT_HEIGHT = 320;

    private static void constrainAlertContent(Alert alert) {
        DialogPane pane = alert.getDialogPane();
        if (!(pane.getContent() instanceof Label label)) {
            return;
        }
        label.setWrapText(true);
        label.setMaxWidth(ALERT_MAX_CONTENT_WIDTH);
        ScrollPane scrollPane = new ScrollPane(label);
        scrollPane.setFitToWidth(true);
        scrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scrollPane.setMaxWidth(ALERT_MAX_CONTENT_WIDTH);
        scrollPane.setMaxHeight(ALERT_MAX_CONTENT_HEIGHT);
        pane.setContent(scrollPane);
        javafx.geometry.Rectangle2D screenBounds = Screen.getPrimary().getVisualBounds();
        pane.setMaxWidth(Math.min(ALERT_MAX_CONTENT_WIDTH + 80, screenBounds.getWidth() * 0.9));
        pane.setMaxHeight(Math.min(ALERT_MAX_CONTENT_HEIGHT + 140, screenBounds.getHeight() * 0.9));
    }

    public static void showMessageAlert(String contents) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION, I18n.tr(contents), closeButtonType());
        alert.setTitle(I18n.tr("commonInfo"));
        alert.setHeaderText(null);
        alert.getDialogPane().setNodeOrientation(I18n.isCurrentLocaleRtl() ? NodeOrientation.RIGHT_TO_LEFT : NodeOrientation.LEFT_TO_RIGHT);
        alert.initModality(Modality.NONE);
        alert.getDialogPane().getStylesheets().add(RootApplication.getCurrentTheme());
        constrainAlertContent(alert);
        alert.showAndWait();
    }

    public static boolean showConfirmationAlert(String contents) {
        ButtonType okButton = okButtonType();
        ButtonType closeButton = closeButtonType();
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION, I18n.tr(contents), okButton, closeButton);
        alert.setTitle(I18n.tr("commonConfirm"));
        alert.setHeaderText(null);
        alert.getDialogPane().setNodeOrientation(I18n.isCurrentLocaleRtl() ? NodeOrientation.RIGHT_TO_LEFT : NodeOrientation.LEFT_TO_RIGHT);
        alert.initModality(Modality.NONE);
        alert.getDialogPane().getStylesheets().add(RootApplication.getCurrentTheme());
        constrainAlertContent(alert);
        Optional<ButtonType> result = alert.showAndWait();
        return result.isPresent() && result.get() == okButton;
    }

    public static void showMessage(String contents) {
        com.uiptv.util.AppLog.addInfoLog(UIptvAlert.class, contents);
    }

    public static void showMessageKey(String key, Object... args) {
        com.uiptv.util.AppLog.addInfoLog(UIptvAlert.class, I18n.trEnglish(key, args));
    }

    public static void showError(String contents) {
        showError(contents, null);
    }

    public static void showErrorKey(String key, Exception ex, Object... args) {
        com.uiptv.util.AppLog.addErrorLog(UIptvAlert.class, I18n.trEnglish(key, args));
        if (ex != null) {
            com.uiptv.util.AppLog.addErrorLog(UIptvAlert.class, ex.getMessage());
        }
    }

    public static void showErrorKey(String key, Object... args) {
        showErrorKey(key, null, args);
    }

    public static void showError(String contents, Exception ex) {
        if (ex != null) {
            com.uiptv.util.AppLog.addErrorLog(UIptvAlert.class, contents);
            com.uiptv.util.AppLog.addErrorLog(UIptvAlert.class, ex.getMessage());
        }
    }

    public static void showErrorAlert(String contents) {
        showErrorAlert(contents, null);
    }
    public static void showErrorAlert(String contents, Exception ex) {
        if (ex != null) {
            com.uiptv.util.AppLog.addErrorLog(UIptvAlert.class, ex.getMessage());
        }
        Alert alert = new Alert(Alert.AlertType.ERROR, I18n.tr(contents), closeButtonType());
        alert.setTitle(I18n.tr("commonError"));
        alert.setHeaderText(null);
        alert.getDialogPane().setNodeOrientation(I18n.isCurrentLocaleRtl() ? NodeOrientation.RIGHT_TO_LEFT : NodeOrientation.LEFT_TO_RIGHT);
        alert.initModality(Modality.NONE);
        alert.getDialogPane().getStylesheets().add(RootApplication.getCurrentTheme());
        constrainAlertContent(alert);
        alert.showAndWait();
    }
}
