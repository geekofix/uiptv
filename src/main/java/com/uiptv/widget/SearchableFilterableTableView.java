package com.uiptv.widget;

import com.uiptv.ui.AccountListUI;
import com.uiptv.util.AccountType;
import com.uiptv.util.I18n;
import javafx.beans.Observable;
import javafx.beans.binding.Bindings;
import javafx.collections.FXCollections;
import javafx.collections.transformation.FilteredList;
import javafx.scene.control.*;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.stream.Collectors;

import static com.uiptv.ui.RootApplication.GUIDED_MAX_WIDTH_PIXELS;
import static com.uiptv.util.AccountType.getAccountTypeByDisplay;

public class SearchableFilterableTableView extends TableView<AccountListUI.AccountItem> {
    private static final String COMMON_ALL = "commonAll";
    private final UIptvText textField = new UIptvText("search" + new Date().getTime(), "commonSearch", 10);
    private final MenuButton menuButton = new MenuButton(I18n.tr(COMMON_ALL));
    private final List<CheckMenuItem> typeCheckMenuItems = new ArrayList<>();
    private final CheckMenuItem allMenuItem;
    private boolean isUpdating = false;
    private final javafx.beans.property.SimpleStringProperty contentSearchKey = new javafx.beans.property.SimpleStringProperty("");
    private final javafx.beans.property.SimpleObjectProperty<java.util.Set<String>> contentSearchResult =
            new javafx.beans.property.SimpleObjectProperty<>(java.util.Set.of());
    private final java.util.Set<String> contentSearchInFlight = java.util.concurrent.ConcurrentHashMap.newKeySet();

    public SearchableFilterableTableView() {
        this.setPrefWidth((double) GUIDED_MAX_WIDTH_PIXELS / 3);
        this.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        textField.setOnMousePressed(event -> textField.clear());
        menuButton.setMinWidth(110);
        menuButton.setPrefWidth(125);
        menuButton.setMaxWidth(125);
        textField.setMinWidth(120);
        textField.setPrefWidth(220);

        allMenuItem = new CheckMenuItem(I18n.tr(COMMON_ALL));
        allMenuItem.setSelected(true);
        allMenuItem.selectedProperty().addListener((obs, wasSelected, isSelected) -> {
            if (isUpdating) return;
            if (Boolean.TRUE.equals(isSelected)) {
                isUpdating = true;
                typeCheckMenuItems.forEach(item -> item.setSelected(false));
                isUpdating = false;
            }
            updateMenuButtonText();
        });

        menuButton.getItems().add(allMenuItem);
        menuButton.getItems().add(new SeparatorMenuItem());

        for (AccountType type : AccountType.values()) {
            CheckMenuItem item = new CheckMenuItem(type.getDisplay());
            item.selectedProperty().addListener((obs, wasSelected, isSelected) -> {
                if (isUpdating) return;
                if (Boolean.TRUE.equals(isSelected)) {
                    isUpdating = true;
                    allMenuItem.setSelected(false);
                    isUpdating = false;
                }
                updateMenuButtonText();
            });
            menuButton.getItems().add(item);
            typeCheckMenuItems.add(item);
        }
    }

    private void updateMenuButtonText() {
        if (allMenuItem.isSelected()) {
            menuButton.setText(I18n.tr(COMMON_ALL));
            return;
        }

        String selectedItemsText = typeCheckMenuItems.stream()
                .filter(CheckMenuItem::isSelected)
                .map(MenuItem::getText)
                .collect(Collectors.joining(", "));

        if (selectedItemsText.isEmpty()) {
            isUpdating = true;
            allMenuItem.setSelected(true);
            isUpdating = false;
            menuButton.setText(I18n.tr(COMMON_ALL));
        } else {
            menuButton.setText(selectedItemsText);
        }
    }

    public TextField getTextField() {
        return textField;
    }

    public MenuButton getMenuButton() {
        return menuButton;
    }

