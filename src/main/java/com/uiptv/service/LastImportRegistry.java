package com.uiptv.service;

import com.uiptv.model.Account;

import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class LastImportRegistry {
    private static volatile Set<String> lastImportedAccountIds = Set.of();

    private LastImportRegistry() {
    }

    public static void set(List<Account> importedAccounts) {
        if (importedAccounts == null || importedAccounts.isEmpty()) {
            lastImportedAccountIds = Set.of();
            return;
        }
        Set<String> ids = ConcurrentHashMap.newKeySet();
        for (Account account : importedAccounts) {
            if (account != null && account.getDbId() != null) {
                ids.add(account.getDbId());
            }
        }
        lastImportedAccountIds = Collections.unmodifiableSet(ids);
    }

    public static boolean contains(String accountId) {
        return accountId != null && lastImportedAccountIds.contains(accountId);
    }

    public static boolean isEmpty() {
        return lastImportedAccountIds.isEmpty();
    }
}
