package org.fit.rewrite
import androidx.compose.runtime.*
import androidx.compose.material3.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
@Composable
fun StructuredHistoryPanel(store:LocalRecords,dayOffset:Int,revision:Int){
    val sleep=remember(store,dayOffset,revision){
        val end=java.util.Calendar.getInstance().apply{add(java.util.Calendar.DAY_OF_MONTH,1-dayOffset);set(java.util.Calendar.HOUR_OF_DAY,0);set(java.util.Calendar.MINUTE,0);set(java.util.Calendar.SECOND,0);set(java.util.Calendar.MILLISECOND,0)}
        val to=end.timeInMillis/1000;end.add(java.util.Calendar.DAY_OF_MONTH,-1)
        StructuredHistory.sleep(store.readableDatabase,end.timeInMillis/1000,to)
    }
    Text("Sueño del día seleccionado",style=MaterialTheme.typography.titleMedium)
    val phases=(1..3).map{phase->sleep.filter{it.phase==phase}.sumOf{it.minutes}}
    Text("Profundo ${phases[0]} min · Ligero ${phases[1]} min · Vigilia ${phases[2]} min")
    Text("Tiempo dormido: ${phases[0]+phases[1]} min")
    if(sleep.isEmpty())Text("Sin segmentos guardados")
    else {
        val colors=listOf(Color(0xff3949ab),Color(0xff81a8e4),Color(0xffe0a451))
        Canvas(Modifier.fillMaxWidth().height(34.dp)){
            val total=phases.sum().coerceAtLeast(1);var x=0f
            for(i in phases.indices){val w=size.width*phases[i]/total;drawRect(colors[i],Offset(x,0f),Size(w,size.height));x+=w}
        }
    }
    val sports=remember(store,revision){StructuredHistory.sports(store.readableDatabase)}
    Text("Sesiones deportivas guardadas",style=MaterialTheme.typography.titleMedium)
    if(sports.isEmpty())Text("Sin sesiones finalizadas")
    sports.forEach{(start,j)->
        val date=java.text.DateFormat.getDateTimeInstance().format(java.util.Date(start*1000))
        Text("$date · Tipo ${j.optInt("type")} · ${j.optLong("seconds")/60} min · ${j.optInt("avg")} BPM")
        val route=remember(store,start,revision){StructuredHistory.route(store.readableDatabase,start)}
        if(route!=null){Text("Ruta asociada: ${route.first.size} puntos · ${HistoryPackets.meters(route.first).toInt()} m · ${if(route.second)"Fin recibido" else "Parcial"}");RouteCanvas(route.first)}
        Text("Pasos: ${if(j.isNull("steps"))"—" else j.optLong("steps")} · Distancia: ${if(j.isNull("meters"))"—" else "${j.optDouble("meters")} m"} · ${if(j.optBoolean("complete"))"Cabecera y detalle" else "Detalle pendiente"}")
    }
    val points=remember(store,revision){StructuredHistory.gps(store.readableDatabase)}
    Text("Último tramo GPS",style=MaterialTheme.typography.titleMedium)
    if(points.isEmpty())Text("Sin coordenadas guardadas")else{
        Text("${points.size} puntos · ${HistoryPackets.meters(points).toInt()} m calculados en este tramo")
        Text("No se unen automáticamente tramos de sesiones distintas.")
        val color=MaterialTheme.colorScheme.primary
        Canvas(Modifier.fillMaxWidth().height(160.dp)){
            val minX=points.minOf{it.lon};val maxX=points.maxOf{it.lon};val minY=points.minOf{it.lat};val maxY=points.maxOf{it.lat}
            fun point(p:TrackPoint)=Offset((8+(size.width-16).coerceAtLeast(0f)*((p.lon-minX)/(maxX-minX).coerceAtLeast(0.000001))).toFloat(),(8+(size.height-16).coerceAtLeast(0f)*(1-(p.lat-minY)/(maxY-minY).coerceAtLeast(0.000001))).toFloat())
            points.zipWithNext().forEach{(a,b)->drawLine(color,point(a),point(b),strokeWidth=3f)}
            drawCircle(color,4f,point(points.first()))
        }
    }
}

@Composable
private fun RouteCanvas(points:List<TrackPoint>){
    if(points.isEmpty())return
    val color=MaterialTheme.colorScheme.primary
    Canvas(Modifier.fillMaxWidth().height(120.dp)){
        val x0=points.minOf{it.lon};val x1=points.maxOf{it.lon};val y0=points.minOf{it.lat};val y1=points.maxOf{it.lat}
        fun pt(p:TrackPoint)=Offset((8+(size.width-16).coerceAtLeast(0f)*(p.lon-x0)/(x1-x0).coerceAtLeast(0.000001)).toFloat(),(8+(size.height-16).coerceAtLeast(0f)*(1-(p.lat-y0)/(y1-y0).coerceAtLeast(0.000001))).toFloat())
        points.zipWithNext().forEach{(a,b)->drawLine(color,pt(a),pt(b),strokeWidth=3f)}
        drawCircle(color,4f,pt(points.first()))
    }
}
