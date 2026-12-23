package org.fit.rewrite

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.compose.runtime.*
import androidx.compose.material3.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp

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
    fun recent(db:SQLiteDatabase):List<HealthReading> = db.rawQuery("SELECT epoch,pulse,sys,dia,oxygen FROM health_readings ORDER BY epoch DESC LIMIT 500",null).use{c->buildList{while(c.moveToNext()){fun value(i:Int):Int?=if(c.isNull(i))null else c.getInt(i);add(HealthReading(c.getLong(0),value(1),value(2),value(3),value(4)))}}}
}
@Composable fun HealthCards(store:LocalRecords,revision:Int,connected:Boolean,active:Int?,status:String,measure:(Int,Boolean)->Unit){
    val readings=remember(store,revision){HealthData.recent(store.readableDatabase)}
    FitSection("Mediciones del reloj")
    Text(status,style=MaterialTheme.typography.bodySmall)
    for(kind in 0..2){
        val name=listOf("Frecuencia cardíaca","Presión arterial","Oxígeno en sangre")[kind]
        val unit=listOf("BPM","mmHg","%")[kind]
        val valid=readings.filter{when(kind){0->it.pulse!=null;1->it.systolic!=null&&it.diastolic!=null;else->it.oxygen!=null}}
        val last=valid.firstOrNull()
        val value=when(kind){0->last?.pulse?.toString();1->last?.let{"${it.systolic} / ${it.diastolic}"};else->last?.oxygen?.toString()}
        Card(Modifier.fillMaxWidth(),shape=RoundedCornerShape(20.dp),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)){
            Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                Text(name,style=MaterialTheme.typography.titleMedium)
                Text((value?:"—")+" "+unit,style=MaterialTheme.typography.headlineMedium)
                Text(last?.let{java.text.DateFormat.getDateTimeInstance().format(java.util.Date(it.epoch*1000))}?:"Sin registros disponibles",style=MaterialTheme.typography.bodySmall)
                val series=valid.take(40).reversed().mapNotNull{when(kind){0->it.pulse;1->it.systolic;else->it.oxygen}}
                if(series.size>=2){
                    val color=MaterialTheme.colorScheme.primary
                    Canvas(Modifier.fillMaxWidth().height(60.dp)){
                        val low=series.minOrNull()?:0;val range=((series.maxOrNull()?:low)-low).coerceAtLeast(1)
                        fun pt(i:Int)=Offset(size.width*i/(series.size-1),size.height-4-(size.height-8)*(series[i]-low)/range)
                        for(i in 1 until series.size)drawLine(color,pt(i-1),pt(i),3f)
                    }
                    if(kind==1)Text("Tendencia sistólica",style=MaterialTheme.typography.labelSmall)
                }
                Button(enabled=connected&&(active==null||active==kind),onClick={measure(kind,active!=kind)},modifier=Modifier.fillMaxWidth()){Text(if(active==kind)"Detener medición" else "Iniciar medición")}
            }
        }
    }
    Text("Estimaciones del reloj; no sustituyen instrumentos médicos. No se inventan valores cuando no hay datos.",style=MaterialTheme.typography.bodySmall)
}
