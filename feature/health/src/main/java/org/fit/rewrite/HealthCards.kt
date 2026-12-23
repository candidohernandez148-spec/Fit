package org.fit.rewrite

import androidx.compose.runtime.*
import androidx.compose.material3.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp

@Composable fun HealthCards(store:LocalRecords,revision:Int,connected:Boolean,active:Int?,status:String,measure:(Int,Boolean)->Unit){
    val readings=remember(store,revision){HealthData.recent(store.readableDatabase)}
    FitSection("Mediciones del reloj")
    Text(status,style=MaterialTheme.typography.bodyMedium)
    if(active!=null)LinearProgressIndicator(Modifier.fillMaxWidth())
    Text("Una lectura válida finaliza la medición automáticamente. Tiempo máximo: 60 segundos antes de solicitar la detención.",style=MaterialTheme.typography.bodySmall)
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
                Button(enabled=connected&&(active==null||active==kind)&&!status.contains("deteniendo sensor"),onClick={measure(kind,active!=kind)},modifier=Modifier.fillMaxWidth()){Text(if(active==kind)"Detener medición" else "Iniciar medición")}
            }
        }
    }
    Text("Estimaciones del reloj; no sustituyen instrumentos médicos. No se inventan valores cuando no hay datos.",style=MaterialTheme.typography.bodySmall)
}
