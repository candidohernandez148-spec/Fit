package org.fit.rewrite
import androidx.compose.runtime.*
import androidx.compose.material3.*
@Composable
fun WeatherSettings(connected:Boolean,configure:(Double?,Double?)->Unit){
    var expanded by remember{mutableStateOf(false)}
    var lat by remember{mutableStateOf("")};var lon by remember{mutableStateOf("")};var message by remember{mutableStateOf("")}
    OutlinedButton(onClick={expanded=!expanded}){Text("Clima automático")}
    if(expanded){
        Text("Open-Meteo: se enviarán solo las coordenadas introducidas, no datos de salud. Actualización cada dos horas mientras el servicio está activo. Uso personal.")
        OutlinedTextField(value=lat,onValueChange={lat=it},label={Text("Latitud de la ciudad")})
        OutlinedTextField(value=lon,onValueChange={lon=it},label={Text("Longitud de la ciudad")})
        OutlinedButton(enabled=connected,onClick={val a=lat.toDoubleOrNull();val b=lon.toDoubleOrNull();if(a!=null&&b!=null&&a in -90.0..90.0&&b in -180.0..180.0){configure(a,b);message="Activado"}else message="Coordenadas inválidas"}){Text("Autorizar y sincronizar")}
        TextButton(onClick={configure(null,null);message="Desactivado"}){Text("Desactivar clima")}
        Text(message)
    }
}
