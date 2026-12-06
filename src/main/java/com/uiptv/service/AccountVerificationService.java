package com.uiptv.service;

import com.uiptv.model.Account;
import com.uiptv.model.AccountInfo;
import com.uiptv.model.AccountStatus;
import com.uiptv.model.Channel;
import com.uiptv.model.PlayerResponse;
import com.uiptv.ui.AccountInfoUiUtil;
import com.uiptv.ui.XtremeParser;
import com.uiptv.util.AccountType;
import com.uiptv.util.FetchAPI;
import com.uiptv.util.HttpUtil;
import com.uiptv.util.StringUtils;
import com.uiptv.util.UiptUtils;
import com.uiptv.util.XtremeCredentialsJson;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.uiptv.model.Account.AccountAction.itv;

public class AccountVerificationService {
    // 15s per user decision: 10s produced false timeouts on slower-but-working servers.
    private static final int VERIFY_TIMEOUT_SECONDS = 15;
    private static final int STREAM_TEST_CONNECT_TIMEOUT_SECONDS = 6;
    private static final int STREAM_TEST_RESPONSE_TIMEOUT_SECONDS = 5;
    private static final int STREAM_TEST_READ_BYTES = 2048;
    private static final HttpUtil.RequestOptions VERIFY_REQUEST_OPTIONS =
            new HttpUtil.RequestOptions(true, true, VERIFY_TIMEOUT_SECONDS, VERIFY_TIMEOUT_SECONDS, VERIFY_TIMEOUT_SECONDS);
    private static final HttpUtil.RequestOptions STREAM_TEST_REQUEST_OPTIONS =
            new HttpUtil.RequestOptions(true, false, STREAM_TEST_CONNECT_TIMEOUT_SECONDS, STREAM_TEST_CONNECT_TIMEOUT_SECONDS,
                    STREAM_TEST_RESPONSE_TIMEOUT_SECONDS);
    private final List<String> failedServers = new ArrayList<>();


    private static final Pattern HTTP_STATUS_PATTERN = Pattern.compile("(?i)HTTP \\d{3}");

    public static String errorCategory(String message) {
        if (message == null || message.isBlank()) {
            return "Unknown error";
        }
        Matcher httpMatcher = HTTP_STATUS_PATTERN.matcher(message);
        if (httpMatcher.find()) {
            return httpMatcher.group().toUpperCase(Locale.ROOT);
        }
        String normalized = message.toLowerCase(Locale.ROOT);
        if (normalized.contains("[streams active (expired)]")) {
            return "Streams active (expired)";
        }
        if (normalized.contains("[expired (api)]")) {
            return "Expired (API)";
        }
        if (normalized.contains("[invalid]")) {
            return "Result: Invalid";
        }
        if (normalized.contains("timed out") || normalized.contains("timeout")) {
            return "Connect timed out";
        }
        if (normalized.contains("refused") || normalized.contains("abgelehnt")) {
            return "Connection refused";
        }
        if (normalized.contains("unreachable") || normalized.contains("nicht erreichbar")) {
            return "Network unreachable";
        }
        if (normalized.contains("unknownhost") || normalized.contains("keine adresse")
                || normalized.contains("name oder der dienst")) {
            return "DNS resolution failed";
        }
        if (normalized.contains("reset")) {
            return "Connection reset";
        }
        if (normalized.contains("json")) {
            return "Invalid server response (JSON)";
        }
        return message;
    }

    public record CredentialCheck(String label, boolean valid, boolean expired, boolean streamsActive, boolean serverError,
                                   boolean skipped, String errorMessage, String expireDate, String accountStatus) {

        public static CredentialCheck skipped(String label) {
            return new CredentialCheck(label, false, false, false, false, true, null, "", "");
        }
    }

    public boolean supports(Account account) {
        return account != null && (account.getType() == AccountType.STALKER_PORTAL || account.getType() == AccountType.XTREME_API);
    }

    public List<CredentialCheck> verifyAccount(Account account) {
        return verifyAccount(account, false);
    }

