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
import java.util.Locale;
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
        return BuildConfig.SUPABASE_URL != null && BuildConfig.SUPABASE_URL.trim().startsWith("https://")
                && BuildConfig.SUPABASE_ANON_KEY != null && !BuildConfig.SUPABASE_ANON_KEY.trim().isEmpty();
    }
    /** Signed in to an account (school may not be joined yet). */
    public static boolean signedIn(Context c) {
        return !Db.setting(c, "syncAccessToken", "").isEmpty()
                || !Db.setting(c, "syncRefreshToken", "").isEmpty();
    }
    /** Signed in AND in a school: ready to sync. */
    public static boolean loggedIn(Context c) {
        return signedIn(c) && !Db.setting(c, "syncSchoolId", "").isEmpty();
    }
    public static String email(Context c){return Db.setting(c,"syncEmail","");}
    public static String schoolCode(Context c){return Db.setting(c,"syncSchoolCode","");}
    public static String role(Context c){return Db.setting(c,"syncRole","");}
    public static String normalizeEmail(String e){return e==null?"":e.trim().toLowerCase(Locale.US);}
    public static String validateEmail(String e){
        e=normalizeEmail(e);
        if(e.isEmpty())return "Enter your email address.";
        if(!e.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]{2,}$"))return "That email address does not look correct.";
        return "";
    }
    public static String validatePassword(String p){
        if(p==null||p.isEmpty())return "Enter your password.";
        if(p.length()<6)return "Password must be at least 6 characters.";
        return "";
    }
    public static String validateInvite(String code){
        String c=code==null?"":code.trim().toUpperCase(Locale.US);
        if(c.isEmpty())return "Enter the school invite code from the admin.";
        if(!c.matches("[A-Z0-9]{8}"))return "Invite code is 8 letters/numbers, e.g. A1B2C3D4.";
        return "";
    }
    /** Turn Supabase/HTTP errors into plain teacher-friendly messages. */
    public static String friendlyError(int code, String body){
        String b=body==null?"":body.toLowerCase(Locale.US);
        if(b.contains("invalid login credentials"))return "Wrong email or password. Check both and try again, or tap Forgot password.";
        if(b.contains("email not confirmed"))return "Email not confirmed yet. Open the confirmation email, then sign in.";
        if(b.contains("user already registered")||b.contains("already been registered"))return "Account already exists. Tap Sign in instead.";
        if(b.contains("password should be at least")||b.contains("weak password"))return "Password is too weak. Use at least 6 characters.";
        if(b.contains("invalid invite code"))return "Invalid invite code. Check the 8-character code from the admin.";
        if(b.contains("not signed in")||code==401)return "Session expired. Sign in again.";
        if(code==429||b.contains("rate limit")||b.contains("too many"))return "Too many tries. Wait a minute and try again.";
        if(code>=500)return "School sync server is busy. Try again shortly.";
        // extract server message if present, else generic
        try{JSONObject o=new JSONObject(body==null?"{}":body);
            for(String k:new String[]{"msg","message","error_description","error"}){
                String v=o.optString(k); if(!v.isEmpty()&&v.length()<160)return v;}}catch(Exception ignored){}
        return "Something went wrong (error "+code+"). Check internet and try again.";
    }
    static final class HttpError extends Exception{
        final int code; HttpError(int c,String m){super(m);code=c;}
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
        auth(c, "/auth/v1/signup", email, password, true, cb);
    }
    public static void signIn(Context c, String email, String password, Callback cb) {
        auth(c, "/auth/v1/token?grant_type=password", email, password, false, cb);
    }
    public static void forgotPassword(Context c, String email, Callback cb) {
        String em=normalizeEmail(email); String v=validateEmail(em);
        if(!v.isEmpty()){cb.done(false,v);return;}
        if(!configured()){cb.done(false,"Login backend not configured in this build. Update the app.");return;}
        new Thread(()->{try{
            request(c,"POST","/auth/v1/recover",new JSONObject().put("email",em),false);
            cb.done(true,"Password reset email sent to "+em+" (check inbox/spam).");
        }catch(Exception e){cb.done(false,friendly(e));}}).start();
    }
    private static String friendly(Exception e){
        if(e instanceof HttpError)return friendlyError(((HttpError)e).code,e.getMessage());
        String m=String.valueOf(e.getMessage());
        if(e instanceof java.net.UnknownHostException||m.contains("Unable to resolve"))
            return "No internet connection. Connect and try again.";
        if(e instanceof java.net.SocketTimeoutException)return "Connection timed out. Try again.";
        return m.isEmpty()||"null".equals(m)?"Something went wrong. Try again.":m;
    }
    private static void auth(Context c, String path, String email, String password, boolean isSignUp, Callback cb) {
        String em=normalizeEmail(email);
        String v=validateEmail(em); if(v.isEmpty())v=validatePassword(password);
        if(!v.isEmpty()){cb.done(false,v);return;}
        if (!configured()) { cb.done(false, "Login backend not configured in this build. Update the app."); return; }
        new Thread(() -> {
            try {
                JSONObject body = new JSONObject().put("email", em).put("password", password);
                JSONObject r = request(c, "POST", path, body, false);
                String token = r.optString("access_token");
                if (token.isEmpty()) {
                    // Signup without session: either confirm-email is on, or the
                    // account already exists (Supabase returns empty identities).
                    JSONObject user=r.optJSONObject("user");
                    JSONArray ids=user==null?null:user.optJSONArray("identities");
                    if(isSignUp&&ids!=null&&ids.length()==0)
                        cb.done(false,"Account already exists. Tap Sign in instead.");
                    else cb.done(true,"Account created. Confirm your email if asked, then Sign in.");
                    return;
                }
                saveSession(c, r, em);
                String school=restoreSchool(c);
                cb.done(true, "Welcome, "+em+(school.isEmpty()
                    ? ". Now create your school (admin) or join with an invite code."
                    : ". School restored, invite code "+school+"."));
            } catch (Exception e) { cb.done(false, friendly(e)); }
        }).start();
    }
    private static void saveSession(Context c, JSONObject r, String email) {
        Db.putSetting(c, "syncAccessToken", r.optString("access_token"));
        if(!r.optString("refresh_token").isEmpty())
            Db.putSetting(c, "syncRefreshToken", r.optString("refresh_token"));
        long exp=r.optLong("expires_in",3600);
        Db.putSetting(c,"syncTokenExpiry",String.valueOf(System.currentTimeMillis()+exp*1000L));
        if(email!=null&&!email.isEmpty())Db.putSetting(c, "syncEmail", email);
        JSONObject user = r.optJSONObject("user");
        if (user != null&&!user.optString("id").isEmpty()) Db.putSetting(c, "syncUserId", user.optString("id"));
    }
    /** Refresh access token before expiry (Supabase tokens last ~1 hour;
     *  without this login silently broke after an hour). */
    private static synchronized void ensureFreshToken(Context c) throws Exception {
        long expiry=parseLong(Db.setting(c,"syncTokenExpiry","0"));
        if(!Db.setting(c,"syncAccessToken","").isEmpty()
                &&System.currentTimeMillis()<expiry-60000)return;
        String refresh=Db.setting(c,"syncRefreshToken","");
        if(refresh.isEmpty())throw new Exception("Session expired. Sign in again.");
        JSONObject r=request(c,"POST","/auth/v1/token?grant_type=refresh_token",
                new JSONObject().put("refresh_token",refresh),false);
        if(r.optString("access_token").isEmpty())throw new Exception("Session expired. Sign in again.");
        saveSession(c,r,Db.setting(c,"syncEmail",""));
    }
    /** Restore school membership on a new/reinstalled phone after sign-in. */
    private static String restoreSchool(Context c){
        try{
            ensureFreshToken(c);
            String uid=Db.setting(c,"syncUserId","");
            String path="/rest/v1/school_members?select=school_id,role,schools(invite_code,name)"
                    +(uid.isEmpty()?"":"&user_id=eq."+uid)+"&limit=1";
            JSONArray rows=requestArray(c,"GET",path,null,true);
            if(rows.length()==0)return "";
            JSONObject row=rows.getJSONObject(0);
            Db.putSetting(c,"syncSchoolId",row.optString("school_id"));
            Db.putSetting(c,"syncRole",row.optString("role","teacher"));
            JSONObject sch=row.optJSONObject("schools");
            String code=sch==null?"":sch.optString("invite_code");
            Db.putSetting(c,"syncSchoolCode",code);
            return code;
        }catch(Exception e){return "";}
    }
    public static void signOut(Context c) {
        String token=Db.setting(c,"syncAccessToken","");
        if(configured()&&!token.isEmpty())new Thread(()->{try{
            http(c,"POST","/auth/v1/logout","{}",true,false);}catch(Exception ignored){}}).start();
        for (String k : new String[]{"syncAccessToken","syncRefreshToken","syncSchoolId",
                "syncSchoolCode","syncRole","syncEmail","syncUserId","syncTokenExpiry",
                "lastPushAt","lastPullAt","lastSyncAt"})
            Db.putSetting(c, k, "");
    }

    /** Admin creates a school; returns invite code teachers use to join. */
    public static void createSchool(Context c, String schoolName, Callback cb) {
        if(schoolName==null||schoolName.trim().isEmpty()){cb.done(false,"Enter the school name first.");return;}
        rpc(c, "create_school", schoolName.trim(), cb);
    }
    /** Teacher joins with invite code from admin. Role defaults to teacher. */
    public static void joinSchool(Context c, String inviteCode, Callback cb) {
        String v=validateInvite(inviteCode);
        if(!v.isEmpty()){cb.done(false,v);return;}
        rpc(c, "join_school", inviteCode.trim().toUpperCase(Locale.US), cb);
    }
    private static void rpc(Context c, String fn, String arg, Callback cb) {
        if (!configured()) { cb.done(false, "Login backend not configured in this build. Update the app."); return; }
        if(!signedIn(c)){cb.done(false,"Sign in first, then create/join your school.");return;}
        new Thread(() -> {
            try {
                ensureFreshToken(c);
                JSONObject body=new JSONObject();
                if (fn.equals("create_school")) body.put("school_name", arg);
                else body.put("invite_code", arg);
                JSONObject r;
                try{r=request(c,"POST","/rest/v1/rpc/"+fn,body,true);}
                catch(HttpError e){if(e.code!=401)throw e;
                    Db.putSetting(c,"syncTokenExpiry","0");ensureFreshToken(c);
                    r=request(c,"POST","/rest/v1/rpc/"+fn,body,true);}
                if(r.optString("school_id").isEmpty())
                    throw new Exception("School was not created/joined. Try again.");
                Db.putSetting(c, "syncSchoolId", r.optString("school_id"));
                Db.putSetting(c, "syncSchoolCode", r.optString("invite_code"));
                Db.putSetting(c, "syncRole", r.optString("role", "teacher"));
                // New school: push everything local on first sync.
                Db.putSetting(c,"lastPushAt","0");Db.putSetting(c,"lastPullAt","0");
                cb.done(true, "School ready. Invite code: " + r.optString("invite_code")
                        + " (" + r.optString("role","teacher") + "). Share it with teachers.");
            } catch (Exception e) { cb.done(false, friendly(e)); }
        }).start();
    }

    // ---------- Sync push/pull ----------
    public static void syncNow(Context c, Callback cb) {
        if (!configured()) { cb.done(false, "Login backend not configured in this build. Update the app."); return; }
        if (!signedIn(c)) { cb.done(false, "Sign in first (Teacher Login)."); return; }
        if (!loggedIn(c)) { cb.done(false, "Create your school (admin) or join with an invite code first."); return; }
        new Thread(() -> {
            try {
                ensureFreshToken(c);
                int pushed, pulled;
                try{pushed=push(c);pulled=pull(c);}
                catch(HttpError e){if(e.code!=401)throw e;
                    Db.putSetting(c,"syncTokenExpiry","0");ensureFreshToken(c);
                    pushed=push(c);pulled=pull(c);}
                Db.putSetting(c, "lastSyncAt", String.valueOf(System.currentTimeMillis()));
                cb.done(true, "Synced ✓ pushed " + pushed + ", received " + pulled);
            } catch (Exception e) { cb.done(false, "Sync failed (will retry): " + friendly(e)); }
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
                            .put("guardian", l.guardian).put("phone", l.phone).put("gender",l.gender).put("status",l.status).put("cohort",l.cohort).put("reportCode",l.reportCode)));
            max = Math.max(max, l.updatedAt);
        }
        for (Db.Staff s : db.staff().allSync()) if (s.updatedAt > since) {
            rows.put(row(schoolId, "staff", s.uuid, s.updatedAt, s.deleted, s.deviceId,
                    new JSONObject().put("name", s.name).put("role", s.role)
                            .put("subject", s.subject).put("phone", s.phone).put("email",s.email).put("initials",s.initials).put("permissions",s.permissions)));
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
        for (Db.Record r : db.records().allSync()) if (r.updatedAt > since && r.uuid!=null && !r.uuid.isEmpty()) {
            rows.put(row(schoolId, "record:"+r.type, r.uuid, r.updatedAt, r.deleted, r.deviceId,
                    new JSONObject().put("type",r.type).put("title",r.title).put("body",r.body).put("date",r.date).put("addedAt",r.addedAt)));
            max = Math.max(max, r.updatedAt);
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
                l.guardian = p.optString("guardian"); l.phone = p.optString("phone"); l.gender=p.optString("gender"); l.status=p.optString("status","active"); l.cohort=p.optString("cohort"); l.reportCode=p.optString("reportCode");
                if (l.id == 0) db.learners().insert(l); else db.learners().update(l);
                return true;
            }
            case "staff": {
                Db.Staff s = db.staff().byUuid(uuid);
                if (s != null && !remoteWins(s.updatedAt, s.deviceId, upd, dev)) return false;
                if (s == null) s = new Db.Staff();
                s.uuid = uuid; s.updatedAt = upd; s.deleted = del; s.deviceId = dev;
                s.name = p.optString("name"); s.role = p.optString("role");
                s.subject = p.optString("subject"); s.phone = p.optString("phone"); s.email=p.optString("email"); s.initials=p.optString("initials"); s.permissions=p.optString("permissions");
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
            default: {
                if(!type.startsWith("record:")) return false;
                Db.Record rec=db.records().byUuid(uuid);
                if(rec!=null && !remoteWins(rec.updatedAt,rec.deviceId,upd,dev)) return false;
                if(rec==null) rec=new Db.Record();
                rec.uuid=uuid;rec.updatedAt=upd;rec.deleted=del;rec.deviceId=dev;
                rec.type=p.optString("type",type.substring(7));rec.title=p.optString("title");rec.body=p.optString("body");rec.date=p.optString("date");rec.addedAt=p.optLong("addedAt",upd);
                if(rec.id==0)db.records().insert(rec);else db.records().update(rec);
                return true;
            }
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
        String s = http(c, method, path, body == null ? null : body.toString(), auth, false);
        return s.trim().isEmpty() ? new JSONObject() : new JSONObject(s);
    }
    private static JSONArray requestArray(Context c, String method, String path,
                                         JSONArray body, boolean auth) throws Exception {
        // Upsert (POST sync_records) needs merge-duplicates; plain GETs must not.
        boolean upsert = "POST".equals(method) && path.contains("sync_records");
        String s = http(c, method, path, body == null ? null : body.toString(), auth, upsert);
        return s.trim().isEmpty() ? new JSONArray() : new JSONArray(s);
    }
    private static String http(Context c, String method, String path, String body,
                               boolean auth, boolean upsert) throws Exception {
        String base=BuildConfig.SUPABASE_URL.trim().replaceAll("/+$", "");
        HttpURLConnection conn = (HttpURLConnection) new URL(base + path).openConnection();
        conn.setRequestMethod(method);
        conn.setConnectTimeout(15000); conn.setReadTimeout(30000);
        conn.setRequestProperty("apikey", BuildConfig.SUPABASE_ANON_KEY.trim());
        conn.setRequestProperty("Content-Type", "application/json");
        conn.setRequestProperty("Accept", "application/json");
        // NOTE: do NOT send Prefer:return=minimal on RPC/auth calls — PostgREST
        // then returns an empty body and create/join school appears to fail.
        if (upsert) conn.setRequestProperty("Prefer", "resolution=merge-duplicates,return=minimal");
        if (auth) conn.setRequestProperty("Authorization",
                "Bearer " + Db.setting(c, "syncAccessToken", ""));
        else if (BuildConfig.SUPABASE_ANON_KEY.trim().startsWith("eyJ"))
            conn.setRequestProperty("Authorization", "Bearer " + BuildConfig.SUPABASE_ANON_KEY.trim());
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
        if (code < 200 || code >= 300) throw new HttpError(code, sb.toString());
        return sb.toString();
    }
    private static long parseLong(String s) {
        try { return Long.parseLong(s); } catch (Exception e) { return 0; }
    }
}
