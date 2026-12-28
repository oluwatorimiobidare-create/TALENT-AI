package com.talent.app;

import android.app.Activity;
import android.content.ContentResolver;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.ImageDecoder;
import android.graphics.Paint;
import android.graphics.drawable.AnimatedImageDrawable;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Size;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.Toast;
import android.widget.VideoView;

import java.io.InputStream;

/**
 * Wallpaper and color theme.
 * Layers, bottom to top: dark base, your wallpaper (image or looping video),
 * a dark dimming layer, then the HUD. The color theme is applied to the HUD
 * layer only, so your wallpaper keeps its own colors.
 * The wallpaper is a file YOU choose with Android's picker. Talent never
 * downloads artwork and needs no storage permission.
 */
public class ThemeManager {

    private static final int REQUEST_WALLPAPER = 42;
    private static final int MAX_IMAGE_SIDE = 1920;

    private static final String[] THEME_NAMES =
            {"Jarvis cyan", "Sharingan red", "Amethyst purple", "Emerald green"};

    // Each row mixes the red, green, blue channels. White stays white.
    private static final float[][] MATRICES = {
            null, // cyan: the original colors
            {0f, 0.5f, 0.5f, 0, 0,
                    0.8f, 0.1f, 0.1f, 0, 0,
                    0.7f, 0.15f, 0.15f, 0, 0,
                    0, 0, 0, 1, 0},
            {0.3f, 0.4f, 0.3f, 0, 0,
                    0.6f, 0.2f, 0.2f, 0, 0,
                    0f, 0f, 1f, 0, 0,
                    0, 0, 0, 1, 0},
            {0.8f, 0.1f, 0.1f, 0, 0,
                    0f, 0.5f, 0.5f, 0, 0,
                    0.5f, 0.2f, 0.3f, 0, 0,
                    0, 0, 0, 1, 0},
    };

    private final Activity activity;
    private final SharedPreferences prefs;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private FrameLayout holder;   // holds the wallpaper view
    private View scrim;           // dark layer over the wallpaper
    private FrameLayout ui;       // the HUD
    private VideoView videoView;
    private Drawable currentDrawable;
    private int loadToken = 0;

    private int theme;
    private int dim; // 0 to 90 percent

    public ThemeManager(Activity a) {
        activity = a;
        prefs = a.getSharedPreferences("talent", Activity.MODE_PRIVATE);
        theme = Math.max(0, Math.min(MATRICES.length - 1, prefs.getInt("theme_id", 0)));
        dim = prefs.getInt("wp_dim", 45);
    }

    /** Wraps the HUD with the wallpaper layers and applies the theme. */
    public View wrap(FrameLayout hud) {
        FrameLayout outer = new FrameLayout(activity);
        outer.setBackgroundColor(Color.rgb(5, 8, 15));

        holder = new FrameLayout(activity);
        outer.addView(holder, match());

        scrim = new View(activity);
        outer.addView(scrim, match());

        ui = hud;
        outer.addView(hud, match());

        applyTheme();
        loadWallpaper();
        return outer;
    }

