package app.revanced.extension.rif;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** JVM tests for {@link GalleryFix}'s URL rewrite and response conversion. */
public class GalleryFixTest {

    @Test
    public void infoRequestBecomesCommentsRequest() {
        assertEquals(
                "https://oauth.reddit.com/comments/abc123.json?limit=1&rifgalleryfix=info",
                GalleryFix.url("https://oauth.reddit.com/api/info?id=t3_abc123"));
        assertEquals(
                "https://www.reddit.com/comments/abc123.json?raw_json=1&limit=1&rifgalleryfix=info",
                GalleryFix.url("https://www.reddit.com/api/info.json?raw_json=1&id=t3_abc123&foo=bar"));
    }

    @Test
    public void galleryLinkLookupsBecomeCommentsRequests() {
        // A tapped reddit.com/gallery/<id> link can reach rif as a url= lookup.
        assertEquals(
                "https://oauth.reddit.com/comments/1yq6eie.json?limit=1&rifgalleryfix=info",
                GalleryFix.url("https://oauth.reddit.com/api/info?url=https://www.reddit.com/gallery/1yq6eie"));
        assertEquals(
                "https://www.reddit.com/comments/abc123.json?raw_json=1&limit=1&rifgalleryfix=info",
                GalleryFix.url("https://www.reddit.com/api/info?raw_json=1&url="
                        + "https%3A%2F%2Fwww.reddit.com%2Fr%2Fpics%2Fcomments%2Fabc123%2Ftitle%2F"));
        assertEquals(
                "https://oauth.reddit.com/comments/abc123.json?limit=1&rifgalleryfix=info",
                GalleryFix.url("https://oauth.reddit.com/api/info?id=abc123"));
        assertEquals(
                "https://oauth.reddit.com/comments/abc123.json?limit=1&rifgalleryfix=info",
                GalleryFix.url("https://oauth.reddit.com/by_id/t3_abc123.json"));
    }

    @Test
    public void unmappableInfoRequestsAreLeftAlone() {
        // Several ids, a non-post url= lookup, and non-post ids can't be mapped to /comments.
        assertEquals(
                "https://oauth.reddit.com/api/info?id=t3_abc123,t3_def456",
                GalleryFix.url("https://oauth.reddit.com/api/info?id=t3_abc123,t3_def456"));
        assertEquals(
                "https://oauth.reddit.com/api/info?url=https://example.com/gallery/abc123",
                GalleryFix.url("https://oauth.reddit.com/api/info?url=https://example.com/gallery/abc123"));
        assertEquals(
                "https://oauth.reddit.com/api/info?id=t1_abc123",
                GalleryFix.url("https://oauth.reddit.com/api/info?id=t1_abc123"));
    }

    @Test
    public void otherUrlsAreLeftAlone() {
        assertNull(GalleryFix.url(null));
        assertEquals(
                "https://oauth.reddit.com/comments/abc123.json?limit=1",
                GalleryFix.url("https://oauth.reddit.com/comments/abc123.json?limit=1"));
        assertEquals(
                "https://oauth.reddit.com/r/pics/hot.json",
                GalleryFix.url("https://oauth.reddit.com/r/pics/hot.json"));
    }

    @Test
    public void onlyRewrittenRequestsForceGet() {
        assertTrue(GalleryFix.forceGet(
                "https://oauth.reddit.com/comments/abc123.json?limit=1&rifgalleryfix=info"));
        assertFalse(GalleryFix.forceGet("https://oauth.reddit.com/r/pics/hot.json"));
    }

    /** Shaded-OkHttp-shaped Builder: url field + get(). */
    public static class FakeShadedBuilder {
        public Object url;
        public boolean getCalled;

        public FakeShadedBuilder get() {
            getCalled = true;
            return this;
        }
    }

    /** Stock obfuscated Builder shape: url field + g(). */
    public static class FakeStockBuilder {
        public Object a;
        public boolean getCalled;

        public FakeStockBuilder g() {
            getCalled = true;
            return this;
        }
    }

    @Test
    public void maybeForceGetSwitchesRewrittenRequestsOnly() {
        FakeShadedBuilder shaded = new FakeShadedBuilder();
        shaded.url = "https://www.reddit.com/comments/abc123.json?limit=1&rifgalleryfix=info";
        GalleryFix.maybeForceGet(shaded);
        assertTrue(shaded.getCalled);

        FakeStockBuilder stock = new FakeStockBuilder();
        stock.a = "https://oauth.reddit.com/comments/abc123.json?limit=1&rifgalleryfix=info";
        GalleryFix.maybeForceGet(stock);
        assertTrue(stock.getCalled);

        FakeShadedBuilder other = new FakeShadedBuilder();
        other.url = "https://oauth.reddit.com/r/pics/hot.json";
        GalleryFix.maybeForceGet(other);
        assertFalse(other.getCalled);

        GalleryFix.maybeForceGet(null);
    }

    @Test
    public void commentsReplyBecomesTheInfoListing() throws Exception {
        String listing = "{\"kind\":\"Listing\",\"data\":{\"children\":[{\"kind\":\"t3\"}]}}";
        String comments = "[" + listing + ",{\"kind\":\"Listing\",\"data\":{\"children\":[]}}]";
        org.json.JSONObject out = new org.json.JSONObject(GalleryFix.convert(comments));
        assertEquals("Listing", out.getString("kind"));
        assertEquals("t3", out.getJSONObject("data").getJSONArray("children")
                .getJSONObject(0).getString("kind"));
    }

    @Test
    public void garbageIsReturnedAsIs() {
        assertEquals("not json", GalleryFix.convert("not json"));
        assertEquals("[]", GalleryFix.convert("[]"));
    }
}
