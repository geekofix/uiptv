package com.uiptv.util;

import com.uiptv.model.Account;
import com.uiptv.service.AccountService;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;

import static com.uiptv.util.UiptUtils.*;
import static com.uiptv.util.StringUtils.isBlank;
import static com.uiptv.util.StringUtils.isNotBlank;

/**
 * Handles parsing of M3U playlist links.
 */
public class M3uParser implements AccountParser {
    private final Function<String, Account> accountProvider;
    private final Consumer<Account> accountSaver;
    private java.util.function.Consumer<String> duplicateSink = _ -> {
    };
    private String accountNameSuffix = "";

    public M3uParser() {
        this(name -> AccountService.getInstance().getByName(name), account -> AccountService.getInstance().save(account));
    }

    public M3uParser(Function<String, Account> accountProvider, Consumer<Account> accountSaver) {
        this.accountProvider = accountProvider;
        this.accountSaver = accountSaver;
    }

    @Override
    public void setAccountNameSuffix(String suffix) {
        this.accountNameSuffix = suffix == null ? "" : suffix;
    }

    @Override
    public void setDuplicateSink(java.util.function.Consumer<String> sink) {
        this.duplicateSink = sink != null ? sink : _ -> {
        };
    }

    @Override
    public List<Account> parseAndSave(String text, boolean groupAccountsByMac, boolean convertM3uToXtreme) {
        List<ParsedPlaylist> parsedPlaylists = new ArrayList<>();
        for (String line : text.split("\\R")) {
            for (final String potentialUrl : replaceAllNonPrintableChars(line).split(SPACER)) {
                if (!isValidURL(potentialUrl)) continue;

                String m3uPlayLIstUrl = potentialUrl;
                String username = null;
                String password = null;
                AccountType accountType = AccountType.M3U8_URL;

                if (convertM3uToXtreme && isUrlValidXtremeLink(potentialUrl)) {
                    accountType = AccountType.XTREME_API;
                    username = getUserNameFromUrl(potentialUrl);
                    password = getPasswordNameFromUrl(potentialUrl);
                    // Some providers combine both credentials in the username
                    // parameter ("username=USER:PASS&password=PASS") - store them
                    // separately like the original app did.
                    if (isNotBlank(username) && isNotBlank(password) && username.endsWith(":" + password)) {
                        username = username.substring(0, username.lastIndexOf(':'));
                    }
                    m3uPlayLIstUrl = potentialUrl.split("get.php?")[0];
                }
                parsedPlaylists.add(new ParsedPlaylist(m3uPlayLIstUrl, username, password, accountType));
            }
        }
        return savePlaylists(parsedPlaylists, groupAccountsByMac);
    }

    private List<Account> savePlaylists(List<ParsedPlaylist> parsedPlaylists, boolean groupAccounts) {
        List<Account> createdAccounts = new ArrayList<>();
        Map<String, Account> groupedAccounts = new LinkedHashMap<>();
        Set<String> processedNames = new java.util.HashSet<>();
        for (ParsedPlaylist item : parsedPlaylists) {
            if (item.accountType() == AccountType.XTREME_API && groupAccounts) {
                groupConvertedXtremeAccount(item, groupedAccounts, createdAccounts);
                continue;
            }
            Account duplicate = findExistingAccount(accountProvider, getNameFromUrl(item.url()), existing ->
                    isSameValue(existing.getM3u8Path(), item.url()));
            if (duplicate != null) {
                duplicateSink.accept(duplicate.getAccountName());
                continue;
            }
            String uniqueName = nextUniqueName(item.url(), processedNames);
            Account account = new Account(uniqueName, item.username(), item.password(), item.url(), null, null, null, null, null, null,
                    item.accountType(), null, item.url(), false);
            if (item.accountType() == AccountType.XTREME_API && isNotBlank(item.username()) && isNotBlank(item.password())) {
                account.setXtremeCredentialsJson(XtremeCredentialsJson.toJson(List.of(
                        new XtremeCredentialsJson.Entry(item.username(), item.password(), true)
                )));
            }
            accountSaver.accept(account);
            processedNames.add(uniqueName);
            createdAccounts.add(account);
        }
        groupedAccounts.values().forEach(accountSaver);
        return createdAccounts;
    }

    private void groupConvertedXtremeAccount(ParsedPlaylist item, Map<String, Account> groupedAccounts, List<Account> createdAccounts) {
        String name = getNameFromUrl(item.url()) + accountNameSuffix;
        Account existing = groupedAccounts.get(name);
        if (existing != null) {
            mergeCredentials(existing, item);
            return;
        }
        Account existingInDb = accountProvider.apply(name);
        if (existingInDb != null) {
            mergeCredentials(existingInDb, item);
            groupedAccounts.put(name, existingInDb);
            return;
        }
        Account account = new Account(name, item.username(), item.password(), item.url(), null, null, null, null, null, null,
                AccountType.XTREME_API, null, item.url(), false);
        mergeCredentials(account, item);
        groupedAccounts.put(name, account);
        createdAccounts.add(account);
    }

    private void mergeCredentials(Account account, ParsedPlaylist item) {
        if (isBlank(item.username()) || isBlank(item.password())) {
            return;
        }
        List<XtremeCredentialsJson.Entry> entries = XtremeCredentialsJson.parse(account.getXtremeCredentialsJson());
        if (entries.isEmpty() && isNotBlank(account.getUsername()) && isNotBlank(account.getPassword())) {
            entries.add(new XtremeCredentialsJson.Entry(account.getUsername(), account.getPassword(), true));
        }
        boolean exists = entries.stream().anyMatch(entry ->
                entry.username().equals(item.username()) && entry.password().equals(item.password()));
        if (!exists) {
            entries.add(new XtremeCredentialsJson.Entry(item.username(), item.password(), entries.isEmpty()));
        }
        List<XtremeCredentialsJson.Entry> normalized = XtremeCredentialsJson.normalize(entries, account.getUsername());
        XtremeCredentialsJson.Entry defaultEntry = XtremeCredentialsJson.resolveDefault(normalized);
        if (defaultEntry != null) {
            account.setUsername(defaultEntry.username());
            account.setPassword(defaultEntry.password());
        }
        account.setXtremeCredentialsJson(XtremeCredentialsJson.toJson(normalized));
    }

    private String nextUniqueName(String url, Set<String> processedNames) {
        String baseName = getNameFromUrl(url);
        int counter = 1;
        String candidate = baseName + " (" + String.format("%04d", counter) + ")" + accountNameSuffix;
        while (accountProvider.apply(candidate) != null || processedNames.contains(candidate)) {
            counter++;
            candidate = baseName + " (" + String.format("%04d", counter) + ")" + accountNameSuffix;
        }
        return candidate;
    }

    private record ParsedPlaylist(String url, String username, String password, AccountType accountType) {
    }
}
