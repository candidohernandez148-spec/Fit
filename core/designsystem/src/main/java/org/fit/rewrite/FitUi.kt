package org.fit.rewrite

import androidx.compose.runtime.Composable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

private val day=lightColorScheme(primary=Color(0xff087F76),onPrimary=Color.White,primaryContainer=Color(0xffC5F2E9),onPrimaryContainer=Color(0xff053C35),background=Color(0xffF4F7F6),surface=Color.White,surfaceVariant=Color(0xffE5EDEA),onSurface=Color(0xff172522),secondary=Color(0xff536A65))
private val night=darkColorScheme(primary=Color(0xff69D6C4),primaryContainer=Color(0xff164E46),background=Color(0xff101C19),surface=Color(0xff192824))
@Composable fun FitTheme(content:@Composable ()->Unit){MaterialTheme(colorScheme=if(isSystemInDarkTheme())night else day,content=content)}
@Composable fun FitSection(title:String){Text(title,style=MaterialTheme.typography.titleLarge)}
@Composable fun FitHeader(section:Int,connected:Boolean){
    Surface(color=MaterialTheme.colorScheme.surface){Row(Modifier.fillMaxWidth().padding(horizontal=20.dp,vertical=18.dp),verticalAlignment=Alignment.CenterVertically){
        Column(Modifier.weight(1f)){Text("FIT",style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.primary);Text(listOf("Mi actividad","Salud y deporte","Mi reloj","Ajustes")[section],style=MaterialTheme.typography.headlineSmall)}
        Surface(shape=RoundedCornerShape(20.dp),color=MaterialTheme.colorScheme.surfaceVariant){Row(Modifier.padding(10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){Canvas(Modifier.size(8.dp)){drawCircle(if(connected)Color(0xff16A36B)else Color.Gray)};Text(if(connected)"Conectado" else "Sin conexión",style=MaterialTheme.typography.labelSmall)}}
    }}
}
@Composable fun FitNavIcon(index:Int){
    val ink=LocalContentColor.current
    Canvas(Modifier.size(24.dp)){
        val w=size.width;val h=size.height;val stroke=2.dp.toPx()
        fun line(x1:Float,y1:Float,x2:Float,y2:Float)=drawLine(ink,Offset(w*x1,h*y1),Offset(w*x2,h*y2),stroke,StrokeCap.Round)
        when(index){
            0->{line(.1f,.47f,.5f,.12f);line(.5f,.12f,.9f,.47f);line(.22f,.4f,.22f,.88f);line(.78f,.4f,.78f,.88f);line(.22f,.88f,.78f,.88f)}
            1->{line(.06f,.5f,.27f,.5f);line(.27f,.5f,.4f,.22f);line(.4f,.22f,.55f,.77f);line(.55f,.77f,.7f,.5f);line(.7f,.5f,.94f,.5f)}
            2->{drawRoundRect(ink,Offset(w*.22f,h*.22f),Size(w*.56f,h*.56f),androidx.compose.ui.geometry.CornerRadius(w*.13f),style=Stroke(stroke));line(.38f,.05f,.38f,.22f);line(.62f,.05f,.62f,.22f);line(.38f,.78f,.38f,.95f);line(.62f,.78f,.62f,.95f)}
            else->{drawCircle(ink,w*.32f,style=Stroke(stroke));drawCircle(ink,w*.12f,style=Stroke(stroke));for(i in 0..3){val a=i*Math.PI/2;val x=kotlin.math.cos(a).toFloat();val y=kotlin.math.sin(a).toFloat();line(.5f+x*.32f,.5f+y*.32f,.5f+x*.45f,.5f+y*.45f)}}
        }
    }
}
@Composable fun FitSummary(label:String,value:String){
    Card(Modifier.fillMaxWidth(),shape=RoundedCornerShape(18.dp),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)){
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
            Text(label,style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.primary)
            Text(value.ifBlank{"Sin datos disponibles"},style=MaterialTheme.typography.bodyLarge)
        }
    }
}
@Composable fun FitOverview(connected:Boolean,battery:String,version:String,activity:String,sync:String){
    val steps=Regex("(\\d+) pasos|Pasos: (\\d+)",RegexOption.IGNORE_CASE).find(activity)?.groupValues?.drop(1)?.firstOrNull{it.isNotBlank()}?.toIntOrNull()
    Card(Modifier.fillMaxWidth(),shape=RoundedCornerShape(24.dp),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.primaryContainer)){
        Column(Modifier.padding(20.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
            Text("WAT-101",style=MaterialTheme.typography.titleMedium)
            Text(if(connected)"Reloj conectado" else "Conecta tu reloj")
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Column{Text("Batería",style=MaterialTheme.typography.labelMedium);Text(battery,style=MaterialTheme.typography.headlineSmall)};Column{Text("Firmware",style=MaterialTheme.typography.labelMedium);Text(version,style=MaterialTheme.typography.headlineSmall)}}
            Text(sync,style=MaterialTheme.typography.bodySmall)
        }
    }
    Card(Modifier.fillMaxWidth(),shape=RoundedCornerShape(24.dp),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)){
        Row(Modifier.padding(20.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(16.dp)){
            val accent=MaterialTheme.colorScheme.primary
            val track=MaterialTheme.colorScheme.surfaceVariant
            Canvas(Modifier.size(100.dp)){drawCircle(track,style=Stroke(10.dp.toPx()));if(steps!=null)drawArc(accent,-90f,360f*(steps/8000f).coerceIn(0f,1f),false,style=Stroke(10.dp.toPx(),cap=StrokeCap.Round))}
            Column(Modifier.weight(1f)){Text("Pasos",style=MaterialTheme.typography.labelLarge);Text(steps?.toString()?:"—",style=MaterialTheme.typography.displaySmall);Text("Meta visual: 8,000",style=MaterialTheme.typography.bodySmall);Text(if(steps==null)"Sin datos disponibles" else "Actividad del reloj",style=MaterialTheme.typography.bodySmall)}
        }
    }
}
