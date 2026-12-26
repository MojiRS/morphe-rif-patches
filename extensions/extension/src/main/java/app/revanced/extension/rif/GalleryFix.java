package app.revanced.extension.rif;

import android.net.Uri;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UnsupportedEncodingException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.URLDecoder;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Makes Reddit galleries open again.
 *
 * Reddit blocked its bulk endpoints for rif in Oct 2026 (403 "Blocked" on /api/info, any method
 * or suffix), and rif loads a gallery's post through /api/info?id=t3_... . /comments/... still
 * works, so the request is rebuilt on it: url() sends /api/info?id=t3_X to
 * /comments/X.json?limit=1, forceGet() makes the rewritten request a GET without rif's form
 * body, and body() hands rif the first element of the reply, the same Listing /api/info
 * returned. Rewritten requests carry rifgalleryfix=info so forceGet() and body() can find them.
 *
 * Ported from notBrian2/revanced-rif-fixes ("Fix Reddit galleries", GPL-3.0), narrowed to the
 * /api/info half: that bundle's "load more comments" rebuild is not included. The existing
 * GalleryRepair patch still runs afterwards in rif's gallery parser and drops images Reddit
 * marks as failed.
 *
 * The rewrite is hooked into rif's request task URI (uri()) as well as OkHttp's
 * Request.Builder.url(String) (url()): with Patcheddit applied, rif's requests go through
 * Patcheddit's shaded OkHttp (app.morphe.extension.shared.http.libraries.okhttp3), so the
 * stock Builder hook alone never fires for rif requests. The task URI is rewritten before
 * either Builder sees it, and maybeForceGet() switches the (shaded or stock) Builder to GET
 * reflectively right before build().
 */
@SuppressWarnings("unused")
public final class GalleryFix {
    private static final String TAG = "RifGalleryFix";
    private static final String MARK = "rifgalleryfix=";
    private static final Pattern INFO =
            Pattern.compile("^https://(oauth|www|old|np|api)\\.reddit\\.com/api/info(?:\\.json)?/?\\?(.*)$");
    private static final Pattern BY_ID = Pattern.compile(
            "^https://(oauth|www|old|np|api)\\.reddit\\.com/by_id/t3_([a-z0-9]+)(?:\\.json)?/?(?:\\?(.*))?$");
    private static final Pattern INFO_ID = Pattern.compile("(?:^|&)id=(?:t3_)?([a-z0-9]+)(?:&|$)");
    // A url= lookup of a post link: reddit.com/gallery/<id>, /comments/<id> or /r/<sub>/comments/<id>.
    private static final Pattern POST_LINK = Pattern.compile(
            "^https?://(?:[a-z]+\\.)?reddit\\.com/(?:gallery|comments|r/[^/]+/comments)/([a-z0-9]+)(?:[/?#].*)?$");
    private static final ThreadLocal<String> RESPONSE_URL = new ThreadLocal<>();

    private GalleryFix() {}

    /**
     * Hooked into rif's request task at the start of G(), with the task's request URI.
     * This is the hook that fires with Patcheddit applied (see class comment).
     */
    public static Uri uri(Uri uri) {
        if (uri == null) return null;
        String in = uri.toString();
        String out = url(in);
        if (out == null || out.equals(in)) return uri;
        Log.i(TAG, "uri rewritten: " + in + " -> " + out);
        return Uri.parse(out);
    }

    /** Hooked into OkHttp's Request.Builder.url(String): every rif request URL. */
    public static String url(String url) {
        if (url == null) return null;
        Matcher byId = BY_ID.matcher(url);
        if (byId.matches()) {
            return comments(byId.group(1), byId.group(2), byId.group(3));
        }
        Matcher m = INFO.matcher(url);
        if (!m.matches()) {
            if (url.contains("/api/info") || url.contains("/by_id/")) {
                Log.i(TAG, "url not matched, leaving alone: " + url);
            }
            return url;
        }
        String query = m.group(2);
        Matcher id = INFO_ID.matcher(query);
        if (id.find()) {
            return comments(m.group(1), id.group(1), query);
        }
        // A url= lookup (e.g. a tapped reddit.com/gallery/<id> link): the post id is in the
        // link itself, so it maps to /comments just the same. Several ids still can't map.
        String postId = postIdFromUrlParam(query);
        if (postId != null) {
            return comments(m.group(1), postId, query);
        }
        Log.w(TAG, "leaving unmappable /api/info request alone: " + url);
        return url;
    }

