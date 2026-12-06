package com.uiptv.ui;

import com.uiptv.api.Callback;
import com.uiptv.model.Account;
import com.uiptv.model.Category;
import com.uiptv.service.AccountChangeListener;
import com.uiptv.service.AccountResolver;
import com.uiptv.service.AccountService;
import com.uiptv.service.AccountVerificationService;
import com.uiptv.service.CacheService;
import com.uiptv.service.CacheServiceImpl;
import com.uiptv.service.CategoryService;
import com.uiptv.service.ConfigurationService;
import com.uiptv.service.LastImportRegistry;
import com.uiptv.util.I18n;
import com.uiptv.widget.AutoGrowPaneVBox;
import com.uiptv.widget.SearchableFilterableTableView;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.SVGPath;
import javafx.stage.Stage;
import lombok.Setter;

import java.net.URI;
import java.util.*;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

import static com.uiptv.model.Account.AccountAction.itv;
import static com.uiptv.model.Account.CACHE_SUPPORTED;
import static com.uiptv.model.Account.VOD_AND_SERIES_SUPPORTED;
import static com.uiptv.widget.UIptvAlert.showConfirmationAlert;
import static com.uiptv.widget.UIptvAlert.showErrorAlert;
import static com.uiptv.widget.UIptvAlert.showMessageAlert;

public class AccountListUI extends HBox {
    private static final String MULTI_SELECTION_DISABLED_KEY = "autoThisActionIsDisabledForMultipleSelections";
    private static final Comparator<AccountItem> ACCOUNT_NAME_COMPARATOR =
            Comparator.comparing(AccountItem::getAccountName, String.CASE_INSENSITIVE_ORDER)
                    .thenComparing(AccountItem::getAccountName);
    private final TableColumn<AccountItem, String> accountName = new TableColumn<>(I18n.tr("accountListTitle"));
    private final AccountResolver accountResolver = new AccountResolver();
    private final boolean embeddedMode;
    private final VBox listView = new VBox(5);
    private final VBox detailView = new VBox(8);
    private final HBox navHeader = new HBox(6);
    private final Button backButton = createBackButton();
    private final Button homeButton = createHomeButton();
    private final VBox detailContent = new VBox();
    private final Button newAccountButton = new Button(I18n.tr("autoAdd"));
    private final Deque<Node> viewStack = new ArrayDeque<>();
    private final VBox embeddedContainer = new VBox();
    SearchableFilterableTableView table = new SearchableFilterableTableView();
    AccountService accountService = AccountService.getInstance();
    @Setter
    private ManageAccountUI manageAccountUI;
    private Node currentContent;
    private Callback<Object> onEditCallback;
    private Callback<Object> onExplicitEditCallback;
    private Callback<Object> onDeleteCallback;
    private boolean isPromptShowing = false;
    private final ObservableList<AccountItem> masterAccountItems = FXCollections.observableArrayList();
    private final TabPane pinTabs = new TabPane();
    private final Tab allAccountsTab = new Tab(I18n.tr("commonAll"));
    private final Tab[] pinnedAccountsTabs = new Tab[AccountResolver.PIN_SVG_HEAD_FILLS.length + 1];
    private final Tab lastImportTab = new Tab();
    private final AccountSortMode[] accountSortModes = new AccountSortMode[AccountResolver.PIN_SVG_HEAD_FILLS.length + 2];
    private final AccountChangeListener accountChangeListener = revision -> Platform.runLater(this::refreshIfAttached);

    public AccountListUI() { // Removed MediaPlayer argument
        this(ConfigurationService.getInstance().read().isEmbeddedPlayer());
    }

    public AccountListUI(boolean embeddedMode) {
        this.embeddedMode = embeddedMode;
        initWidgets();
        // Don't load accounts on startup - load lazily when visible
        registerVisibilityListener();
    }

    private void registerVisibilityListener() {
        // Load data only when tab becomes visible
        sceneProperty().addListener((_, _, newScene) -> {
            if (newScene != null) {
                accountService.addChangeListener(accountChangeListener);
                refresh();
            } else {
                accountService.removeChangeListener(accountChangeListener);
            }
        });
    }

    private void refreshIfAttached() {
        if (getScene() != null) {
            refresh();
        }
    }

    public void addUpdateCallbackHandler(Callback<Object> onEditCallback) {
        this.onEditCallback = onEditCallback;
    }

    public void addExplicitEditCallbackHandler(Callback<Object> onExplicitEditCallback) {
        this.onExplicitEditCallback = onExplicitEditCallback;
    }

    public void addDeleteCallbackHandler(Callback<Object> onDeleteCallback) {
        this.onDeleteCallback = onDeleteCallback;
    }

    private final Map<String, AccountInfoUiUtil.ExpiryState> expiryStateByAccountId = new HashMap<>();
    private final Map<String, String> expiryDateByAccountId = new HashMap<>();
    private static final String EXPIRY_WARNING_TEXT_COLOR = "#f9a825";
    private static final String EXPIRY_EXPIRED_TEXT_COLOR = "#ef5350";

    public void refresh() {
        List<AccountItem> catList = new ArrayList<>();

        List<AccountResolver.AccountRow> resolved = accountResolver.resolveAccounts();
        for (int index = 0; index < resolved.size(); index++) {
            AccountResolver.AccountRow account = resolved.get(index);
            catList.add(new AccountItem(
                    new SimpleStringProperty(account.getAccountName()),
                    new SimpleStringProperty(account.getDbId()),
                    new SimpleStringProperty(account.getType()),
                    account.isPinToTop(),
                    account.getPinLevel(),
                    index
            ));
        }
        masterAccountItems.setAll(catList);
        refreshExpiryIndicators(catList);
        applyAccountOrdering();
    }

