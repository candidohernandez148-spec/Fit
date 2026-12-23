package org.fit.rewrite
import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.*
data class SleepSegment(val start:Long,val minutes:Int,val phase:Int)
data class TrackPoint(val lat:Double,val lon:Double)
data class SportSession(val start:Long,val type:Int,val seconds:Long,val average:Int,val minimum:Int,val maximum:Int,val calories:Int,val steps:Long?,val meters:Double?,val pace:Int?,val gps:Boolean?,val pulse:List<Pair<Long,Int>>,val complete:Boolean)
object HistoryPackets {
    fun u(p:ByteArray,i:Int)=p[i].toInt() and 255
    fun u16(p:ByteArray,i:Int)=(u(p,i) shl 8) or u(p,i+1)
    fun u32(p:ByteArray,i:Int)=(0..3).fold(0L){v,j->(v shl 8) or u(p,i+j).toLong()}
    fun sleep(p:ByteArray):List<SleepSegment>{
        if(p.size<15 || u(p,0)!=0x95 || u16(p,1)==65535)return emptyList()
        return listOf(3,9).map{SleepSegment(u32(p,it),u(p,it+4),u(p,it+5))}.filter{it.start>0 && it.minutes>0 && it.phase in 1..3}
    }
    private fun signed(v:Long,sign:Long,scale:Double):Double=if(v and sign!=0L) -(v and (sign-1))/scale else v/scale
    fun gps(p:ByteArray):List<TrackPoint>{
        if(p.size<18 || u(p,0)!=0xdd)return emptyList()
        val n=u(p,5);if(n==0||p.size<18+5*(n-1))return emptyList()
        var lat=signed(u32(p,10),0x80000000L,600000.0);var lon=signed(u32(p,14),0x80000000L,600000.0)
        val result=mutableListOf<TrackPoint>()
        fun add(){if(lat in -90.0..90.0 && lon in -180.0..180.0 && !(lat==0.0&&lon==0.0))result.add(TrackPoint(lat,lon))}
        add()
        for(j in 0 until n-1){val i=18+j*5;lat+=signed(u16(p,i+1).toLong(),32768L,1000000.0);lon+=signed(u16(p,i+3).toLong(),32768L,1000000.0);add()}
        return result
    }
    fun meters(points:List<TrackPoint>):Double=points.zipWithNext().sumOf{(a,b)->
        val r=PI/180;val h=sin((b.lat-a.lat)*r/2).pow(2)+cos(a.lat*r)*cos(b.lat*r)*sin((b.lon-a.lon)*r/2).pow(2)
        6371000*2*asin(sqrt(h.coerceIn(0.0,1.0)))
    }
}
class SportAssembler {
    private data class Group(var header:ByteArray?=null,var detail:ByteArray?=null,val pulse:MutableMap<Int,ByteArray> = sortedMapOf())
    private val groups=linkedMapOf<Int,Group>()
    fun reset(){groups.clear()}
    fun accept(p:ByteArray):List<SportSession>?{
        if(p.size<4||HistoryPackets.u(p,0)!=0x9b)return null
        fun u(i:Int)=HistoryPackets.u(p,i)
        if(u(1)==255&&u(2)==255&&u(3)==255){
            val result=groups.values.mapNotNull{g->
                val h=g.header?:return@mapNotNull null
                val d=g.detail
                val interval=d?.let{HistoryPackets.u(it,15)}?:0
                val samples=g.pulse.flatMap{(block,bytes)->bytes.asList().mapIndexedNotNull{j,b->val v=b.toInt() and 255;if(v in 1..254) ((block*15L+j+1)*interval) to v else null}}
                SportSession(HistoryPackets.u32(h,4),HistoryPackets.u(h,8),HistoryPackets.u32(h,9),HistoryPackets.u(h,13),HistoryPackets.u(h,14),HistoryPackets.u(h,15),HistoryPackets.u16(h,16),d?.let{HistoryPackets.u32(it,11)},d?.let{HistoryPackets.u32(it,4)/10.0},d?.let{HistoryPackets.u16(it,8)},d?.let{HistoryPackets.u(it,10)==1},samples,d!=null)
            }.filter{it.start>0}
            reset();return result
        }
        if(u(1)==254||u(1)==255)return null
        val id=u(2)
        if(u(1)==0xe1){if(p.size>=5){val block=HistoryPackets.u16(p,3);if(block<4096)groups.getOrPut(id){Group()}.pulse[block]=p.copyOfRange(5,p.size)}}
        else if(u(3)==1&&p.size>=18){val g=groups.getOrPut(id){Group()};if(g.header?.let{HistoryPackets.u32(it,4)!=HistoryPackets.u32(p,4)}==true){g.detail=null;g.pulse.clear()};g.header=p.copyOf()}
        else if(u(3)==2&&p.size>=16)groups.getOrPut(id){Group()}.detail=p.copyOf()
        return null
    }
}
object StructuredHistory {
    fun create(db:SQLiteDatabase){
        db.execSQL("CREATE TABLE IF NOT EXISTS sport_routes (start INTEGER PRIMARY KEY, points TEXT NOT NULL, finished INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS sleep_segments (start INTEGER PRIMARY KEY, minutes INTEGER NOT NULL, phase INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS sport_sessions (start INTEGER PRIMARY KEY, payload TEXT NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS gps_packets (id INTEGER PRIMARY KEY, received INTEGER NOT NULL, packet TEXT UNIQUE NOT NULL, points TEXT NOT NULL)")
    }
    fun putSleep(db:SQLiteDatabase,v:SleepSegment){db.insertWithOnConflict("sleep_segments",null,ContentValues().apply{put("start",v.start);put("minutes",v.minutes);put("phase",v.phase)},SQLiteDatabase.CONFLICT_REPLACE)}
    fun putSport(db:SQLiteDatabase,v:SportSession){
        val obj=JSONObject().put("type",v.type).put("seconds",v.seconds).put("avg",v.average).put("min",v.minimum).put("max",v.maximum).put("calories",v.calories).put("steps",v.steps?:JSONObject.NULL).put("meters",v.meters?:JSONObject.NULL).put("pace",v.pace?:JSONObject.NULL).put("gps",v.gps?:JSONObject.NULL).put("complete",v.complete)
        val pulse=JSONArray();v.pulse.forEach{pulse.put(JSONArray().put(it.first).put(it.second))};obj.put("pulse",pulse)
        db.insertWithOnConflict("sport_sessions",null,ContentValues().apply{put("start",v.start);put("payload",obj.toString())},SQLiteDatabase.CONFLICT_REPLACE)
    }
    fun putRoute(db:SQLiteDatabase,start:Long,points:List<TrackPoint>,finished:Boolean){
        if(points.isEmpty())return
        val arr=JSONArray();points.forEach{arr.put(JSONArray().put(it.lat).put(it.lon))}
        db.insertWithOnConflict("sport_routes",null,ContentValues().apply{put("start",start);put("points",arr.toString());put("finished",if(finished)1 else 0)},SQLiteDatabase.CONFLICT_REPLACE)
    }
    fun route(db:SQLiteDatabase,start:Long):Pair<List<TrackPoint>,Boolean>?=db.rawQuery("SELECT points,finished FROM sport_routes WHERE start=?",arrayOf(start.toString())).use{c->
        if(!c.moveToFirst())null else {val arr=JSONArray(c.getString(0));(0 until arr.length()).map{val p=arr.getJSONArray(it);TrackPoint(p.getDouble(0),p.getDouble(1))} to (c.getInt(1)==1)}
    }
    fun putGps(db:SQLiteDatabase,p:ByteArray,points:List<TrackPoint>){
        if(points.isEmpty())return
        val arr=JSONArray();points.forEach{arr.put(JSONArray().put(it.lat).put(it.lon))}
        db.insertWithOnConflict("gps_packets",null,ContentValues().apply{put("received",System.currentTimeMillis());put("packet",p.joinToString(""){"%02x".format(it.toInt() and 255)});put("points",arr.toString())},SQLiteDatabase.CONFLICT_IGNORE)
        db.execSQL("DELETE FROM gps_packets WHERE id NOT IN (SELECT id FROM gps_packets ORDER BY id DESC LIMIT 1000)")
    }
    fun sleep(db:SQLiteDatabase,from:Long,to:Long):List<SleepSegment> =db.rawQuery("SELECT start,minutes,phase FROM sleep_segments WHERE start>=? AND start<? ORDER BY start",arrayOf(from.toString(),to.toString())).use{c->buildList{while(c.moveToNext())add(SleepSegment(c.getLong(0),c.getInt(1),c.getInt(2)))}}
    fun sports(db:SQLiteDatabase):List<Pair<Long,JSONObject>> =db.rawQuery("SELECT start,payload FROM sport_sessions ORDER BY start DESC LIMIT 30",null).use{c->buildList{while(c.moveToNext())add(c.getLong(0) to JSONObject(c.getString(1)))}}
    fun gps(db:SQLiteDatabase):List<TrackPoint> =db.rawQuery("SELECT points FROM gps_packets ORDER BY id DESC LIMIT 1",null).use{c->if(!c.moveToFirst())emptyList() else {val arr=JSONArray(c.getString(0));(0 until arr.length()).map{val p=arr.getJSONArray(it);TrackPoint(p.getDouble(0),p.getDouble(1))}}}
}
