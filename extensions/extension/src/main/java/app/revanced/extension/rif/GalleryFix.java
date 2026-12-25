package app.revanced.extension.rif;

import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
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
 */
@SuppressWarnings("unused")
public final class GalleryFix {
    private static final String TAG = "RifGalleryFix";
    private static final String MARK = "rifgalleryfix=";
    private static final Pattern INFO =
            Pattern.compile("^https://(oauth|www)\\.reddit\\.com/api/info(?:\\.json)?/?\\?(.*)$");
    private static final Pattern INFO_ID = Pattern.compile("(?:^|&)id=t3_([a-z0-9]+)(?:&|$)");
    private static final ThreadLocal<String> RESPONSE_URL = new ThreadLocal<>();

    private GalleryFix() {}

    /** Hooked into OkHttp's Request.Builder.url(String): every rif request URL. */
    public static String url(String url) {
        if (url == null) return null;
        Matcher m = INFO.matcher(url);
        if (!m.matches()) return url;
        String query = m.group(2);
        Matcher id = INFO_ID.matcher(query);
        if (!id.find()) {
            return url;  // several ids or a url= lookup: nothing we can map, leave it
        }
        String raw = query.contains("raw_json=1") ? "raw_json=1&" : "";
        return "https://" + m.group(1) + ".reddit.com/comments/" + id.group(1) + ".json?" + raw
                + "limit=1&" + MARK + "info";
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

    /** Hooked into rif's request task with every response, on the thread that reads its body next. */
    public static void response(Object response) {
        String s = String.valueOf(response);  // Response{protocol=.., code=.., message=.., url=...}
        int i = s.indexOf("url=");
        RESPONSE_URL.set(i < 0 ? null : s.substring(i + 4, s.length() - 1));
    }

    /** Hooked into rif's request task with the body stream of a successful response. */
    public static InputStream body(InputStream in) throws IOException {
        String url = RESPONSE_URL.get();
        RESPONSE_URL.remove();
        if (in == null || !ours(url)) return in;
        String text = read(in);
        return new ByteArrayInputStream(convert(text).getBytes("UTF-8"));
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