    private void refreshExpiryIndicators(List<AccountItem> items) {
        expiryStateByAccountId.clear();
        expiryDateByAccountId.clear();
        for (AccountItem item : items) {
            com.uiptv.model.AccountInfo info = com.uiptv.service.AccountInfoService.getInstance().getByAccountId(item.getAccountId());
            if (info == null) {
                continue;
            }
            item.applyInfoCounts(info);
            String rawExpire = info.getExpireDate();
            if (rawExpire == null || rawExpire.isBlank() || rawExpire.startsWith("0000-00-00")) {
                continue;
            }
            AccountInfoUiUtil.ParsedDate parsed = AccountInfoUiUtil.parseDateValue(rawExpire);
            if (parsed.instant() == null) {
                continue;
            }
            expiryStateByAccountId.put(item.getAccountId(), AccountInfoUiUtil.resolveExpiryState(parsed.instant()));
            expiryDateByAccountId.put(item.getAccountId(), AccountInfoUiUtil.formatDate(rawExpire));
        }
    }

    private int activePinLevel() {
        for (int i = 0; i < pinnedAccountsTabs.length; i++) {
            if (pinnedAccountsTabs[i] != null && pinnedAccountsTabs[i] == pinTabs.getSelectionModel().getSelectedItem()) {
                return i + 1;
            }
        }
        return 0;
    }

    private AccountSortMode activeSortMode() {
        int sortIndex = activePinLevel();
        AccountSortMode mode = accountSortModes[sortIndex];
        return mode != null ? mode : AccountSortMode.ASCENDING;
    }

    private void initWidgets() {
        setSpacing(5);
        setPadding(new Insets(5));
        setFillHeight(true);
        table.setEditable(true);
        table.getColumns().add(accountName);
        accountName.setVisible(true);
        accountName.setSortType(TableColumn.SortType.ASCENDING);
        accountName.setSortable(false);
        accountName.setCellValueFactory(cellData -> cellData.getValue().accountNameProperty());
        accountName.setCellFactory(_ -> createAccountNameCell());
        installAccountHeaderSortHandler();
        setupPinTabs();
        HBox sceneBox = new HBox(5, table.getTextField(), table.getMenuButton(), newAccountButton);
        sceneBox.setAlignment(Pos.CENTER_LEFT);
        sceneBox.setMaxHeight(25);
        HBox.setHgrow(table.getTextField(), Priority.ALWAYS);
        table.getTextField().setMinWidth(120);
        table.getTextField().setMaxWidth(Double.MAX_VALUE);
        newAccountButton.setManaged(embeddedMode);
        newAccountButton.setVisible(embeddedMode);
        AutoGrowPaneVBox contentBox = new AutoGrowPaneVBox(5, sceneBox, table);
        VBox.setVgrow(contentBox, Priority.ALWAYS);
        listView.getChildren().setAll(pinTabs, contentBox);
        if (embeddedMode) {
            initDetailView();
            embeddedContainer.getChildren().setAll(navHeader, listView);
            showAccountListView();
        } else {
            getChildren().setAll(listView);
        }
        table.setMaxHeight(Double.MAX_VALUE);
        VBox.setVgrow(table, Priority.ALWAYS);
        setMaxHeight(Double.MAX_VALUE);
        setMinHeight(0);
        HBox.setHgrow(listView, Priority.ALWAYS);
        listView.setMaxHeight(Double.MAX_VALUE);
        listView.setMinHeight(0);
        detailView.setMaxHeight(Double.MAX_VALUE);
        detailView.setMinHeight(0);
        configureNewAccountButton();
        addAccountClickHandler();
        table.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        registerSceneCleanupListener();
    }

    private void configureNewAccountButton() {
        newAccountButton.setMinWidth(64);
        newAccountButton.setPrefWidth(64);
        newAccountButton.setMaxWidth(Region.USE_COMPUTED_SIZE);
        newAccountButton.setMinHeight(Region.USE_COMPUTED_SIZE);
        newAccountButton.setPrefHeight(Region.USE_COMPUTED_SIZE);
        newAccountButton.setPadding(new Insets(6, 12, 6, 12));
        newAccountButton.setTooltip(new Tooltip(I18n.tr("autoNewAccount")));
        newAccountButton.setOnAction(_ -> {
            if (!embeddedMode) {
                return;
            }
            if (manageAccountUI == null) {
                showErrorAlert(I18n.tr("autoManageAccountUIIsNotAvailable"));
                return;
            }
            manageAccountUI.clearAll();
            showDetailView(manageAccountUI);
        });
    }

    private void initDetailView() {
        backButton.setOnAction(_ -> showPreviousView());
        homeButton.setOnAction(_ -> showAccountListView());
        navHeader.setPadding(new Insets(0, 8, 6, 8));
        navHeader.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        navHeader.getChildren().setAll(backButton, homeButton);
        detailContent.setSpacing(5);
        detailContent.setPadding(new Insets(5, 0, 0, 0));
        VBox.setVgrow(detailContent, Priority.ALWAYS);
        detailView.getChildren().setAll(detailContent);
    }

    private Button createBackButton() {
        Button button = new Button(I18n.tr("autoBack"));
        button.setFocusTraversable(false);
        return button;
    }

    private Button createHomeButton() {
        Button button = new Button();
        button.getStyleClass().add("nav-back-button");
        button.setFocusTraversable(false);
        button.setTooltip(new Tooltip(I18n.tr("autoHome")));
        SVGPath icon = new SVGPath();
        icon.setContent("M4 10 L12 4 L20 10 V20 H14 V13 H10 V20 H4 Z");
        icon.setScaleX(1.25);
        icon.setScaleY(1.25);
        icon.getStyleClass().add("nav-back-icon");
        button.setGraphic(icon);
        return button;
    }

    public void showAccountListView() {
        if (!embeddedMode) {
            return;
        }
        viewStack.clear();
        setCurrentContent(listView);
        updateNavButtons();
        if (embeddedContainer.getChildren().isEmpty()) {
            embeddedContainer.getChildren().setAll(navHeader, listView);
        } else {
            embeddedContainer.getChildren().setAll(navHeader, currentContent);
        }
        getChildren().setAll(embeddedContainer);
    }