    public void filterByAccountType() {
        FilteredList<AccountListUI.AccountItem> filteredItems = new FilteredList<>(FXCollections.observableList(getItems()));
        setItems(filteredItems);

        List<Observable> dependencies = new ArrayList<>();
        dependencies.add(textField.textProperty());
        dependencies.add(allMenuItem.selectedProperty());
        dependencies.add(contentSearchKey);
        dependencies.add(contentSearchResult);
        typeCheckMenuItems.forEach(item -> dependencies.add(item.selectedProperty()));

        filteredItems.predicateProperty().bind(Bindings.createObjectBinding(() -> {
            String searchText = textField.getText() == null ? "" : textField.getText().toLowerCase();
            List<String> selectedTypes = typeCheckMenuItems.stream()
                    .filter(CheckMenuItem::isSelected)
                    .map(item -> getAccountTypeByDisplay(item.getText()).name())
                    .toList();

            // Search commands, e.g. "!live 20000": show only accounts whose cached
            // live TV count is at least the given number. "!live"/"!vod"/"!series".
            // A TEXT argument switches to a content search instead:
            // "!categories sweden" (accounts with a category named sweden) and
            // "!channel NPO 1 HD" (accounts with that channel) run in the background.
            int minLive = -1;
            int minVod = -1;
            int minSeries = -1;
            int minCategories = -1;
            if (searchText.startsWith("!")) {
                String[] commandParts = searchText.substring(1).trim().split("\\s+", 2);
                if (commandParts.length == 2 && commandParts[1].matches("\\d+")) {
                    int threshold = Integer.parseInt(commandParts[1]);
                    switch (commandParts[0]) {
                        case "live" -> minLive = threshold;
                        case "vod" -> minVod = threshold;
                        case "series" -> minSeries = threshold;
                        case "categories" -> minCategories = threshold;
                    }
                }
                String[] contentParts = searchText.substring(1).trim().split("\\s+", 2);
                if (contentParts.length == 2 && !contentParts[1].isBlank()
                        && ("categories".equals(contentParts[0]) || "category".equals(contentParts[0])
                        || "channel".equals(contentParts[0]) || "channels".equals(contentParts[0]))) {
                    final boolean byChannel = contentParts[0].startsWith("channel");
                    final String contentTerm = contentParts[1].trim();
                    final String requestKey = (byChannel ? "channel" : "categories") + "\u0000" + contentTerm;
                    if (!requestKey.equals(contentSearchKey.get())) {
                        startContentSearch(byChannel, contentTerm, requestKey);
                        return accountItem -> false;
                    }
                    final java.util.Set<String> matchedAccountIds = contentSearchResult.get();
                    return accountItem -> {
                        boolean matchesType = allMenuItem.isSelected() || selectedTypes.contains(accountItem.getAccountType());
                        return matchesType && matchedAccountIds.contains(accountItem.getAccountId());
                    };
                }
                if (minLive >= 0 || minVod >= 0 || minSeries >= 0 || minCategories >= 0) {
                    final int requiredLive = minLive;
                    final int requiredVod = minVod;
                    final int requiredSeries = minSeries;
                    final int requiredCategories = minCategories;
                    return accountItem -> {
                        boolean matchesType = allMenuItem.isSelected() || selectedTypes.contains(accountItem.getAccountType());
                        if (!matchesType) {
                            return false;
                        }
                        if (requiredLive >= 0 && accountItem.getLiveCount() < requiredLive) {
                            return false;
                        }
                        if (requiredVod >= 0 && accountItem.getVodCount() < requiredVod) {
                            return false;
                        }
                        if (requiredSeries >= 0 && accountItem.getSeriesCount() < requiredSeries) {
                            return false;
                        }
                        if (requiredCategories >= 0 && accountItem.getCategoriesCount() < requiredCategories) {
                            return false;
                        }
                        return true;
                    };
                }
                // Unknown command: fall through to the plain text search.
            }

            return accountItem -> {
                boolean matchesText = accountItem.getAccountName().toLowerCase().contains(searchText);
                boolean matchesType = allMenuItem.isSelected() || selectedTypes.contains(accountItem.getAccountType());
                return matchesText && matchesType;
            };
        }, dependencies.toArray(Observable[]::new)));
    }

    private void startContentSearch(boolean byChannel, String term, String requestKey) {
        if (!contentSearchInFlight.add(requestKey)) {
            return;
        }
        Thread searchThread = new Thread(() -> {
            java.util.Set<String> matchedIds = byChannel
                    ? com.uiptv.service.ContentSearchService.findAccountIdsWithChannel(term)
                    : com.uiptv.service.ContentSearchService.findAccountIdsWithCategory(term);
            contentSearchInFlight.remove(requestKey);
            javafx.application.Platform.runLater(() -> {
                contentSearchKey.set(requestKey);
                contentSearchResult.set(matchedIds);
            });
        }, "uiptv-content-search");
        searchThread.setDaemon(true);
        searchThread.start();
    }
    }
}
