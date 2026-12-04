package com.example.maze_maze;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

/**
 * [로컬 데이터베이스] 이 휴대폰에만 저장하는 SQLite (docs/database.md 의 'SQLite' 부분)
 *
 *   saved_combos     저장한 조합 (즐겨찾기) : 누가(uid) 어떤 조합(combo_id)을 저장했는지 + 목록에 보여 줄 글자 복사본
 *   recent_searches  최근 검색어           : 최근 10개만 유지
 *
 * 다른 사용자가 볼 필요가 없는 데이터라서 서버(Firebase)가 아니라 기기에 둡니다.
 * 앱을 지우거나 휴대폰을 바꾸면 사라지는 것이 로컬 저장의 한계입니다.
 *
 * 사용법:  LocalDb db = LocalDb.get(context);  db.saveCombo(uid, combo);
 */
public class LocalDb extends SQLiteOpenHelper {

    private static final String DB_NAME = "maze_local.db";
    private static final int DB_VERSION = 1;

    // ----- 테이블 · 칸 이름 -----
    public static final String T_SAVED = "saved_combos";
    public static final String T_RECENT = "recent_searches";

    /** 최근 검색어를 몇 개까지 남길지 */
    public static final int RECENT_MAX = 10;

    private static final String SQL_CREATE_SAVED =
            "CREATE TABLE " + T_SAVED + " ("
                    + "_id INTEGER PRIMARY KEY AUTOINCREMENT, "
                    + "uid TEXT NOT NULL, "              // 저장한 사람 (Firebase Auth uid)
                    + "combo_id TEXT NOT NULL, "         // Firestore combos 문서 id
                    + "title TEXT NOT NULL, "
                    + "info TEXT, "
                    + "tags TEXT, "
                    + "photo_url TEXT, "
                    + "rating_avg REAL DEFAULT 0, "
                    + "rating_count INTEGER DEFAULT 0, "
                    + "saved_at INTEGER NOT NULL, "
                    + "UNIQUE (uid, combo_id))";         // 같은 사람이 같은 조합을 두 번 저장할 수 없음

    private static final String SQL_CREATE_RECENT =
            "CREATE TABLE " + T_RECENT + " ("
                    + "_id INTEGER PRIMARY KEY AUTOINCREMENT, "
                    + "keyword TEXT NOT NULL UNIQUE, "   // 같은 검색어는 한 줄만
                    + "searched_at INTEGER NOT NULL)";

    private static LocalDb instance;

    /** 앱 전체에서 하나만 만들어 같이 씀 */
    public static synchronized LocalDb get(Context context) {
        if (instance == null) {
            instance = new LocalDb(context.getApplicationContext());
        }
        return instance;
    }

    private LocalDb(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
    }

    /** 앱을 처음 실행해서 DB 파일이 없을 때 한 번만 실행됨 */
    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL(SQL_CREATE_SAVED);
        db.execSQL(SQL_CREATE_RECENT);
    }

    /** DB_VERSION 을 올렸을 때 실행됨: 1차에서는 지우고 새로 만듦 */
    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        db.execSQL("DROP TABLE IF EXISTS " + T_SAVED);
        db.execSQL("DROP TABLE IF EXISTS " + T_RECENT);
        onCreate(db);
    }

    // =====================================================================
    // saved_combos : 저장한 조합
    // =====================================================================

    /** 저장 (이미 있으면 새 내용으로 덮어씀) */
    public void saveCombo(String uid, SavedCombo combo) {
        ContentValues values = new ContentValues();
        values.put("uid", uid);
        values.put("combo_id", combo.comboId);
        values.put("title", combo.title);
        values.put("info", combo.info);
        values.put("tags", combo.tags);
        values.put("photo_url", combo.photoUrl);
        values.put("rating_avg", combo.ratingAvg);
        values.put("rating_count", combo.ratingCount);
        values.put("saved_at", System.currentTimeMillis());
        getWritableDatabase().insertWithOnConflict(T_SAVED, null, values, SQLiteDatabase.CONFLICT_REPLACE);
    }

    /** 저장 취소 */
    public void unsaveCombo(String uid, String comboId) {
        getWritableDatabase().delete(T_SAVED, "uid = ? AND combo_id = ?", new String[]{uid, comboId});
    }

    /** 이 사람이 이 조합을 저장했는지 */
    public boolean isSaved(String uid, String comboId) {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT 1 FROM " + T_SAVED + " WHERE uid = ? AND combo_id = ? LIMIT 1",
                new String[]{uid, comboId})) {
            return c.moveToFirst();
        }
    }

    /** 이 사람이 저장한 조합 목록 (최근에 저장한 것부터) */
    public List<SavedCombo> getSavedCombos(String uid) {
        List<SavedCombo> list = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT combo_id, title, info, tags, photo_url, rating_avg, rating_count, saved_at FROM "
                        + T_SAVED + " WHERE uid = ? ORDER BY saved_at DESC",
                new String[]{uid})) {
            while (c.moveToNext()) {
                SavedCombo combo = new SavedCombo(c.getString(0), c.getString(1));
                combo.info = c.getString(2);
                combo.tags = c.getString(3);
                combo.photoUrl = c.getString(4);
                combo.ratingAvg = c.getDouble(5);
                combo.ratingCount = c.getInt(6);
                combo.savedAt = c.getLong(7);
                list.add(combo);
            }
        }
        return list;
    }

    // =====================================================================
    // recent_searches : 최근 검색어
    // =====================================================================

    /** 검색어 추가 (같은 단어면 시각만 새로) → 10개 넘으면 오래된 것부터 지움 */
    public void addRecentSearch(String keyword) {
        ContentValues values = new ContentValues();
        values.put("keyword", keyword);
        values.put("searched_at", System.currentTimeMillis());
        SQLiteDatabase db = getWritableDatabase();
        db.insertWithOnConflict(T_RECENT, null, values, SQLiteDatabase.CONFLICT_REPLACE);
        db.execSQL("DELETE FROM " + T_RECENT + " WHERE _id NOT IN (SELECT _id FROM " + T_RECENT
                + " ORDER BY searched_at DESC LIMIT " + RECENT_MAX + ")");
    }

    /** 최근 검색어 목록 (최근 것부터) */
    public List<String> getRecentSearches() {
        List<String> list = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT keyword FROM " + T_RECENT + " ORDER BY searched_at DESC", null)) {
            while (c.moveToNext()) {
                list.add(c.getString(0));
            }
        }
        return list;
    }

    public void deleteRecentSearch(String keyword) {
        getWritableDatabase().delete(T_RECENT, "keyword = ?", new String[]{keyword});
    }

    public void clearRecentSearches() {
        getWritableDatabase().delete(T_RECENT, null, null);
    }
}
