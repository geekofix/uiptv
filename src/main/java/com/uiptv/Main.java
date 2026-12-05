package com.uiptv;

import com.uiptv.service.AccountCleanupService;
import com.uiptv.ui.RootApplication;
import com.uiptv.util.TerminalInterruptGuard;

public class Main {
    static void main(String[] args) {
        String firstArg = args != null && args.length > 0 ? args[0].trim() : "";
        if ("-names".equals(firstArg)) {
            TerminalInterruptGuard.install();
            long[] startedAt = {System.currentTimeMillis()};
            System.out.println("UIPTV: normalizing account names...");
            int renamed = 0;
            boolean interrupted = false;
            try {
                renamed = com.uiptv.util.AccountNameFormats.normalizeExistingAccountNames((processed, total, count) -> {
                    TerminalInterruptGuard.finishStep();
                    if (TerminalInterruptGuard.isInterruptRequested()) {
                        throw new IllegalStateException("interrupted");
                    }
                    double percent = total <= 0 ? 100.0 : processed * 100.0 / total;
                    long elapsed = System.currentTimeMillis() - startedAt[0];
                    String eta = processed <= 0 ? "-" : (elapsed * (total - processed) / processed / 1000) + "s";
                    System.out.printf("\rUIPTV: %d/%d accounts (%.0f%%) renamed: %d, remaining: %s   ",
                            processed, total, percent, count, eta);
                    System.out.flush();
                });
            } catch (IllegalStateException _) {
                interrupted = true;
            }
            long durationSeconds = (System.currentTimeMillis() - startedAt[0]) / 1000;
            System.out.println();
            if (interrupted) {
                System.out.println("UIPTV: interrupted, exiting after the current account.");
            }
            System.out.println("UIPTV: account names normalized, renamed accounts: " + renamed
                    + ", duration: " + durationSeconds + "s");
            System.out.flush();
            TerminalInterruptGuard.finishStep();
            System.exit(0);
        }
        if ("-duplicates".equals(firstArg)) {
            TerminalInterruptGuard.install();
            long[] startedAt = {System.currentTimeMillis()};
            System.out.println("UIPTV: removing duplicate accounts...");
            AccountCleanupService service = new AccountCleanupService();
            AccountCleanupService.CleanupListener listener = new AccountCleanupService.CleanupListener() {
                private long lastPrintMillis = 0;

                @Override
                public void onProgress(int processed, int total) {
                    TerminalInterruptGuard.finishStep();
                    long now = System.currentTimeMillis();
                    if (now - lastPrintMillis < 100 && processed < total) {
                        return;
                    }
                    lastPrintMillis = now;
                    double percent = total <= 0 ? 100.0 : processed * 100.0 / total;
                    long elapsed = now - startedAt[0];
                    String eta = processed <= 0 ? "-" : (elapsed * (total - processed) / processed / 1000) + "s";
                    System.out.printf("\rUIPTV: %d/%d accounts (%.0f%%) remaining: %s   ",
                            processed, total, percent, eta);
                    System.out.flush();
                }

                @Override
                public void onLog(String message) {
                    System.out.println();
                    System.out.println("UIPTV: removed duplicate: " + message);
                }

                @Override
                public boolean isStopRequested() {
                    return TerminalInterruptGuard.isInterruptRequested();
                }
            };
            int removedCount = service.removeDuplicatesOnly(listener);
            long durationSeconds = (System.currentTimeMillis() - startedAt[0]) / 1000;
            System.out.println();
            if (TerminalInterruptGuard.isInterruptRequested()) {
                System.out.println("UIPTV: interrupted, exiting after the current account.");
            }
            System.out.println("UIPTV: duplicates removed: " + removedCount
                    + ", duration: " + durationSeconds + "s");
            System.out.flush();
            TerminalInterruptGuard.finishStep();
            System.exit(0);
        }
        if ("-expiry".equals(firstArg)) {
            TerminalInterruptGuard.install();
            long[] startedAt = {System.currentTimeMillis()};
            System.out.println("UIPTV: pinning accounts expiring within 7 days...");
            AccountCleanupService service = new AccountCleanupService();
            AccountCleanupService.ExpiryPinResult result = service.pinExpiringAccounts(new AccountCleanupService.CleanupListener() {
                private long lastPrintMillis = 0;

                @Override
                public void onProgress(int processed, int total) {
                    TerminalInterruptGuard.finishStep();
                    long now = System.currentTimeMillis();
                    if (now - lastPrintMillis < 100 && processed < total) {
                        return;
                    }
                    lastPrintMillis = now;
                    double percent = total <= 0 ? 100.0 : processed * 100.0 / total;
                    long elapsed = now - startedAt[0];
                    String eta = processed <= 0 ? "-" : (elapsed * (total - processed) / processed / 1000) + "s";
                    System.out.printf("\rUIPTV: %d/%d accounts (%.0f%%) remaining: %s   ",
                            processed, total, percent, eta);
                    System.out.flush();
                }

                @Override
                public void onLog(String message) {
                    System.out.println();
                    System.out.println("UIPTV: expiry pin changed: " + message);
                }

                @Override
                public boolean isStopRequested() {
                    return TerminalInterruptGuard.isInterruptRequested();
                }
            });
            long durationSeconds = (System.currentTimeMillis() - startedAt[0]) / 1000;
            System.out.println();
            if (TerminalInterruptGuard.isInterruptRequested()) {
                System.out.println("UIPTV: interrupted, exiting after the current account.");
            }
            System.out.println("UIPTV: expiry pins set: " + result.pinned()
                    + ", removed: " + result.unpinned() + ", duration: " + durationSeconds + "s");
            System.out.flush();
            TerminalInterruptGuard.finishStep();
            System.exit(0);
        }
        if ("-portals".equals(firstArg)) {
            System.out.println("UIPTV: collecting unique Stalker portal servers...");
            java.util.TreeSet<String> servers = new java.util.TreeSet<>();
            int stalkerAccounts = 0;
            for (com.uiptv.model.Account account : com.uiptv.service.AccountService.getInstance().getAll().values()) {
                if (account == null || account.getType() != com.uiptv.util.AccountType.STALKER_PORTAL) {
                    continue;
                }
                stalkerAccounts++;
                String server = portalServerName(account);
                if (!server.isBlank()) {
                    servers.add(server);
                }
            }
            java.nio.file.Path outputPath = java.nio.file.Path.of(
                    com.uiptv.util.Platform.getUserHomeDirPath(), "stalker_portals.txt");
            try {
                String content = servers.isEmpty() ? "" : String.join("\n", servers) + "\n";
                java.nio.file.Files.write(outputPath, content.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            } catch (Exception e) {
                System.out.println("UIPTV: failed to write " + outputPath + ": " + e.getMessage());
                System.exit(1);
            }
            System.out.println("UIPTV: " + stalkerAccounts + " Stalker accounts, "
                    + servers.size() + " unique portals (sorted A-Z).");
            System.out.println("UIPTV: written to " + outputPath);
            System.out.flush();
            System.exit(0);
        }
        RootApplication.main(args);
    }

    private static String portalServerName(com.uiptv.model.Account account) {
        String url = account.getUrl();
        if (url != null && !url.isBlank()) {
            try {
                java.net.URI uri = java.net.URI.create(url.trim());
                String host = uri.getHost();
                if (host != null && !host.isBlank()) {
                    int port = uri.getPort();
                    return port > 0 ? host + ":" + port : host;
                }
            } catch (Exception _) {
                // Fall back to the account-name base below.
            }
        }
        String name = account.getAccountName();
        if (name == null) {
            return "";
        }
        return name.replaceAll("\\s*\\(\\d{4}\\)\\s*$", "").trim();
    }
}