    private FrameLayout.LayoutParams match() {
        return new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT);
    }

    // ---------------------------------------------------------------
    // Commands. Returns a message, or null if it is not a theme command.
    // ---------------------------------------------------------------
    public String handleCommand(Activity a, String lower) {
        String t = lower.replaceAll("[^a-z ]", "").replaceAll("\\s+", " ").trim();

        if (is(t, "change wallpaper", "set wallpaper", "choose wallpaper",
                "pick wallpaper", "wallpaper", "live wallpaper")) {
            openPicker();
            return "Choose an image, GIF or video from your phone.";
        }
        if (is(t, "remove wallpaper", "clear wallpaper", "no wallpaper")) {
            clearWallpaperSetting();
            return "Wallpaper removed.";
        }
        if (is(t, "darker wallpaper", "dim wallpaper", "darker", "dim background")) {
            dim = Math.min(90, dim + 10);
            saveDim();
            return "Wallpaper dimming is " + dim + " percent.";
        }
        if (is(t, "brighter wallpaper", "brighten wallpaper", "brighter",
                "undim wallpaper", "brighten background")) {
            dim = Math.max(0, dim - 10);
            saveDim();
            return "Wallpaper dimming is " + dim + " percent.";
        }

        int pick = -1;
        if (is(t, "cyan theme", "jarvis theme", "theme cyan", "blue theme")) {
            pick = 0;
        } else if (is(t, "red theme", "sharingan theme", "itachi theme", "theme red",
                "theme sharingan")) {
            pick = 1;
        } else if (is(t, "purple theme", "theme purple", "amethyst theme")) {
            pick = 2;
        } else if (is(t, "green theme", "theme green", "emerald theme")) {
            pick = 3;
        } else if (is(t, "change theme", "next theme", "switch theme", "theme")) {
            pick = (theme + 1) % MATRICES.length;
        }
        if (pick >= 0) {
            theme = pick;
            prefs.edit().putInt("theme_id", theme).apply();
            applyTheme();
            return "Theme set to " + THEME_NAMES[theme] + ".";
        }
        return null;
    }

    private boolean is(String t, String... options) {
        for (String o : options) {
            if (t.equals(o)) {
                return true;
            }
        }
        return false;
    }

    // ---------------------------------------------------------------
    // Theme and dimming
    // ---------------------------------------------------------------
    private void applyTheme() {
        float[] m = MATRICES[theme];
        if (m == null) {
            ui.setLayerType(View.LAYER_TYPE_NONE, null);
        } else {
            Paint p = new Paint();
            p.setColorFilter(new ColorMatrixColorFilter(new ColorMatrix(m)));
            ui.setLayerType(View.LAYER_TYPE_HARDWARE, p);
        }
    }

    private void saveDim() {
        prefs.edit().putInt("wp_dim", dim).apply();
        applyDim();
    }

    private void applyDim() {
        boolean hasWallpaper = !prefs.getString("wp_uri", "").isEmpty();
        int alpha = hasWallpaper ? Math.round(dim * 255 / 100f) : 0;
        scrim.setBackgroundColor(Color.argb(alpha, 3, 5, 10));
    }

    // ---------------------------------------------------------------
    // Choosing a wallpaper
    // ---------------------------------------------------------------
    private void openPicker() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"image/*", "video/*"});
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try {
            activity.startActivityForResult(intent, REQUEST_WALLPAPER);
        } catch (Exception e) {
            Toast.makeText(activity, "I couldn't open your phone's file picker.",
                    Toast.LENGTH_LONG).show();
        }
    }

    /** MainActivity forwards picker results here. Returns a message or null. */
    public String onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode != REQUEST_WALLPAPER) {
            return null;
        }
        if (resultCode != Activity.RESULT_OK || data == null || data.getData() == null) {
            return "No wallpaper chosen.";
        }
        Uri uri = data.getData();
        try {
            // Lets Talent open the same file again after a restart.
            activity.getContentResolver().takePersistableUriPermission(uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (Exception e) {
            // Still works this session. It may need choosing again later.
        }
        String type = activity.getContentResolver().getType(uri);
        boolean video = type != null && type.startsWith("video/");
        prefs.edit().putString("wp_uri", uri.toString())
                .putBoolean("wp_video", video).apply();
        loadWallpaper();
        return video
                ? "Live wallpaper set. Say \"darker wallpaper\" if text is hard to read."
                : "Wallpaper set. Say \"darker wallpaper\" if text is hard to read.";
    }

    private void clearWallpaperSetting() {
        prefs.edit().remove("wp_uri").remove("wp_video").apply();
        loadWallpaper();
    }

    // ---------------------------------------------------------------
    // Showing the wallpaper
    // ---------------------------------------------------------------
    private void loadWallpaper() {
        loadToken++;
        if (videoView != null) {
            videoView.stopPlayback();
            videoView = null;
        }
        currentDrawable = null;
        holder.removeAllViews();
        applyDim();

        String uriText = prefs.getString("wp_uri", "");
        if (uriText.isEmpty()) {
            return;
        }
        Uri uri = Uri.parse(uriText);
        if (prefs.getBoolean("wp_video", false)) {
            showVideo(uri);
        } else {
            showImage(uri);
        }
    }

    private void showVideo(Uri uri) {
        final VideoView v = new VideoView(activity);
        videoView = v;
        // Do not grab audio focus: it would pause your music.
        v.setAudioFocusRequest(AudioManager.AUDIOFOCUS_NONE);

        v.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
            @Override
            public void onPrepared(MediaPlayer mp) {
                mp.setLooping(true);
                mp.setVolume(0f, 0f);
                int vw = mp.getVideoWidth();
                int vh = mp.getVideoHeight();
                float hw = holder.getWidth();
                float hh = holder.getHeight();
                if (hw <= 0 || hh <= 0) {
                    hw = activity.getResources().getDisplayMetrics().widthPixels;
                    hh = activity.getResources().getDisplayMetrics().heightPixels;
                }
                if (vw > 0 && vh > 0) {
                    // Scale up so the video fills the screen (edges are cropped).
                    float scale = Math.max(hw / vw, hh / vh);
                    v.setLayoutParams(new FrameLayout.LayoutParams(
                            Math.round(vw * scale), Math.round(vh * scale), Gravity.CENTER));
                }
            }
        });
        v.setOnErrorListener(new MediaPlayer.OnErrorListener() {
            @Override
            public boolean onError(MediaPlayer mp, int what, int extra) {
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        Toast.makeText(activity, "I couldn't play that video. Try a "
                                        + "1080p MP4, or choose the wallpaper again.",
                                Toast.LENGTH_LONG).show();
                        clearWallpaperSetting();
                    }
                });
                return true;
            }
        });

        holder.addView(v, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT,
                Gravity.CENTER));
        try {
            v.setVideoURI(uri);
            v.start();
        } catch (Exception e) {
            Toast.makeText(activity, "I couldn't open that video.", Toast.LENGTH_LONG).show();
        }
    }

    private void showImage(final Uri uri) {
        final int token = loadToken;
        new Thread(new Runnable() {
            @Override
            public void run() {
                Drawable d = null;
                try {
                    d = decode(uri);
                } catch (Exception e) {
                    d = null;
                } catch (OutOfMemoryError e) {
                    d = null;
                }
                final Drawable result = d;
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (token != loadToken) {
                            return; // a newer wallpaper was chosen meanwhile
                        }
                        if (result == null) {
                            Toast.makeText(activity, "I couldn't load that image. "
                                    + "Choose the wallpaper again.", Toast.LENGTH_LONG).show();
                            return;
                        }
                        ImageView iv = new ImageView(activity);
                        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                        iv.setImageDrawable(result);
                        holder.addView(iv, match());
                        currentDrawable = result;
                        startAnimation(result);
                    }
                });
            }
        }).start();
    }

    private Drawable decode(Uri uri) throws Exception {
        if (Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.Source src =
                    ImageDecoder.createSource(activity.getContentResolver(), uri);
            return ImageDecoder.decodeDrawable(src, new ImageDecoder.OnHeaderDecodedListener() {
                @Override
                public void onHeaderDecoded(ImageDecoder decoder,
                                            ImageDecoder.ImageInfo info,
                                            ImageDecoder.Source source) {
                    Size size = info.getSize();
                    int longest = Math.max(size.getWidth(), size.getHeight());
                    if (longest > MAX_IMAGE_SIDE) {
                        float f = (float) MAX_IMAGE_SIDE / longest;
                        decoder.setTargetSize(Math.round(size.getWidth() * f),
                                Math.round(size.getHeight() * f));
                    }
                }
            });
        }

        // Older phones: still images only.
        ContentResolver cr = activity.getContentResolver();
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        InputStream in = cr.openInputStream(uri);
        BitmapFactory.decodeStream(in, null, bounds);
        in.close();
        int sample = 1;
        while (Math.max(bounds.outWidth, bounds.outHeight) / sample > MAX_IMAGE_SIDE) {
            sample *= 2;
        }
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = sample;
        in = cr.openInputStream(uri);
        Bitmap bmp = BitmapFactory.decodeStream(in, null, opts);
        in.close();
        if (bmp == null) {
            throw new Exception("not an image");
        }
        return new BitmapDrawable(activity.getResources(), bmp);
    }

    private void startAnimation(Drawable d) {
        if (Build.VERSION.SDK_INT >= 28 && d instanceof AnimatedImageDrawable) {
            AnimatedImageDrawable a = (AnimatedImageDrawable) d;
            a.setRepeatCount(AnimatedImageDrawable.REPEAT_INFINITE);
            a.start();
        }
    }

    // ---------------------------------------------------------------
    // Save battery: pause the wallpaper when you leave Talent
    // ---------------------------------------------------------------
    public void pause() {
        if (videoView != null) {
            videoView.pause();
        }
        if (Build.VERSION.SDK_INT >= 28 && currentDrawable instanceof AnimatedImageDrawable) {
            ((AnimatedImageDrawable) currentDrawable).stop();
        }
    }

    public void resume() {
        if (videoView != null) {
            videoView.start();
        }
        if (currentDrawable != null) {
            startAnimation(currentDrawable);
        }
    }
}
