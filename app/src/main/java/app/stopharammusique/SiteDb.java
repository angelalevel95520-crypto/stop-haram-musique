package app.stopharammusique;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

/** Liste des sites visités. Reste dans le téléphone. S'efface toute seule après 30 jours. */
final class SiteDb extends SQLiteOpenHelper {
    private static final long KEEP_MS = 30L * 24 * 3600 * 1000;
    private static SiteDb inst;

    static synchronized SiteDb get(Context c) {
        if (inst == null) inst = new SiteDb(c.getApplicationContext());
        return inst;
    }

    private SiteDb(Context c) {
        super(c, "sites.db", null, 1);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE visits (id INTEGER PRIMARY KEY AUTOINCREMENT, ts INTEGER NOT NULL, app TEXT, site TEXT NOT NULL)");
        db.execSQL("CREATE INDEX visits_ts ON visits(ts)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int o, int n) { }

    synchronized void purge() {
        getWritableDatabase().delete("visits", "ts < ?",
                new String[]{String.valueOf(System.currentTimeMillis() - KEEP_MS)});
    }

    synchronized void add(String app, String site) {
        purge();
        ContentValues v = new ContentValues();
        v.put("ts", System.currentTimeMillis());
        v.put("app", app);
        v.put("site", site);
        getWritableDatabase().insert("visits", null, v);
    }

    /** Chaque ligne : {date en millisecondes, application, site}. Le plus récent en premier. */
    synchronized List<String[]> list() {
        purge();
        List<String[]> out = new ArrayList<>();
        Cursor c = getReadableDatabase().rawQuery("SELECT ts, app, site FROM visits ORDER BY ts DESC LIMIT 3000", null);
        try {
            while (c.moveToNext()) {
                out.add(new String[]{String.valueOf(c.getLong(0)), c.getString(1), c.getString(2)});
            }
        } finally {
            c.close();
        }
        return out;
    }
}
