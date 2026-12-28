package com.mukuyujuniorschool.independent;

import android.content.Context;

import androidx.room.Dao;
import androidx.room.Database;
import androidx.room.Delete;
import androidx.room.Entity;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.PrimaryKey;
import androidx.room.Query;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.room.Update;

import java.util.List;

/**
 * Offline-first Room database. Independent from Mukuyu website DB; optional
 * teacher sync (SyncManager) mirrors records to its own Supabase project.
 */
public final class Db {
    private Db() {}

    @Entity(tableName = "learners")
    public static class Learner {
        @PrimaryKey(autoGenerate = true) public long id;
        public String uuid = ""; public long updatedAt; public int deleted; public String deviceId = "";
        public String name = "";
        public String admissionNo = "";
        public String grade = "";      // e.g. Grade 7
        public String stream = "";     // e.g. NORTH
        public String guardian = "";
        public String phone = "";
        public String gender=""; public String status="active"; public String cohort=""; public String reportCode="";
    }

    @Entity(tableName = "staff")
    public static class Staff {
        @PrimaryKey(autoGenerate = true) public long id;
        public String uuid = ""; public long updatedAt; public int deleted; public String deviceId = "";
        public String name = "";
        public String role = "";       // Teacher, Deputy, Headteacher...
        public String subject = "";
        public String phone = ""; public String email=""; public String initials=""; public String permissions="";
    }

    @Entity(tableName = "marks")
    public static class Mark {
        @PrimaryKey(autoGenerate = true) public long id;
        public String uuid = ""; public long updatedAt; public int deleted; public String deviceId = "";
        public long learnerId; public String learnerUuid = "";
        public String subject = "";
        public String term = "Term 1"; // Term 1/2/3
        public String exam = "CAT 1"; // CAT 1 / CAT 2
        public String year = "";
        public double score;           // out of 100
    }

    @Entity(tableName = "timetable")
    public static class TimetableEntry {
        @PrimaryKey(autoGenerate = true) public long id;
        public String uuid = ""; public long updatedAt; public int deleted; public String deviceId = "";
        public String day = "Monday";
        public String time = "";       // e.g. 08:00-08:40
        public String grade = "";
        public String subject = "";
        public String teacher = "";
    }

    @Entity(tableName = "documents")
    public static class DocumentMeta {
        @PrimaryKey(autoGenerate = true) public long id;
        public String name = "";
        public String fileName = "";   // inside app files/documents
        public String mime = "";
        public long size;
        public long addedAt;
    }

    @Entity(tableName = "records")
    public static class Record {
        @PrimaryKey(autoGenerate = true) public long id;
        public String type = ""; public String title = ""; public String body = "";
        public String date = ""; public long addedAt;
        public String uuid=""; public long updatedAt; public int deleted; public String deviceId="";
    }
    @Dao public interface RecordDao {
        @Query("SELECT * FROM records WHERE type=:type AND deleted=0 ORDER BY addedAt DESC") List<Record> byType(String type);
        @Query("SELECT * FROM records") List<Record> allSync();
        @Query("SELECT * FROM records WHERE uuid=:u") Record byUuid(String u);
        @Query("SELECT COUNT(*) FROM records WHERE deleted=0") int count();
        @Insert long insert(Record r); @Update void update(Record r); @Delete void delete(Record r);
    }
    @Entity(tableName = "settings")
    public static class Setting {
        @PrimaryKey @androidx.annotation.NonNull public String key = "";
        public String value = "";
    }

    @Dao public interface LearnerDao {
        @Query("SELECT * FROM learners WHERE deleted=0 ORDER BY grade, stream, name") List<Learner> all();
        @Query("SELECT * FROM learners WHERE id=:id") Learner byId(long id);
        @Query("SELECT COUNT(*) FROM learners WHERE deleted=0") int count();
        @Query("SELECT * FROM learners WHERE uuid=:u") Learner byUuid(String u);
        @Query("SELECT * FROM learners") List<Learner> allSync();
        @Insert long insert(Learner l);
        @Update void update(Learner l);
        @Delete void delete(Learner l);
    }
    @Dao public interface StaffDao {
        @Query("SELECT * FROM staff WHERE deleted=0 ORDER BY name") List<Staff> all();
        @Query("SELECT COUNT(*) FROM staff WHERE deleted=0") int count();
        @Query("SELECT * FROM staff WHERE uuid=:u") Staff byUuid(String u);
        @Query("SELECT * FROM staff") List<Staff> allSync();
        @Insert long insert(Staff s);
        @Update void update(Staff s);
        @Delete void delete(Staff s);
    }
    @Dao public interface MarkDao {
        @Query("SELECT * FROM marks WHERE deleted=0 ORDER BY subject") List<Mark> all();
        @Query("SELECT * FROM marks WHERE deleted=0 AND learnerId=:id ORDER BY subject") List<Mark> forLearner(long id);
        @Query("SELECT * FROM marks WHERE deleted=0 AND term=:term AND year=:year") List<Mark> forTerm(String term, String year);
        @Query("SELECT COUNT(*) FROM marks WHERE deleted=0") int count();
        @Query("SELECT * FROM marks WHERE uuid=:u") Mark byUuid(String u);
        @Query("SELECT * FROM marks") List<Mark> allSync();
        @Insert long insert(Mark m);
        @Update void update(Mark m);
        @Delete void delete(Mark m);
        @Query("DELETE FROM marks WHERE deleted=0 AND learnerId=:id") void deleteForLearner(long id);
    }
    @Dao public interface TimetableDao {
        @Query("SELECT * FROM timetable WHERE deleted=0 ORDER BY CASE day WHEN 'Monday' THEN 1 WHEN 'Tuesday' THEN 2 WHEN 'Wednesday' THEN 3 WHEN 'Thursday' THEN 4 WHEN 'Friday' THEN 5 ELSE 6 END, time")
        List<TimetableEntry> all();
        @Query("SELECT * FROM timetable WHERE uuid=:u") TimetableEntry byUuid(String u);
        @Query("SELECT * FROM timetable") List<TimetableEntry> allSync();
        @Insert long insert(TimetableEntry t);
        @Update void update(TimetableEntry t);
        @Delete void delete(TimetableEntry t);
    }
    @Dao public interface DocumentDao {
        @Query("SELECT * FROM documents ORDER BY addedAt DESC") List<DocumentMeta> all();
        @Insert long insert(DocumentMeta d);
        @Delete void delete(DocumentMeta d);
    }
    @Dao public interface SettingDao {
        @Query("SELECT value FROM settings WHERE key=:k") String get(String k);
        @Insert(onConflict = OnConflictStrategy.REPLACE) void put(Setting s);
        @Query("SELECT * FROM settings") List<Setting> all();
    }