    private static String comments(String host, String postId, String query) {
        String raw = query != null && query.contains("raw_json=1") ? "raw_json=1&" : "";
        String target = "oauth".equals(host) ? "oauth" : "www";
        return "https://" + target + ".reddit.com/comments/" + postId + ".json?" + raw
                + "limit=1&" + MARK + "info";
    }

    /** The post id in an /api/info query's url= parameter, or null if it isn't a post link. */
    private static String postIdFromUrlParam(String query) {
        for (String pair : query.split("&")) {
            if (!pair.startsWith("url=")) continue;
            String value = pair.substring(4);
            try {
                value = URLDecoder.decode(value, "UTF-8");
            } catch (UnsupportedEncodingException | IllegalArgumentException e) {
                return null;
            }
            Matcher link = POST_LINK.matcher(value);
            return link.matches() ? link.group(1) : null;
        }
        return null;
    }

    /**
     * Hooked into Request.Builder.build() with its HttpUrl: our rewritten requests are listing
     * fetches, so they go out as GET without rif's form body.
     */
    public static boolean forceGet(Object httpUrl) {
        return ours(String.valueOf(httpUrl));
    }

    private static boolean ours(String url) {
        return url != null && url.contains(MARK);
    }

    /**
     * Hooked into rif's request task right before Request.Builder.build(), with the Builder
     * (stock Lokhttp3/c0$a; or Patcheddit's shaded Request$Builder, hence reflection): if the
     * Builder's URL is one of our rewritten requests, switch it to GET, dropping rif's form
     * body. Gallery requests are GET tasks already; this covers POST /api/info lookups.
     */
    public static void maybeForceGet(Object builder) {
        if (builder == null) return;
        try {
            String url = builderUrl(builder);
            if (!ours(url)) return;
            Method get = findMethod(builder.getClass(), "get", "g");
            if (get == null) {
                Log.w(TAG, "maybeForceGet: no get() on " + builder.getClass().getName());
                return;
            }
            get.invoke(builder);
            Log.i(TAG, "maybeForceGet: switched to GET: " + url);
        } catch (Throwable t) {
            Log.w(TAG, "maybeForceGet failed", t);
        }
    }

    /** The Builder's URL as a string, found reflectively (field names differ stock vs shaded). */
    private static String builderUrl(Object builder) throws Exception {
        for (Class<?> c = builder.getClass(); c != null; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                f.setAccessible(true);
                Object value = f.get(builder);
                if (value != null && String.valueOf(value).contains(MARK)) {
                    return String.valueOf(value);
                }
            }
        }
        return null;
    }

    private static Method findMethod(Class<?> type, String... names) {
        for (String name : names) {
            try {
                Method m = type.getMethod(name);
                if (m.getParameterTypes().length == 0) return m;
            } catch (NoSuchMethodException ignored) {
            }
        }
        return null;
    }

    /** Hooked into rif's request task with every response, on the thread that reads its body next. */
    public static void response(Object response) {
        String s = String.valueOf(response);  // Response{protocol=.., code=.., message=.., url=...}
        int i = s.indexOf("url=");
        String url = i < 0 ? null : s.substring(i + 4, s.length() - 1);
        RESPONSE_URL.set(url);
        if (url != null && (ours(url) || url.contains("/api/info") || url.contains("/by_id/"))) {
            Log.i(TAG, "response: " + s);
        }
    }

    /** Hooked into rif's request task with the body stream of a successful response. */
    public static InputStream body(InputStream in) throws IOException {
        String url = RESPONSE_URL.get();
        RESPONSE_URL.remove();
        if (in == null || !ours(url)) {
            if (url != null && (url.contains("/api/info") || url.contains("/by_id/"))) {
                Log.i(TAG, "body not converted (not our rewrite): " + url);
            }
            return in;
        }
        String text = read(in);
        String out = convert(text);
        Log.i(TAG, "body converted for " + url + ": " + text.length() + " -> " + out.length()
                + " chars");
        return new ByteArrayInputStream(out.getBytes("UTF-8"));
    }

    /** The /comments reply as the Listing /api/info returned: its first element. */
    static String convert(String text) {
        try {
            return new JSONArray(text).getJSONObject(0).toString();
        } catch (JSONException e) {
            Log.w(TAG, "could not convert gallery response", e);
            return text;
        }
    }

    private static String read(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        for (int n; (n = in.read(buf)) >= 0; ) {
            out.write(buf, 0, n);
        }
        in.close();
        return out.toString("UTF-8");
    }
}
