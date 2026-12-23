package org.fit.rewrite
import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
data class DailyActivity(val day:String,val steps:Long,val calories:Long,val distance:Long,val received:Long){
    fun summary()="$steps pasos · calorías (raw): $calories · distancia (raw): $distance"
}
object DailyHistory {
    fun create(db:SQLiteDatabase){db.execSQL("CREATE TABLE IF NOT EXISTS daily_activity (day TEXT PRIMARY KEY, steps INTEGER NOT NULL, calories INTEGER NOT NULL, distance INTEGER NOT NULL, received INTEGER NOT NULL)")}
    fun today():String=java.text.SimpleDateFormat("yyyy-MM-dd",java.util.Locale.US).format(java.util.Date())
    fun parse(p:ByteArray):DailyActivity?{
        if(p.isEmpty())return null
        val u=HistoryPackets
        val code=u.u(p,0)
        val day:String;val i:Int
        when(code){
            0x93->{if(p.size<15||u.u(p,4)!=255)return null
                val m=u.u(p,2);val d=u.u(p,3);if(m !in 1..12||d !in 1..31)return null
                day=String.format(java.util.Locale.US,"%04d-%02d-%02d",2000+u.u(p,1),m,d);i=5}
            0xb3->{if(p.size<12)return null;day=today();i=2}
            else->return null
        }
        return DailyActivity(day,u.u32(p,i),u.u16(p,i+4).toLong(),u.u32(p,i+6),System.currentTimeMillis())
    }
    fun put(db:SQLiteDatabase,v:DailyActivity){
        db.insertWithOnConflict("daily_activity",null,ContentValues().apply{put("day",v.day);put("steps",v.steps);put("calories",v.calories);put("distance",v.distance);put("received",v.received)},SQLiteDatabase.CONFLICT_REPLACE)
    }
    fun recent(db:SQLiteDatabase,limit:Int=30):List<DailyActivity> = db.rawQuery("SELECT day,steps,calories,distance,received FROM daily_activity ORDER BY day DESC LIMIT ?",arrayOf(limit.coerceIn(1,365).toString())).use{c->buildList{while(c.moveToNext())add(DailyActivity(c.getString(0),c.getLong(1),c.getLong(2),c.getLong(3),c.getLong(4)))}}
}
data class SleepInterval(val start:Long,val end:Long,val phase:Int)
object SleepTimeline {
    // Phase 0 means conflicting source segments; never count the interval twice.
    fun normalize(records:List<SleepSegment>,from:Long,to:Long):List<SleepInterval>{
        val source=records.mapNotNull{val a=maxOf(from,it.start);val b=minOf(to,it.start+it.minutes*60L);if(b>a)SleepInterval(a,b,it.phase)else null}
        val cuts=source.flatMap{listOf(it.start,it.end)}.distinct().sorted()
        val out=mutableListOf<SleepInterval>()
        for((a,b) in cuts.zipWithNext()){
            val phases=source.filter{it.start<b&&it.end>a}.map{it.phase}.distinct()
            if(phases.isEmpty())continue
            val phase=phases.singleOrNull()?:0
            val last=out.lastOrNull()
            if(last!=null&&last.end==a&&last.phase==phase)out[out.lastIndex]=last.copy(end=b)else out.add(SleepInterval(a,b,phase))
        }
        return out
    }
}
