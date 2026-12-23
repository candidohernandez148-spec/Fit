package org.fit.rewrite
import androidx.compose.runtime.*
import androidx.compose.material3.*
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun WatchSettings(connected:Boolean, send:(Int,IntArray)->Unit) {
    var selected by remember { mutableStateOf(-1) }
    var error by remember { mutableStateOf("") }
    var values by remember { mutableStateOf(emptyList<String>()) }
    var confirm by remember { mutableStateOf(false) }
    Text("Configuración avanzada (experimental)",style=MaterialTheme.typography.titleMedium)
    Text("Los cambios se envían al reloj solo tras confirmación. Verifica su compatibilidad.")
    OutlinedButton(enabled=connected,onClick={selected=0;values=listOf("70","30","170","70","0","8000");error=""}) {Text("Perfil personal")}
    OutlinedButton(enabled=connected,onClick={selected=1;values=List(5){listOf("0","7","0","0")}.flatten();error=""}) {Text("Configurar cinco alarmas")}
    OutlinedButton(enabled=connected,onClick={selected=2;values=listOf("1","7","0","22","0","60");error=""}) {Text("Recordatorio de agua")}
    if(selected>=0) {
        val labels=when(selected){
            0->listOf("Peso kg","Edad","Altura cm","Zancada cm","Código sexo (0/1)","Meta pasos")
            1->List(5){i->listOf("Alarma ${i+1}: control 0/1","Hora","Minuto","Repetición (máscara 0–127)")}.flatten()
            else->listOf("Activo 0/1","Hora inicial","Minuto inicial","Hora final","Minuto final","Intervalo (valor de protocolo)")
        }
        labels.forEachIndexed { i,label -> OutlinedTextField(value=values[i],onValueChange={s->values=values.toMutableList().also{it[i]=s};error=""},label={Text(label)},singleLine=true,modifier=Modifier.fillMaxWidth()) }
        if(error.isNotEmpty()) Text(error,color=MaterialTheme.colorScheme.error)
        Button(enabled=connected,onClick={
            val parsed=values.mapNotNull{it.toIntOrNull()}
            val v=(if(selected==0) parsed+1 else parsed).toIntArray()
            if(parsed.size!=values.size || runCatching{NativeCore.settingsPacket(selected,v).isEmpty()}.getOrDefault(true)) error="Valores inválidos"
            else confirm=true
        }){Text("Revisar y enviar")}
        TextButton(onClick={selected=-1}){Text("Cancelar")}
        if(confirm) AlertDialog(onDismissRequest={confirm=false},title={Text("Confirmar cambios en el reloj")},text={Text(if(selected==1) "Se reemplazará la configuración de las cinco alarmas. Revisa todos los valores." else "Se enviará la configuración introducida. Los valores de protocolo todavía requieren validación física.")},confirmButton={TextButton(enabled=connected,onClick={val parsed=values.map{it.toInt()};send(selected,(if(selected==0) parsed+1 else parsed).toIntArray());confirm=false;selected=-1}){Text("Enviar")}},dismissButton={TextButton(onClick={confirm=false}){Text("Cancelar")}})
    }
}
