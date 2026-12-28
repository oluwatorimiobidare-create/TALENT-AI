package com.talent.app;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.net.TrafficStats;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.BatteryManager;
import android.os.Environment;
import android.os.StatFs;
import android.os.SystemClock;

import java.io.BufferedReader;
import java.io.FileReader;

/**
 * Collects phone stats using normal Android APIs. Call refresh() about once a
 * second, then read the public fields. Anything the phone will not tell us is
 * left at -1 or 0 and the screen shows "N/A".
 */
public class SystemStats {

    public int batteryPercent = -1;
    public boolean charging = false;
    public float batteryTempC = -1;

    public long storageTotal = 0;
    public long storageFree = 0;
    public long ramTotal = 0;
    public long ramFree = 0;

    public float cpuFraction = -1;   // -1 means "not available"
    public String cpuSource = "N/A"; // CLOCK, LOAD or N/A
    public int cpuCores;

    public String networkType = "OFFLINE";
    public int wifiLinkMbps = -1;
    public int wifiSignalPercent = -1;
    public float downMbps = 0;
    public float upMbps = 0;

    public long uptimeMs = 0;

    private final Context context;
    private long lastRx = -1;
    private long lastTx = -1;
    private long lastTime = 0;

    public SystemStats(Context c) {
        context = c.getApplicationContext();
        cpuCores = Runtime.getRuntime().availableProcessors();
    }

    public void refresh() {
        readBattery();
        readStorage();
        readRam();
        readCpu();
        readNetwork();
        uptimeMs = SystemClock.elapsedRealtime();
    }

    private void readBattery() {
        // The battery broadcast is "sticky": we can read it without waiting.
        Intent i = context.registerReceiver(null,
                new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (i == null) {
            return;
        }
        int level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
        if (level >= 0 && scale > 0) {
            batteryPercent = Math.round(level * 100f / scale);
        }
        int status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        charging = status == BatteryManager.BATTERY_STATUS_CHARGING
                || status == BatteryManager.BATTERY_STATUS_FULL;
        int temp = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1);
        batteryTempC = temp >= 0 ? temp / 10f : -1;
    }

    private void readStorage() {
        try {
            StatFs fs = new StatFs(Environment.getDataDirectory().getPath());
            storageTotal = fs.getTotalBytes();
            storageFree = fs.getAvailableBytes();
        } catch (Exception e) {
            storageTotal = 0;
        }
    }

    private void readRam() {
        try {
            ActivityManager am =
                    (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
            ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(info);
            ramTotal = info.totalMem;
            ramFree = info.availMem;
        } catch (Exception e) {
            ramTotal = 0;
        }
    }

    private void readCpu() {
        // Method 1: how fast the CPU cores are running right now (if readable).
        float sum = 0;
        int readable = 0;
        for (int i = 0; i < cpuCores; i++) {
            String base = "/sys/devices/system/cpu/cpu" + i + "/cpufreq/";
            long cur = readLong(base + "scaling_cur_freq");
            long max = readLong(base + "cpuinfo_max_freq");
            if (cur > 0 && max > 0) {
                sum += (float) cur / max;
                readable++;
            }
        }
        if (readable > 0) {
            cpuFraction = Math.min(1f, sum / readable);
            cpuSource = "CLOCK";
            return;
        }

        // Method 2: system load average (if readable).
        try (BufferedReader r = new BufferedReader(new FileReader("/proc/loadavg"))) {
            String line = r.readLine();
            if (line != null) {
                float load = Float.parseFloat(line.trim().split(" ")[0]);
                cpuFraction = Math.max(0f, Math.min(1f, load / cpuCores));
                cpuSource = "LOAD";
                return;
            }
        } catch (Exception e) {
            // Android blocked it. Fall through to "not available".
        }

        cpuFraction = -1;
        cpuSource = "N/A";
    }

    private long readLong(String path) {
        try (BufferedReader r = new BufferedReader(new FileReader(path))) {
            String line = r.readLine();
            return line == null ? -1 : Long.parseLong(line.trim());
        } catch (Exception e) {
            return -1;
        }
    }

    private void readNetwork() {
        networkType = "OFFLINE";
        wifiLinkMbps = -1;
        wifiSignalPercent = -1;

        try {
            ConnectivityManager cm = (ConnectivityManager)
                    context.getSystemService(Context.CONNECTIVITY_SERVICE);
            NetworkCapabilities caps = cm.getNetworkCapabilities(cm.getActiveNetwork());
            if (caps != null) {
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                    networkType = "WI-FI";
                } else if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) {
                    networkType = "MOBILE";
                } else if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) {
                    networkType = "ETHERNET";
                } else {
                    networkType = "ONLINE";
                }
            }
        } catch (Exception e) {
            networkType = "UNKNOWN";
        }

        if (networkType.equals("WI-FI")) {
            try {
                WifiManager wm = (WifiManager)
                        context.getSystemService(Context.WIFI_SERVICE);
                WifiInfo info = wm.getConnectionInfo();
                if (info != null) {
                    if (info.getLinkSpeed() > 0) {
                        wifiLinkMbps = info.getLinkSpeed();
                    }
                    int rssi = info.getRssi();
                    wifiSignalPercent = Math.max(0, Math.min(100, (rssi + 100) * 2));
                }
            } catch (Exception e) {
                // Leave as -1 (shown as "--").
            }
        }

        // Live speed: how many bytes this phone moved since last second.
        long rx = TrafficStats.getTotalRxBytes();
        long tx = TrafficStats.getTotalTxBytes();
        long now = SystemClock.elapsedRealtime();
        if (rx != TrafficStats.UNSUPPORTED && tx != TrafficStats.UNSUPPORTED
                && lastRx >= 0 && now > lastTime) {
            float secs = (now - lastTime) / 1000f;
            downMbps = Math.max(0f, (rx - lastRx) * 8f / 1000000f / secs);
            upMbps = Math.max(0f, (tx - lastTx) * 8f / 1000000f / secs);
        } else {
            downMbps = 0;
            upMbps = 0;
        }
        if (rx == TrafficStats.UNSUPPORTED || tx == TrafficStats.UNSUPPORTED) {
            lastRx = -1;
            lastTx = -1;
        } else {
            lastRx = rx;
            lastTx = tx;
        }
        lastTime = now;
    }
}
