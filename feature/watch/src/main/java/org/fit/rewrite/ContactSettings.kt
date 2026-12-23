package org.fit.rewrite
import androidx.compose.runtime.*
import androidx.compose.material3.*
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier

@Composable
fun ContactSettings(connected:Boolean,send:(String)->Boolean) {
    var expanded by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    OutlinedButton(onClick={expanded=!expanded}){Text("Contactos del reloj (experimental)")}
    if(expanded) {
        Text("Introduce hasta 10 contactos manualmente, uno por línea, nombre|número. Nombre de hasta 6 unidades UTF-16; número de hasta 14 dígitos sin prefijo +. Esta variante puede reemplazar la agenda del reloj.")
        OutlinedTextField(value=text,onValueChange={text=it;status=""},label={Text("Nombre|número")},modifier=Modifier.fillMaxWidth())
        OutlinedButton(enabled=connected,onClick={
            if(runCatching{NativeCore.contactFrames(text).isNotEmpty()}.getOrDefault(false)) confirm=true else status="Formato inválido"
        }){Text("Revisar contactos")}
        if(status.isNotEmpty()) Text(status)
        if(confirm) AlertDialog(onDismissRequest={confirm=false},title={Text("Enviar agenda al reloj")},text={Text("Puede reemplazar los contactos existentes. Se enviarán únicamente los contactos escritos. Compatibilidad pendiente de validar.")},confirmButton={TextButton(enabled=connected,onClick={status=if(send(text)) "Transmisión iniciada; verifica en el reloj" else "Canal ocupado o no disponible";confirm=false}){Text("Enviar")}},dismissButton={TextButton(onClick={confirm=false}){Text("Cancelar")}})
    }
}
