package org.fit.rewrite
import androidx.compose.runtime.Composable
import androidx.compose.material3.*
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
@Composable fun HomeScreen(connected:Boolean,battery:String,version:String,activity:String,sync:String,sleep:String,health:String,sport:String,onSync:()->Unit,onConnect:()->Unit,onHistory:()->Unit){
    FitOverview(connected,battery,version,activity,sync)
    Button(enabled=connected,onClick=onSync,modifier=Modifier.fillMaxWidth()){Text("Sincronizar ahora")}
    if(!connected)Button(onClick=onConnect,modifier=Modifier.fillMaxWidth()){Text("Conectar reloj")}
    FitSection("Tu bienestar")
    FitSummary("Sueño",sleep)
    FitSummary("Salud",health)
    FitSummary("Deporte",sport)
    OutlinedButton(onClick=onHistory,modifier=Modifier.fillMaxWidth()){Text("Ver historial completo")}
}