    private void showDetailView(Node content) {
        if (!embeddedMode) {
            return;
        }
        detailContent.getChildren().setAll(content);
        VBox.setVgrow(content, Priority.ALWAYS);
        if (currentContent != null) {
            viewStack.push(currentContent);
        }
        setCurrentContent(detailView);
        updateNavButtons();
        embeddedContainer.getChildren().setAll(navHeader, currentContent);
        getChildren().setAll(embeddedContainer);
    }

    private void showDetailViewNonEmbedded(Node content) {
        HBox sceneBox = new HBox(5, table.getTextField(), table.getMenuButton(), newAccountButton);
        sceneBox.setMaxHeight(25);
        AutoGrowPaneVBox listContainer = new AutoGrowPaneVBox(5, sceneBox, table);
        VBox.setVgrow(listContainer, Priority.ALWAYS);
        VBox listBox = new VBox(5, pinTabs, listContainer);
        VBox.setVgrow(listBox, Priority.ALWAYS);
        HBox.setHgrow(listBox, Priority.ALWAYS);
        HBox.setHgrow(content, Priority.ALWAYS);
        getChildren().setAll(listBox, content);
    }

    private void setCurrentContent(Node content) {
        currentContent = content;
        VBox.setVgrow(content, Priority.ALWAYS);
    }

    private void showPreviousView() {
        if (!embeddedMode) {
            return;
        }
        if (!detailContent.getChildren().isEmpty()) {
            Node content = detailContent.getChildren().getFirst();
            if (content instanceof CategoryListUI categoryListUI && categoryListUI.navigateBackEmbedded()) {
                return;
            }
        }
        if (viewStack.isEmpty()) {
            return;
        }
        Node prev = viewStack.pop();
        setCurrentContent(prev);
        updateNavButtons();
        embeddedContainer.getChildren().setAll(navHeader, currentContent);
        getChildren().setAll(embeddedContainer);
    }

    private void updateNavButtons() {
        backButton.setDisable(viewStack.isEmpty());
        homeButton.setDisable(false);
    }