    public List<CredentialCheck> verifyAccount(Account account, boolean withStreamTest) {
        if (account.getType() == AccountType.STALKER_PORTAL) {
            return verifyStalkerAccount(account, withStreamTest);
        }
        if (account.getType() == AccountType.XTREME_API) {
            return verifyXtremeAccount(account, withStreamTest);
        }
        return List.of();
    }

    public int checkCount(Account account) {
        if (account.getType() == AccountType.STALKER_PORTAL) {
            return stalkerMacs(account).size();
        }
        if (account.getType() == AccountType.XTREME_API) {
            return xtremeCredentials(account).size();
        }
        return 0;
    }

    private List<CredentialCheck> verifyStalkerAccount(Account account, boolean withStreamTest) {
        AccountInfo info = AccountInfoService.getInstance().getByAccountId(account.getDbId());
        String expireDate = formatExpireDate(info != null ? info.getExpireDate() : null);
        String status = info != null && info.getAccountStatus() != null ? info.getAccountStatus().toDisplay() : "unknown";
        List<CredentialCheck> checks = new ArrayList<>();
        for (String mac : stalkerMacs(account)) {
            if (isServerKnownFailed(account)) {
                checks.add(CredentialCheck.skipped(mac));
                continue;
            }
            CredentialCheck check = verifyStalkerMac(account, mac, expireDate, status, withStreamTest);
            checks.add(check);
            if (check.serverError() && !isRateLimited(check.errorMessage())) {
                markServerFailed(account);
            }
        }
        return checks;
    }

    private CredentialCheck verifyStalkerMac(Account account, String mac, String expireDate, String status, boolean withStreamTest) {
        String originalMac = account.getMacAddress();
        try {
            account.setMacAddress(mac);
            HandshakeService.getInstance().connect(account);
            if (account.isNotConnected()) {
                boolean streamsActive = withStreamTest && testStalkerStream(account);
                return new CredentialCheck(mac, false, false, streamsActive, false, false, null, expireDate, status);
            }
            String jsonCategories = FetchAPI.fetch(stalkerCategoryParams(account.getAction()), account, VERIFY_REQUEST_OPTIONS);
            boolean valid = !CategoryService.getInstance().parseCategories(jsonCategories, false).isEmpty();
            boolean streamsActive = !valid && withStreamTest && testStalkerStream(account);
            return new CredentialCheck(mac, valid, false, streamsActive, false, false, null, expireDate, status);
        } catch (Exception e) {
            return new CredentialCheck(mac, false, false, false, true, false, rootMessage(e), expireDate, status);
        } finally {
            account.setMacAddress(originalMac);
        }
    }

    private List<CredentialCheck> verifyXtremeAccount(Account account, boolean withStreamTest) {
        List<CredentialCheck> checks = new ArrayList<>();
        for (XtremeCredentialsJson.Entry entry : xtremeCredentials(account)) {
            String label = entry.username() + ":" + entry.password();
            if (isServerKnownFailed(account)) {
                checks.add(CredentialCheck.skipped(label));
                continue;
            }
            String originalUsername = account.getUsername();
            String originalPassword = account.getPassword();
            try {
                account.setUsername(entry.username());
                account.setPassword(entry.password());
                JSONObject userInfo = XtremeParser.fetchUserInfo(account, VERIFY_REQUEST_OPTIONS);
                boolean valid = userInfo != null && !"0".equals(userInfo.optString("auth"));
                boolean expired = !valid && isXtremeExpiredAccount(userInfo);
                boolean streamsActive = !valid && withStreamTest && testXtremeStream(account);
                String expireDate = formatExpireDate(userInfo == null ? null : userInfo.optString("exp_date", ""));
                String status = resolveXtreamStatus(userInfo);
                returnXtremeCredentials(account, originalUsername, originalPassword);
                checks.add(new CredentialCheck(label, valid, expired, streamsActive, false, false, null, expireDate, status));
            } catch (Exception e) {
                returnXtremeCredentials(account, originalUsername, originalPassword);
                String message = rootMessage(e);
                if (message.contains("HTTP 401") || message.contains("HTTP 403")) {
                    boolean streamsActive = withStreamTest && testXtremeStreamWithCredentials(account, entry);
                    checks.add(new CredentialCheck(label, false, false, streamsActive, false, false, null, "Unknown", "unknown"));
                } else if (isRateLimited(message)) {
                    checks.add(new CredentialCheck(label, false, false, false, true, false, message, "Unknown", "unknown"));
                } else {
                    checks.add(new CredentialCheck(label, false, false, false, true, false, message, "Unknown", "unknown"));
                    markServerFailed(account);
                }
            }
        }
        return checks;
    }

