package org.fit.rewrite
import android.content.Context
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Handler
import android.os.Looper
object WatchEvents {
    data class Alarm(val enabled:Boolean,val hour:Int,val minute:Int,val repeat:Int)
    fun alarms(p:ByteArray):List<Alarm>?{
        if(p.size<15||p[0].toInt()!=2||p[1].toInt()!=3)return null
        val n=p[14].toInt() and 255
        if(n !in 0..5)return null
        val offsets=listOf(2,6,10,15,19).take(n)
        if(offsets.any{it+3>=p.size})return null
        val alarms=offsets.map{i->Alarm(p[i].toInt()!=0,p[i+1].toInt() and 255,p[i+2].toInt() and 255,p[i+3].toInt() and 255)}
        return alarms.takeIf{list->list.all{it.hour in 0..23&&it.minute in 0..59&&it.repeat in 0..127}}
    }
    fun alarmPacket(list:List<Alarm>):ByteArray?{
        if(list.size>5||list.any{it.hour !in 0..23||it.minute !in 0..59||it.repeat !in 0..127})return null
        val p=ByteArray(if(list.size==5)23 else 19)
        p[0]=2;p[1]=3;p[14]=list.size.toByte()
        list.forEachIndexed{index,v->val i=listOf(2,6,10,15,19)[index];p[i]=if(v.enabled)1 else 0;p[i+1]=v.hour.toByte();p[i+2]=v.minute.toByte();p[i+3]=v.repeat.toByte()}
        return p
    }
    fun sportState(p:ByteArray):Int?=if(p.size==2&&p[0].toInt().and(255)==0x9b){when(p[1].toInt().and(255)){0xf2->2;0xf3->3;0xf4->4;else->null}}else null
    private val main=Handler(Looper.getMainLooper())
    private var ringtone:Ringtone?=null
    private val stop=Runnable{stopPhone()}
    fun stopPhone(){main.removeCallbacks(stop);runCatching{ringtone?.stop()};ringtone=null}
    fun findPhone(context:Context,active:Boolean){
        stopPhone()
        if(!active)return
        runCatching{
            val uri=RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ringtone=RingtoneManager.getRingtone(context,uri)?.apply{audioAttributes=AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build();play()}
        }
        main.postDelayed(stop,15000)
    }
}
