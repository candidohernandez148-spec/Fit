package org.fit.rewrite
/**
 * DD coordinates have no unique historical session ID. Only bind a route
 * when a single historical header has established a unique active context.
 * Never infer a session from a matching sport type alone.
 */
class RouteCollector {
    private val headers=linkedMapOf<Int,Pair<Long,Int>>()
    private val chunks=linkedMapOf<String,List<TrackPoint>>()
    private var ambiguous=false
    private var ended=false
    private var total=0
    private var selected:Pair<Long,Int>?=null
    val active:Boolean get()=selected!=null && !ambiguous && !ended
    fun reset(){headers.clear();chunks.clear();ambiguous=false;ended=false;total=0;selected=null}
    fun header(p:ByteArray){
        if(p.size<18||HistoryPackets.u(p,0)!=0x9b||HistoryPackets.u(p,1) in listOf(0xe1,254,255)||HistoryPackets.u(p,3)!=1)return
        val id=HistoryPackets.u(p,2);val value=HistoryPackets.u32(p,4) to HistoryPackets.u(p,8)
        if(value.first==0L)return
        val previous=headers[id]
        if(previous!=null&&previous!=value)ambiguous=true
        headers[id]=value
        if(headers.size>1)ambiguous=true
        if(!ambiguous)selected=value
    }
    data class Result(val next:ByteArray?,val terminal:Boolean)
    fun accept(p:ByteArray):Result?{
        if(!active||p.size<6||HistoryPackets.u(p,0)!=0xdd)return null
        val n=HistoryPackets.u(p,5)
        if(n==0){ended=true;return Result(null,true)}
        val points=HistoryPackets.gps(p)
        if(points.isEmpty())return null
        val key=p.joinToString(""){"%02x".format(it.toInt() and 255)}
        if(chunks.containsKey(key)){ended=true;return Result(null,false)}
        if(chunks.size>=1024||total+points.size>50000){ended=true;return Result(null,false)}
        chunks[key]=points;total+=points.size
        val type=selected?.second?:return null
        return Result(byteArrayOf(0x18,0,0,p[3],p[4],p[5],type.toByte(),0,5),false)
    }
    fun save(db:android.database.sqlite.SQLiteDatabase,validSessions:Set<Long>){
        val key=selected?.first?:return
        if(ambiguous||key !in validSessions)return
        val points=mutableListOf<TrackPoint>()
        chunks.values.forEach{chunk->chunk.forEach{if(points.lastOrNull()!=it)points.add(it)}}
        StructuredHistory.putRoute(db,key,points,ended)
    }
}
