package com.mukuyujuniorschool.independent;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.os.Bundle;
import android.print.PrintAttributes;
import android.print.PrintManager;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.ImageView;
import android.graphics.BitmapFactory;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Mukuyu Independent — school-related but fully independent.
 * NOT linked to the Mukuyu website/database. All data is in a local Room
 * database on this phone and works offline. Internet is used only to check
 * GitHub Releases for app updates.
 */
public class MainActivity extends Activity {
    private static final int MAROON = 0xFF6B1220, GOLD = 0xFFC9A227, INK = 0xFF241A12,
            MUTED = 0xFF6E5F52, CARD = 0xFFFFFFFF, LINE = 0xFFE8DCC8;
    private static final String[] MODULES = {"Teacher Login", "Overview", "Textbooks", "Learners", "Enter marks",
            "Timetable", "School Services", "Documents", "Parents Feedback", "Notifications",
            "Newsletters", "Analysis", "Report cards", "Mark lists", "Students progress",
            "Staff", "Mail log", "Settings", "Calendar", "Music / Videos / TV",
            "Attendance", "Homework", "Holiday Wishes", "Parent Contacts", "Self Check", "Download update"};
    private static final String[] SUBJECTS = {"MATHEMATICS", "ENGLISH", "KISWAHILI",
            "SOCIAL STUDIES", "CHRISTIAN RELIGIOUS EDUCATION", "INTEGRATED SCIENCE",
            "AGRICULTURE AND NUTRITION", "CREATIVE ARTS & SPORTS", "PRETECHNICAL STUDIES"};
    private static final String[] GRADES = {"Grade 7", "Grade 8", "Grade 9"};
    private static final String[] STREAMS = {"NORTH", "SOUTH"};
    private static final String[] EXAMS = {"CAT 1", "CAT 2"};
    private static final String[] YEARS = {"2024", "2025", "2026", "2027", "2028"};
    private String fGrade="All", fStream="All", fTerm="All", fYear="All", fExam="All", fSearch="";
    private static final String[] TERMS = {"Term 1", "Term 2", "Term 3"};
    private static final String[] DAYS = {"Monday", "Tuesday", "Wednesday", "Thursday", "Friday"};

    private Db.AppDb db;
    private LinearLayout content, nav;
    private String module = "Overview";
    private final List<Button> navButtons = new ArrayList<>();

