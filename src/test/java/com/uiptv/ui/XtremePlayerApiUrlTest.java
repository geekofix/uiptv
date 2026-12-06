package com.uiptv.ui;

import com.uiptv.model.Account;
import com.uiptv.util.AccountType;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Verifies the exact request addresses used for Xtream player API calls,
 * including accounts whose URL field contains the full get.php playlist link.
 */
class XtremePlayerApiUrlTest {

    private Account xtremeAccount(String url, String m3u8Path, String username, String password) {
        return new Account("test", username, password, url, null, null, null, null, null, null,
                AccountType.XTREME_API, null, m3u8Path, false);
    }

    @Test
    void fullGetPhpPlaylistUrlIsStrippedToTheServerRoot() {
        Account account = xtremeAccount(
                "http://test.com:8080/get.php?username=TestUser&password=TestPass&type=m3u",
                "http://test.com:8080/get.php?username=TestUser&password=TestPass&type=m3u",
                "TestUser", "TestPass");
        List<String> candidates = XtremeParser.baseUrlCandidates(account);
        assertEquals("http://test.com:8080/", candidates.getFirst());
        assertEquals("http://test.com:8080/player_api.php?username=TestUser&password=TestPass&action=get_live_categories",
                XtremeParser.buildPlayerApiUrl(candidates.getFirst(), account, "get_live_categories", Map.of()));
    }

    @Test
    void plainServerBaseUrlIsKept() {
        Account account = xtremeAccount("http://test.com:8080/", "http://test.com:8080/", "TestUser", "TestPass");
        List<String> candidates = XtremeParser.baseUrlCandidates(account);
        assertEquals("http://test.com:8080/", candidates.getFirst());
        assertEquals("http://test.com:8080/player_api.php?username=TestUser&password=TestPass&action=get_vod_categories",
                XtremeParser.buildPlayerApiUrl(candidates.getFirst(), account, "get_vod_categories", Map.of()));
    }

    @Test
    void playerApiUrlInAccountIsStripped() {
        Account account = xtremeAccount("http://test.com:8080/player_api.php?username=TestUser&password=TestPass",
                "http://test.com:8080/player_api.php?username=TestUser&password=TestPass",
                "TestUser", "TestPass");
        assertEquals("http://test.com:8080/", XtremeParser.baseUrlCandidates(account).getFirst());
    }

    @Test
    void hostWithoutSchemeIsCompleted() {
        Account account = xtremeAccount("test.com:8080", "test.com:8080", "TestUser", "TestPass");
        assertEquals("http://test.com:8080/", XtremeParser.baseUrlCandidates(account).getFirst());
    }

    @Test
    void extraParamsAreAppendedEncoded() {
        Account account = xtremeAccount("http://test.com:8080/", "http://test.com:8080/", "TestUser", "TestPass");
        assertEquals("http://test.com:8080/player_api.php?username=TestUser&password=TestPass&action=get_live_streams&category_id=12",
                XtremeParser.buildPlayerApiUrl("http://test.com:8080/", account, "get_live_streams", Map.of("category_id", "12")));
    }
}
