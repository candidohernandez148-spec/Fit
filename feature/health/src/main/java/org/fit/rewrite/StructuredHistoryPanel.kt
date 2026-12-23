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
    var period by remember{mutableStateOf(1)}
    FitSection("Historial local")
    Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
        listOf(1 to "Día",7 to "Semana",30 to "Mes").forEach{(days,label)->FilterChip(selected=period==days,onClick={period=days},label={Text(label)})}
    }
    val bounds=remember(dayOffset,period,revision){
        val end=java.util.Calendar.getInstance().apply{add(java.util.Calendar.DAY_OF_MONTH,1-dayOffset);set(java.util.Calendar.HOUR_OF_DAY,0);set(java.util.Calendar.MINUTE,0);set(java.util.Calendar.SECOND,0);set(java.util.Calendar.MILLISECOND,0)}
        val to=end.timeInMillis/1000;end.add(java.util.Calendar.DAY_OF_MONTH,-period);end.timeInMillis/1000 to to
    }
    val sleep=remember(store,bounds,revision){StructuredHistory.sleep(store.readableDatabase,bounds.first-86400,bounds.second)}
    val intervals=remember(sleep,bounds){SleepTimeline.normalize(sleep,bounds.first,bounds.second)}
    val colors=listOf(Color(0xffA0A0A0),Color(0xff3949ab),Color(0xff81a8e4),Color(0xffe0a451))
    val phases=(0..3).map{phase->intervals.filter{it.phase==phase}.sumOf{it.end-it.start}/60}
    Card(Modifier.fillMaxWidth()){
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text("Sueño · $period día(s)",style=MaterialTheme.typography.titleLarge)
            if(intervals.isEmpty())Text("Sin segmentos guardados")
            else{
                val total=phases.sum()
                Text("${total/60} h ${total%60} min",style=MaterialTheme.typography.headlineMedium)
                Text("Tiempo registrado sin duplicar intervalos; unidades y fases candidatas.",style=MaterialTheme.typography.bodySmall)
                val from=intervals.first().start;val span=(intervals.last().end-from).coerceAtLeast(1)
                Canvas(Modifier.fillMaxWidth().height(58.dp)){
                    intervals.forEach{v->val x=size.width*(v.start-from)/span;val w=size.width*(v.end-v.start)/span;drawRect(colors[v.phase],Offset(x,0f),Size(w,size.height))}
                }
                val format=java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT,java.text.DateFormat.SHORT)
                Text(format.format(java.util.Date(from*1000))+" — "+format.format(java.util.Date(intervals.last().end*1000)),style=MaterialTheme.typography.labelSmall)
                listOf("Solapamiento ambiguo","Tipo 1 · profundo (candidato)","Tipo 2 · ligero (candidato)","Tipo 3 · vigilia (candidato)").forEachIndexed{i,label->
                    if(phases[i]>0)Text("$label: ${phases[i]} min",color=if(i==0)MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
    val activity=remember(store,revision,bounds){val f=java.text.SimpleDateFormat("yyyy-MM-dd",java.util.Locale.US);val first=f.format(java.util.Date(bounds.first*1000));val last=f.format(java.util.Date((bounds.second-1)*1000));DailyHistory.recent(store.readableDatabase,365).filter{it.day>=first&&it.day<=last}.reversed()}
    Card(Modifier.fillMaxWidth()){
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text("Actividad",style=MaterialTheme.typography.titleLarge)
            if(activity.isEmpty())Text("Sin registros para este período")else{
                Text("${activity.sumOf{it.steps}} pasos",style=MaterialTheme.typography.headlineMedium)
                val max=activity.maxOf{it.steps}.coerceAtLeast(1)
                val color=MaterialTheme.colorScheme.primary
                Canvas(Modifier.fillMaxWidth().height(90.dp)){
                    val w=size.width/activity.size
                    activity.forEachIndexed{i,v->val bar=size.height*v.steps/max;drawRect(color,Offset(i*w+w*.12f,size.height-bar),Size(w*.76f,bar))}
                }
                activity.forEach{v->Text("${v.day} · ${v.steps} pasos · energía raw ${v.calories} · distancia raw ${v.distance}",style=MaterialTheme.typography.bodySmall)}
            }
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
