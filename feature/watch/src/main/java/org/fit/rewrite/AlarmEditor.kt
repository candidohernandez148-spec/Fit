package org.fit.rewrite
import androidx.compose.runtime.*
import androidx.compose.material3.*
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
@Composable fun AlarmEditor(connected:Boolean,received:List<WatchEvents.Alarm>?,send:(List<WatchEvents.Alarm>)->Unit){
    var draft by remember(received){mutableStateOf(received?:emptyList())}
    var editing by remember(received){mutableStateOf(false)}
    var confirm by remember{mutableStateOf(false)}
    var message by remember{mutableStateOf("")}
    FitSection("Alarmas del reloj")
    if(received==null){Text("Esperando configuración del reloj");return}
    Text("${received.size} de 5 alarmas · estado recibido")
    val list=if(editing)draft else received
    list.forEachIndexed{i,v->
        Card(Modifier.fillMaxWidth()){
            Column(Modifier.padding(12.dp)){
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    Text(String.format(java.util.Locale.US,"%02d:%02d",v.hour,v.minute),style=MaterialTheme.typography.headlineSmall,modifier=Modifier.weight(1f))
                    Switch(checked=v.enabled,enabled=connected&&editing,onCheckedChange={value->draft=draft.toMutableList().also{it[i]=v.copy(enabled=value)}})
                }
                if(editing){
                    Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                        TextButton(onClick={draft=draft.toMutableList().also{it[i]=v.copy(hour=(v.hour+1)%24)}}){Text("Hora +")}
                        TextButton(onClick={draft=draft.toMutableList().also{it[i]=v.copy(minute=(v.minute+1)%60)}}){Text("Min +")}
                        TextButton(onClick={draft=draft.filterIndexed{index,_->index!=i}}){Text("Eliminar")}
                    }
                    Text("Repetición (máscara): ${v.repeat}")
                }
            }
        }
    }
    if(editing){
        OutlinedButton(enabled=connected&&draft.size<5,onClick={draft=draft+WatchEvents.Alarm(false,7,0,0)}){Text("Añadir alarma")}
        Button(enabled=connected,onClick={confirm=true}){Text("Revisar y sincronizar")}
        TextButton(onClick={editing=false;draft=received}){Text("Cancelar")}
    }else OutlinedButton(enabled=connected,onClick={draft=received;editing=true;message=""}){Text("Editar alarmas")}
    if(message.isNotEmpty())Text(message)
    if(confirm)AlertDialog(onDismissRequest={confirm=false},title={Text("Actualizar alarmas")},text={Text("Se enviará la lista completa de ${draft.size} alarmas. El estado recibido del reloj seguirá siendo la referencia.")},confirmButton={TextButton(enabled=connected,onClick={send(draft);confirm=false;editing=false;message="Solicitud enviada; esperando actualización del reloj"}){Text("Enviar")}},dismissButton={TextButton(onClick={confirm=false}){Text("Cancelar")}})
}