    @Database(entities = {Learner.class, Staff.class, Mark.class, TimetableEntry.class,
            DocumentMeta.class, Setting.class, Record.class}, version = 5, exportSchema = false)
    public abstract static class AppDb extends RoomDatabase {
        public abstract LearnerDao learners();
        public abstract StaffDao staff();
        public abstract MarkDao marks();
        public abstract TimetableDao timetable();
        public abstract DocumentDao documents();
        public abstract SettingDao settings();
        public abstract RecordDao records();
    }


    static final Migration MIGRATION_1_2 = new Migration(1, 2) {
        @Override public void migrate(SupportSQLiteDatabase db) {
            for (String tbl : new String[]{"learners","staff","marks","timetable"}) {
                db.execSQL("ALTER TABLE " + tbl + " ADD COLUMN uuid TEXT NOT NULL DEFAULT ''");
                db.execSQL("ALTER TABLE " + tbl + " ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0");
                db.execSQL("ALTER TABLE " + tbl + " ADD COLUMN deleted INTEGER NOT NULL DEFAULT 0");
                db.execSQL("ALTER TABLE " + tbl + " ADD COLUMN deviceId TEXT NOT NULL DEFAULT ''");
            }
            db.execSQL("ALTER TABLE marks ADD COLUMN learnerUuid TEXT NOT NULL DEFAULT ''");
        }
    };

    static final Migration MIGRATION_2_3 = new Migration(2, 3) {
        @Override public void migrate(SupportSQLiteDatabase db) {
            db.execSQL("CREATE TABLE IF NOT EXISTS records (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, type TEXT NOT NULL, title TEXT NOT NULL, body TEXT NOT NULL, date TEXT NOT NULL, addedAt INTEGER NOT NULL)");
        }
    };
    static final Migration MIGRATION_3_4 = new Migration(3, 4) {
        @Override public void migrate(SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE marks ADD COLUMN exam TEXT NOT NULL DEFAULT 'CAT 1'");
        }
    };
    static final Migration MIGRATION_4_5 = new Migration(4, 5) {
        @Override public void migrate(SupportSQLiteDatabase db) {
            for(String col:new String[]{"gender","status","cohort","reportCode"})
                db.execSQL("ALTER TABLE learners ADD COLUMN "+col+" TEXT NOT NULL DEFAULT ''");
            db.execSQL("UPDATE learners SET status='active' WHERE status=''");
            for(String col:new String[]{"email","initials","permissions"})
                db.execSQL("ALTER TABLE staff ADD COLUMN "+col+" TEXT NOT NULL DEFAULT ''");
            db.execSQL("ALTER TABLE records ADD COLUMN uuid TEXT NOT NULL DEFAULT ''");
            db.execSQL("ALTER TABLE records ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE records ADD COLUMN deleted INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE records ADD COLUMN deviceId TEXT NOT NULL DEFAULT ''");
        }
    };
    private static AppDb instance;
    public static synchronized AppDb get(Context ctx) {
        if (instance == null) {
            instance = Room.databaseBuilder(ctx.getApplicationContext(), AppDb.class,
                            "mukuyu-independent.db")
                    // Small on-device data set; main-thread queries keep v1 simple
                    // and instant. Revisit if records grow into the thousands.
                    .allowMainThreadQueries()
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .build();
        }
        return instance;
    }

    public static String setting(Context ctx, String key, String fallback) {
        String v = get(ctx).settings().get(key);
        return v == null || v.isEmpty() ? fallback : v;
    }
    public static void putSetting(Context ctx, String key, String value) {
        Setting s = new Setting(); s.key = key; s.value = value == null ? "" : value;
        get(ctx).settings().put(s);
    }
}
