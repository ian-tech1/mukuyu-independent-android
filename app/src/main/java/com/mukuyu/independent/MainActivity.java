package com.mukuyu.independent;
import android.app.*;import android.content.*;import android.database.*;import android.database.sqlite.*;import android.graphics.Color;import android.net.Uri;import android.os.*;import android.view.*;import android.widget.*;
import java.io.*;import java.net.*;import java.util.*;
public class MainActivity extends Activity{
 SQLiteDatabase db; LinearLayout root,content; String screen="Dashboard";
 static final String REPO="ian-tech1/mukuyu-independent-android";
 protected void onCreate(Bundle b){super.onCreate(b);
  db=new SQLiteOpenHelper(this,"mukuyu_independent.db",null,1){
   public void onCreate(SQLiteDatabase d){
    d.execSQL("CREATE TABLE learners(id INTEGER PRIMARY KEY AUTOINCREMENT,name TEXT,adm TEXT,grade TEXT,stream TEXT)");
    d.execSQL("CREATE TABLE marks(id INTEGER PRIMARY KEY AUTOINCREMENT,learner TEXT,subject TEXT,score REAL,term TEXT)");
    d.execSQL("CREATE TABLE staff(id INTEGER PRIMARY KEY AUTOINCREMENT,name TEXT,role TEXT,phone TEXT)");
    d.execSQL("CREATE TABLE timetable(id INTEGER PRIMARY KEY AUTOINCREMENT,day TEXT,time TEXT,subject TEXT,grade TEXT)");
    d.execSQL("CREATE TABLE documents(id INTEGER PRIMARY KEY AUTOINCREMENT,title TEXT,note TEXT)");
    d.execSQL("CREATE TABLE settings(k TEXT PRIMARY KEY,v TEXT)");
   } public void onUpgrade(SQLiteDatabase d,int o,int n){}
  }.getWritableDatabase();
  ScrollView sv=new ScrollView(this); root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(24,24,24,24);sv.addView(root);setContentView(sv);
  show("Dashboard"); checkUpdate(false);
 }
 TextView tv(String s,float sz,int col){TextView t=new TextView(this);t.setText(s);t.setTextSize(sz);t.setTextColor(col);t.setPadding(0,8,0,8);return t;}
 Button btn(String s,View.OnClickListener l){Button b=new Button(this);b.setText(s);b.setOnClickListener(l);root.addView(b);return b;}
 EditText input(String hint){EditText e=new EditText(this);e.setHint(hint);root.addView(e);return e;}
 int count(String t){Cursor c=db.rawQuery("SELECT COUNT(*) FROM "+t,null);c.moveToFirst();int n=c.getInt(0);c.close();return n;}
 String grade(double s){if(s>=90)return"EE1";if(s>=75)return"EE2";if(s>=58)return"ME1";if(s>=41)return"ME2";if(s>=31)return"AE1";if(s>=21)return"AE2";if(s>=11)return"BE1";return"BE2";}
 void header(){root.removeAllViews();root.addView(tv("MUKUYU INDEPENDENT",26,Color.rgb(11,94,215)));root.addView(tv("Independent • Offline • Local database only",14,Color.DKGRAY));
  String[] tabs={"Dashboard","Learners","Marks","Analysis","Report Cards","Timetable","Staff","Documents","Settings"};
  LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.VERTICAL);
  for(String t:tabs){Button b=new Button(this);b.setText(t);b.setOnClickListener(v->show(t));row.addView(b);}
  root.addView(row);root.addView(tv(screen,22,Color.BLACK));}
 void list(String sql){Cursor c=db.rawQuery(sql,null);if(c.getCount()==0)root.addView(tv("No records yet.",16,Color.GRAY));
  while(c.moveToNext()){StringBuilder s=new StringBuilder();for(int i=0;i<c.getColumnCount();i++){if(i>0)s.append(" • ");s.append(c.getString(i));}root.addView(tv(s.toString(),16,Color.BLACK));}c.close();}
 void show(String s){screen=s;header();
  if(s.equals("Dashboard")){root.addView(tv("Learners: "+count("learners")+"\nMarks: "+count("marks")+"\nStaff: "+count("staff")+"\nTimetable entries: "+count("timetable")+"\nDocuments: "+count("documents"),18,Color.BLACK));
   root.addView(tv("Works fully offline. Data stays on this phone. Updates come from GitHub Releases.",15,Color.DKGRAY));
   btn("Check for update",v->checkUpdate(true));}
  else if(s.equals("Learners")){EditText n=input("Learner name"),a=input("Admission no"),g=input("Grade e.g. Grade 5"),st=input("Stream");
   btn("Add learner",v->{ContentValues c=new ContentValues();c.put("name",n.getText().toString());c.put("adm",a.getText().toString());c.put("grade",g.getText().toString());c.put("stream",st.getText().toString());db.insert("learners",null,c);show(s);});
   list("SELECT name,adm,grade,stream FROM learners ORDER BY name");}
  else if(s.equals("Marks")){EditText n=input("Learner name"),sub=input("Subject"),sc=input("Score 0-100"),t=input("Term");
   btn("Save mark",v->{try{double v2=Double.parseDouble(sc.getText().toString());ContentValues c=new ContentValues();c.put("learner",n.getText().toString());c.put("subject",sub.getText().toString());c.put("score",v2);c.put("term",t.getText().toString());db.insert("marks",null,c);show(s);}catch(Exception e){toast("Enter valid score");}});
   list("SELECT learner,subject,score,term FROM marks ORDER BY learner,subject");}
  else if(s.equals("Analysis")){Cursor c=db.rawQuery("SELECT subject,COUNT(*),AVG(score),MAX(score),MIN(score) FROM marks GROUP BY subject",null);
   if(c.getCount()==0)root.addView(tv("No marks yet.",16,Color.GRAY));
   while(c.moveToNext())root.addView(tv(c.getString(0)+": n="+c.getInt(1)+" mean="+String.format("%.1f",c.getDouble(2))+" ("+grade(c.getDouble(2))+") max="+c.getDouble(3)+" min="+c.getDouble(4),16,Color.BLACK));c.close();}
  else if(s.equals("Report Cards")){Cursor c=db.rawQuery("SELECT learner,COUNT(*),SUM(score),AVG(score) FROM marks GROUP BY learner ORDER BY AVG(score) DESC",null);int pos=1;
   if(c.getCount()==0)root.addView(tv("No marks yet.",16,Color.GRAY));
   while(c.moveToNext())root.addView(tv(pos+++". "+c.getString(0)+"\nSubjects: "+c.getInt(1)+" Total: "+String.format("%.0f",c.getDouble(2))+" Mean: "+String.format("%.1f",c.getDouble(3))+" Grade: "+grade(c.getDouble(3)),17,Color.BLACK));c.close();}
  else if(s.equals("Timetable")){EditText d=input("Day"),t=input("Time"),sub=input("Subject"),g=input("Grade");
   btn("Add lesson",v->{ContentValues c=new ContentValues();c.put("day",d.getText().toString());c.put("time",t.getText().toString());c.put("subject",sub.getText().toString());c.put("grade",g.getText().toString());db.insert("timetable",null,c);show(s);});
   list("SELECT day,time,subject,grade FROM timetable ORDER BY day,time");}
  else if(s.equals("Staff")){EditText n=input("Staff name"),r=input("Role"),p=input("Phone");
   btn("Add staff",v->{ContentValues c=new ContentValues();c.put("name",n.getText().toString());c.put("role",r.getText().toString());c.put("phone",p.getText().toString());db.insert("staff",null,c);show(s);});
   list("SELECT name,role,phone FROM staff ORDER BY name");}
  else if(s.equals("Documents")){EditText t=input("Document title"),n=input("Note / location");
   btn("Add document record",v->{ContentValues c=new ContentValues();c.put("title",t.getText().toString());c.put("note",n.getText().toString());db.insert("documents",null,c);show(s);});
   list("SELECT title,note FROM documents ORDER BY title");}
  else if(s.equals("Settings")){root.addView(tv("Version 1.0.0\nDatabase: local SQLite on phone\nWebsite link: NONE (independent)\nAuto-update repo: github.com/"+REPO,16,Color.BLACK));
   btn("Check for update now",v->checkUpdate(true));
   btn("Open GitHub releases",v->startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://github.com/"+REPO+"/releases"))));}
 }
 void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
 void checkUpdate(boolean manual){new Thread(()->{try{
   HttpURLConnection con=(HttpURLConnection)new URL("https://api.github.com/repos/"+REPO+"/releases/latest").openConnection();
   con.setRequestProperty("Accept","application/vnd.github+json");con.setConnectTimeout(8000);
   BufferedReader r=new BufferedReader(new InputStreamReader(con.getInputStream()));StringBuilder sb=new StringBuilder();String l;while((l=r.readLine())!=null)sb.append(l);
   String json=sb.toString();String tag=json.split("\"tag_name\"\\s*:\\s*\"")[1].split("\"")[0];
   String url=null;for(String part:json.split("\"browser_download_url\"\\s*:\\s*\"")){if(part.contains(".apk")){url=part.split("\"")[0];break;}}
   String furl=url;
   runOnUiThread(()->{if(furl!=null)new AlertDialog.Builder(this).setTitle("Update available: "+tag).setMessage("Download and install over current app. Your local data will be kept.").setPositiveButton("Download", (d,w)->startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(furl)))).setNegativeButton("Later",null).show();
    else if(manual)toast("No APK in latest release yet");});
  }catch(Exception e){if(manual)runOnUiThread(()->toast("No update found / offline"));}}).start();}
}
