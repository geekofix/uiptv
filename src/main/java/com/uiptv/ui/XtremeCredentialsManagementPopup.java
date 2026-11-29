package com.uiptv.ui;

import com.uiptv.model.Account;
import com.uiptv.model.AccountStatus;
import com.uiptv.ui.AccountInfoUiUtil;
import com.uiptv.util.AccountType;
import com.uiptv.util.HttpUtil;
import com.uiptv.util.I18n;
import com.uiptv.util.StringUtils;
import com.uiptv.util.XtremeCredentialsJson;
import com.uiptv.ui.XtremeParser;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.Separator;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import javafx.stage.Modality;
import javafx.stage.Stage;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

import static com.uiptv.widget.UIptvAlert.okButtonType;
import static com.uiptv.util.StringUtils.isBlank;
import static com.uiptv.util.StringUtils.isNotBlank;

public class XtremeCredentialsManagementPopup extends VBox {
    private static final int VERIFY_TIMEOUT_SECONDS = 10;
    private static final HttpUtil.RequestOptions VERIFY_REQUEST_OPTIONS =
            new HttpUtil.RequestOptions(true, true, VERIFY_TIMEOUT_SECONDS, VERIFY_TIMEOUT_SECONDS, VERIFY_TIMEOUT_SECONDS);

    private final Stage stage;
    private final Account baseAccount;
    private final ListView<CredentialItem> credentialListView = new ListView<>();
    private final TextField usernameField = new TextField();
    private final TextField passwordField = new TextField();
    private final Button addButton = new Button(I18n.tr("autoAdd"));
    private final Button updateButton = new Button(I18n.tr("commonSave"));
    private final Button removeButton = new Button(I18n.tr("autoRemoveSelected"));
    private final Button setDefaultButton = new Button(I18n.tr("autoSetAsDefault"));
    private final Button verifyInfoButton = new Button(I18n.tr("autoVerify"));
    private final Button saveButton = new Button(I18n.tr("autoSaveClose"));
    private final Button closeButton = new Button(I18n.tr("autoCancel"));
    private final CheckBox selectAllCheckBox = new CheckBox(I18n.tr("autoSelectAll"));

    private ObservableList<CredentialItem> credentialItems;
    private String defaultUsername;
    private final BiConsumer<List<XtremeCredentialsJson.Entry>, String> onSave;

    public XtremeCredentialsManagementPopup(Stage owner,
                                            Account baseAccount,
                                            List<XtremeCredentialsJson.Entry> initialEntries,
                                            String currentDefaultUsername,
                                            BiConsumer<List<XtremeCredentialsJson.Entry>, String> onSave) {
        this.baseAccount = baseAccount;
        this.defaultUsername = currentDefaultUsername;
        this.onSave = onSave;
        List<CredentialItem> items = new ArrayList<>();
        if (initialEntries != null) {
            for (XtremeCredentialsJson.Entry entry : initialEntries) {
                if (entry == null || isBlank(entry.username()) || isBlank(entry.password())) {
                    continue;
                }
                items.add(new CredentialItem(entry.username(), entry.password()));
                if (entry.isDefault()) {
                    defaultUsername = entry.username();
                }
            }
        }
        this.credentialItems = FXCollections.observableArrayList(items);
        stage = createStage(owner);
        configureLayout();
        configureSelectionHandling();
        configureListView();
        configureButtons();
        buildContent();
        updateActionButtons();
        stage.setScene(createScene(owner));
    }

    public void show() {
        stage.show();
    }

    private Stage createStage(Stage owner) {
        Stage popupStage = new Stage();
        popupStage.initOwner(owner);
        popupStage.initModality(Modality.APPLICATION_MODAL);
        popupStage.setTitle(I18n.tr("autoManageXtremeCredentials"));
        return popupStage;
    }

    private void configureLayout() {
        setPadding(new Insets(10));
        setSpacing(10);
    }

