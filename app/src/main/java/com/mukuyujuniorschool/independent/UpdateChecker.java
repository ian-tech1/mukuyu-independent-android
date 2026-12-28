package com.mukuyujuniorschool.independent;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.Settings;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Self-update from GitHub Releases of ian-tech1/mukuyu-independent-android.
 * When the repo is updated and CI publishes a new release, the app offers it,
 * downloads the APK with DownloadManager and opens the installer.
 * Installing over the old app keeps all local data (same package + signing key).
 * This is the ONLY network use in the app; school data never leaves the phone.
 */
public final class UpdateChecker {
    public static final String REPO = "ian-tech1/mukuyu-independent-android";
    private static final String API =
            "https://api.github.com/repos/" + REPO + "/releases/latest";

    private UpdateChecker() {}

    /** Check at most once a day automatically; manual=true always checks. */
    public static void check(Activity activity, boolean manual) {
        long last = 0;
        try { last = Long.parseLong(Db.setting(activity, "lastUpdateCheck", "0")); }
        catch (Exception ignored) {}
        if (!manual && System.currentTimeMillis() - last < 24L * 3600 * 1000) return;
        Db.putSetting(activity, "lastUpdateCheck", String.valueOf(System.currentTimeMillis()));

        new Thread(() -> {
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(API).openConnection();
                c.setRequestProperty("Accept", "application/vnd.github+json");
                c.setConnectTimeout(10000); c.setReadTimeout(10000);
                if (c.getResponseCode() != 200) throw new Exception("HTTP " + c.getResponseCode());
                StringBuilder sb = new StringBuilder();
                try (BufferedReader r = new BufferedReader(
                        new InputStreamReader(c.getInputStream(), "UTF-8"))) {
                    String line; while ((line = r.readLine()) != null) sb.append(line);
                }
                JSONObject rel = new JSONObject(sb.toString());
                String tag = rel.optString("tag_name", "");
                String apkUrl = null, apkName = "Mukuyu-Independent.apk";
                JSONArray assets = rel.optJSONArray("assets");
                if (assets != null) for (int i = 0; i < assets.length(); i++) {
                    JSONObject a = assets.getJSONObject(i);
                    if (a.optString("name").toLowerCase().endsWith(".apk")) {
                        apkUrl = a.optString("browser_download_url");
                        apkName = a.optString("name");
                        break;
                    }
                }
                String current = BuildConfig.VERSION_NAME;
                boolean newer = apkUrl != null && Calc.compareVersions(tag, current) > 0;
                String url = apkUrl, name = apkName;
                activity.runOnUiThread(() -> {
                    if (activity.isFinishing()) return;
                    if (newer) {
                        new AlertDialog.Builder(activity)
                                .setTitle("Update available: " + tag)
                                .setMessage("You have v" + current + ". Download and install "
                                        + tag + "? Your learners, marks and documents stay "
                                        + "on this phone — installing over the old app keeps all data.")
                                .setPositiveButton("Download & install",
                                        (d, w) -> download(activity, url, name))
                                .setNegativeButton("Later", null)
                                .show();
                    } else if (manual) {
                        Toast.makeText(activity, "You are up to date (v" + current + ")",
                                Toast.LENGTH_LONG).show();
                    }
                });
            } catch (Exception e) {
                if (manual) activity.runOnUiThread(() -> Toast.makeText(activity,
                        "Update check failed — check internet and try again.",
                        Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    private static void download(Activity activity, String url, String name) {
        try {
            DownloadManager dm = (DownloadManager)
                    activity.getSystemService(Context.DOWNLOAD_SERVICE);
            DownloadManager.Request req = new DownloadManager.Request(Uri.parse(url));
            req.setTitle("Mukuyu Independent update");
            req.setDescription(name);
            req.setNotificationVisibility(
                    DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            req.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name);
            req.setMimeType("application/vnd.android.package-archive");
            long id = dm.enqueue(req);
            Toast.makeText(activity, "Downloading update…", Toast.LENGTH_LONG).show();

            BroadcastReceiver receiver = new BroadcastReceiver() {
                @Override public void onReceive(Context ctx, Intent intent) {
                    long done = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1);
                    if (done != id) return;
                    try { ctx.unregisterReceiver(this); } catch (Exception ignored) {}
                    install(activity, dm, id);
                }
            };
            IntentFilter filter = new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE);
            if (Build.VERSION.SDK_INT >= 33) {
                activity.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
            } else {
                activity.registerReceiver(receiver, filter);
            }
        } catch (Exception e) {
            Toast.makeText(activity, "Download failed: " + e.getMessage(),
                    Toast.LENGTH_LONG).show();
        }
    }

    private static void install(Activity activity, DownloadManager dm, long id) {
        Uri uri = dm.getUriForDownloadedFile(id);
        if (uri == null) {
            try (Cursor cur = dm.query(new DownloadManager.Query().setFilterById(id))) {
                if (cur != null && cur.moveToFirst()) {
                    int i = cur.getColumnIndex(DownloadManager.COLUMN_LOCAL_URI);
                    if (i >= 0 && cur.getString(i) != null) uri = Uri.parse(cur.getString(i));
                }
            } catch (Exception ignored) {}
        }
        if (uri == null) {
            Toast.makeText(activity, "Update downloaded to Downloads — tap it to install.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        if (Build.VERSION.SDK_INT >= 26
                && !activity.getPackageManager().canRequestPackageInstalls()) {
            Toast.makeText(activity, "Allow “Install unknown apps” for Mukuyu Independent, "
                    + "then tap the downloaded APK in Downloads.", Toast.LENGTH_LONG).show();
            try {
                activity.startActivity(new Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + activity.getPackageName())));
            } catch (Exception ignored) {}
            return;
        }
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(uri, "application/vnd.android.package-archive");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        try { activity.startActivity(i); }
        catch (Exception e) {
            Toast.makeText(activity, "Open the APK from Downloads to install.",
                    Toast.LENGTH_LONG).show();
        }
    }
}
