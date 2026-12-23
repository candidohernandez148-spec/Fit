package org.fit.rewrite
import androidx.compose.runtime.*
import androidx.compose.material3.*
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun ExtraModules(connected:Boolean, send:(Int,IntArray,String)->Unit) {
    var expanded by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(-1) }
    var values by remember { mutableStateOf(emptyList<String>()) }
    var message by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    val names=listOf("Medición remota","Modo cámara","Clima manual","Aviso de llamada manual","Unidades","Antipérdida","Consultar esferas instaladas","Aviso de texto manual")
    val labels=listOf(listOf("Tipo: pulso 0, presión 1, SpO2 2","Activar 1 / detener 0"),listOf("Activar 1 / detener 0"),listOf("Código de clima (0–255)","Parámetro 2 (0–255)","Parámetro 3 (0–255)"),listOf("Avisar 1 / finalizar 0"),listOf("Métrico 0 / imperial 1","Celsius 0 / Fahrenheit 1"),listOf("Activar 1 / detener 0"),emptyList(),listOf("Tipo de aviso (código 0–255)"))
    val defaults=listOf(listOf("0","1"),listOf("1"),listOf("0","0","0"),listOf("1"),listOf("0","0"),listOf("1"),emptyList(),listOf("1"))
    OutlinedButton(onClick={expanded=!expanded}){Text(if(expanded) "Ocultar funciones adicionales" else "Funciones adicionales")}
    if(expanded) {
        Text("Pruebas de protocolo. No equivalen a funciones verificadas. Clima y avisos son manuales; no se leen notificaciones ni llamadas del teléfono.")
        names.forEachIndexed{i,n->if(i!=6&&i!=0)OutlinedButton(enabled=connected,onClick={selected=i;values=defaults[i];message="";error=""}){Text(n)}}
        if(selected>=0) {
            Text(names[selected],style=MaterialTheme.typography.titleMedium)
            labels[selected].forEachIndexed{i,n->OutlinedTextField(value=values[i],onValueChange={s->values=values.toMutableList().also{it[i]=s};error=""},label={Text(n)},singleLine=true,modifier=Modifier.fillMaxWidth())}
            if(selected==7) OutlinedTextField(value=message,onValueChange={message=it;error=""},label={Text("Texto: máximo 255 bytes UTF-8")},singleLine=true)
            if(error.isNotEmpty()) Text(error,color=MaterialTheme.colorScheme.error)
            Button(enabled=connected,onClick={
                val v=values.mapNotNull{it.toIntOrNull()}
                if(v.size!=values.size || runCatching{if(selected==7) NativeCore.messageFrames(v.firstOrNull()?:-1,message).isEmpty() else NativeCore.extraPacket(selected,v.toIntArray(),message).isEmpty()}.getOrDefault(true)) error="Parámetros inválidos" else confirm=true
            }){Text("Revisar")}
            TextButton(onClick={selected=-1}){Text("Cancelar")}
            if(confirm) AlertDialog(onDismissRequest={confirm=false},title={Text(names[selected])},text={Text("Enviar comando experimental al reloj. "+if(selected==1) "Solo activa el modo remoto, no captura fotografías." else if(selected==6) "Solo consulta: no modifica esferas." else "Comprueba el resultado en el dispositivo.")},confirmButton={TextButton(enabled=connected,onClick={send(selected,values.map{it.toInt()}.toIntArray(),message);confirm=false;selected=-1}){Text("Enviar")}},dismissButton={TextButton(onClick={confirm=false}){Text("Cancelar")}})
        }
    }
}
