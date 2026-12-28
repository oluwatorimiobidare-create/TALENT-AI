package com.talent.app;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.ViewGroup;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.Toast;

import org.json.JSONObject;

/**
 * Shows the live school map. The page and map library are bundled inside
 * Talent. The ONLY network traffic allowed is OpenStreetMap map tiles.
 */
public class MapActivity extends Activity {

    private WebView web;
    private TileProxy tiles;
    private boolean started = false;
    private String config = "{}";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        SharedPreferences prefs = getSharedPreferences("talent", MODE_PRIVATE);
        try {
            JSONObject cfg = new JSONObject();
            cfg.put("name", prefs.getString("school_name", "School"));
            cfg.put("lat", Double.parseDouble(prefs.getString("school_lat", "")));
            cfg.put("lon", Double.parseDouble(prefs.getString("school_lon", "")));
            cfg.put("south", Double.parseDouble(prefs.getString("school_south", "")));
            cfg.put("north", Double.parseDouble(prefs.getString("school_north", "")));
            cfg.put("west", Double.parseDouble(prefs.getString("school_west", "")));
            cfg.put("east", Double.parseDouble(prefs.getString("school_east", "")));
            config = cfg.toString();
        } catch (Exception e) {
            Toast.makeText(this, "No school set yet. Say \"set my school\" in Talent.",
                    Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        tiles = new TileProxy(this, new TileProxy.Listener() {
            @Override
            public void onProblem(final String message) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (web != null) {
                            web.evaluateJavascript(
                                    "setNotice(" + JSONObject.quote(message) + ")", null);
                        }
                    }
                });
            }
        });

        try {
            web = new WebView(this);
        } catch (Exception e) {
            Toast.makeText(this, "Android System WebView isn't available on this phone.",
                    Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        web.setBackgroundColor(Color.rgb(5, 8, 15));

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);          // the map needs it
        s.setDomStorageEnabled(true);          // saves your pins on this phone
        s.setAllowFileAccess(false);           // assets still work
        s.setAllowContentAccess(false);
        s.setAllowFileAccessFromFileURLs(false);
        s.setAllowUniversalAccessFromFileURLs(false);
        s.setGeolocationEnabled(false);
        s.setBuiltInZoomControls(false);

        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                if (!started) {
                    started = true;
                    view.evaluateJavascript("initMap(" + config + ")", null);
                }
            }

            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view,
                                                              WebResourceRequest request) {
                Uri uri = request.getUrl();
                String scheme = uri.getScheme();
                if ("file".equals(scheme) || "data".equals(scheme)) {
                    return null; // Talent's own page and files
                }
                if ("https".equals(scheme) && "tile.openstreetmap.org".equals(uri.getHost())) {
                    return tiles.fetch(uri.toString());
                }
                return TileProxy.error(403, "Blocked"); // everything else is blocked
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                // Only the OpenStreetMap credit link may open (in your browser).
                Uri uri = request.getUrl();
                String host = uri.getHost();
                if ("https".equals(uri.getScheme()) && host != null
                        && (host.equals("openstreetmap.org")
                        || host.equals("www.openstreetmap.org"))) {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, uri));
                    } catch (Exception e) {
                        // No browser: ignore.
                    }
                }
                return true; // never navigate away inside the map
            }
        });

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.rgb(5, 8, 15));
        root.addView(web, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);

        web.loadUrl("file:///android_asset/map.html");
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (web != null) {
            web.onPause();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (web != null) {
            web.onResume();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (web != null) {
            web.destroy();
            web = null;
        }
    }
}
