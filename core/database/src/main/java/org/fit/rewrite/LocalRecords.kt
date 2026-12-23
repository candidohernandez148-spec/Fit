package org.fit.rewrite
import android.content.Context
import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
class LocalRecords(context: Context): SQLiteOpenHelper(context,"fit-local.db",null,5) {
    override fun onCreate(db: SQLiteDatabase) { db.execSQL("CREATE TABLE records (id INTEGER PRIMARY KEY, received INTEGER NOT NULL, kind INTEGER NOT NULL, value TEXT NOT NULL)"); StructuredHistory.create(db);HealthData.create(db);DailyHistory.create(db) }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {if(oldVersion<3)StructuredHistory.create(db);if(oldVersion<4)HealthData.create(db);if(oldVersion<5)DailyHistory.create(db)}
    fun add(kind: Int, value: String) {
        val db = writableDatabase
        if(kind in listOf(0x93,0x95,0x96,0x9b,0xdd)) {
            // Avoid storing identical historical payloads more than once.
            val exists=db.rawQuery("SELECT 1 FROM records WHERE kind=? AND value=? LIMIT 1",arrayOf(kind.toString(),value)).use {it.moveToFirst()}
            if(exists) return
        }
        db.insert("records",null,ContentValues().apply { put("received",System.currentTimeMillis()); put("kind",kind); put("value",value) })
        db.execSQL("DELETE FROM records WHERE id NOT IN (SELECT id FROM records ORDER BY id DESC LIMIT 10000)")
    }
    fun recent(): List<String> = readableDatabase.rawQuery("SELECT received,value FROM records ORDER BY id DESC LIMIT 50",null).use { c ->
        buildList { while(c.moveToNext()) add(java.text.DateFormat.getDateTimeInstance().format(java.util.Date(c.getLong(0)))+" · "+c.getString(1)) }
    }
    fun pulseSeries():List<Int> = readableDatabase.rawQuery("SELECT value FROM records WHERE kind=225 ORDER BY id DESC LIMIT 100",null).use { c ->
        buildList { val pattern=Regex("Pulso del reloj: (\\d+) BPM"); while(c.moveToNext()) pattern.find(c.getString(0))?.groupValues?.get(1)?.toIntOrNull()?.let { if(it in 1..255) add(it) } }.reversed()
    }
    fun clear() { val db=writableDatabase;db.beginTransaction();try{for(t in listOf("records","sleep_segments","sport_sessions","gps_packets","sport_routes","health_readings","daily_activity"))db.delete(t,null,null);db.setTransactionSuccessful()}finally{db.endTransaction()} }
}
