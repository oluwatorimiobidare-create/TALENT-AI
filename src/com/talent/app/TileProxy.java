package com.talent.app;

import android.content.Context;
import android.webkit.WebResourceResponse;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.UnknownHostException;
import java.util.HashMap;
import java.util.concurrent.Semaphore;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Downloads OpenStreetMap tiles for the school map, following OpenStreetMap's
 * tile usage policy: an identifying User-Agent and Referer, caching for at
 * least 7 days, and at most 2 downloads at the same time.
 * Only tile.openstreetmap.org tile addresses are accepted.
 */
public class TileProxy {

    public interface Listener {
        /** Called with a problem message, or "" when tiles work again. */
        void onProblem(String message);
    }

    public static final String USER_AGENT =
            "Talent/2.1 (personal Android assistant app; built on a phone)";
    public static final String REFERER = "https://talent.local/";

    private static final Pattern TILE = Pattern.compile(
            "^https://tile\\.openstreetmap\\.org/(\\d{1,2})/(\\d{1,7})/(\\d{1,7})\\.png$");
    private static final long MAX_AGE_MS = 7L * 24 * 60 * 60 * 1000;

    private final File dir;
    private final Listener listener;
    private final Semaphore slots = new Semaphore(2); // at most 2 downloads at once
    private String lastProblem = "";

    public TileProxy(Context context, Listener l) {
        listener = l;
        dir = new File(context.getCacheDir(), "osm_tiles");
        dir.mkdirs();
        // Tidy up: delete tiles older than 14 days.
        File[] files = dir.listFiles();
        if (files != null) {
            long limit = System.currentTimeMillis() - 14L * 24 * 60 * 60 * 1000;
            for (File f : files) {
                if (f.lastModified() < limit) {
                    f.delete();
                }
            }
        }
    }

    public WebResourceResponse fetch(String url) {
        Matcher m = TILE.matcher(url);
        if (!m.matches() || Integer.parseInt(m.group(1)) > 19) {
            return error(403, "Blocked");
        }
        File file = new File(dir, m.group(1) + "_" + m.group(2) + "_" + m.group(3) + ".png");
        if (isFresh(file)) {
            return serve(file);
        }

        try {
            slots.acquire();
        } catch (InterruptedException e) {
            return error(503, "Busy");
        }
        try {
            if (isFresh(file)) {
                return serve(file); // another thread just downloaded it
            }
            HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
            try {
                c.setConnectTimeout(8000);
                c.setReadTimeout(8000);
                c.setRequestProperty("User-Agent", USER_AGENT);
                c.setRequestProperty("Referer", REFERER);
                int status = c.getResponseCode();
                if (status != 200) {
                    problem(status == 403
                            ? "OpenStreetMap refused the tile request (403). The map may be "
                            + "blocked for this app."
                            : "Map tile server error " + status + ".");
                    return fallback(file, status);
                }
                File tmp = new File(dir, "tmp_" + System.nanoTime());
                InputStream in = c.getInputStream();
                OutputStream out = new FileOutputStream(tmp);
                byte[] buffer = new byte[8192];
                int n;
                while ((n = in.read(buffer)) > 0) {
                    out.write(buffer, 0, n);
                }
                out.close();
                in.close();
                tmp.renameTo(file);
                problem("");
                return serve(file);
            } finally {
                c.disconnect();
            }
        } catch (UnknownHostException e) {
            problem("No internet connection. New map tiles can't load.");
            return fallback(file, 504);
        } catch (Exception e) {
            problem("Map tiles couldn't load (" + e.getClass().getSimpleName() + ").");
            return fallback(file, 504);
        } finally {
            slots.release();
        }
    }

    private boolean isFresh(File f) {
        return f.exists() && f.length() > 0
                && System.currentTimeMillis() - f.lastModified() < MAX_AGE_MS;
    }

    /** If a download fails, an older cached copy is better than a blank tile. */
    private WebResourceResponse fallback(File f, int status) {
        if (f.exists() && f.length() > 0) {
            return serve(f);
        }
        return error(status, "Unavailable");
    }

    private WebResourceResponse serve(File f) {
        try {
            return new WebResourceResponse("image/png", null, new FileInputStream(f));
        } catch (Exception e) {
            return error(404, "Not found");
        }
    }

    private void problem(String message) {
        if (!message.equals(lastProblem)) {
            lastProblem = message;
            listener.onProblem(message);
        }
    }

    public static WebResourceResponse error(int code, String reason) {
        return new WebResourceResponse("text/plain", "UTF-8", code, reason,
                new HashMap<String, String>(), new ByteArrayInputStream(new byte[0]));
    }
}
