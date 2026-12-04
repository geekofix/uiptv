package com.uiptv.util;

import com.uiptv.model.Account;

import java.util.List;

/**
 * Main service for parsing text into accounts.
 * This class now acts as a factory to select and create the appropriate parser.
 */
public class TextParserService {
    private TextParserService() {
    }

    public static final String MODE_STALKER = "Stalker Portal";
    public static final String MODE_XTREME = "Xtream";
    public static final String MODE_M3U = "M3U Playlists";

    public static List<Account> saveBulkAccounts(String text, String mode, boolean groupAccountsByMac, boolean convertM3uToXtreme) {
        return saveBulkAccounts(text, mode, groupAccountsByMac, convertM3uToXtreme, null);
    }

    public static List<Account> saveBulkAccounts(String text, String mode, boolean groupAccountsByMac, boolean convertM3uToXtreme, java.util.function.Consumer<String> duplicateSink) {
        return saveBulkAccounts(text, mode, groupAccountsByMac, convertM3uToXtreme, duplicateSink, "");
    }

    public static List<Account> saveBulkAccounts(String text, String mode, boolean groupAccountsByMac, boolean convertM3uToXtreme, java.util.function.Consumer<String> duplicateSink, String accountNameSuffix) {
        AccountParser parser;

        // Load all accounts once and index them by name: duplicate detection and
        // unique-name generation then run in memory instead of one DB query per
        // lookup, which made large imports extremely slow (findExistingAccount tries
        // up to 20 name variants per parsed line, plus one query per save).
        java.util.Map<String, Account> accountsByName = new java.util.HashMap<>(com.uiptv.service.AccountService.getInstance().getAll());
        java.util.function.Function<String, Account> accountProvider = name -> name == null ? null : accountsByName.get(name);
        java.util.function.Consumer<Account> accountSaver = account -> {
            com.uiptv.service.AccountService.getInstance().save(account);
            if (account != null && account.getAccountName() != null) {
                accountsByName.put(account.getAccountName(), account);
            }
        };

        if (MODE_STALKER.equals(mode)) {
            parser = new StalkerPortalParser(accountProvider, accountSaver);
        } else if (MODE_XTREME.equals(mode)) {
            parser = new XtremeParser(accountProvider, accountSaver);
        } else {
            parser = new M3uParser(accountProvider, accountSaver);
        }

        if (duplicateSink != null) {
            parser.setDuplicateSink(duplicateSink);
        }
        parser.setAccountNameSuffix(accountNameSuffix);
        java.util.List<Account> createdAccounts = parser.parseAndSave(text, groupAccountsByMac, convertM3uToXtreme);
        com.uiptv.service.LastImportRegistry.set(createdAccounts);
        return createdAccounts;
    }
}
