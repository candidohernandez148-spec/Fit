package org.fit.rewrite
import androidx.compose.runtime.Composable
import androidx.compose.material3.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp

@Composable
fun PulseChart(samples:List<Int>) {
    Text("Pulso: últimas muestras guardadas", style=MaterialTheme.typography.titleMedium)
    if(samples.isEmpty()) { Text("Sin muestras disponibles");return }
    Text("Mín. ${samples.minOrNull()} · Máx. ${samples.maxOrNull()} · Media ${samples.average().toInt()} BPM")
    Text("Orden de recepción; intervalos no uniformes. No es una medición clínica.",style=MaterialTheme.typography.bodySmall)
    val color=MaterialTheme.colorScheme.primary
    val grid=MaterialTheme.colorScheme.outlineVariant
    Canvas(Modifier.fillMaxWidth().height(144.dp)) {
        val lo=(samples.minOrNull()?:0)-5
        val hi=(samples.maxOrNull()?:0)+5
        fun point(i:Int,v:Int)=Offset(size.width*(if(samples.size==1) 0.5f else i.toFloat()/(samples.size-1)),size.height*(hi-v).toFloat()/(hi-lo))
        for(i in 0..4) drawLine(grid,Offset(0f,size.height*i/4),Offset(size.width,size.height*i/4))
        samples.forEachIndexed {i,v -> if(i>0) drawLine(color,point(i-1,samples[i-1]),point(i,v),strokeWidth=2.dp.toPx());drawCircle(color,3.dp.toPx(),point(i,v))}
    }
}