    private boolean isXtremeExpiredAccount(JSONObject userInfo) {
        if (userInfo == null) {
            return false;
        }
        String expDate = userInfo.optString("exp_date", "");
        boolean hasExpDate = !expDate.isBlank() && !"null".equals(expDate) && !"0".equals(expDate);
        boolean statusExpired = "expired".equalsIgnoreCase(userInfo.optString("status", ""));
        return hasExpDate || statusExpired;
    }

    private static boolean isRateLimited(String message) {
        return message != null && message.contains("HTTP 429");
    }

    private boolean testXtremeStreamWithCredentials(Account account, XtremeCredentialsJson.Entry entry) {
        String originalUsername = account.getUsername();
        String originalPassword = account.getPassword();
        try {
            account.setUsername(entry.username());
            account.setPassword(entry.password());
            return testXtremeStream(account);
        } finally {
            returnXtremeCredentials(account, originalUsername, originalPassword);
        }
    }

    private boolean testXtremeStream(Account account) {
        Account.AccountAction originalAction = account.getAction();
        try {
            account.setAction(itv);
            List<Channel> channels = XtremeParser.parseAllChannels(account);
            if (channels.isEmpty()) {
                return false;
            }
            String streamUrl = channels.get(0).getCmd();
            if (StringUtils.isBlank(streamUrl)) {
                return false;
            }
            return deliversStreamData(streamUrl, null);
        } catch (Exception _) {
            return false;
        } finally {
            account.setAction(originalAction);
        }
    }

    private boolean testStalkerStream(Account account) {
        try {
            Channel channel = firstStalkerLiveChannel(account);
            if (channel == null || StringUtils.isBlank(channel.getCmd())) {
                return false;
            }
            String streamUrl = resolveStalkerStreamUrl(account, channel);
            if (StringUtils.isBlank(streamUrl)) {
                return false;
            }
            Map<String, String> headers = new HashMap<>();
            String referer = StringUtils.isBlank(account.getServerPortalUrl()) ? account.getUrl() : account.getServerPortalUrl();
            if (StringUtils.isNotBlank(referer)) {
                headers.put("Referer", referer);
            }
            return deliversStreamData(streamUrl, headers);
        } catch (Exception _) {
            return false;
        }
    }

    private Channel firstStalkerLiveChannel(Account account) {
        Map<String, String> params = new HashMap<>();
        params.put("type", Account.AccountAction.itv.name());
        params.put("action", "get_all_channels");
        params.put("JsHttpRequest", new Date().getTime() + "-xml");
        String json = FetchAPI.fetch(params, account, VERIFY_REQUEST_OPTIONS);
        JSONObject root = new JSONObject(json);
        JSONObject js = root.optJSONObject("js", root);
        JSONArray data = js != null ? js.optJSONArray("data") : null;
        if (data == null || data.length() == 0) {
            return null;
        }
        JSONObject first = data.optJSONObject(0);
        if (first == null) {
            return null;
        }
        return new Channel(String.valueOf(first.opt("id")), first.optString("name"), first.optString("number"),
                first.optString("cmd"), first.optString("cmd_1"), first.optString("cmd_2"), first.optString("cmd_3"),
                null, 0, 0, 0, null, null, null, null, null);
    }

    private String resolveStalkerStreamUrl(Account account, Channel channel) {
        try {
            PlayerResponse response = new StalkerPortalPlayerService().get(account, channel, "", null, null);
            if (response != null && StringUtils.isNotBlank(response.getUrl())) {
                return response.getUrl();
            }
        } catch (Exception _) {
            // create_link failed; fall back to the plain channel cmd below.
        }
        String cmd = channel.getCmd();
        if (cmd != null && cmd.toLowerCase(Locale.ROOT).startsWith("ffmpeg ")) {
            cmd = cmd.substring(7).trim();
        }
        return cmd;
    }