    private void configureSelectionHandling() {
        selectAllCheckBox.setOnAction(e -> {
            boolean selected = selectAllCheckBox.isSelected();
            for (CredentialItem item : credentialItems) {
                item.setSelected(selected);
            }
        });
        credentialListView.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal == null) {
                return;
            }
            usernameField.setText(newVal.getUsername());
            passwordField.setText(newVal.getPassword());
        });
    }

    private void configureListView() {
        credentialListView.setItems(credentialItems);
        credentialListView.setCellFactory(param -> new CredentialListCell());
        VBox.setVgrow(credentialListView, Priority.ALWAYS);
        usernameField.setPromptText(I18n.tr("manageUserNamePrompt"));
        passwordField.setPromptText(I18n.tr("managePasswordPrompt"));
        credentialItems.addListener((javafx.collections.ListChangeListener<CredentialItem>) change -> updateActionButtons());
    }

    private void configureButtons() {
        addButton.setOnAction(e -> addCredential());
        updateButton.setOnAction(e -> updateSelectedCredential());
        removeButton.setOnAction(e -> removeCredentials());
        setDefaultButton.setOnAction(e -> setDefaultCredential());
        verifyInfoButton.setOnAction(e -> verifyCredentialsInfo());
        saveButton.setOnAction(e -> saveAndClose());
        closeButton.setOnAction(e -> stage.close());
    }

    private void buildContent() {
        HBox actionBox = new HBox(10, removeButton, setDefaultButton, verifyInfoButton);
        HBox bottomBox = new HBox(10, saveButton, closeButton);
        bottomBox.setAlignment(Pos.CENTER_RIGHT);

        HBox inputRow = new HBox(10, usernameField, passwordField);
        HBox.setHgrow(usernameField, Priority.ALWAYS);
        HBox.setHgrow(passwordField, Priority.ALWAYS);

        HBox inputActions = new HBox(10, addButton, updateButton);

        getChildren().addAll(
                selectAllCheckBox,
                credentialListView,
                actionBox,
                new Separator(),
                new Label(I18n.tr("autoAddNew")),
                inputRow,
                inputActions,
                new Separator(),
                bottomBox
        );
    }

    private Scene createScene(Stage owner) {
        Scene scene = new Scene(this, 480, 520);
        I18n.applySceneOrientation(scene);
        if (owner != null && owner.getScene() != null) {
            scene.getStylesheets().addAll(owner.getScene().getStylesheets());
        }
        return scene;
    }

    private void addCredential() {
        String username = usernameField.getText();
        String password = passwordField.getText();
        if (isBlank(username) || isBlank(password)) {
            showAlert(I18n.tr("xtremeCredentialsUsernamePasswordRequired"));
            return;
        }
        boolean exists = credentialItems.stream().anyMatch(item ->
                username.equals(item.getUsername()) && password.equals(item.getPassword()));
        if (exists) {
            return;
        }
        CredentialItem added = new CredentialItem(username, password);
        credentialItems.add(added);
        if (isBlank(defaultUsername)) {
            defaultUsername = username;
            added.setDefault(true);
        }
        usernameField.clear();
        passwordField.clear();
        credentialListView.refresh();
        updateActionButtons();
    }

    private void updateSelectedCredential() {
        CredentialItem selected = credentialListView.getSelectionModel().getSelectedItem();
        if (selected == null) {
            showAlert(I18n.tr("xtremeCredentialsSelectEntryToUpdate"));
            return;
        }
        String username = usernameField.getText();
        String password = passwordField.getText();
        if (isBlank(username) || isBlank(password)) {
            showAlert(I18n.tr("xtremeCredentialsUsernamePasswordRequired"));
            return;
        }
        boolean duplicate = credentialItems.stream()
                .anyMatch(item -> item != selected && username.equals(item.getUsername()) && password.equals(item.getPassword()));
        if (duplicate) {
            return;
        }
        boolean wasDefault = selected.isDefault();
        selected.setUsername(username);
        selected.setPassword(password);
        if (wasDefault) {
            defaultUsername = username;
            credentialItems.forEach(item -> item.setDefault(item == selected));
        }
        credentialListView.refresh();
    }

    private void removeCredentials() {
        List<CredentialItem> selectedItems = credentialItems.stream().filter(CredentialItem::isSelected).toList();

        if (selectedItems.isEmpty()) {
            showAlert(I18n.tr("autoNoItemsSelectedForRemoval"));
            return;
        }

        if (selectedItems.size() == credentialItems.size()) {
            showAlert(I18n.tr("xtremeCredentialsCannotRemoveAll"));
            return;
        }

        boolean removingDefault = selectedItems.stream().anyMatch(CredentialItem::isDefault);
        credentialItems.removeAll(selectedItems);

        if (removingDefault) {
            CredentialItem first = credentialItems.isEmpty() ? null : credentialItems.getFirst();
            if (first != null) {
                first.setDefault(true);
                defaultUsername = first.getUsername();
            } else {
                defaultUsername = null;
            }
        }

        selectAllCheckBox.setSelected(false);
        credentialListView.refresh();
        updateActionButtons();
    }

    private void setDefaultCredential() {
        CredentialItem selected = credentialListView.getSelectionModel().getSelectedItem();
        if (selected == null) {
            showAlert(I18n.tr("xtremeCredentialsSelectEntryForDefault"));
            return;
        }
        credentialItems.forEach(item -> item.setDefault(item == selected));
        defaultUsername = selected.getUsername();
        credentialListView.refresh();
        updateActionButtons();
    }

    private void verifyCredentialsInfo() {
        if (baseAccount == null || baseAccount.getType() != AccountType.XTREME_API) {
            showAlert(I18n.tr("autoFailed"));
            return;
        }
        List<CredentialItem> targets = credentialItems.stream().filter(CredentialItem::isSelected).toList();
        if (targets.isEmpty()) {
            targets = credentialItems;
        }
        if (targets.isEmpty()) {
            return;
        }
        verifyInfoButton.setDisable(true);
        final List<CredentialItem> finalTargets = new ArrayList<>(targets);
        new Thread(() -> {
            try {
                for (CredentialItem item : finalTargets) {
                    AccountInfoHolder info = fetchCredentialInfo(item);
                    updateCredentialItemInfo(item, info);
                }
            } finally {
                javafx.application.Platform.runLater(() -> {
                    verifyInfoButton.setDisable(false);
                    credentialListView.refresh();
                });
            }
        }).start();
    }

    private AccountInfoHolder fetchCredentialInfo(CredentialItem item) {
        try {
            Account probe = new Account(
                    baseAccount.getAccountName(),
                    item.getUsername(),
                    item.getPassword(),
                    baseAccount.getUrl(),
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    AccountType.XTREME_API,
                    null,
                    baseAccount.getUrl(),
                    false
            );
            JSONObject userInfo = XtremeParser.fetchUserInfo(probe, VERIFY_REQUEST_OPTIONS);
            return new AccountInfoHolder(userInfo);
        } catch (Exception _) {
            return new AccountInfoHolder(null);
        }
    }

    private void updateCredentialItemInfo(CredentialItem item, AccountInfoHolder info) {
        String statusText = info.statusDisplay();
        String expireText = AccountInfoUiUtil.formatDate(info.expireDate());
        AccountInfoUiUtil.ExpiryState expiryState = AccountInfoUiUtil.resolveExpiryState(info.expireDate());
        AccountInfoUiUtil.StatusState statusState = AccountInfoUiUtil.resolveStatusState(statusText);
        javafx.application.Platform.runLater(() -> {
            item.setStatusText(statusText);
            item.setExpiryText(expireText);
            item.setStatusState(statusState);
            item.setExpiryState(expiryState);
        });
    }

    private void updateActionButtons() {
        boolean singleOrLess = credentialItems.size() <= 1;
        removeButton.setDisable(singleOrLess);
        setDefaultButton.setDisable(singleOrLess);
        selectAllCheckBox.setDisable(singleOrLess);
    }

    private void saveAndClose() {
        if (onSave != null) {
            CredentialItem defaultItem = credentialItems.stream().filter(CredentialItem::isDefault).findFirst().orElse(null);
            if (defaultItem == null && !credentialItems.isEmpty()) {
                defaultItem = credentialItems.getFirst();
            }
            final CredentialItem finalDefaultItem = defaultItem;
            List<XtremeCredentialsJson.Entry> entries = credentialItems.stream()
                    .map(item -> new XtremeCredentialsJson.Entry(item.getUsername(), item.getPassword(),
                            item == finalDefaultItem))
                    .toList();
            onSave.accept(entries, finalDefaultItem != null ? finalDefaultItem.getUsername() : null);
        }
        stage.close();
    }

    private void showAlert(String message) {
        Alert alert = new Alert(Alert.AlertType.WARNING, message, okButtonType());
        alert.initOwner(stage);
        alert.showAndWait();
    }

    private record AccountInfoHolder(JSONObject userInfo) {
        private String expireDate() {
            String raw = userInfo != null ? userInfo.optString("exp_date", "") : "";
            return StringUtils.isBlank(raw) || "null".equals(raw) || "0".equals(raw) ? "" : raw;
        }

        private String statusDisplay() {
            if (userInfo == null) {
                return "";
            }
            if ("0".equals(userInfo.optString("auth"))) {
                return "Expired";
            }
            String rawStatus = userInfo.optString("status", "");
            if (isNotBlank(rawStatus) && !"null".equals(rawStatus)) {
                AccountStatus parsed = AccountStatus.fromValue(rawStatus);
                return parsed != null ? parsed.toDisplay() : rawStatus;
            }
            return "Active";
        }
    }

    private static class CredentialItem {
        private final StringProperty username = new SimpleStringProperty();
        private final StringProperty password = new SimpleStringProperty();
        private final BooleanProperty selected = new SimpleBooleanProperty(false);
        private final BooleanProperty isDefault = new SimpleBooleanProperty(false);
        private final StringProperty statusText = new SimpleStringProperty("");
        private final StringProperty expiryText = new SimpleStringProperty("");
        private final ObjectProperty<AccountInfoUiUtil.StatusState> statusState =
                new SimpleObjectProperty<>(AccountInfoUiUtil.StatusState.UNKNOWN);
        private final ObjectProperty<AccountInfoUiUtil.ExpiryState> expiryState =
                new SimpleObjectProperty<>(AccountInfoUiUtil.ExpiryState.UNKNOWN);

        CredentialItem(String username, String password) {
            this.username.set(username);
            this.password.set(password);
        }

        public String getUsername() {
            return username.get();
        }

        public void setUsername(String username) {
            this.username.set(username);
        }

        public String getPassword() {
            return password.get();
        }

        public void setPassword(String password) {
            this.password.set(password);
        }

        public boolean isSelected() {
            return selected.get();
        }

        public BooleanProperty selectedProperty() {
            return selected;
        }

        public void setSelected(boolean selected) {
            this.selected.set(selected);
        }

        public boolean isDefault() {
            return isDefault.get();
        }

        public void setDefault(boolean isDefault) {
            this.isDefault.set(isDefault);
        }

        public String getStatusText() {
            return statusText.get();
        }

        public void setStatusText(String statusText) {
            this.statusText.set(statusText);
        }

        public String getExpiryText() {
            return expiryText.get();
        }

        public void setExpiryText(String expiryText) {
            this.expiryText.set(expiryText);
        }

        public AccountInfoUiUtil.StatusState getStatusState() {
            return statusState.get();
        }

        public void setStatusState(AccountInfoUiUtil.StatusState statusState) {
            this.statusState.set(statusState);
        }

        public AccountInfoUiUtil.ExpiryState getExpiryState() {
            return expiryState.get();
        }

        public void setExpiryState(AccountInfoUiUtil.ExpiryState expiryState) {
            this.expiryState.set(expiryState);
        }
    }

    private class CredentialListCell extends ListCell<CredentialItem> {
        private final CheckBox checkBox = new CheckBox();
        private final TextFlow textFlow = new TextFlow();
        private final Region statusIndicator = new Region();
        private final Region expiryIndicator = new Region();
        private final Label statusLabel = new Label();
        private final Label expiryLabel = new Label();
        private BooleanProperty currentBoundProperty;

        @Override
        protected void updateItem(CredentialItem item, boolean empty) {
            super.updateItem(item, empty);
            unbindCurrentProperty();
            if (empty || item == null) {
                setGraphic(null);
                setText(null);
                return;
            }
            bindSelection(item);
            setGraphic(buildGraphic(item));
        }

        private void unbindCurrentProperty() {
            if (currentBoundProperty != null) {
                checkBox.selectedProperty().unbindBidirectional(currentBoundProperty);
                currentBoundProperty = null;
            }
        }

        private void bindSelection(CredentialItem item) {
            currentBoundProperty = item.selectedProperty();
            checkBox.selectedProperty().bindBidirectional(currentBoundProperty);
        }

        private HBox buildGraphic(CredentialItem item) {
            textFlow.getChildren().setAll(new Text(item.getUsername() + ":" + item.getPassword()));
            if (item.isDefault()) {
                textFlow.getChildren().addAll(new Text(" ("), defaultTextNode(), new Text(")"));
            }

            statusIndicator.setMinSize(8, 8);
            statusIndicator.setPrefSize(8, 8);
            statusIndicator.setMaxSize(8, 8);
            statusIndicator.setStyle("-fx-background-radius: 6px;");

            expiryIndicator.setMinSize(8, 8);
            expiryIndicator.setPrefSize(8, 8);
            expiryIndicator.setMaxSize(8, 8);
            expiryIndicator.setStyle("-fx-background-radius: 6px;");

            statusLabel.setText(item.getStatusText());
            expiryLabel.setText(item.getExpiryText());

            applyStatusIndicator(item.getStatusState());
            applyExpiryIndicator(item.getExpiryState());

            HBox statusBox = new HBox(6, statusIndicator, statusLabel);
            statusBox.setAlignment(Pos.CENTER_LEFT);
            HBox expiryBox = new HBox(6, expiryIndicator, expiryLabel);
            expiryBox.setAlignment(Pos.CENTER_LEFT);
            VBox infoBox = new VBox(2, statusBox, expiryBox);

            boolean hasStatus = isNotBlank(item.getStatusText());
            boolean hasExpiry = isNotBlank(item.getExpiryText());
            statusBox.setVisible(hasStatus);
            statusBox.setManaged(hasStatus);
            expiryBox.setVisible(hasExpiry);
            expiryBox.setManaged(hasExpiry);
            infoBox.setVisible(hasStatus || hasExpiry);
            infoBox.setManaged(hasStatus || hasExpiry);

            HBox topRow = new HBox(10, checkBox, textFlow);
            topRow.setAlignment(Pos.CENTER_LEFT);
            VBox container = new VBox(4, topRow, infoBox);
            return new HBox(container);
        }

        private void applyStatusIndicator(AccountInfoUiUtil.StatusState state) {
            String color = AccountInfoUiUtil.colorForStatus(state);
            boolean visible = state != AccountInfoUiUtil.StatusState.UNKNOWN;
            AccountInfoUiUtil.applyIndicator(statusIndicator, color, visible);
        }

        private void applyExpiryIndicator(AccountInfoUiUtil.ExpiryState state) {
            String color = AccountInfoUiUtil.colorForExpiry(state);
            boolean visible = state != AccountInfoUiUtil.ExpiryState.UNKNOWN;
            AccountInfoUiUtil.applyIndicator(expiryIndicator, color, visible);
        }

        private Text defaultTextNode() {
            Text defaultText = new Text("Default");
            defaultText.getStyleClass().add("default-text");
            return defaultText;
        }
    }

    void setInputForTest(String username, String password) {
        usernameField.setText(username);
        passwordField.setText(password);
    }

    void addCredentialForTest() {
        addCredential();
    }

    void selectIndexForTest(int index) {
        credentialListView.getSelectionModel().select(index);
    }

    void updateSelectedForTest() {
        updateSelectedCredential();
    }

    void setItemSelectedForTest(int index, boolean selected) {
        if (index < 0 || index >= credentialItems.size()) {
            return;
        }
        credentialItems.get(index).setSelected(selected);
    }

    void selectAllForTest(boolean selected) {
        selectAllCheckBox.setSelected(selected);
        selectAllCheckBox.fire();
    }

    void removeSelectedForTest() {
        removeCredentials();
    }

    void setDefaultForTest() {
        setDefaultCredential();
    }

    boolean isDeleteDisabledForTest() {
        return removeButton.isDisable();
    }

    boolean isDefaultDisabledForTest() {
        return setDefaultButton.isDisable();
    }

    int itemCountForTest() {
        return credentialItems.size();
    }

    String defaultUsernameForTest() {
        return defaultUsername;
    }

    List<XtremeCredentialsJson.Entry> entriesForTest() {
        CredentialItem defaultItem = credentialItems.stream().filter(CredentialItem::isDefault).findFirst().orElse(null);
        return credentialItems.stream()
                .map(item -> new XtremeCredentialsJson.Entry(item.getUsername(), item.getPassword(),
                        item == defaultItem))
                .toList();
    }
}
