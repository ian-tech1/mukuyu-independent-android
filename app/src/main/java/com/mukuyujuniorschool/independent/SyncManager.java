package com.mukuyujuniorschool.independent;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * Optional teacher sync for Mukuyu Independent.
 *
 * Backend: a DEDICATED Supabase project for this app only (free tier) —
 * independent from the Mukuyu website database. Only the publishable anon
 * key ships in the APK (BuildConfig, injected by CI secrets); Row Level
 * Security in supabase/schema.sql restricts every row to members of its
 * school. Never put the service_role key in the app or repo.
 *
 * Model: offline-first. Local Room DB is source of truth on the phone.
 * Each record has uuid + updatedAt + deleted tombstone + deviceId.
 * Sync pushes local records changed since last push and pulls remote
 * records changed since last pull from generic `sync_records` rows
 * (entity_type + JSON payload). Conflicts: last-write-wins by updatedAt,
 * tie broken by deviceId (see {@link #remoteWins}).
 *
 * If SUPABASE_URL / SUPABASE_ANON_KEY are not configured at build time,
 * sync is disabled and the app works fully offline/local as before.
 */
public final class SyncManager {
    private SyncManager() {}

    public interface Callback { void done(boolean ok, String message); }

    public static boolean configured() {
        return BuildConfig.SUPABASE_URL != null && !BuildConfig.SUPABASE_URL.isEmpty()
                && BuildConfig.SUPABASE_ANON_KEY != null && !BuildConfig.SUPABASE_ANON_KEY.isEmpty();
    }
    public static boolean loggedIn(Context c) {
        return !Db.setting(c, "syncAccessToken", "").isEmpty()
                && !Db.setting(c, "syncSchoolId", "").isEmpty();
    }
    public static String deviceId(Context c) {
        String id = Db.setting(c, "deviceId", "");
        if (id.isEmpty()) { id = UUID.randomUUID().toString(); Db.putSetting(c, "deviceId", id); }
        return id;
    }
    /** Stamp a record before insert/update. Call from UI save paths. */
    public static String stamp(Context c, String uuid) {
        return (uuid == null || uuid.isEmpty()) ? UUID.randomUUID().toString() : uuid;
    }

    /** Last-write-wins: newer updatedAt wins; equal -> larger deviceId wins. */
    public static boolean remoteWins(long localUpdatedAt, String localDevice,
                                     long remoteUpdatedAt, String remoteDevice) {
        if (remoteUpdatedAt != localUpdatedAt) return remoteUpdatedAt > localUpdatedAt;
        String l = localDevice == null ? "" : localDevice;
        String r = remoteDevice == null ? "" : remoteDevice;
        return r.compareTo(l) > 0;
    }

    // ---------- Auth + school membership (Supabase Auth REST + RPC) ----------
    public static void signUp(Context c, String email, String password, Callback cb) {
        auth(c, "/auth/v1/signup", email, password, cb);
    }
    public static void signIn(Context c, String email, String password, Callback cb) {
        auth(c, "/auth/v1/token?grant_type=password", email, password, cb);
    }
    private static void auth(Context c, String path, String email, String password, Callback cb) {
        if (!configured()) { cb.done(false, "Sync backend not configured in this build"); return; }
        new Thread(() -> {
            try {
                JSONObject body = new JSONObject().put("email", email).put("password", password);
                JSONObject r = request(c, "POST", path, body, false);
                String token = r.optString("access_token");
                if (token.isEmpty()) { // email confirmation may be required
                    cb.done(true, "Account created. Confirm email if asked, then Sign in.");
                    return;
                }
                saveSession(c, r, email);
                cb.done(true, "Signed in as " + email);
            } catch (Exception e) { cb.done(false, "Sign-in failed: " + e.getMessage()); }
        }).start();
    }
    private static void saveSession(Context c, JSONObject r, String email) {
        Db.putSetting(c, "syncAccessToken", r.optString("access_token"));
        Db.putSetting(c, "syncRefreshToken", r.optString("refresh_token"));
        Db.putSetting(c, "syncEmail", email);
        JSONObject user = r.optJSONObject("user");
        if (user != null) Db.putSetting(c, "syncUserId", user.optString("id"));
    }
    public static void signOut(Context c) {
        for (String k : new String[]{"syncAccessToken","syncRefreshToken","syncSchoolId",
                "syncSchoolCode","syncRole","lastPushAt","lastPullAt"})
            Db.putSetting(c, k, "");
    }

    /** Admin creates a school; returns invite code teachers use to join. */
    public static void createSchool(Context c, String schoolName, Callback cb) {
        rpc(c, "create_school", new JSONObject(), schoolName, cb);
    }
    /** Teacher joins with invite code from admin. Role defaults to teacher. */
    public static void joinSchool(Context c, String inviteCode, Callback cb) {
        rpc(c, "join_school", new JSONObject(), inviteCode, cb);
    }
    private static void rpc(Context c, String fn, JSONObject body, String arg, Callback cb) {
        if (!configured()) { cb.done(false, "Sync backend not configured in this build"); return; }
        new Thread(() -> {
            try {
                if (fn.equals("create_school")) body.put("school_name", arg);
                else body.put("invite_code", arg.trim().toUpperCase());
                JSONObject r = request(c, "POST", "/rest/v1/rpc/" + fn, body, true);
                Db.putSetting(c, "syncSchoolId", r.optString("school_id"));
                Db.putSetting(c, "syncSchoolCode", r.optString("invite_code"));
                Db.putSetting(c, "syncRole", r.optString("role", "teacher"));
                cb.done(true, "School ready. Invite code: " + r.optString("invite_code")
                        + " (" + r.optString("role") + ")");
            } catch (Exception e) { cb.done(false, e.getMessage()); }
        }).start();
    }

    // ---------- Sync push/pull ----------
    public static void syncNow(Context c, Callback cb) {
        if (!configured()) { cb.done(false, "Sync backend not configured in this build"); return; }
        if (!loggedIn(c)) { cb.done(false, "Sign in and join/create a school first (Settings)"); return; }
        new Thread(() -> {
            try {
                int pushed = push(c);
                int pulled = pull(c);
                Db.putSetting(c, "lastSyncAt", String.valueOf(System.currentTimeMillis()));
                cb.done(true, "Synced ✓ pushed " + pushed + ", received " + pulled);
            } catch (Exception e) { cb.done(false, "Sync failed (will retry): " + e.getMessage()); }
        }).start();
    }

    private static int push(Context c) throws Exception {
        Db.AppDb db = Db.get(c);
        long since = parseLong(Db.setting(c, "lastPushAt", "0"));
        String schoolId = Db.setting(c, "syncSchoolId", "");
        JSONArray rows = new JSONArray();
        long max = since;
        for (Db.Learner l : db.learners().allSync()) if (l.updatedAt > since) {
            rows.put(row(schoolId, "learner", l.uuid, l.updatedAt, l.deleted, l.deviceId,
                    new JSONObject().put("name", l.name).put("admissionNo", l.admissionNo)
                            .put("grade", l.grade).put("stream", l.stream)
                            .put("guardian", l.guardian).put("phone", l.phone)));
            max = Math.max(max, l.updatedAt);
        }
        for (Db.Staff s : db.staff().allSync()) if (s.updatedAt > since) {
            rows.put(row(schoolId, "staff", s.uuid, s.updatedAt, s.deleted, s.deviceId,
                    new JSONObject().put("name", s.name).put("role", s.role)
                            .put("subject", s.subject).put("phone", s.phone)));
            max = Math.max(max, s.updatedAt);
        }
        for (Db.Mark m : db.marks().allSync()) if (m.updatedAt > since) {
            String learnerUuid = m.learnerUuid;
            if (learnerUuid == null || learnerUuid.isEmpty()) {
                Db.Learner l = db.learners().byId(m.learnerId);
                learnerUuid = l == null ? "" : l.uuid;
            }
            rows.put(row(schoolId, "mark", m.uuid, m.updatedAt, m.deleted, m.deviceId,
                    new JSONObject().put("learnerUuid", learnerUuid).put("subject", m.subject)
                            .put("term", m.term).put("exam", m.exam).put("year", m.year).put("score", m.score)));
            max = Math.max(max, m.updatedAt);
        }
        for (Db.TimetableEntry t : db.timetable().allSync()) if (t.updatedAt > since) {
            rows.put(row(schoolId, "timetable", t.uuid, t.updatedAt, t.deleted, t.deviceId,
                    new JSONObject().put("day", t.day).put("time", t.time).put("grade", t.grade)
                            .put("subject", t.subject).put("teacher", t.teacher)));
            max = Math.max(max, t.updatedAt);
        }
        if (rows.length() > 0)
            requestArray(c, "POST", "/rest/v1/sync_records?on_conflict=school_id,entity_type,entity_uuid",
                    rows, true);
        Db.putSetting(c, "lastPushAt", String.valueOf(max));
        return rows.length();
    }

    private static JSONObject row(String schoolId, String type, String uuid, long updatedAt,
                                  int deleted, String deviceId, JSONObject payload) throws Exception {
        return new JSONObject().put("school_id", schoolId).put("entity_type", type)
                .put("entity_uuid", uuid).put("payload", payload)
                .put("updated_at_ms", updatedAt).put("deleted", deleted != 0)
                .put("device_id", deviceId == null ? "" : deviceId);
    }

    private static int pull(Context c) throws Exception {
        Db.AppDb db = Db.get(c);
        long since = parseLong(Db.setting(c, "lastPullAt", "0"));
        String schoolId = Db.setting(c, "syncSchoolId", "");
        String path = "/rest/v1/sync_records?school_id=eq." + schoolId
                + "&updated_at_ms=gt." + since + "&order=updated_at_ms.asc&limit=1000";
        JSONArray rows = requestArray(c, "GET", path, null, true);
        long max = since; int applied = 0;
        // Learners first so marks can resolve learnerUuid.
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < rows.length(); i++) {
                JSONObject r = rows.getJSONObject(i);
                String type = r.optString("entity_type");
                if ((pass == 0) != type.equals("learner")) continue;
                max = Math.max(max, r.optLong("updated_at_ms"));
                if (apply(db, r)) applied++;
            }
        }
        Db.putSetting(c, "lastPullAt", String.valueOf(max));
        return applied;
    }

    private static boolean apply(Db.AppDb db, JSONObject r) {
        String type = r.optString("entity_type"), uuid = r.optString("entity_uuid");
        long upd = r.optLong("updated_at_ms");
        int del = r.optBoolean("deleted") ? 1 : 0;
        String dev = r.optString("device_id");
        JSONObject p = r.optJSONObject("payload");
        if (p == null) p = new JSONObject();
        switch (type) {
            case "learner": {
                Db.Learner l = db.learners().byUuid(uuid);
                if (l != null && !remoteWins(l.updatedAt, l.deviceId, upd, dev)) return false;
                if (l == null) l = new Db.Learner();
                l.uuid = uuid; l.updatedAt = upd; l.deleted = del; l.deviceId = dev;
                l.name = p.optString("name"); l.admissionNo = p.optString("admissionNo");
                l.grade = p.optString("grade"); l.stream = p.optString("stream");
                l.guardian = p.optString("guardian"); l.phone = p.optString("phone");
                if (l.id == 0) db.learners().insert(l); else db.learners().update(l);
                return true;
            }
            case "staff": {
                Db.Staff s = db.staff().byUuid(uuid);
                if (s != null && !remoteWins(s.updatedAt, s.deviceId, upd, dev)) return false;
                if (s == null) s = new Db.Staff();
                s.uuid = uuid; s.updatedAt = upd; s.deleted = del; s.deviceId = dev;
                s.name = p.optString("name"); s.role = p.optString("role");
                s.subject = p.optString("subject"); s.phone = p.optString("phone");
                if (s.id == 0) db.staff().insert(s); else db.staff().update(s);
                return true;
            }
            case "mark": {
                Db.Mark m = db.marks().byUuid(uuid);
                if (m != null && !remoteWins(m.updatedAt, m.deviceId, upd, dev)) return false;
                if (m == null) m = new Db.Mark();
                m.uuid = uuid; m.updatedAt = upd; m.deleted = del; m.deviceId = dev;
                m.learnerUuid = p.optString("learnerUuid");
                Db.Learner l = db.learners().byUuid(m.learnerUuid);
                m.learnerId = l == null ? 0 : l.id;
                m.subject = p.optString("subject"); m.term = p.optString("term", "Term 1"); m.exam = MainActivity.normExam(p.optString("exam", "CAT 1"));
                m.year = p.optString("year"); m.score = p.optDouble("score");
                if (m.id == 0) db.marks().insert(m); else db.marks().update(m);
                return true;
            }
            case "timetable": {
                Db.TimetableEntry t = db.timetable().byUuid(uuid);
                if (t != null && !remoteWins(t.updatedAt, t.deviceId, upd, dev)) return false;
                if (t == null) t = new Db.TimetableEntry();
                t.uuid = uuid; t.updatedAt = upd; t.deleted = del; t.deviceId = dev;
                t.day = p.optString("day", "Monday"); t.time = p.optString("time");
                t.grade = p.optString("grade"); t.subject = p.optString("subject");
                t.teacher = p.optString("teacher");
                if (t.id == 0) db.timetable().insert(t); else db.timetable().update(t);
                return true;
            }
            default: return false;
        }
    }

    /** Auto-sync when connectivity returns (and once on app start). */
    public static void autoSyncOnReconnect(Context c) {
        if (!configured() || !loggedIn(c)) return;
        syncNow(c, (ok, msg) -> {});
        try {
            ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return;
            cm.registerNetworkCallback(new NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(),
                    new ConnectivityManager.NetworkCallback() {
                        @Override public void onAvailable(Network n) {
                            syncNow(c, (ok, msg) -> {});
                        }
                    });
        } catch (Exception ignored) {}
    }

    // ---------- HTTP ----------
    private static JSONObject request(Context c, String method, String path,
                                      JSONObject body, boolean auth) throws Exception {
        String s = http(c, method, path, body == null ? null : body.toString(), auth);
        return s.trim().isEmpty() ? new JSONObject() : new JSONObject(s);
    }
    private static JSONArray requestArray(Context c, String method, String path,
                                         JSONArray body, boolean auth) throws Exception {
        String s = http(c, method, path, body == null ? null : body.toString(), auth);
        return s.trim().isEmpty() ? new JSONArray() : new JSONArray(s);
    }
    private static String http(Context c, String method, String path, String body,
                               boolean auth) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(
                BuildConfig.SUPABASE_URL.replaceAll("/+$", "") + path).openConnection();
        conn.setRequestMethod(method);
        conn.setConnectTimeout(15000); conn.setReadTimeout(30000);
        conn.setRequestProperty("apikey", BuildConfig.SUPABASE_ANON_KEY);
        conn.setRequestProperty("Content-Type", "application/json");
        conn.setRequestProperty("Prefer", "resolution=merge-duplicates,return=minimal");
        if (auth) conn.setRequestProperty("Authorization",
                "Bearer " + Db.setting(c, "syncAccessToken", ""));
        if (body != null) {
            conn.setDoOutput(true);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(body.getBytes(StandardCharsets.UTF_8));
            }
        }
        int code = conn.getResponseCode();
        InputStream in = code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream();
        StringBuilder sb = new StringBuilder();
        if (in != null) try (BufferedReader r = new BufferedReader(
                new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line; while ((line = r.readLine()) != null) sb.append(line);
        }
        if (code < 200 || code >= 300)
            throw new Exception("HTTP " + code + " " + sb);
        return sb.toString();
    }
    private static long parseLong(String s) {
        try { return Long.parseLong(s); } catch (Exception e) { return 0; }
    }
}
