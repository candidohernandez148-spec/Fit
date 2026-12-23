package org.fit.rewrite
import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
data class HealthReading(val epoch:Long,val pulse:Int?,val systolic:Int?,val diastolic:Int?,val oxygen:Int?)
object HealthData {
    fun create(db:SQLiteDatabase){db.execSQL("CREATE TABLE IF NOT EXISTS health_readings (epoch INTEGER PRIMARY KEY,pulse INTEGER,sys INTEGER,dia INTEGER,oxygen INTEGER)")}
    fun parse(p:ByteArray,now:Long=System.currentTimeMillis()/1000):List<HealthReading>{
        fun u(i:Int)=p[i].toInt() and 255
        fun reading(t:Long,i:Int):HealthReading? {
            val pulse=u(i).takeIf{it in 1..254}
            val bp=u(i+1).takeIf{it in 1..254 && u(i+2) in 1..254}
            val dia=if(bp!=null)u(i+2)else null
            val oxygen=u(i+3).takeIf{it in 1..100}
            return if(t>0&&(pulse!=null||bp!=null||oxygen!=null))HealthReading(t,pulse,bp,dia,oxygen)else null
        }
        if(p.isEmpty())return emptyList()
        return when(u(0)){
            0xe1->if(p.size>=8)listOfNotNull(reading(now,1))else emptyList()
            0x96->if(p.size>=19&&!(u(1)==255&&u(2)==255))listOf(3,11).mapNotNull{i->val t=(0..3).fold(0L){v,j->(v shl 8)+u(i+j)};reading(t,i+4)}else emptyList()
            else->emptyList()
        }
    }
    fun put(db:SQLiteDatabase,v:HealthReading){
        db.insertWithOnConflict("health_readings",null,ContentValues().apply{put("epoch",v.epoch)},SQLiteDatabase.CONFLICT_IGNORE)
        val values=ContentValues().apply{v.pulse?.let{put("pulse",it)};v.systolic?.let{put("sys",it)};v.diastolic?.let{put("dia",it)};v.oxygen?.let{put("oxygen",it)}}
        if(values.size()>0)db.update("health_readings",values,"epoch=?",arrayOf(v.epoch.toString()))
        db.execSQL("DELETE FROM health_readings WHERE epoch NOT IN (SELECT epoch FROM health_readings ORDER BY epoch DESC LIMIT 20000)")
    }
    fun recent(db:SQLiteDatabase):List<HealthReading> = db.rawQuery("SELECT epoch,pulse,sys,dia,oxygen FROM health_readings ORDER BY epoch DESC LIMIT 500",null).use{c->buildList{while(c.moveToNext()){val value:(Int)->Int?={i->if(c.isNull(i))null else c.getInt(i)};add(HealthReading(c.getLong(0),value(1),value(2),value(3),value(4)))}}}
}
