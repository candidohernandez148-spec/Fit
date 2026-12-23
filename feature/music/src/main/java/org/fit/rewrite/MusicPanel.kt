package org.fit.rewrite

import android.content.Context
import android.content.ComponentName
import android.content.Intent
import android.media.AudioManager
import android.media.AudioDeviceInfo
import android.media.MediaRouter
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.media.MediaMetadata
import android.os.Build
import androidx.compose.runtime.*
import androidx.compose.material3.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

private data class MusicState(val title:String,val artist:String,val playing:Boolean?,val route:String,val devices:List<String>,val watchAudio:Boolean,val access:Boolean,val volume:Int,val max:Int)
private object MusicControl {
    fun controller(c:Context):MediaController?=runCatching{
        val sessions=c.getSystemService(MediaSessionManager::class.java).getActiveSessions(ComponentName(c,FitNotificationListener::class.java))
        sessions.firstOrNull{it.playbackState?.state==PlaybackState.STATE_PLAYING}?:sessions.firstOrNull()
    }.getOrNull()
    fun state(c:Context):MusicState{
        val a=c.getSystemService(AudioManager::class.java)
        val media=controller(c);val metadata=media?.metadata
        val route=runCatching{c.getSystemService(MediaRouter::class.java).getSelectedRoute(MediaRouter.ROUTE_TYPE_LIVE_AUDIO)?.name?.toString()}.getOrNull()
        val outputs=runCatching{a.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList()}.getOrDefault(emptyList())
        val bluetooth=outputs.filter{it.type in listOf(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,AudioDeviceInfo.TYPE_BLE_HEADSET,AudioDeviceInfo.TYPE_BLE_SPEAKER)}
        val watch=bluetooth.any{it.productName.toString().contains("WAT-101",true)}
        val access=runCatching{c.getSystemService(MediaSessionManager::class.java).getActiveSessions(ComponentName(c,FitNotificationListener::class.java));true}.getOrDefault(false)
        return MusicState(metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)?:"Sin canción identificada",metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty(),media?.playbackState?.let{it.state==PlaybackState.STATE_PLAYING},route?:"Salida no identificada",bluetooth.map{it.productName.toString()}.distinct(),watch,access,a.getStreamVolume(AudioManager.STREAM_MUSIC),a.getStreamMaxVolume(AudioManager.STREAM_MUSIC))
    }
    fun action(c:Context,kind:Int){
        val controller=controller(c)
        if(controller==null){PhoneIntegrations.media(c,kind);return}
        runCatching{when(kind){
            0->controller.transportControls.pause()
            1->if(controller.playbackState?.state==PlaybackState.STATE_PLAYING)controller.transportControls.pause()else controller.transportControls.play()
            2->controller.transportControls.play()
            3->controller.transportControls.skipToPrevious()
            4->controller.transportControls.skipToNext()
            else->PhoneIntegrations.media(c,kind)
        }}
    }
    fun output(c:Context){
        // Android owns routing for other players; never use SCO for music.
        val a=c.getSystemService(AudioManager::class.java)
        a.adjustStreamVolume(AudioManager.STREAM_MUSIC,AudioManager.ADJUST_SAME,AudioManager.FLAG_SHOW_UI)
    }
}
@Composable fun MusicPanel(allowWatch:Boolean,onAllowWatch:(Boolean)->Unit){
    val c=LocalContext.current
    var state by remember{mutableStateOf(MusicControl.state(c))}
    LaunchedEffect(Unit){while(true){state=MusicControl.state(c);delay(1000)}}
    FitSection("Música")
    Card(Modifier.fillMaxWidth(),shape=RoundedCornerShape(22.dp),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)){
        Column(Modifier.padding(18.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
            Surface(Modifier.fillMaxWidth().height(76.dp),shape=RoundedCornerShape(16.dp),color=MaterialTheme.colorScheme.primaryContainer){Box(contentAlignment=Alignment.Center){Text("♫",style=MaterialTheme.typography.displayMedium)}}
            Text(state.title,style=MaterialTheme.typography.titleLarge)
            if(state.artist.isNotBlank())Text(state.artist)
            Text(when(state.playing){true->"Reproduciendo";false->"En pausa";null->"Sin sesión identificada"})
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                OutlinedButton(onClick={MusicControl.action(c,3)},modifier=Modifier.weight(1f)){Text("Anterior")}
                Button(onClick={MusicControl.action(c,1)},modifier=Modifier.weight(1f)){Text(if(state.playing==true)"Pausa" else "Play")}
                OutlinedButton(onClick={MusicControl.action(c,4)},modifier=Modifier.weight(1f)){Text("Siguiente")}
            }
            Text("Volumen multimedia")
            Slider(value=state.volume.toFloat(),onValueChange={v->runCatching{c.getSystemService(AudioManager::class.java).setStreamVolume(AudioManager.STREAM_MUSIC,v.toInt(),0)};state=state.copy(volume=v.toInt())},valueRange=0f..state.max.coerceAtLeast(1).toFloat())
            if(!state.access)OutlinedButton(onClick={c.startActivity(Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))}){Text("Autorizar lectura de canción")}
        }
    }
    FitSection("Salida de audio")
    FitSummary("Salida informada por Android",state.route)
    FitSummary("WAT-101",if(state.watchAudio)"Dispositivo de audio multimedia detectado" else "Audio multimedia del reloj no identificado")
    if(state.devices.isNotEmpty())Text("Salidas Bluetooth detectadas: "+state.devices.joinToString())
    Button(onClick={MusicControl.output(c)},modifier=Modifier.fillMaxWidth()){Text("Elegir teléfono o reloj")}
    Text("En el panel de volumen o reproducción de Android, selecciona la salida multimedia. La conexión BLE no garantiza audio A2DP. Android puede limitar el cambio de salida de otras aplicaciones.",style=MaterialTheme.typography.bodySmall)
    OutlinedButton(onClick={c.startActivity(Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS))},modifier=Modifier.fillMaxWidth()){Text("Configurar audio Bluetooth")}
    Row(verticalAlignment=Alignment.CenterVertically){Switch(checked=allowWatch,onCheckedChange=onAllowWatch);Spacer(Modifier.width(8.dp));Text("Aceptar comandos musicales del reloj")}
}