    private boolean deliversStreamData(String streamUrl, Map<String, String> headers) {
        HttpUtil.StreamResult streamResult = null;
        try {
            streamResult = HttpUtil.openStream(streamUrl, headers, "GET", null, STREAM_TEST_REQUEST_OPTIONS);
            int statusCode = streamResult.statusCode();
            if (statusCode != 200 && statusCode != 206) {
                return false;
            }
            InputStream stream = streamResult.bodyStream();
            byte[] buffer = new byte[STREAM_TEST_READ_BYTES];
            int read = stream.read(buffer);
            return read >= 1;
        } catch (Exception _) {
            return false;
        } finally {
            if (streamResult != null) {
                try {
                    streamResult.close();
                } catch (Exception _) {
                    // Ignore close failures; the test result is already determined.
                }
            }
        }
    }

    private synchronized boolean isServerKnownFailed(Account account) {
        String url = account.getUrl();
        if (StringUtils.isBlank(url)) {
            return false;
        }
        return failedServers.stream().anyMatch(failed -> UiptUtils.isSameServerUrl(failed, url));
    }

    private synchronized void markServerFailed(Account account) {
        // DISABLED by user decision: the server-exclusion cascade marked a server as
        // failed after a single (possibly transient) error and then SKIPPED all
        // remaining accounts and credentials on that server - working accounts were
        // silently not verified. To re-enable the cascade, restore:
        //   if (!isServerKnownFailed(account)) { failedServers.add(account.getUrl()); }
        // (isServerKnownFailed then resumes skipping subsequent checks for that server.)
    }

    private String resolveXtreamStatus(JSONObject userInfo) {
        String rawStatus = userInfo == null ? "" : userInfo.optString("status", "");
        if (StringUtils.isBlank(rawStatus) || "null".equals(rawStatus)) {
            return "unknown";
        }
        AccountStatus parsedStatus = AccountStatus.fromValue(rawStatus);
        return parsedStatus != null ? parsedStatus.toDisplay() : rawStatus;
    }

    private void returnXtremeCredentials(Account account, String username, String password) {
        account.setUsername(username);
        account.setPassword(password);
    }

    private List<String> stalkerMacs(Account account) {
        Set<String> macs = new LinkedHashSet<>();
        if (StringUtils.isNotBlank(account.getMacAddress())) {
            macs.add(account.getMacAddress().trim());
        }
        if (StringUtils.isNotBlank(account.getMacAddressList())) {
            Arrays.stream(account.getMacAddressList().split(","))
                    .map(String::trim)
                    .filter(StringUtils::isNotBlank)
                    .forEach(macs::add);
        }
        return new ArrayList<>(macs);
    }

    private List<XtremeCredentialsJson.Entry> xtremeCredentials(Account account) {
        List<XtremeCredentialsJson.Entry> entries = XtremeCredentialsJson.parse(account.getXtremeCredentialsJson());
        if (entries.isEmpty() && StringUtils.isNotBlank(account.getUsername()) && StringUtils.isNotBlank(account.getPassword())) {
            entries.add(new XtremeCredentialsJson.Entry(account.getUsername(), account.getPassword(), true));
        }
        return entries;
    }

    private String formatExpireDate(String rawExpireDate) {
        String formatted = AccountInfoUiUtil.formatDate(rawExpireDate);
        return StringUtils.isBlank(formatted) ? "Unknown" : formatted;
    }

    private String rootMessage(Exception e) {
        Throwable cause = e;
        while (cause.getCause() != null) {
            cause = cause.getCause();
        }
        String message = cause.getMessage();
        return StringUtils.isNotBlank(message) ? message : cause.getClass().getSimpleName();
    }

    private Map<String, String> stalkerCategoryParams(Account.AccountAction accountAction) {
        final Map<String, String> params = new HashMap<>();
        params.put("JsHttpRequest", new Date().getTime() + "-xml");
        params.put("type", accountAction.name());
        params.put("action", accountAction == itv ? "get_genres" : "get_categories");
        return params;
    }
}