    private static final int REQ_IMPORT_DOC = 41, REQ_EXPORT_BACKUP = 42, REQ_IMPORT_BACKUP = 43;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        db = Db.get(this);
        setContentView(R.layout.activity_main);
        content = findViewById(R.id.content);
        nav = findViewById(R.id.nav);
        for (String m : MODULES) {
            Button b = new Button(this);
            b.setText(m); b.setAllCaps(false); b.setTextSize(16); b.setGravity(Gravity.LEFT|Gravity.CENTER_VERTICAL);
            b.setPadding(dp(14),dp(10),dp(14),dp(10));
            b.setOnClickListener(v -> { findViewById(R.id.drawerWrap).setVisibility(View.GONE); show(m); });
            nav.addView(b); navButtons.add(b);
        }
        findViewById(R.id.menuBtn).setOnClickListener(v -> findViewById(R.id.drawerWrap).setVisibility(View.VISIBLE));
        findViewById(R.id.drawerScrim).setOnClickListener(v -> findViewById(R.id.drawerWrap).setVisibility(View.GONE));
        refreshHeader();
        // Website-style login is the first screen until signed in;
        // "Continue offline" on that screen still opens the full app.
        show(SyncManager.signedIn(this) ? "Overview" : "Teacher Login");
        UpdateChecker.check(this, false);
        SyncManager.autoSyncOnReconnect(this);
    }


    // Stamp sync metadata (uuid/updatedAt/device) before every save; soft-delete
    // so deletions sync to other teachers instead of resurrecting.
    private void stampLearner(Db.Learner l){ l.uuid=SyncManager.stamp(this,l.uuid); l.updatedAt=System.currentTimeMillis(); l.deviceId=SyncManager.deviceId(this); }
    private void stampStaff(Db.Staff s){ s.uuid=SyncManager.stamp(this,s.uuid); s.updatedAt=System.currentTimeMillis(); s.deviceId=SyncManager.deviceId(this); }
    private void stampMark(Db.Mark m){ m.uuid=SyncManager.stamp(this,m.uuid); m.updatedAt=System.currentTimeMillis(); m.deviceId=SyncManager.deviceId(this);
        Db.Learner l=db.learners().byId(m.learnerId); if(l!=null) m.learnerUuid=l.uuid; }
    private void stampRecord(Db.Record r){ r.uuid=SyncManager.stamp(this,r.uuid); r.updatedAt=System.currentTimeMillis(); r.deviceId=SyncManager.deviceId(this); }
    private void stampTimetable(Db.TimetableEntry e){ e.uuid=SyncManager.stamp(this,e.uuid); e.updatedAt=System.currentTimeMillis(); e.deviceId=SyncManager.deviceId(this); }

    private void refreshHeader() {
        ((TextView) findViewById(R.id.schoolName))
                .setText(schoolName().toUpperCase(Locale.US));
    }
    private String schoolName() { return Db.setting(this, "schoolName", "Mukuyu Junior School"); }
    private String motto() { return Db.setting(this, "motto", ""); }

    private void show(String m) {
        module = m;
        for (int i = 0; i < MODULES.length; i++) {
            Button b = navButtons.get(i);
            boolean sel = MODULES[i].equals(m);
            b.setBackgroundColor(sel ? GOLD : Color.TRANSPARENT);
            b.setTextColor(sel ? INK : Color.WHITE);
        }
        for (int i = 0; i < MODULES.length; i++)
            navButtons.get(i).setVisibility("1".equals(Db.setting(this,"hide_"+MODULES[i],"0")) && !MODULES[i].equals("Settings") ? View.GONE : View.VISIBLE);
        ((TextView) findViewById(R.id.moduleTitle)).setText(m);
        content.removeAllViews();
        switch (m) {
            case "Learners": learners(); break;
            case "Enter marks": marks(); break;
            case "Analysis": analysis(); break;
            case "Report cards": reports(); break;
            case "Mark lists": markLists(); break;
            case "Students progress": progress(); break;
            case "Timetable": timetable(); break;
            case "Staff": staff(); break;
            case "Documents": documents(); break;
            case "Settings": settings(); break;
            case "Teacher Login": login(); break;
            case "Calendar": calendar(); break;
            case "Music / Videos / TV": media(); break;
            case "Textbooks": library(); break;
            case "School Services": generic("services","School Services","Add service record"); break;
            case "Parents Feedback": generic("feedback","Parents Feedback","Add feedback"); break;
            case "Notifications": generic("notifications","Notifications","Add notification"); break;
            case "Newsletters": generic("newsletters","Newsletters","Add newsletter"); break;
            case "Mail log": generic("maillog","Mail log","Add mail log entry"); break;
            case "Attendance": attendance(); break;
            case "Homework": generic("homework","Homework","Add homework task"); break;
            case "Holiday Wishes": wishes(); break;
            case "Parent Contacts": parentContacts(); break;
            case "Self Check": selfCheck(); break;
            case "Download update": updateTab(); break;
            default: dashboard();
        }
    }

    // ---------- small UI helpers ----------
    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(sp); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, dp(3), 0, dp(3));
        return t;
    }
    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();
        bg.setColor(CARD); bg.setCornerRadius(dp(14)); bg.setStroke(dp(1),LINE); c.setBackground(bg);
        c.setPadding(dp(16), dp(14), dp(16), dp(14)); c.setElevation(dp(2));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, 0, 0, dp(10)); c.setLayoutParams(lp);
        content.addView(c);
        return c;
    }
    private Button button(LinearLayout parent, String label, View.OnClickListener click) {
        Button b = new Button(this);
        b.setText(label); b.setAllCaps(false); b.setTextSize(15);
        b.setBackgroundColor(MAROON); b.setTextColor(Color.WHITE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(6), 0, dp(2)); b.setLayoutParams(lp);
        b.setOnClickListener(click);
        parent.addView(b);
        return b;
    }
    private void empty(LinearLayout c, String msg) { c.addView(text(msg, 15, MUTED, false)); }
    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }
    private void assetImage(LinearLayout parent, String name) {
        try { ImageView iv=new ImageView(this);
            iv.setImageBitmap(BitmapFactory.decodeStream(getAssets().open("images/"+name+".jpg")));
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP); iv.setAdjustViewBounds(true);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(190)); lp.setMargins(0,dp(6),0,dp(10));
            iv.setLayoutParams(lp); parent.addView(iv);
        } catch(Exception ignored) {}
    }
    private String assetText(String path) {
        try { StringBuilder sb=new StringBuilder();
            try(BufferedReader r=new BufferedReader(new InputStreamReader(getAssets().open(path),StandardCharsets.UTF_8))){
                String line; while((line=r.readLine())!=null) sb.append(line).append("\n"); }
            return sb.toString();
        } catch(Exception e){ return "Resource not found: "+path; }
    }
    private void library() {
        LinearLayout head=card(); assetImage(head,"library");
        head.addView(text("Offline Library",22,MAROON,true));
        head.addView(text("CBC revision notes Grade 7-9, all 9 subjects, help and calendar guides. Works offline.",15,MUTED,false));
        try { String[] files=getAssets().list("library"); if(files!=null) for(String f:files){
            LinearLayout c=card(); c.addView(text(f.replace("-"," ").replace(".txt",""),17,INK,true));
            button(c,"Read offline",v->new AlertDialog.Builder(this).setTitle(f)
                .setMessage(assetText("library/"+f)).setPositiveButton("Close",null).show());
        }} catch(Exception ignored) {}
        generic("textbooks","Textbook records","Add textbook / issue record");
    }

    private EditText field(LinearLayout form, String hint, String value) {
        EditText e = new EditText(this);
        e.setHint(hint); e.setText(value == null ? "" : value); e.setTextSize(16);
        form.addView(e); return e;
    }
    private Spinner spinner(LinearLayout form, String[] items, String selected) {
        Spinner s = new Spinner(this);
        s.setAdapter(new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item, items));
        for (int i = 0; i < items.length; i++)
            if (items[i].equalsIgnoreCase(selected==null?"":selected.trim())) s.setSelection(i);
        form.addView(s); return s;
    }
    private void formDialog(String title, LinearLayout form, Runnable save) {
        new AlertDialog.Builder(this).setTitle(title).setView(form)
                .setPositiveButton("Save", (d, w) -> { save.run(); show(module); })
                .setNegativeButton("Cancel", null).show();
    }
    private void confirm(String title, String msg, Runnable yes) {
        new AlertDialog.Builder(this).setTitle(title).setMessage(msg)
                .setPositiveButton("Delete", (d, w) -> { yes.run(); show(module); })
                .setNegativeButton("Cancel", null).show();
    }
    private LinearLayout form() {
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL); f.setPadding(dp(18), dp(8), dp(18), 0);
        return f;
    }


    // ---------- Website-style filters ----------
    private static String[] withAll(String[] a){String[] r=new String[a.length+1];r[0]="All";System.arraycopy(a,0,r,1,a.length);return r;}
    private static boolean match(String filter,String value){return filter==null||filter.equals("All")||filter.equalsIgnoreCase(value==null?"":value.trim());}
    private boolean learnerMatches(Db.Learner l){
        if(!match(fGrade,l.grade)||!match(fStream,l.stream))return false;
        if(fSearch==null||fSearch.trim().isEmpty())return true;
        String q=fSearch.trim().toLowerCase(Locale.US);
        return l.name.toLowerCase(Locale.US).contains(q)||l.admissionNo.toLowerCase(Locale.US).contains(q);
    }
    private boolean markMatches(Db.Mark m){
        Db.Learner l=db.learners().byId(m.learnerId);
        return match(fTerm,m.term)&&match(fYear,m.year)&&match(fExam,normExam(m.exam))
            &&(l==null||(match(fGrade,l.grade)&&match(fStream,l.stream)));
    }
    private List<Db.Learner> filteredLearners(){List<Db.Learner> r=new ArrayList<>();for(Db.Learner l:db.learners().all())if(learnerMatches(l))r.add(l);return r;}
    private List<Db.Mark> filteredMarks(){List<Db.Mark> r=new ArrayList<>();for(Db.Mark m:db.marks().all())if(markMatches(m))r.add(m);
        r.sort((a,b)->{int i=Integer.compare(subjectIndex(a.subject),subjectIndex(b.subject));return i!=0?i:a.subject.compareToIgnoreCase(b.subject);});return r;}
    private List<Db.Mark> filteredMarksFor(long learnerId){List<Db.Mark> r=new ArrayList<>();for(Db.Mark m:filteredMarks())if(m.learnerId==learnerId)r.add(m);return r;}
    private static int subjectIndex(String s){for(int i=0;i<SUBJECTS.length;i++)if(SUBJECTS[i].equalsIgnoreCase(s==null?"":s.trim()))return i;return 99;}
    private void filterCard(boolean search){
        LinearLayout c=card(); c.addView(text("Filter — like website",18,MAROON,true));
        final EditText q=search?field(c,"Search learner name / admission no.",fSearch):null;
        c.addView(text("Grade",13,MUTED,true)); Spinner g=spinner(c,withAll(GRADES),fGrade);
        c.addView(text("Stream",13,MUTED,true)); Spinner st=spinner(c,withAll(STREAMS),fStream);
        c.addView(text("Term",13,MUTED,true)); Spinner te=spinner(c,withAll(TERMS),fTerm);
        c.addView(text("Year",13,MUTED,true)); Spinner y=spinner(c,withAll(YEARS),fYear);
        c.addView(text("Exam",13,MUTED,true)); Spinner ex=spinner(c,withAll(EXAMS),fExam);
        button(c,"Apply filters",v->{fGrade=withAll(GRADES)[g.getSelectedItemPosition()];fStream=withAll(STREAMS)[st.getSelectedItemPosition()];
            fTerm=withAll(TERMS)[te.getSelectedItemPosition()];fYear=withAll(YEARS)[y.getSelectedItemPosition()];
            fExam=withAll(EXAMS)[ex.getSelectedItemPosition()];if(q!=null)fSearch=q.getText().toString();show(module);});
        button(c,"Clear filters",v->{fGrade=fStream=fTerm=fYear=fExam="All";fSearch="";show(module);});
    }

    // ---------- Dashboard ----------
    private void dashboard() {
        LinearLayout c = card(); assetImage(c,"hero-school");
        c.addView(text("A brighter school day starts here", 26, MAROON, true));
        c.addView(text("Exam portal for Grade 7, Grade 8 and Grade 9", 16, GOLD, true));
        c.addView(text(schoolName() + (motto().isEmpty() ? "" : "\n" + motto()), 15, MUTED, false));
        c.addView(text("Marks, streams, merit lists and report cards stay in one office.\nMotto · Hard Work Pays\nIndependent app — not linked to the website database. Works offline; teacher sync when internet returns.", 14, MUTED, false));
        LinearLayout counts = card();
        counts.addView(text("At a glance", 18, MAROON, true));
        counts.addView(text("👩‍🎓 Learners: " + db.learners().count(), 17, INK, false));
        counts.addView(text("👩‍🏫 Staff: " + db.staff().count(), 17, INK, false));
        counts.addView(text("✏️ Marks recorded: " + db.marks().count(), 17, INK, false));
        counts.addView(text("🗂️ Documents: " + db.documents().all().size(), 17, INK, false));
        counts.addView(text("🕐 Timetable lessons: " + db.timetable().all().size(), 17, INK, false));
        for(String g:GRADES)for(String s:STREAMS){int n=0;for(Db.Learner l:db.learners().all())if(g.equalsIgnoreCase(l.grade)&&s.equalsIgnoreCase(l.stream))n++;
            if(n>0)counts.addView(text(g+" "+s+": "+n+" learners",15,MUTED,false));}
        LinearLayout quick = card();
        quick.addView(text("Quick actions", 18, MAROON, true));
        button(quick, "＋ Add learner", v -> learnerForm(null));
        button(quick, "✏️ Enter marks", v -> show("Enter marks"));
        button(quick, "📄 Report cards", v -> show("Report cards"));
        button(quick, "⬇️ Check for app update", v -> UpdateChecker.check(this, true));
        if (db.learners().count() == 0) {
            LinearLayout start = card();
            start.addView(text("Getting started", 18, MAROON, true));
            empty(start, "No learners yet. Tap “Add learner” to add your own real learners — "
                    + "this app starts empty, with no sample data.");
        }
    }

    // ---------- Learners ----------
    private void learners() {
        LinearLayout head = card();
        head.addView(text("Learners (" + db.learners().count() + ")", 20, MAROON, true));
        button(head, "＋ Add learner", v -> learnerForm(null));
        button(head, "📋 Paste / bulk add learners", v -> bulkLearners());
        button(head, "🔢 Generate report codes (all missing)", v -> { int n=0;
            for(Db.Learner l:db.learners().all()) if(l.reportCode==null||l.reportCode.isEmpty()){l.reportCode=reportCode(l);stampLearner(l);db.learners().update(l);n++;}
            toast(n+" report codes generated"); show("Learners"); });
        button(head, "🖨 Share report-code slips", v -> { StringBuilder sb=new StringBuilder(schoolName()+" REPORT CODE SLIPS\n");
            for(Db.Learner l:filteredLearners()) sb.append(l.name).append(" · ").append(l.grade).append(" ").append(l.stream)
              .append(" · Adm ").append(l.admissionNo).append(" · Code ").append(l.reportCode).append("\n");
            shareText(sb.toString(),"Report code slips"); });
        filterCard(true);
        List<Db.Learner> all = filteredLearners();
        head.addView(text("Showing "+all.size()+" of "+db.learners().count(),14,MUTED,false));
        if (all.isEmpty()) { LinearLayout c = card(); empty(c, "No learners yet."); }
        for (Db.Learner l : all) {
            LinearLayout c = card();
            c.addView(text(l.name, 18, INK, true));
            c.addView(text(join(" · ", l.grade, l.stream,
                    l.admissionNo.isEmpty() ? "" : "Adm " + l.admissionNo), 14, MUTED, false));
            c.addView(text(join(" · ", l.gender, l.status, l.cohort.isEmpty()?"":"Cohort "+l.cohort,
                    l.reportCode.isEmpty()?"":"Code "+l.reportCode),14,MUTED,false));
            if (!l.guardian.isEmpty() || !l.phone.isEmpty())
                c.addView(text(join(" · ", l.guardian, l.phone), 14, MUTED, false));
            button(c, "Edit", v -> learnerForm(l));
            button(c, "Delete", v -> confirm("Delete learner",
                    "Delete " + l.name + " and their marks? This cannot be undone.", () -> {
                        for (Db.Mark mm : db.marks().forLearner(l.id)) { mm.deleted=1; stampMark(mm); db.marks().update(mm); } l.deleted=1; stampLearner(l); db.learners().update(l);
                    }));
        }
    }
    private void learnerForm(Db.Learner existing) {
        Db.Learner l = existing == null ? new Db.Learner() : existing;
        LinearLayout f = form();
        EditText name = field(f, "Full name *", l.name);
        EditText adm = field(f, "Admission number", l.admissionNo);
        f.addView(text("Grade",14,MUTED,true)); Spinner grade = spinner(f, GRADES, l.grade.isEmpty()?GRADES[0]:l.grade);
        f.addView(text("Stream",14,MUTED,true)); Spinner stream = spinner(f, STREAMS, l.stream.isEmpty()?STREAMS[0]:l.stream);
        f.addView(text("Gender",14,MUTED,true)); Spinner gender=spinner(f,new String[]{"","Female","Male"},l.gender);
        f.addView(text("Status",14,MUTED,true)); Spinner status=spinner(f,new String[]{"active","inactive","transferred","alumni"},l.status.isEmpty()?"active":l.status);
        EditText cohort=field(f,"Entry cohort year",l.cohort);
        EditText code=field(f,"Report code (blank = auto)",l.reportCode);
        EditText guardian = field(f, "Parent/guardian name", l.guardian);
        EditText phone = field(f, "Parent phone", l.phone);
        phone.setInputType(InputType.TYPE_CLASS_PHONE);
        formDialog(existing == null ? "Add learner" : "Edit learner", f, () -> {
            if (name.getText().toString().trim().isEmpty()) { toast("Name is required"); return; }
            l.name = name.getText().toString().trim();
            l.admissionNo = adm.getText().toString().trim();
            l.grade = GRADES[grade.getSelectedItemPosition()];
            l.stream = STREAMS[stream.getSelectedItemPosition()];
            l.gender=new String[]{"","Female","Male"}[gender.getSelectedItemPosition()];
            l.status=new String[]{"active","inactive","transferred","alumni"}[status.getSelectedItemPosition()];
            l.cohort=cohort.getText().toString().trim(); l.reportCode=code.getText().toString().trim();
            if(l.reportCode.isEmpty()) l.reportCode=reportCode(l);
            l.guardian = guardian.getText().toString().trim();
            l.phone = phone.getText().toString().trim();
            stampLearner(l); if (existing == null) db.learners().insert(l); else db.learners().update(l);
            toast("Saved " + l.name);
        });
    }

    // ---------- Staff ----------
    private void staff() {
        LinearLayout head = card();
        head.addView(text("Staff (" + db.staff().count() + ")", 20, MAROON, true));
        button(head, "＋ Add staff member", v -> staffForm(null));
        List<Db.Staff> all = db.staff().all();
        if (all.isEmpty()) { LinearLayout c = card(); empty(c, "No staff yet."); }
        for (Db.Staff s : all) {
            LinearLayout c = card();
            c.addView(text(s.name, 18, INK, true));
            c.addView(text(join(" · ", s.role, s.subject, s.phone, s.email, s.initials, s.permissions), 14, MUTED, false));
            button(c, "Edit", v -> staffForm(s));
            button(c, "Delete", v -> confirm("Delete staff member",
                    "Delete " + s.name + "?", () -> { s.deleted=1; stampStaff(s); db.staff().update(s); }));
        }
    }
    private void staffForm(Db.Staff existing) {
        Db.Staff s = existing == null ? new Db.Staff() : existing;
        LinearLayout f = form();
        EditText name = field(f, "Full name *", s.name);
        EditText role = field(f, "Role (Teacher, Deputy…)", s.role);
        EditText subject = field(f, "Subject", s.subject);
        EditText phone = field(f, "Phone", s.phone);
        phone.setInputType(InputType.TYPE_CLASS_PHONE);
        EditText email=field(f,"Email",s.email); EditText initials=field(f,"Initials",s.initials);
        EditText perms=field(f,"Permissions (settings,staff,import,calendar,downloads)",s.permissions);
        formDialog(existing == null ? "Add staff member" : "Edit staff member", f, () -> {
            if (name.getText().toString().trim().isEmpty()) { toast("Name is required"); return; }
            s.name = name.getText().toString().trim();
            s.role = role.getText().toString().trim();
            s.subject = subject.getText().toString().trim();
            s.phone = phone.getText().toString().trim(); s.email=email.getText().toString().trim();
            s.initials=initials.getText().toString().trim(); s.permissions=perms.getText().toString().trim();
            stampStaff(s); if (existing == null) db.staff().insert(s); else db.staff().update(s);
            toast("Saved " + s.name);
        });
    }

    // ---------- Marks ----------
    private String currentYear() {
        return Db.setting(this, "year",
                String.valueOf(java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)));
    }
    private void marks() {
        LinearLayout head = card();
        head.addView(text("Marks", 20, MAROON, true));
        head.addView(text("Scores out of 100. Missing marks are excluded from means — never counted as 0.",
                14, MUTED, false));
        if (db.learners().count() == 0) empty(head, "Add learners first, then enter marks.");
        else button(head, "＋ Enter mark", v -> markForm(null));
        filterCard(true);
        Map<Long, String> names = learnerNames();
        List<Db.Mark> all = filteredMarks();
        head.addView(text("Showing "+all.size()+" of "+db.marks().count()+" marks",14,MUTED,false));
        if (all.isEmpty()) { LinearLayout c = card(); empty(c, "No marks recorded yet."); }
        for (Db.Mark m : all) {
            LinearLayout c = card();
            c.addView(text(nameOf(names, m.learnerId) + " — " + m.subject,
                    17, INK, true));
            c.addView(text(m.exam + " · " + m.term + " " + m.year + " · " + Calc.fmt(m.score) + "% · "
                    + Calc.grade(m.score), 15, MUTED, false));
            button(c, "Edit", v -> markForm(m));
            button(c, "Delete", v -> confirm("Delete mark", "Delete this mark?",
                    () -> { m.deleted=1; stampMark(m); db.marks().update(m); }));
        }
    }
    private Map<Long, String> learnerNames() {
        Map<Long, String> map = new LinkedHashMap<>();
        for (Db.Learner l : db.learners().all()) map.put(l.id, l.name);
        return map;
    }
    private void markForm(Db.Mark existing) {
        List<Db.Learner> learners = db.learners().all();
        if (learners.isEmpty()) { toast("Add a learner first"); return; }
        Db.Mark m = existing == null ? new Db.Mark() : existing;
        String[] names = new String[learners.size()];
        int sel = 0;
        for (int i = 0; i < learners.size(); i++) {
            names[i] = learners.get(i).name
                    + (learners.get(i).grade.isEmpty() ? "" : " (" + learners.get(i).grade + ")");
            if (learners.get(i).id == m.learnerId) sel = i;
        }
        LinearLayout f = form();
        f.addView(text("Learner", 14, MUTED, true));
        Spinner learner = spinner(f, names, names[sel]);
        f.addView(text("Subject", 14, MUTED, true));
        Spinner subject = spinner(f, SUBJECTS, m.subject.isEmpty() ? SUBJECTS[0] : m.subject);
        f.addView(text("Term", 14, MUTED, true));
        Spinner term = spinner(f, TERMS, m.term);
        f.addView(text("Exam", 14, MUTED, true));
        Spinner exam = spinner(f, EXAMS, m.exam==null||m.exam.isEmpty()?"CAT 1":m.exam);
        f.addView(text("Year", 14, MUTED, true));
        Spinner year = spinner(f, YEARS, m.year.isEmpty() ? currentYear() : m.year);
        EditText score = field(f, "Score out of 100 *",
                existing == null ? "" : String.valueOf(m.score));
        score.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        formDialog(existing == null ? "Enter mark" : "Edit mark", f, () -> {
            double v;
            try { v = Double.parseDouble(score.getText().toString().trim()); }
            catch (Exception e) { toast("Enter a score between 0 and 100"); return; }
            if (v < 0 || v > 100) { toast("Score must be between 0 and 100"); return; }
            m.learnerId = learners.get(learner.getSelectedItemPosition()).id;
            m.subject = SUBJECTS[subject.getSelectedItemPosition()];
            m.term = TERMS[term.getSelectedItemPosition()];
            m.exam = EXAMS[exam.getSelectedItemPosition()];
            m.year = YEARS[year.getSelectedItemPosition()];
            m.score = v;
            if (existing == null) { for(Db.Mark old:db.marks().forLearner(m.learnerId))
                if(old.subject.equalsIgnoreCase(m.subject)&&old.term.equals(m.term)&&old.year.equals(m.year)&&old.exam.equals(m.exam)){m.id=old.id;m.uuid=old.uuid;break;} }
            stampMark(m); if (m.id == 0) db.marks().insert(m); else db.marks().update(m);
            toast("Saved " + Calc.fmt(v) + "% (" + Calc.grade(v) + ")");
        });
    }

    // ---------- Analysis ----------
    private void analysis() {
        LinearLayout head = card();
        head.addView(text("Analysis", 20, MAROON, true));
        head.addView(text("Grading: EE1 ≥90 · EE2 ≥75 · ME1 ≥58 · ME2 ≥41 · AE1 ≥31 · "
                + "AE2 ≥21 · BE1 ≥11 · BE2 below 11. Missing marks excluded.", 14, MUTED, false));
        filterCard(false);
        List<Db.Mark> all = filteredMarks();
        if (all.isEmpty()) { LinearLayout c = card(); empty(c, "No marks yet — analysis appears here."); return; }

        // Per-learner totals/means/positions
        Map<Long, List<Double>> byLearner = new LinkedHashMap<>();
        Map<String, List<Double>> bySubject = new LinkedHashMap<>();
        for (Db.Mark m : all) {
            addTo(byLearner, m.learnerId, m.score);
            addTo(bySubject, m.subject, m.score);
        }
        List<Double> totals = new ArrayList<>();
        for (List<Double> v : byLearner.values()) totals.add(Calc.total(v));
        Map<Long, String> names = learnerNames();
        List<Map.Entry<Long, List<Double>>> ranked = new ArrayList<>(byLearner.entrySet());
        ranked.sort((a, b) -> Double.compare(Calc.total(b.getValue()), Calc.total(a.getValue())));

        LinearLayout c = card();
        c.addView(text("Learner ranking (by total marks)", 18, MAROON, true));
        for (Map.Entry<Long, List<Double>> e : ranked) {
            double total = Calc.total(e.getValue()), mean = Calc.mean(e.getValue());
            c.addView(text(Calc.position(total, totals) + ". "
                    + nameOf(names, e.getKey())
                    + " — total " + Calc.fmt(total) + " · mean " + Calc.fmt(mean)
                    + " · " + Calc.grade(mean) + " (" + e.getValue().size() + " subjects)",
                    16, INK, false));
        }
        LinearLayout s = card();
        s.addView(text("Subject means", 18, MAROON, true));
        for (Map.Entry<String, List<Double>> e : bySubject.entrySet()) {
            double mean = Calc.mean(e.getValue());
            double mx=0,mn=100; for(double v:e.getValue()){mx=Math.max(mx,v);mn=Math.min(mn,v);}
            s.addView(text(e.getKey() + " — mean " + Calc.fmt(mean) + " · " + Calc.grade(mean)
                    + " · highest " + Calc.fmt(mx) + " · lowest " + Calc.fmt(mn)
                    + " (" + e.getValue().size() + " marks)", 16, INK, false));
        }
        List<Double> allScores = new ArrayList<>();
        for (Db.Mark m : all) allScores.add(m.score);
        LinearLayout dist=card(); dist.addView(text("Grade distribution",18,MAROON,true));
        for(String g:new String[]{"EE1","EE2","ME1","ME2","AE1","AE2","BE1","BE2"}){int n=0;
            for(Db.Mark m:all) if(Calc.grade(m.score).equals(g)) n++;
            dist.addView(text(g+": "+n+" marks",15,INK,false));}
        LinearLayout o = card();
        o.addView(text("Overall", 18, MAROON, true));
        o.addView(text("School mean " + Calc.fmt(Calc.mean(allScores)) + " · "
                + Calc.grade(Calc.mean(allScores)) + " from " + allScores.size() + " marks",
                16, INK, false));
    }

    // ---------- Report Cards ----------
    private void reports() {
        LinearLayout head = card();
        head.addView(text("Report Cards", 20, MAROON, true));
        head.addView(text("View, save as PDF, print or share — generated on this phone.",
                14, MUTED, false));
        filterCard(true);
        List<Db.Learner> learners = filteredLearners();
        if (learners.isEmpty()) { LinearLayout c = card(); empty(c, "Add learners and marks first."); return; }
        for (Db.Learner l : learners) {
            List<Db.Mark> ms = filteredMarksFor(l.id);
            LinearLayout c = card();
            c.addView(text(l.name, 18, INK, true));
            c.addView(text(join(" · ", l.grade, l.stream, ms.size() + " subjects"), 14, MUTED, false));
            button(c, "👁 View report card", v -> viewReport(l));
            button(c, "⬇️ Save PDF", v -> saveReportPdf(l));
            button(c, "🖨 Print", v -> printReport(l));
            button(c, "↗ Share", v -> shareText(reportText(l), "Report card — " + l.name));
        }
    }
    private String reportText(Db.Learner l) {
        List<Db.Mark> ms = filteredMarksFor(l.id);
        StringBuilder sb = new StringBuilder();
        sb.append(schoolName().toUpperCase(Locale.US)).append("\n");
        if (!motto().isEmpty()) sb.append(motto()).append("\n");
        sb.append("REPORT CARD\n\n");
        sb.append("Name: ").append(l.name).append("\n");
        if (!l.admissionNo.isEmpty()) sb.append("Admission No: ").append(l.admissionNo).append("\n");
        sb.append("Class: ").append(join(" ", l.grade, l.stream)).append("\n");
        sb.append("Exam: ").append(fExam).append(" · ").append(fTerm).append(" ").append(fYear).append("\n\n");
        List<Double> scores = new ArrayList<>();
        for (Db.Mark m : ms) {
            scores.add(m.score);
            sb.append(String.format(Locale.US, "%-26s %5.1f%%  %s%n",
                    m.subject, m.score, Calc.grade(m.score)));
        }
        if (ms.isEmpty()) sb.append("No marks recorded yet.\n");
        double mean = Calc.mean(scores);
        sb.append("\nTotal: ").append(Calc.fmt(Calc.total(scores)))
          .append("\nMean: ").append(Calc.fmt(mean));
        if (!Double.isNaN(mean))
            sb.append("  ").append(Calc.grade(mean))
              .append(" (").append(Calc.gradeLabel(Calc.grade(mean))).append(")");
        // Position among learners with marks
        Map<Long, List<Double>> byLearner = new LinkedHashMap<>();
        for (Db.Mark m : filteredMarks()) { Db.Learner o=db.learners().byId(m.learnerId);
            if(o!=null&&o.grade.equalsIgnoreCase(l.grade)&&o.stream.equalsIgnoreCase(l.stream)) addTo(byLearner, m.learnerId, m.score); }
        if (byLearner.containsKey(l.id)) {
            List<Double> totals = new ArrayList<>();
            for (List<Double> v : byLearner.values()) totals.add(Calc.total(v));
            sb.append("\nPosition: ").append(Calc.position(Calc.total(scores), totals))
              .append(" of ").append(totals.size()).append(" in class");
        }
        if(!l.reportCode.isEmpty()) sb.append("\nReport code: ").append(l.reportCode);
        int[] att=attendanceFor(l); if(att[1]>0) sb.append("\nAttendance: ").append(att[0]).append("/").append(att[1]);
        String remark=Db.setting(this,"remark_"+Calc.grade(mean),"");
        if(!remark.isEmpty()) sb.append("\nClass teacher remark: ").append(remark);
        sb.append("\n\nGenerated by Mukuyu Independent app (offline, on-device).");
        return sb.toString();
    }
    private void viewReport(Db.Learner l) {
        TextView t = new TextView(this);
        t.setText(reportText(l)); t.setTextSize(16); t.setTextColor(INK);
        t.setTypeface(Typeface.MONOSPACE); t.setPadding(dp(18), dp(12), dp(18), dp(12));
        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.addView(t);
        new AlertDialog.Builder(this).setTitle("Report card — " + l.name).setView(sv)
                .setPositiveButton("Save PDF", (d, w) -> saveReportPdf(l))
                .setNeutralButton("Print", (d, w) -> printReport(l))
                .setNegativeButton("Close", null).show();
    }
    private File reportPdfFile(Db.Learner l) throws Exception {
        File dir = new File(getFilesDir(), "reports");
        if (!dir.exists()) dir.mkdirs();
        String safe = l.name.replaceAll("[^A-Za-z0-9]+", "_");
        File out = new File(dir, "Report_" + safe + ".pdf");
        PdfDocument doc = new PdfDocument();
        PdfDocument.PageInfo info = new PdfDocument.PageInfo.Builder(595, 842, 1).create();
        PdfDocument.Page page = doc.startPage(info);
        android.graphics.Canvas canvas = page.getCanvas();
        Paint title = new Paint(); title.setColor(MAROON); title.setTextSize(22);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        Paint body = new Paint(); body.setColor(INK); body.setTextSize(13);
        Paint gold = new Paint(); gold.setColor(GOLD);
        canvas.drawRect(0, 0, 595, 10, gold);
        float y = 56;
        String[] lines = reportText(l).split("\n");
        for (int i = 0; i < lines.length; i++) {
            canvas.drawText(lines[i], 48, y, i == 0 ? title : body);
            y += i == 0 ? 34 : 20;
            if (y > 800) break;
        }
        doc.finishPage(page);
        try (FileOutputStream fos = new FileOutputStream(out)) { doc.writeTo(fos); }
        doc.close();
        return out;
    }
    private void saveReportPdf(Db.Learner l) {
        try {
            File f = reportPdfFile(l);
            toast("Saved PDF: " + f.getName() + " (app storage). Use Share to send it.");
            shareFile(f, "application/pdf", "Report card — " + l.name);
        } catch (Exception e) { toast("Could not save PDF: " + e.getMessage()); }
    }
    private void printReport(Db.Learner l) {
        WebView web = new WebView(this);
        web.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView view, String url) {
                PrintManager pm = (PrintManager) getSystemService(PRINT_SERVICE);
                if (pm != null) pm.print("Report card — " + l.name,
                        view.createPrintDocumentAdapter("Report card — " + l.name),
                        new PrintAttributes.Builder().build());
            }
        });
        String html = "<html><body style='font-family:sans-serif;padding:24px'>"
                + "<h2 style='color:#6B1220'>" + esc(schoolName()) + "</h2><pre style='font-size:15px'>"
                + esc(reportText(l)) + "</pre></body></html>";
        web.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null);
    }
    private static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
    private void shareText(String text, String title) {
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("text/plain"); i.putExtra(Intent.EXTRA_SUBJECT, title);
        i.putExtra(Intent.EXTRA_TEXT, text);
        startActivity(Intent.createChooser(i, title));
    }
    private void shareFile(File f, String mime, String title) {
        Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".files", f);
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType(mime); i.putExtra(Intent.EXTRA_STREAM, uri);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(Intent.createChooser(i, title));
    }

    // ---------- Timetable ----------
    private void timetable() {
        LinearLayout head = card();
        head.addView(text("Timetable", 20, MAROON, true));
        button(head, "＋ Add lesson", v -> timetableForm(null));
        button(head, "🕐 Periods / breaks", v -> generic("periods","Timetable periods","Add period (label, start-end, break?)"));
        for(Db.Record r:db.records().byType("periods")) head.addView(text("Period: "+r.title+" "+r.body,14,MUTED,false));
        List<Db.TimetableEntry> all = db.timetable().all();
        if (all.isEmpty()) { LinearLayout c = card(); empty(c, "No lessons yet."); }
        String day = "";
        for (Db.TimetableEntry t : all) {
            if (!t.day.equals(day)) {
                day = t.day;
                LinearLayout h = card();
                h.addView(text(day, 18, MAROON, true));
            }
            LinearLayout c = card();
            c.addView(text(join(" · ", t.time, t.subject, t.grade), 17, INK, true));
            if (!t.teacher.isEmpty()) c.addView(text(t.teacher, 14, MUTED, false));
            button(c, "Edit", v -> timetableForm(t));
            button(c, "Delete", v -> confirm("Delete lesson", "Delete this lesson?",
                    () -> { t.deleted=1; stampTimetable(t); db.timetable().update(t); }));
        }
    }
    private void timetableForm(Db.TimetableEntry existing) {
        Db.TimetableEntry t = existing == null ? new Db.TimetableEntry() : existing;
        LinearLayout f = form();
        f.addView(text("Day", 14, MUTED, true));
        Spinner day = spinner(f, DAYS, t.day);
        EditText time = field(f, "Time (e.g. 08:00-08:40)", t.time);
        EditText grade = field(f, "Grade/class", t.grade);
        f.addView(text("Subject", 14, MUTED, true));
        Spinner subject = spinner(f, SUBJECTS, t.subject.isEmpty() ? SUBJECTS[0] : t.subject);
        EditText teacher = field(f, "Teacher", t.teacher);
        formDialog(existing == null ? "Add lesson" : "Edit lesson", f, () -> {
            t.day = DAYS[day.getSelectedItemPosition()];
            t.time = time.getText().toString().trim();
            t.grade = grade.getText().toString().trim();
            t.subject = SUBJECTS[subject.getSelectedItemPosition()];
            t.teacher = teacher.getText().toString().trim();
            stampTimetable(t); if (existing == null) db.timetable().insert(t); else db.timetable().update(t);
            toast("Lesson saved");
        });
    }

    // ---------- Documents ----------
    private File docsDir() {
        File d = new File(getFilesDir(), "documents");
        if (!d.exists()) d.mkdirs();
        return d;
    }
    private void documents() {
        LinearLayout head = card();
        head.addView(text("Documents", 20, MAROON, true));
        head.addView(text("Imported files are copied into this app's storage on the phone.",
                14, MUTED, false));
        button(head, "＋ Import document", v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE); i.setType("*/*");
            startActivityForResult(i, REQ_IMPORT_DOC);
        });
        List<Db.DocumentMeta> all = db.documents().all();
        if (all.isEmpty()) { LinearLayout c = card(); empty(c, "No documents yet."); }
        for (Db.DocumentMeta d : all) {
            LinearLayout c = card();
            c.addView(text(d.name, 17, INK, true));
            c.addView(text((d.size / 1024) + " KB · " + new SimpleDateFormat(
                    "dd MMM yyyy", Locale.US).format(new Date(d.addedAt)), 14, MUTED, false));
            File f = new File(docsDir(), d.fileName);
            button(c, "Open / share", v -> {
                if (f.exists()) shareFile(f, d.mime.isEmpty() ? "*/*" : d.mime, d.name);
                else toast("File missing from app storage");
            });
            button(c, "Delete", v -> confirm("Delete document", "Delete " + d.name + "?", () -> {
                if (f.exists()) f.delete();
                db.documents().delete(d);
            }));
        }
    }
    private void importDocument(Uri uri) {
        try {
            String name = "document";
            try (android.database.Cursor cur = getContentResolver().query(uri, null, null, null, null)) {
                if (cur != null && cur.moveToFirst()) {
                    int i = cur.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                    if (i >= 0 && cur.getString(i) != null) name = cur.getString(i);
                }
            }
            String mime = getContentResolver().getType(uri);
            String stored = System.currentTimeMillis() + "_" + name.replaceAll("[^A-Za-z0-9._-]", "_");
            File out = new File(docsDir(), stored);
            long size = 0;
            try (InputStream in = getContentResolver().openInputStream(uri);
                 OutputStream os = new FileOutputStream(out)) {
                byte[] buf = new byte[8192]; int n;
                while (in != null && (n = in.read(buf)) > 0) { os.write(buf, 0, n); size += n; }
            }
            Db.DocumentMeta d = new Db.DocumentMeta();
            d.name = name; d.fileName = stored; d.mime = mime == null ? "" : mime;
            d.size = size; d.addedAt = System.currentTimeMillis();
            db.documents().insert(d);
            toast("Imported " + name);
            show("Documents");
        } catch (Exception e) { toast("Import failed: " + e.getMessage()); }
    }


    // ---------- Website-parity extra modules (local records) ----------
    private void generic(String type, String title, String addLabel) {
        LinearLayout head = card();
        head.addView(text(title, 22, MAROON, true));
        head.addView(text("Saved on this phone (independent app).", 14, MUTED, false));
        button(head, "＋ " + addLabel, v -> genericForm(type, null));
        List<Db.Record> all = db.records().byType(type);
        if (all.isEmpty()) { LinearLayout c=card(); empty(c,"Nothing here yet. Tap add to create the first record."); }
        for (Db.Record r : all) {
            LinearLayout c=card();
            c.addView(text(r.title,18,INK,true));
            if(!r.date.isEmpty()) c.addView(text(r.date,14,GOLD,true));
            if(!r.body.isEmpty()) c.addView(text(r.body,15,INK,false));
            button(c,"Edit",v->genericForm(type,r));
            button(c,"Delete",v->confirm("Delete","Delete "+r.title+"?",()->{r.deleted=1;stampRecord(r);db.records().update(r);}));
            button(c,"↗ Share",v->shareText(r.title+"\n"+r.date+"\n"+r.body,title));
        }
    }
    private void genericForm(String type, Db.Record existing){
        Db.Record r=existing==null?new Db.Record():existing; r.type=type;
        LinearLayout f=form();
        EditText title=field(f,"Title *",r.title);
        EditText date=field(f,"Date (e.g. 2026-01-05)",r.date);
        EditText body=field(f,"Details",r.body); body.setMinLines(3);
        formDialog(existing==null?"Add":"Edit",f,()->{
            if(title.getText().toString().trim().isEmpty()){toast("Title required");return;}
            r.title=title.getText().toString().trim(); r.date=date.getText().toString().trim();
            r.body=body.getText().toString().trim(); r.addedAt=System.currentTimeMillis(); stampRecord(r);
            if(existing==null) db.records().insert(r); else db.records().update(r);
            toast("Saved");
        });
    }
    private void markLists(){
        LinearLayout head=card(); head.addView(text("Mark lists",22,MAROON,true));
        head.addView(text("Marks by subject for selected grade/stream/term/year/exam. Missing marks excluded, never zero.",14,MUTED,false));
        filterCard(false);
        Map<Long,String> names=learnerNames();
        List<Db.Mark> fmarks=filteredMarks();
        if(fmarks.isEmpty()){LinearLayout c=card();empty(c,"No marks for this filter.");return;}
        String subj="";
        for(Db.Mark m:fmarks){
            if(!m.subject.equals(subj)){subj=m.subject;LinearLayout h=card();h.addView(text(subj,18,MAROON,true));}
            LinearLayout c=card();
            c.addView(text(nameOf(names,m.learnerId)+" — "+Calc.fmt(m.score)+"% · "+Calc.grade(m.score),16,INK,false));
            c.addView(text(m.exam+" · "+m.term+" "+m.year,13,MUTED,false));
        }
        button(head,"↗ Share mark list",v->{
            StringBuilder sb=new StringBuilder(schoolName()+" MARK LIST\n");
            for(Db.Mark m:fmarks) sb.append(m.subject).append(": ").append(nameOf(names,m.learnerId)).append(" ").append(Calc.fmt(m.score)).append("% ").append(Calc.grade(m.score)).append("\n");
            shareText(sb.toString(),"Mark list");
        });
    }
    private void progress(){
        LinearLayout head=card(); head.addView(text("Students progress",22,MAROON,true));
        filterCard(true);
        for(Db.Learner l:filteredLearners()){
            List<Db.Mark> ms=filteredMarksFor(l.id); List<Double> sc=new ArrayList<>();
            for(Db.Mark m:ms) sc.add(m.score);
            LinearLayout c=card(); c.addView(text(l.name,18,INK,true));
            c.addView(text(join(" · ",l.grade,l.stream),14,MUTED,false));
            c.addView(text(ms.isEmpty()?"No marks yet":"Mean "+Calc.fmt(Calc.mean(sc))+" · "+Calc.grade(Calc.mean(sc))+" · "+ms.size()+" subjects",16,INK,false));
            button(c,"View report card",v->viewReport(l));
        }
        if(db.learners().count()==0){LinearLayout c=card();empty(c,"Add learners first.");}
    }
    private void calendar(){
        LinearLayout head=card(); assetImage(head,"calendar"); head.addView(text("Calendar",22,MAROON,true));
        head.addView(text("Kenya term dates 2027 (junior): Term 1 4 Jan–9 Apr · Term 2 3 May–30 Jul · Term 3 30 Aug–5 Nov. Confirm against Ministry revisions.",15,INK,false));
        button(head,"＋ Add school event",v->genericForm("calendar",null));
        for(Db.Record r:db.records().byType("calendar")){
            LinearLayout c=card(); c.addView(text(r.title,18,INK,true));
            c.addView(text(join(" · ",r.date,r.body),14,MUTED,false));
            button(c,"Delete",v->confirm("Delete","Delete "+r.title+"?",()->{r.deleted=1;stampRecord(r);db.records().update(r);}));
        }
    }
    private void media(){
        LinearLayout head=card(); assetImage(head,"music-tv"); head.addView(text("Music / Videos / TV",22,MAROON,true));
        head.addView(text("Internet required for streaming. Opens in browser/YouTube; nothing streams offline.",14,MUTED,false));
        String[][] links={{"🎵 Gospel music (YouTube search)","https://www.youtube.com/results?search_query=kenya+gospel+music"},
        {"🎤 Worship & Praise","https://www.youtube.com/results?search_query=worship+and+praise+kenya"},
        {"📺 Al Jazeera Live","https://www.youtube.com/@aljazeeraenglish/live"},
        {"📺 KTN Live search","https://www.youtube.com/results?search_query=KTN+live"},
        {"📺 NTV Kenya Live search","https://www.youtube.com/results?search_query=NTV+Kenya+live"},
        {"📺 KBC Live search","https://www.youtube.com/results?search_query=KBC+live"}};
        for(String[] l:links) button(head,l[0],v->startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(l[1]))));
    }



    // ---------- v6 website features ----------
    private String reportCode(Db.Learner l){
        String base=(l.admissionNo==null||l.admissionNo.isEmpty()?String.valueOf(Math.abs((l.name+l.grade).hashCode()%100000)):l.admissionNo);
        return "MJS-"+base.replaceAll("[^A-Za-z0-9]","").toUpperCase(Locale.US);
    }
    private void bulkLearners(){
        LinearLayout f=form();
        EditText paste=field(f,"One per line: Name, Admission, Grade 7, NORTH, Female",""); paste.setMinLines(6);
        formDialog("Paste / bulk add learners",f,()->{int n=0;
            for(String line:paste.getText().toString().split("\n")){ if(line.trim().isEmpty())continue;
                String[] a=line.split(","); Db.Learner l=new Db.Learner(); l.name=a[0].trim();
                if(a.length>1)l.admissionNo=a[1].trim(); if(a.length>2)l.grade=a[2].trim();
                if(a.length>3)l.stream=a[3].trim().toUpperCase(Locale.US); if(a.length>4)l.gender=a[4].trim();
                l.status="active"; l.reportCode=reportCode(l); stampLearner(l); db.learners().insert(l); n++; }
            toast(n+" learners added"); show("Learners");});
    }
    private int[] attendanceFor(Db.Learner l){int present=0,total=0;
        for(Db.Record r:db.records().byType("attendance")) if(r.title.equals(l.name)){total++; if(r.body.toLowerCase(Locale.US).startsWith("present"))present++;}
        return new int[]{present,total};}
    private void attendance(){
        LinearLayout head=card(); head.addView(text("Attendance",22,MAROON,true));
        head.addView(text("Mark present/absent/late per learner per date. Shown as fraction on report cards, no percentage.",14,MUTED,false));
        String today=new SimpleDateFormat("yyyy-MM-dd",Locale.US).format(new Date());
        EditText date=field(head,"Date",today);
        filterCard(true);
        for(Db.Learner l:filteredLearners()){ LinearLayout c=card(); c.addView(text(l.name,17,INK,true));
            int[] a=attendanceFor(l); c.addView(text(l.grade+" "+l.stream+" · "+a[0]+"/"+a[1],14,MUTED,false));
            for(String st:new String[]{"Present","Absent","Late"}) button(c,st,v->{
                Db.Record r=new Db.Record(); r.type="attendance"; r.title=l.name; r.body=st; r.date=date.getText().toString().trim();
                r.addedAt=System.currentTimeMillis(); stampRecord(r); db.records().insert(r); toast(l.name+" "+st); show("Attendance");});
        }
        if(db.learners().count()==0){LinearLayout c=card();empty(c,"Add learners first.");}
    }
    private void wishes(){
        LinearLayout head=card(); head.addView(text("Holiday Wishes",22,MAROON,true));
        head.addView(text("Templates for Christmas, New Year, Easter, Eid, Madaraka, Mashujaa, Jamhuri and custom days. Share via WhatsApp/SMS here; automatic email sending needs internet + mail service (not in independent app).",14,MUTED,false));
        String[][] w={{"Merry Christmas","Merry Christmas from "+schoolName()+"! Wishing you peace, joy and rest. Hard Work Pays."},
        {"Happy New Year","Happy New Year from "+schoolName()+"! A brighter school day starts here."},
        {"Eid Mubarak","Eid Mubarak from "+schoolName()+"! Wishing you blessings and peace."},
        {"Happy Easter","Happy Easter from "+schoolName()+"!"},
        {"Madaraka Day","Happy Madaraka Day from "+schoolName()+"!"},
        {"Mashujaa Day","Happy Mashujaa Day — celebrating our heroes, from "+schoolName()+"."},
        {"Jamhuri Day","Happy Jamhuri Day from "+schoolName()+"!"}};
        for(String[] x:w){LinearLayout c=card();c.addView(text(x[0],17,INK,true));c.addView(text(x[1],15,MUTED,false));
            button(c,"↗ Share wish",v->shareText(x[1],x[0]));}
        generic("wishes","Custom wishes","Add custom wish / occasion");
    }
    private void parentContacts(){
        LinearLayout head=card(); head.addView(text("Parent Contacts",22,MAROON,true));
        button(head,"↗ Share parent contacts (CSV text)",v->{StringBuilder sb=new StringBuilder("Learner,Grade,Stream,Guardian,Phone\n");
            for(Db.Learner l:db.learners().all()) sb.append(l.name).append(",").append(l.grade).append(",").append(l.stream).append(",").append(l.guardian).append(",").append(l.phone).append("\n");
            shareText(sb.toString(),"Parent contacts");});
        filterCard(true);
        for(Db.Learner l:filteredLearners()){LinearLayout c=card();c.addView(text(l.name,17,INK,true));
            c.addView(text(join(" · ",l.grade,l.stream,l.guardian,l.phone),14,MUTED,false));
            if(!l.phone.isEmpty()) button(c,"📞 Call guardian",v->startActivity(new Intent(Intent.ACTION_DIAL,Uri.parse("tel:"+l.phone))));}
    }

    // ---------- Teacher Login (website-style first screen) ----------
    private boolean signUpMode = false;
    private void login() {
        LinearLayout hero = card();
        assetImage(hero, "welcome");
        hero.addView(text("M U K U Y U   J U N I O R   S C H O O L   P O R T A L", 15, GOLD, true));
        hero.addView(text("A brighter school day starts here", 26, MAROON, true));
        hero.addView(text("Exam portal for Grade 7, Grade 8 and Grade 9\n"
                + "Marks, streams, merit lists and report cards stay in one office.\n"
                + "Motto · Hard Work Pays", 15, MUTED, false));

        LinearLayout c = card();
        if (!SyncManager.configured()) {
            c.addView(text("Sign in", 22, MAROON, true));
            c.addView(text("Login is not configured in this build. Update the app to the "
                    + "latest version, or continue offline below — all records stay on this phone.", 15, MUTED, false));
            button(c, "Continue offline → Overview", v -> show("Overview"));
            return;
        }
        if (SyncManager.signedIn(this)) {
            c.addView(text("Welcome back", 22, MAROON, true));
            String code = SyncManager.schoolCode(this);
            c.addView(text("Signed in: " + SyncManager.email(this)
                    + (code.isEmpty() ? "\nNo school yet — create one (admin) or join with an invite code below."
                    : "\nSchool invite code: " + code + " (" + SyncManager.role(this) + ")"
                    + "\nShare the code with teachers; records sync between phones."), 15, INK, false));
            TextView status = text("", 15, MAROON, true); c.addView(status);
            SyncManager.Callback cb = (ok, msg) -> runOnUiThread(() -> {
                status.setText(msg); toast(msg); if (ok) show("Teacher Login"); });
            if (code.isEmpty()) {
                c.addView(text("School name (admin creating the school)", 13, MUTED, true));
                EditText school = field(c, "School name", schoolName());
                button(c, "Create school (admin, get invite code)",
                        v -> SyncManager.createSchool(this, school.getText().toString(), cb));
                c.addView(text("OR join an existing school", 13, MUTED, true));
                EditText invite = field(c, "School invite code (8 characters)", "");
                button(c, "Join school with invite code",
                        v -> SyncManager.joinSchool(this, invite.getText().toString(), cb));
            } else {
                button(c, "🔄 Sync now", v -> SyncManager.syncNow(this, cb));
                button(c, "Go to Overview", v -> show("Overview"));
            }
            button(c, "Sign out", v -> { SyncManager.signOut(this); toast("Signed out"); show("Teacher Login"); });
            return;
        }
        c.addView(text(signUpMode ? "Create teacher account" : "Sign in", 22, MAROON, true));
        c.addView(text("Secure school office. Use your teacher email and password. "
                + "New teacher? Create an account, then join with the school invite code from the admin.", 14, MUTED, false));
        TextView status = text("", 15, MAROON, true); c.addView(status);
        c.addView(text("Email", 13, MUTED, true));
        EditText email = field(c, "Teacher email", Db.setting(this, "syncEmail", ""));
        email.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        c.addView(text("Password", 13, MUTED, true));
        EditText pass = field(c, "Password (at least 6 characters)", "");
        pass.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        final boolean[] shown = {false};
        button(c, "👁 Show / hide password", v -> {
            shown[0] = !shown[0];
            pass.setInputType(InputType.TYPE_CLASS_TEXT | (shown[0]
                    ? InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                    : InputType.TYPE_TEXT_VARIATION_PASSWORD));
            pass.setSelection(pass.getText().length());
        });
        SyncManager.Callback cb = (ok, msg) -> runOnUiThread(() -> {
            status.setText(msg); toast(msg);
            if (ok && SyncManager.signedIn(this)) show("Teacher Login");
            else if (ok && signUpMode) { signUpMode = false; show("Teacher Login"); }
        });
        button(c, signUpMode ? "Create account" : "Sign in", v -> {
            String em = email.getText().toString(), pw = pass.getText().toString();
            String err = SyncManager.validateEmail(em);
            if (err.isEmpty()) err = SyncManager.validatePassword(pw);
            if (!err.isEmpty()) { status.setText(err); toast(err); return; }
            status.setText(signUpMode ? "Creating account…" : "Signing in…");
            if (signUpMode) SyncManager.signUp(this, em, pw, cb);
            else SyncManager.signIn(this, em, pw, cb);
        });
        button(c, signUpMode ? "Already have an account? Sign in" : "New teacher? Create account",
                v -> { signUpMode = !signUpMode; show("Teacher Login"); });
        if (!signUpMode) button(c, "Forgot password?",
                v -> SyncManager.forgotPassword(this, email.getText().toString(), cb));
        button(c, "Continue offline → Overview", v -> show("Overview"));
    }

    // ---------- Settings / backup ----------

    private void selfCheck(){
        LinearLayout c=card(); c.addView(text("Self Check — auto error check",20,MAROON,true));
        StringBuilder sb=new StringBuilder();
        sb.append("Learners: ").append(db.learners().count()).append("\n");
        sb.append("Marks: ").append(db.marks().count()).append(" (missing excluded, never zero)\n");
        sb.append("Staff: ").append(db.staff().count()).append(" · Records: ").append(db.records().count()).append("\n");
        sb.append("Login configured: ").append(SyncManager.configured()).append(" · Signed in: ").append(SyncManager.signedIn(this)).append("\n");
        sb.append("School code: ").append(SyncManager.schoolCode(this).isEmpty()?"not joined yet":SyncManager.schoolCode(this)).append("\n");
        int dup=0; java.util.Set<String> seen=new java.util.HashSet<>();
        for(Db.Learner l:db.learners().all()){String k=(l.name+"|"+l.grade+"|"+l.stream).toLowerCase(Locale.US); if(!seen.add(k))dup++;}
        sb.append("Possible duplicate learners: ").append(dup).append("\n");
        int bad=0; for(Db.Mark mk:db.marks().all()) if(mk.score<0||mk.score>100)bad++;
        sb.append("Marks outside 0-100: ").append(bad).append("\n");
        sb.append("All website tabs present: ").append(MODULES.length).append(" modules\n");
        c.addView(text(sb.toString(),15,INK,false));
        button(c,"Sync now (fix sync errors)",v->SyncManager.syncNow(this,(ok,msg)->runOnUiThread(()->{toast(msg);show("Self Check");})));
        button(c,"Check for app update",v->UpdateChecker.check(this,true));
    }
    private void updateTab(){
        LinearLayout c=card(); c.addView(text("Download update",20,MAROON,true));
        c.addView(text("App auto-checks GitHub Releases. Updating installs over this app and keeps all data.",14,MUTED,false));
        button(c,"Check for update now",v->UpdateChecker.check(this,true));
    }
    private void settings() {
        LinearLayout c = card();
        c.addView(text("Settings", 20, MAROON, true));
        EditText name = field(c, "School name", schoolName());
        EditText motto = field(c, "Motto", motto());
        EditText year = field(c, "Current year", currentYear());
        year.setInputType(InputType.TYPE_CLASS_NUMBER);
        button(c, "Save settings", v -> {
            Db.putSetting(this, "schoolName", name.getText().toString().trim());
            Db.putSetting(this, "motto", motto.getText().toString().trim());
            Db.putSetting(this, "year", year.getText().toString().trim());
            refreshHeader(); toast("Settings saved");
        });

        LinearLayout sy = card();
        sy.addView(text("Teacher sync (share with other teachers)", 18, MAROON, true));
        sy.addView(text(!SyncManager.configured()
                ? "Login not configured in this build. Update the app."
                : SyncManager.signedIn(this)
                ? "Signed in: " + SyncManager.email(this)
                    + (SyncManager.schoolCode(this).isEmpty() ? "\nNo school yet."
                    : "\nSchool invite code: " + SyncManager.schoolCode(this)
                    + " (" + SyncManager.role(this) + ")")
                : "Not signed in. Sign in so learners/marks/timetable/staff sync between teachers.",
                14, MUTED, false));
        button(sy, "🔐 Open Teacher Login", v -> show("Teacher Login"));
        if (SyncManager.loggedIn(this)) {
            SyncManager.Callback cb = (ok, msg) -> runOnUiThread(() -> { toast(msg); show("Settings"); });
            button(sy, "🔄 Sync now", v -> SyncManager.syncNow(this, cb));
        }

        LinearLayout prof=card(); prof.addView(text("School profile (website fields)",18,MAROON,true));
        EditText headT=field(prof,"Head teacher",Db.setting(this,"headTeacher",""));
        EditText loc=field(prof,"Location",Db.setting(this,"location",""));
        EditText contact=field(prof,"Contact phone",Db.setting(this,"contact",""));
        EditText semail=field(prof,"School email",Db.setting(this,"schoolEmail",""));
        EditText termName=field(prof,"Term name",Db.setting(this,"termName","Term 1"));
        EditText closing=field(prof,"Closing date",Db.setting(this,"closingDate",""));
        EditText resumption=field(prof,"Resumption date",Db.setting(this,"resumptionDate",""));
        EditText reportTitle=field(prof,"Report title",Db.setting(this,"reportTitle","Report Card"));
        button(prof,"Save school profile",v->{Db.putSetting(this,"headTeacher",headT.getText().toString().trim());
            Db.putSetting(this,"location",loc.getText().toString().trim());Db.putSetting(this,"contact",contact.getText().toString().trim());
            Db.putSetting(this,"schoolEmail",semail.getText().toString().trim());Db.putSetting(this,"termName",termName.getText().toString().trim());
            Db.putSetting(this,"closingDate",closing.getText().toString().trim());Db.putSetting(this,"resumptionDate",resumption.getText().toString().trim());
            Db.putSetting(this,"reportTitle",reportTitle.getText().toString().trim());toast("Profile saved");});
        LinearLayout gb=card(); gb.addView(text("Grading bands (website)",18,MAROON,true));
        gb.addView(text("EE1 ≥90 · EE2 ≥75 · ME1 ≥58 · ME2 ≥41 · AE1 ≥31 · AE2 ≥21 · BE1 ≥11 · BE2 below 11. Missing marks excluded.",14,MUTED,false));
        for(String g:new String[]{"EE1","EE2","ME1","ME2","AE1","AE2","BE1","BE2"}){
            EditText r=field(gb,g+" remark",Db.setting(this,"remark_"+g,""));
            button(gb,"Save "+g+" remark",v->{Db.putSetting(this,"remark_"+g,r.getText().toString().trim());toast("Saved");});}
        LinearLayout structure=card(); structure.addView(text("Grades / streams / subjects / exams",18,MAROON,true));
        structure.addView(text("Grades: Grade 7, 8, 9\nStreams: NORTH, SOUTH\nExams: CAT 1, CAT 2\nSubjects: "+join(", ",SUBJECTS),14,INK,false));
        button(structure,"Manage subjects (records)",v->generic("subjects","Subjects","Add subject"));
        button(structure,"Manage grades/streams/exams",v->generic("structure","Grades, streams, exams","Add grade/stream/exam"));
        LinearLayout usage=card(); usage.addView(text("Database usage (this phone)",18,MAROON,true));
        java.io.File dbf=getDatabasePath("mukuyu-independent.db");
        usage.addView(text("Database file: "+(dbf.exists()?String.format(Locale.US,"%.2f MB",dbf.length()/1048576.0):"—")
            +"\nLearners "+db.learners().count()+" · Staff "+db.staff().count()+" · Marks "+db.marks().count()
            +" · Timetable "+db.timetable().all().size()+" · Records "+db.records().count()
            +" · Documents "+db.documents().all().size(),14,INK,false));
        button(usage,"Cleanup: remove deleted-record tombstones older than 90 days",v->toast("Cleanup preview only in v6 — tombstones kept for sync safety"));
        LinearLayout hide=card(); hide.addView(text("Show / hide sections",18,MAROON,true));
        hide.addView(text("All sections open by default. Hide selected ones; Settings always stays.",14,MUTED,false));
        button(hide,"Unlock / show all",v->{for(String m:MODULES)Db.putSetting(this,"hide_"+m,"0");toast("All sections shown");show("Settings");});
        button(hide,"Hide all except Settings/Overview",v->{for(String m:MODULES)Db.putSetting(this,"hide_"+m,(m.equals("Settings")||m.equals("Overview"))?"0":"1");toast("Sections hidden");show("Settings");});
        for(String m:MODULES){ if(m.equals("Settings"))continue;
            boolean hidden="1".equals(Db.setting(this,"hide_"+m,"0"));
            button(hide,(hidden?"Show ":"Hide ")+m,v->{Db.putSetting(this,"hide_"+m,hidden?"0":"1");show("Settings");}); }
        LinearLayout roles=card(); roles.addView(text("Roles & permissions",18,MAROON,true));
        roles.addView(text("Sync role: "+(SyncManager.signedIn(this)?SyncManager.role(this):"offline / not signed in")
            +"\nAdmin creates school + invite code; teachers join. Staff permissions are set per staff member (Staff tab).",14,MUTED,false));
        boolean blockDl="1".equals(Db.setting(this,"blockReportDownload","0"));
        button(roles,(blockDl?"Allow":"Block")+" report-card download/share for non-admin",v->{
            Db.putSetting(this,"blockReportDownload",blockDl?"0":"1");toast("Saved");show("Settings");});
        LinearLayout b = card();
        b.addView(text("Backup", 18, MAROON, true));
        b.addView(text("Export all learners, staff, marks, timetable and settings as one JSON file. "
                + "Import it on another phone or after reinstalling. Documents files are not "
                + "inside the JSON — keep them separately.", 14, MUTED, false));
        button(b, "⬇️ Export backup (JSON)", v -> {
            Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE); i.setType("application/json");
            i.putExtra(Intent.EXTRA_TITLE, "mukuyu-independent-backup.json");
            startActivityForResult(i, REQ_EXPORT_BACKUP);
        });
        button(b, "⬆️ Import backup (JSON)", v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE); i.setType("*/*");
            startActivityForResult(i, REQ_IMPORT_BACKUP);
        });
        LinearLayout u = card();
        u.addView(text("App update", 18, MAROON, true));
        u.addView(text("Version " + BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ")\n"
                + "Updates come from GitHub Releases (" + UpdateChecker.REPO + "). "
                + "When the repo is updated, a new release is published automatically and this "
                + "app offers it. Installing over the old app keeps all data.", 14, MUTED, false));
        button(u, "⬇️ Check for update now", v -> UpdateChecker.check(this, true));
        LinearLayout a = card();
        a.addView(text("About", 18, MAROON, true));
        a.addView(text("Mukuyu Independent is school-related but independent: it is not linked "
                + "to the Mukuyu website or database. All records stay in a local database on "
                + "this phone and work offline. Internet is used only for app updates and, if the admin enables it, teacher sync to this app's own backend.", 14, MUTED, false));
    }

    private String backupJson() throws Exception {
        JSONObject root = new JSONObject();
        root.put("app", "mukuyu-independent"); root.put("version", 1);
        root.put("exportedAt", System.currentTimeMillis());
        JSONArray learners = new JSONArray();
        for (Db.Learner l : db.learners().all()) learners.put(new JSONObject()
                .put("id", l.id).put("name", l.name).put("admissionNo", l.admissionNo)
                .put("grade", l.grade).put("stream", l.stream)
                .put("guardian", l.guardian).put("phone", l.phone).put("gender",l.gender).put("status",l.status).put("cohort",l.cohort).put("reportCode",l.reportCode));
        root.put("learners", learners);
        JSONArray staff = new JSONArray();
        for (Db.Staff s : db.staff().all()) staff.put(new JSONObject()
                .put("name", s.name).put("role", s.role).put("subject", s.subject).put("phone", s.phone));
        root.put("staff", staff);
        JSONArray marks = new JSONArray();
        for (Db.Mark m : db.marks().all()) marks.put(new JSONObject()
                .put("learnerId", m.learnerId).put("subject", m.subject)
                .put("term", m.term).put("exam", m.exam).put("year", m.year).put("score", m.score));
        root.put("marks", marks);
        JSONArray tt = new JSONArray();
        for (Db.TimetableEntry t : db.timetable().all()) tt.put(new JSONObject()
                .put("day", t.day).put("time", t.time).put("grade", t.grade)
                .put("subject", t.subject).put("teacher", t.teacher));
        root.put("timetable", tt);
        JSONObject settings = new JSONObject();
        for (Db.Setting s : db.settings().all())
            if (!s.key.equals("lastUpdateCheck") && !s.key.startsWith("sync")) settings.put(s.key, s.value);
        JSONArray recs=new JSONArray();
        for(Db.Record r:db.records().allSync()) if(r.deleted==0) recs.put(new JSONObject().put("type",r.type).put("title",r.title).put("body",r.body).put("date",r.date).put("addedAt",r.addedAt));
        root.put("records",recs);
        root.put("settings", settings);
        return root.toString(2);
    }
    private void importBackup(Uri uri) {
        try {
            StringBuilder sb = new StringBuilder();
            try (InputStream in = getContentResolver().openInputStream(uri);
                 BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                String line; while ((line = r.readLine()) != null) sb.append(line);
            }
            JSONObject root = new JSONObject(sb.toString());
            if (!"mukuyu-independent".equals(root.optString("app")))
                throw new Exception("Not a Mukuyu Independent backup");
            // Replace current data with the backup (confirmed by user below is v2;
            // v1 imports into the existing data set, remapping learner ids).
            Map<Long, Long> idMap = new LinkedHashMap<>();
            JSONArray learners = root.optJSONArray("learners");
            if (learners != null) for (int i = 0; i < learners.length(); i++) {
                JSONObject o = learners.getJSONObject(i);
                Db.Learner l = new Db.Learner();
                l.name = o.optString("name"); l.admissionNo = o.optString("admissionNo");
                l.grade = o.optString("grade"); l.stream = o.optString("stream");
                l.guardian = o.optString("guardian"); l.phone = o.optString("phone"); l.gender=o.optString("gender"); l.status=o.optString("status","active"); l.cohort=o.optString("cohort"); l.reportCode=o.optString("reportCode");
                for(Db.Learner old:db.learners().all())
                    if((!l.admissionNo.isEmpty()&&l.admissionNo.equalsIgnoreCase(old.admissionNo))
                    ||(l.name.equalsIgnoreCase(old.name)&&l.grade.equalsIgnoreCase(old.grade)&&l.stream.equalsIgnoreCase(old.stream))){l.id=old.id;l.uuid=old.uuid;break;}
                stampLearner(l); long nid=l.id==0?db.learners().insert(l):l.id; if(l.id!=0)db.learners().update(l); idMap.put(o.optLong("id"), nid);
            }
            JSONArray staff = root.optJSONArray("staff");
            if (staff != null) for (int i = 0; i < staff.length(); i++) {
                JSONObject o = staff.getJSONObject(i);
                Db.Staff s = new Db.Staff();
                s.name = o.optString("name"); s.role = o.optString("role");
                s.subject = o.optString("subject"); s.phone = o.optString("phone");
                stampStaff(s); db.staff().insert(s);
            }
            JSONArray marks = root.optJSONArray("marks");
            if (marks != null) for (int i = 0; i < marks.length(); i++) {
                JSONObject o = marks.getJSONObject(i);
                Long newId = idMap.get(o.optLong("learnerId"));
                if (newId == null) continue;
                Db.Mark m = new Db.Mark();
                m.learnerId = newId; m.subject = o.optString("subject");
                m.term = o.optString("term", "Term 1"); m.exam = normExam(o.optString("exam", "CAT 1")); m.year = o.optString("year");
                m.score = o.optDouble("score");
                for(Db.Mark old:db.marks().forLearner(m.learnerId))
                    if(old.subject.equalsIgnoreCase(m.subject)&&old.term.equals(m.term)&&old.year.equals(m.year)&&old.exam.equals(m.exam)){m.id=old.id;m.uuid=old.uuid;break;}
                stampMark(m); if(m.id==0)db.marks().insert(m); else db.marks().update(m);
            }
            JSONArray tt = root.optJSONArray("timetable");
            if (tt != null) for (int i = 0; i < tt.length(); i++) {
                JSONObject o = tt.getJSONObject(i);
                Db.TimetableEntry t = new Db.TimetableEntry();
                t.day = o.optString("day", "Monday"); t.time = o.optString("time");
                t.grade = o.optString("grade"); t.subject = o.optString("subject");
                t.teacher = o.optString("teacher");
                stampTimetable(t); db.timetable().insert(t);
            }
            JSONArray recs=root.optJSONArray("records");
            if(recs!=null) for(int i=0;i<recs.length();i++){JSONObject o=recs.getJSONObject(i);
                Db.Record r=new Db.Record(); r.type=o.optString("type"); r.title=o.optString("title");
                r.body=o.optString("body"); r.date=o.optString("date"); r.addedAt=o.optLong("addedAt",System.currentTimeMillis());
                stampRecord(r); db.records().insert(r);}
            JSONObject settings = root.optJSONObject("settings");
            if (settings != null) {
                java.util.Iterator<String> keys = settings.keys();
                while (keys.hasNext()) {
                    String k = keys.next();
                    Db.putSetting(this, k, settings.optString(k));
                }
            }
            refreshHeader();
            toast("Backup imported");
            show("Overview");
        } catch (Exception e) { toast("Import failed: " + e.getMessage()); }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (request == REQ_IMPORT_DOC) importDocument(uri);
        else if (request == REQ_IMPORT_BACKUP) importBackup(uri);
        else if (request == REQ_EXPORT_BACKUP) {
            try (OutputStream os = getContentResolver().openOutputStream(uri)) {
                os.write(backupJson().getBytes(StandardCharsets.UTF_8));
                toast("Backup exported");
            } catch (Exception e) { toast("Export failed: " + e.getMessage()); }
        }
    }

    static String normExam(String e){String s=e==null?"":e.trim().toUpperCase(Locale.US).replace(" ","");
        return s.equals("CAT2")?"CAT 2":"CAT 1";}
    private static String nameOf(Map<Long, String> names, long id) {
        String n = names.get(id); return n == null ? "Learner" : n;
    }
    private static <K> void addTo(Map<K, List<Double>> map, K key, double v) {
        List<Double> list = map.get(key);
        if (list == null) { list = new ArrayList<>(); map.put(key, list); }
        list.add(v);
    }
    private static String join(String sep, String... parts) {
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p == null || p.trim().isEmpty()) continue;
            if (sb.length() > 0) sb.append(sep);
            sb.append(p.trim());
        }
        return sb.toString();
    }
}