    private TableCell<AccountItem, String> createAccountNameCell() {
        return new TableCell<>() {
            private final HBox graphic = new HBox(6);
            private final SVGPath pinStem = new SVGPath();
            private final SVGPath pinHead = new SVGPath();
            private final Group pinIcon = new Group(pinStem, pinHead);
            private final StackPane pinIconWrapper = new StackPane(pinIcon);
            private final Label clockGlyph = new Label(AccountResolver.EXPIRY_CLOCK_GLYPH);
            private final Label nameLabel = new Label();
            private final Pane spacer = new Pane();

            {
                pinStem.setContent(AccountResolver.PIN_SVG_STEM_PATH);
                pinStem.setFill(Color.web(AccountResolver.PIN_SVG_STEM_FILL));
                pinHead.setContent(AccountResolver.PIN_SVG_HEAD_PATH);
                pinHead.setFill(Color.web(AccountResolver.PIN_SVG_HEAD_FILL));
                pinIcon.setScaleX(AccountResolver.PIN_SVG_SCALE);
                pinIcon.setScaleY(AccountResolver.PIN_SVG_SCALE);
                pinIconWrapper.setPrefSize(24, 24);
                pinIconWrapper.setMinSize(24, 24);
                pinIconWrapper.setMaxSize(24, 24);
                pinIconWrapper.setVisible(false);
                pinIconWrapper.setManaged(false);
                clockGlyph.setVisible(false);
                clockGlyph.setManaged(false);
                clockGlyph.setStyle("-fx-text-fill: " + AccountResolver.EXPIRY_PIN_FILL + ";");

                HBox.setHgrow(spacer, Priority.ALWAYS);
                graphic.setAlignment(Pos.CENTER_LEFT);
                graphic.getChildren().addAll(pinIconWrapper, clockGlyph, nameLabel, spacer);
            }

            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);

                if (empty || item == null) {
                    setText(null);
                    setGraphic(null);
                    return;
                }

                AccountItem accountItem = getIndex() >= 0 && getIndex() < getTableView().getItems().size()
                        ? getTableView().getItems().get(getIndex())
                        : null;

                if (accountItem == null) {
                    setText(null);
                    setGraphic(null);
                    return;
                }

                nameLabel.setText(item);
                int pinLevel = accountItem.getPinLevel();
                boolean pinned = pinLevel > 0 || accountItem.isPinToTop();
                boolean expiryPinned = pinLevel == AccountResolver.EXPIRY_PIN_LEVEL;
                pinHead.setFill(Color.web(AccountResolver.pinHeadFillForLevel(pinLevel)));
                pinIconWrapper.setVisible(pinned && !expiryPinned);
                pinIconWrapper.setManaged(pinned && !expiryPinned);
                clockGlyph.setVisible(expiryPinned);
                clockGlyph.setManaged(expiryPinned);
                AccountInfoUiUtil.ExpiryState expiryState = expiryStateByAccountId.get(accountItem.getAccountId());
                if (expiryState == AccountInfoUiUtil.ExpiryState.WARNING || expiryState == AccountInfoUiUtil.ExpiryState.EXPIRED) {
                    nameLabel.setTextFill(Color.web(expiryState == AccountInfoUiUtil.ExpiryState.WARNING
                            ? EXPIRY_WARNING_TEXT_COLOR
                            : EXPIRY_EXPIRED_TEXT_COLOR));
                    String expireDate = expiryDateByAccountId.get(accountItem.getAccountId());
                    nameLabel.setTooltip(new Tooltip(I18n.tr("manageAccountInfoExpireDate") + ": " + expireDate));
                } else {
                    nameLabel.setTextFill(null);
                    nameLabel.setTooltip(null);
                }
                setText(null);
                setGraphic(graphic);
            }
        };
    }

    private void registerSceneCleanupListener() {
        sceneProperty().addListener((_, _, newScene) -> {
            if (newScene == null) {
                // Clear all children to allow garbage collection of CategoryListUI
                getChildren().clear();
                table.getItems().clear();
                masterAccountItems.clear();
            }
        });
    }

    private void applyAccountOrdering() {
        int pinLevel = activePinLevel();
        List<AccountItem> orderedItems = new ArrayList<>(masterAccountItems);
        if (pinTabs.getSelectionModel().getSelectedItem() == lastImportTab) {
            orderedItems = orderedItems.stream()
                    .filter(item -> LastImportRegistry.contains(item.getAccountId()))
                    .collect(Collectors.toList());
        } else if (pinLevel > 0) {
            orderedItems = orderedItems.stream()
                    .filter(item -> item.getPinLevel() == pinLevel)
                    .collect(Collectors.toList());
        }
        switch (activeSortMode()) {
            case DEFAULT -> orderedItems.sort(Comparator.comparingInt(AccountItem::getPinLevel).reversed()
                    .thenComparingInt(AccountItem::getOriginalOrder));
            case DESCENDING -> orderedItems.sort(ACCOUNT_NAME_COMPARATOR.reversed());
            default -> orderedItems.sort(ACCOUNT_NAME_COMPARATOR);
        }
        table.setItems(FXCollections.observableArrayList(orderedItems));
        table.filterByAccountType();
    }

    private void setupPinTabs() {
        pinTabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        pinTabs.setPrefHeight(36);
        pinTabs.setMinHeight(36);
        pinTabs.setMaxHeight(36);
        pinTabs.setTabMinHeight(28);
        pinTabs.setTabMaxHeight(28);
        allAccountsTab.setClosable(false);
        allAccountsTab.setUserData(0);
        List<Tab> tabs = new ArrayList<>();
        tabs.add(allAccountsTab);
        for (int i = 0; i < AccountResolver.PIN_SVG_HEAD_FILLS.length; i++) {
            Tab tab = new Tab(String.valueOf(i + 1));
            tab.setClosable(false);
            tab.setUserData(i + 1);
            pinnedAccountsTabs[i] = tab;
            tabs.add(tab);
        }
        Tab expiryTab = new Tab(AccountResolver.EXPIRY_CLOCK_GLYPH);
        expiryTab.setClosable(false);
        expiryTab.setUserData(AccountResolver.EXPIRY_PIN_LEVEL);
        pinnedAccountsTabs[AccountResolver.PIN_SVG_HEAD_FILLS.length] = expiryTab;
        tabs.add(expiryTab);
        lastImportTab.setText(AccountResolver.LAST_IMPORT_GLYPH);
        lastImportTab.setClosable(false);
        lastImportTab.setTooltip(new Tooltip(I18n.tr("accountListLastImportTab")));
        tabs.add(lastImportTab);
        pinTabs.getTabs().setAll(tabs);
        pinTabs.getSelectionModel().selectFirst();
        pinTabs.getSelectionModel().selectedItemProperty().addListener((_, _, selectedTab) -> {
            if (selectedTab != null) {
                applyAccountOrdering();
            }
        });
    }

    private void installAccountHeaderSortHandler() {
        table.skinProperty().addListener((_, _, newSkin) -> {
            if (newSkin != null) {
                Platform.runLater(this::bindAccountHeaderClickHandler);
            }
        });
        Platform.runLater(this::bindAccountHeaderClickHandler);
    }

    private void bindAccountHeaderClickHandler() {
        for (Node header : table.lookupAll(".column-header")) {
            if (Boolean.TRUE.equals(header.getProperties().get("account-sort-bound"))) {
                continue;
            }
            Node labelNode = header.lookup(".label");
            if (labelNode instanceof Labeled labeled && Objects.equals(labeled.getText(), accountName.getText())) {
                header.addEventFilter(MouseEvent.MOUSE_CLICKED, this::handleAccountHeaderClick);
                header.getProperties().put("account-sort-bound", true);
            }
        }
    }

    private void handleAccountHeaderClick(MouseEvent event) {
        if (event.getButton() != MouseButton.PRIMARY || event.getClickCount() != 1) {
            return;
        }
        int sortIndex = activePinLevel();
        AccountSortMode sortMode = activeSortMode();
        accountSortModes[sortIndex] = switch (sortMode) {
            case DEFAULT -> AccountSortMode.ASCENDING;
            case ASCENDING -> AccountSortMode.DESCENDING;
            case DESCENDING -> AccountSortMode.DEFAULT;
        };
        accountName.setSortType(accountSortModes[sortIndex] == AccountSortMode.DESCENDING
                ? TableColumn.SortType.DESCENDING
                : TableColumn.SortType.ASCENDING);
        applyAccountOrdering();
        event.consume();
    }

    private void addAccountClickHandler() {
        table.setOnKeyReleased(this::handleAccountKeyReleased);
        table.setRowFactory(_ -> {
            TableRow<AccountItem> row = new TableRow<>();
            row.setOnMouseClicked(event -> handleAccountRowClick(row, event));
            addRightClickContextMenu(row);
            return row;
        });
    }

    private void handleAccountKeyReleased(javafx.scene.input.KeyEvent event) {
        AccountItem focusedItem = table.getFocusModel().getFocusedItem();
        openFocusedAccountForEditing(focusedItem);
        if (event.getCode() == KeyCode.DELETE) {
            handleDeleteAccounts();
            return;
        }
        if (event.getCode() == KeyCode.ENTER) {
            handleEnterKey(event, focusedItem);
        }
    }

    private void openFocusedAccountForEditing(AccountItem focusedItem) {
        if (!embeddedMode && focusedItem != null && onEditCallback != null) {
            onEditCallback.call(accountService.getById(focusedItem.accountId.get()));
        }
    }

    private void handleEnterKey(javafx.scene.input.KeyEvent event, AccountItem focusedItem) {
        if (isPromptShowing) {
            event.consume();
            isPromptShowing = false;
            return;
        }
        retrieveThreadedAccountCategories(focusedItem, itv);
    }

    private void handleAccountRowClick(TableRow<AccountItem> row, javafx.scene.input.MouseEvent event) {
        if (row.isEmpty() || event.getButton() != MouseButton.PRIMARY) {
            return;
        }
        if (!embeddedMode && event.getClickCount() == 1) {
            openManageAccount(row.getItem());
            return;
        }
        if (event.getClickCount() == 2) {
            retrieveThreadedAccountCategories(row.getItem(), itv);
        }
    }

    private void addRightClickContextMenu(TableRow<AccountItem> row) {
        final ContextMenu rowMenu = new ContextMenu();
        I18n.preparePopupControl(rowMenu, row);
        rowMenu.setHideOnEscape(true);
        rowMenu.setAutoHide(true);

        MenuItem editAccount = new MenuItem(I18n.tr("autoEditManageAccount"));
        editAccount.setOnAction(_ -> runSingleSelectionAction(() -> openManageAccount(row.getItem(), true)));

        MenuItem itv = new MenuItem(I18n.tr("autoTvChannels"));
        itv.setOnAction(_ -> runSingleSelectionAction(() -> retrieveThreadedAccountCategories(row.getItem(), Account.AccountAction.itv)));

        MenuItem vod = new MenuItem(I18n.tr("autoVod"));
        vod.setOnAction(_ -> runSingleSelectionAction(() -> retrieveThreadedAccountCategories(row.getItem(), Account.AccountAction.vod)));

        MenuItem series = new MenuItem(I18n.tr("autoSeries"));
        series.setOnAction(_ -> runSingleSelectionAction(() -> retrieveThreadedAccountCategories(row.getItem(), Account.AccountAction.series)));

        Menu pinMenu = new Menu(I18n.tr("accountListPinMenu"));
        for (int level = 1; level <= AccountResolver.PIN_SVG_HEAD_FILLS.length; level++) {
            final int pinLevel = level;
            MenuItem pinItem = new MenuItem(I18n.tr("autoPinLevel" + level));
            pinItem.setOnAction(_ -> handleSetPinLevel(pinLevel));
            pinMenu.getItems().add(pinItem);
        }
        MenuItem unpinItem = new MenuItem(I18n.tr("accountListUnpinMenu"));
        unpinItem.setOnAction(_ -> handleSetPinLevel(0));
        pinMenu.getItems().add(unpinItem);

        MenuItem reloadCache = new MenuItem(I18n.tr("autoReloadCache"));
        reloadCache.setOnAction(_ -> handleReloadCache(row.getItem()));

        Menu verifyMenu = new Menu(I18n.tr("autoVerify"));
        for (String delay : List.of("1 sec", "5 secs", "10 secs", "30 secs", "1 min", "10 mins", "30 mins")) {
            MenuItem verifyDelayItem = new MenuItem(I18n.tr("verifyDelayOption", delay));
            verifyDelayItem.setOnAction(_ -> handleVerifyAccounts(delay));
            verifyMenu.getItems().add(verifyDelayItem);
        }

        MenuItem deleteCache = new MenuItem(I18n.tr("accountListDeleteCache"));
        deleteCache.setOnAction(_ -> handleDeleteCache());

        MenuItem deleteItem = new MenuItem(I18n.tr("autoDeleteAccount"));
        deleteItem.getStyleClass().add("danger-menu-item");
        deleteItem.setOnAction(_ -> handleDeleteAccounts());

        rowMenu.getItems().addAll(editAccount, new SeparatorMenuItem(), itv, vod, series, new SeparatorMenuItem(), pinMenu, new SeparatorMenuItem(), reloadCache, verifyMenu, deleteCache, deleteItem);

        rowMenu.setOnShowing(_ -> {
            if (row.getItem() != null) {
                Account account = accountService.getById(row.getItem().getAccountId());
                if (account == null) {
                    vod.setVisible(false);
                    series.setVisible(false);
                    reloadCache.setVisible(false);
                    return;
                }
                boolean vodSupported = VOD_AND_SERIES_SUPPORTED.contains(account.getType());
                vod.setVisible(vodSupported);
                series.setVisible(vodSupported);

                boolean cacheSupported = CACHE_SUPPORTED.contains(account.getType());
                reloadCache.setVisible(cacheSupported);
                deleteCache.setVisible(cacheSupported);
                verifyMenu.setVisible(VOD_AND_SERIES_SUPPORTED.contains(account.getType()));
            }
        });

        row.contextMenuProperty().bind(
                Bindings.when(row.emptyProperty())
                        .then((ContextMenu) null)
                        .otherwise(rowMenu));
    }

    private void handleDeleteCache() {
        List<Account> accounts = new ArrayList<>();
        LinkedHashSet<String> uniqueAccountIds = new LinkedHashSet<>();
        for (AccountItem item : table.getSelectionModel().getSelectedItems()) {
            if (item == null || !uniqueAccountIds.add(item.getAccountId())) {
                continue;
            }
            Account account = accountService.getById(item.getAccountId());
            if (account != null && CACHE_SUPPORTED.contains(account.getType())) {
                accounts.add(account);
            }
        }
        if (accounts.isEmpty()) {
            showErrorAlert(I18n.tr("autoNoCacheSupportedAccountSelected"));
            return;
        }
        isPromptShowing = true;
        String confirmMessage = I18n.tr("accountListDeleteCacheConfirm", accounts.size());
        if (!showConfirmationAlert(confirmMessage)) {
            return;
        }
        new Thread(() -> {
            CacheService cacheService = new CacheServiceImpl();
            for (Account account : accounts) {
                cacheService.clearCache(account);
            }
            Platform.runLater(() -> showMessageAlert(I18n.tr("autoCacheCleared")));
        }).start();
    }

    private void handleVerifyAccounts(String delayLabel) {
        AccountVerificationService verificationService = new AccountVerificationService();
        List<Account> accounts = new ArrayList<>();
        LinkedHashSet<String> uniqueAccountIds = new LinkedHashSet<>();
        for (AccountItem item : table.getSelectionModel().getSelectedItems()) {
            if (item == null || !uniqueAccountIds.add(item.getAccountId())) {
                continue;
            }
            Account account = accountService.getById(item.getAccountId());
            if (verificationService.supports(account)) {
                accounts.add(account);
            }
        }
        if (accounts.isEmpty()) {
            showErrorAlert(I18n.tr("verifyNoSupportedAccountSelected"));
            return;
        }

        ProgressDialog progressDialog = new ProgressDialog(resolveOwnerStage());
        progressDialog.setTitle(I18n.tr("verifyAccountsTitle"));
        progressDialog.setSelectedDelay(delayLabel);
        progressDialog.show();

        AtomicBoolean stopRequested = new AtomicBoolean(false);
        // Stream tests removed per user decision (rate-limit risk + false positives
        // via intro videos); the checkbox stays hidden. To re-enable, restore
        //   boolean withStreamTest = progressDialog.isStreamTestSelected();
        // and call progressDialog.setStreamTestVisible(true).
        boolean withStreamTest = false;
        progressDialog.setStreamTestVisible(false);

        progressDialog.setOnDeleteSelectedAccounts(accountsToDelete ->
                deleteVerifiedAccounts(accountsToDelete, progressDialog, stopRequested));

        Task<Void> task = new Task<>() {
            @Override
            protected Void call() {
                int totalChecks = accounts.stream().mapToInt(verificationService::checkCount).sum();
                progressDialog.setTotal(Math.max(totalChecks, 1));
                runParallelVerification(accounts, verificationService, progressDialog, stopRequested, withStreamTest);
                return null;
            }
        };

        progressDialog.setOnClose(task::cancel);
        progressDialog.setOnStop(() -> stopRequested.set(true));

        task.setOnSucceeded(e -> progressDialog.markCompleted());

        task.setOnFailed(e -> {
            progressDialog.addProgressText(I18n.tr("autoVerificationFailed", task.getException().getMessage()));
            showErrorAlert(I18n.tr("autoVerificationFailed", task.getException().getMessage()));
            progressDialog.markCompleted();
        });

        task.setOnCancelled(e -> {
            progressDialog.addProgressText(I18n.tr("autoVerificationCancelled"));
            progressDialog.markCompleted();
        });

        new Thread(task).start();
    }

    private void deleteVerifiedAccounts(List<Account> accountsToDelete, ProgressDialog progressDialog, AtomicBoolean stopRequested) {
        if (accountsToDelete == null || accountsToDelete.isEmpty()) {
            return;
        }
        String confirmMessage = I18n.tr("verifyDeleteInvalidAccountsConfirm", accountsToDelete.size(),
                accountsToDelete.stream().map(Account::getAccountName).collect(Collectors.joining(", ")));
        isPromptShowing = true;
        if (showConfirmationAlert(confirmMessage)) {
            for (Account account : accountsToDelete) {
                AccountService.getInstance().delete(account.getDbId());
                if (onDeleteCallback != null) {
                    onDeleteCallback.call(accountService.getById(account.getDbId()));
                }
            }
            refresh();
            // One confirmed delete should finish the interaction: stop the (possibly
            // still running) verification and close the popup, so already-deleted
            // accounts cannot be offered for deletion again while new entries keep
            // appearing. Only the reload status popup remains for the user to close.
            stopRequested.set(true);
            progressDialog.markCompleted();
            progressDialog.close();
        }
    }

    private static final int MAX_PARALLEL_VERIFICATIONS = 5;

    private void runParallelVerification(List<Account> accounts, AccountVerificationService verificationService,
                                         ProgressDialog progressDialog, AtomicBoolean stopRequested, boolean withStreamTest) {
        Map<Account, Integer> positions = new IdentityHashMap<>();
        for (int index = 0; index < accounts.size(); index++) {
            positions.put(accounts.get(index), index);
        }
        Map<String, Deque<Account>> serverQueues = new LinkedHashMap<>();
        for (Account account : accounts) {
            serverQueues.computeIfAbsent(verificationServerKey(account.getUrl()), _ -> new ArrayDeque<>()).add(account);
        }
        Object lock = new Object();
        Set<String> runningServers = new HashSet<>();
        List<String> serverOrder = new ArrayList<>(serverQueues.keySet());
        int[] roundRobin = new int[1];
        ExecutorService executor = Executors.newFixedThreadPool(MAX_PARALLEL_VERIFICATIONS);
        CountDownLatch finished = new CountDownLatch(MAX_PARALLEL_VERIFICATIONS);
        for (int worker = 0; worker < MAX_PARALLEL_VERIFICATIONS; worker++) {
            executor.submit(() -> {
                try {
                    while (!isVerificationStopped(stopRequested)) {
                        Account account = claimNextAccount(serverQueues, serverOrder, runningServers, roundRobin, lock);
                        if (account == null) {
                            return;
                        }
                        try {
                            verifyAccountChecks(account, positions.get(account), accounts.size(),
                                    verificationService, progressDialog, stopRequested, withStreamTest);
                        } finally {
                            synchronized (lock) {
                                runningServers.remove(verificationServerKey(account.getUrl()));
                                lock.notifyAll();
                            }
                        }
                    }
                } finally {
                    finished.countDown();
                }
            });
        }
        executor.shutdown();
        try {
            finished.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private Account claimNextAccount(Map<String, Deque<Account>> serverQueues, List<String> serverOrder,
                                     Set<String> runningServers, int[] roundRobin, Object lock) {
        while (true) {
            synchronized (lock) {
                for (int offset = 0; offset < serverOrder.size(); offset++) {
                    int index = (roundRobin[0] + offset) % serverOrder.size();
                    String server = serverOrder.get(index);
                    if (runningServers.contains(server)) {
                        continue;
                    }
                    Deque<Account> queue = serverQueues.get(server);
                    if (queue == null || queue.isEmpty()) {
                        continue;
                    }
                    roundRobin[0] = (index + 1) % serverOrder.size();
                    runningServers.add(server);
                    return queue.poll();
                }
                boolean workLeft = serverQueues.values().stream().anyMatch(queue -> !queue.isEmpty())
                        || !runningServers.isEmpty();
                if (!workLeft) {
                    return null;
                }
                try {
                    lock.wait(500);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return null;
                }
            }
        }
    }

    private void verifyAccountChecks(Account account, int accountPosition, int totalAccounts,
                                     AccountVerificationService verificationService, ProgressDialog progressDialog,
                                     AtomicBoolean stopRequested, boolean withStreamTest) {
        progressDialog.addProgressText(I18n.tr("verifyAccountProgress", accountPosition + 1, totalAccounts,
                account.getAccountName()));
        List<AccountVerificationService.CredentialCheck> checks = verificationService.verifyAccount(account, withStreamTest);
        for (int checkIndex = 0; checkIndex < checks.size(); checkIndex++) {
            if (isVerificationStopped(stopRequested)) {
                break;
            }
            AccountVerificationService.CredentialCheck check = checks.get(checkIndex);
            if (check.skipped()) {
                progressDialog.addErrorResult();
                progressDialog.addProgressText(I18n.tr("verifySkippedServerFailed", check.label()));
                continue;
            }
            progressDialog.addProgressText(I18n.tr("verifyCheckProgress", account.getAccountName(),
                    checkIndex + 1, checks.size(), check.label()));
            if (check.serverError()) {
                progressDialog.addErrorResult();
                progressDialog.addProgressText(I18n.tr("verifyResultError", check.errorMessage()));
                progressDialog.addProblemEntry(account, check.label(), check.errorMessage(),
                        AccountVerificationService.errorCategory(check.errorMessage()));
            } else if (check.valid()) {
                progressDialog.addResult(true);
                progressDialog.addProgressText(I18n.tr("manageResultValid"));
            } else if (check.streamsActive()) {
                progressDialog.addResult(false);
                progressDialog.addProgressText(I18n.tr("verifyStreamTestActive"));
                progressDialog.addProgressText(I18n.tr("manageResultStreamsActive"));
                progressDialog.addProblemEntry(account, check.label(), I18n.tr("manageResultStreamsActive"),
                        AccountVerificationService.errorCategory(I18n.tr("manageResultStreamsActive")));
            } else {
                progressDialog.addResult(false);
                if (withStreamTest) {
                    progressDialog.addProgressText(I18n.tr("verifyStreamTestDead"));
                }
                if (check.expired() && !withStreamTest) {
                    progressDialog.addProgressText(I18n.tr("manageResultExpiredApi"));
                    progressDialog.addProblemEntry(account, check.label(), I18n.tr("manageResultExpiredApi"),
                            AccountVerificationService.errorCategory(I18n.tr("manageResultExpiredApi")));
                } else {
                    progressDialog.addProgressText(I18n.tr("manageResultInvalid"));
                    progressDialog.addProblemEntry(account, check.label(), I18n.tr("manageResultInvalid"),
                            AccountVerificationService.errorCategory(I18n.tr("manageResultInvalid")));
                }
            }
            progressDialog.addProgressText(I18n.tr("manageAccountInfoExpireDate") + ": " + check.expireDate());
            progressDialog.addProgressText(I18n.tr("manageAccountInfoStatus") + ": " + check.accountStatus());
            if (checkIndex < checks.size() - 1) {
                pauseBetweenChecks(progressDialog, stopRequested);
            }
        }
    }

    private static String verificationServerKey(String url) {
        String text = url == null ? "" : url.trim();
        if (text.contains("://")) {
            try {
                String host = URI.create(text).getHost();
                if (host != null && !host.isBlank()) {
                    return host.toLowerCase(Locale.ROOT);
                }
            } catch (IllegalArgumentException _) {
            }
        }
        return text.toLowerCase(Locale.ROOT);
    }

    private boolean isVerificationStopped(AtomicBoolean stopRequested) {
        return Thread.currentThread().isInterrupted() || stopRequested.get();
    }

    private void pauseBetweenChecks(ProgressDialog progressDialog, AtomicBoolean stopRequested) {
        long delayMillis = progressDialog.getSelectedDelayMillis();
        int totalSeconds = (int) (delayMillis / 1000);
        for (int seconds = totalSeconds; seconds > 0; seconds--) {
            if (isVerificationStopped(stopRequested)) {
                break;
            }
            progressDialog.setPauseStatus(seconds, totalSeconds);
            try {
                Thread.sleep(1000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        progressDialog.setPauseStatus(0, 0);
    }

    private void handleSetPinLevel(int pinLevel) {
        List<AccountItem> selectedItems = table.getSelectionModel().getSelectedItems();
        if (selectedItems.isEmpty()) {
            return;
        }
        for (AccountItem item : selectedItems) {
            Account account = accountService.getById(item.getAccountId());
            if (account == null) {
                continue;
            }
            account.setPinLevel(pinLevel);
            account.setPinToTop(pinLevel > 0);
            accountService.save(account);
        }
        refresh();
    }

    private void handleReloadCache(AccountItem contextItem) {
        List<Account> accounts = resolveAccountsForReload(contextItem);
        if (accounts.isEmpty()) {
            showErrorAlert(I18n.tr("autoNoCacheSupportedAccountSelected"));
            return;
        }
        ReloadCachePopup.showPopup(resolveOwnerStage(), accounts, () -> {
            refresh();
            if (manageAccountUI != null) {
                manageAccountUI.refreshDisplayedAccountInfo();
            }
        });
    }

    private void runSingleSelectionAction(Runnable action) {
        if (table.getSelectionModel().getSelectedItems().size() > 1) {
            showErrorAlert(I18n.tr(MULTI_SELECTION_DISABLED_KEY));
            return;
        }
        action.run();
    }

    private List<Account> resolveAccountsForReload(AccountItem contextItem) {
        List<AccountItem> selectedItems = table.getSelectionModel().getSelectedItems();
        boolean contextInSelection = contextItem != null
                && selectedItems.stream().anyMatch(item -> contextItem.getAccountId().equals(item.getAccountId()));

        List<AccountItem> sourceItems;
        if (!selectedItems.isEmpty() && contextInSelection) {
            sourceItems = selectedItems;
        } else if (contextItem != null) {
            sourceItems = List.of(contextItem);
        } else {
            sourceItems = List.of();
        }

        LinkedHashSet<String> uniqueAccountIds = new LinkedHashSet<>();
        List<Account> accounts = new ArrayList<>();
        for (AccountItem sourceItem : sourceItems) {
            if (sourceItem == null || !uniqueAccountIds.add(sourceItem.getAccountId())) {
                continue;
            }
            Account account = accountService.getById(sourceItem.getAccountId());
            if (account != null && CACHE_SUPPORTED.contains(account.getType())) {
                accounts.add(account);
            }
        }
        return accounts;
    }

    private void handleDeleteAccounts() {
        int selectedCount = table.getSelectionModel().getSelectedItems().size();
        String localizedMessage = I18n.tr(
                "accountListDeleteAccountsConfirm",
                selectedCount,
                table.getSelectionModel().getSelectedItems().stream()
                        .map(AccountItem::getAccountName)
                        .collect(Collectors.joining(", "))
        );
        isPromptShowing = true;
        if (showConfirmationAlert(localizedMessage)) {
            for (AccountItem selectedItem : table.getSelectionModel().getSelectedItems()) {
                AccountService.getInstance().delete(selectedItem.getAccountId());
                if (onDeleteCallback != null) {
                    onDeleteCallback.call(accountService.getById(selectedItem.getAccountId()));
                }
            }
            refresh();
        }
    }

    private void retrieveThreadedAccountCategories(AccountItem item, Account.AccountAction accountAction) {
        Account account = accountService.getById(item.getAccountId());
        if (account == null) {
            showErrorAlert(I18n.tr("autoUnableToFindAccount"));
            return;
        }
        account.setAction(accountAction);

        // Immediately show the CategoryListUI in loading state
        CategoryListUI categoryListUI = new CategoryListUI(account, embeddedMode);
        if (embeddedMode) {
            showDetailView(categoryListUI);
        } else {
            showDetailViewNonEmbedded(categoryListUI);
        }

        RootApplication.getPrimaryStage().getScene().setCursor(Cursor.WAIT);

        new Thread(() -> {
            try {
                final List<Category> list = CategoryService.getInstance().get(account, true,
                        message -> com.uiptv.util.AppLog.addInfoLog(AccountListUI.class,
                                "[ParentalLock] account=" + account.getAccountName()
                                        + " type=" + account.getType()
                                        + " action=" + account.getAction()
                                        + " categories: " + message));

                Platform.runLater(() -> categoryListUI.setItems(list));
            } catch (Exception e) {
                Platform.runLater(() -> showErrorAlert(I18n.tr("autoFailedRefreshChannels", e.getMessage())));
            } finally {
                Platform.runLater(() -> RootApplication.getPrimaryStage().getScene().setCursor(Cursor.DEFAULT));
            }
        }).start();
    }

    private Stage resolveOwnerStage() {
        if (getScene() != null && getScene().getWindow() instanceof Stage stage) {
            return stage;
        }
        return RootApplication.getPrimaryStage();
    }

    private void openManageAccount(AccountItem item) {
        openManageAccount(item, false);
    }

    private void openManageAccount(AccountItem item, boolean explicitManageAction) {
        if (item == null) {
            return;
        }
        Account account = accountService.getById(item.getAccountId());
        if (account == null) {
            showErrorAlert(I18n.tr("autoUnableToFindAccount"));
            return;
        }
        if (embeddedMode && manageAccountUI != null) {
            manageAccountUI.editAccount(account);
            showDetailView(manageAccountUI);
            return;
        }
        if (!embeddedMode && manageAccountUI != null) {
            Callback<Object> callback = explicitManageAction && onExplicitEditCallback != null
                    ? onExplicitEditCallback
                    : onEditCallback;
            if (callback != null) {
                callback.call(account);
            } else {
                manageAccountUI.editAccount(account);
            }
            return;
        }
        Callback<Object> callback = explicitManageAction && onExplicitEditCallback != null
                ? onExplicitEditCallback
                : onEditCallback;
        if (callback != null) {
            callback.call(account);
        }
    }

    public static class AccountItem {
        private final SimpleStringProperty accountName;
        private final SimpleStringProperty accountId;
        private final SimpleStringProperty accountType;
        private final boolean pinToTop;
        private final int pinLevel;
        private final int originalOrder;
        private int liveCount = -1;
        private int vodCount = -1;
        private int seriesCount = -1;
        private int categoriesCount = -1;

        public AccountItem(SimpleStringProperty accountName, SimpleStringProperty accountId, SimpleStringProperty accountType, boolean pinToTop, int pinLevel, int originalOrder) {
            this.accountName = accountName;
            this.accountId = accountId;
            this.accountType = accountType;
            this.pinToTop = pinToTop;
            this.pinLevel = pinLevel;
            this.originalOrder = originalOrder;
        }

        public String getAccountId() {
            return accountId.get();
        }

        public void setAccountId(String accountId) {
            this.accountId.set(accountId);
        }

        public String getAccountName() {
            return accountName.get();
        }

        public void setAccountName(String accountName) {
            this.accountName.set(accountName);
        }

        public SimpleStringProperty accountNameProperty() {
            return accountName;
        }

        public boolean isPinToTop() {
            return pinToTop;
        }

        public int getPinLevel() {
            return pinLevel;
        }

        public int getOriginalOrder() {
            return originalOrder;
        }

        public String getAccountType() {
            return accountType.get();
        }

        public int getLiveCount() {
            return liveCount;
        }

        public int getVodCount() {
            return vodCount;
        }

        public int getSeriesCount() {
            return seriesCount;
        }

        public int getCategoriesCount() {
            return categoriesCount;
        }

        public void applyInfoCounts(com.uiptv.model.AccountInfo info) {
            if (info == null) {
                return;
            }
            if (info.getLiveCount() != null) {
                this.liveCount = Math.max(info.getLiveCount(), 0);
            }
            if (info.getVodCount() != null) {
                this.vodCount = Math.max(info.getVodCount(), 0);
            }
            if (info.getSeriesCount() != null) {
                this.seriesCount = Math.max(info.getSeriesCount(), 0);
            }
            if (info.getCategoriesCount() != null) {
                this.categoriesCount = Math.max(info.getCategoriesCount(), 0);
            }
        }

        public void setAccountType(String accountType) {
            this.accountType.set(accountType);
        }

    }

    private enum AccountSortMode {
        DEFAULT,
        ASCENDING,
        DESCENDING
    }
}
