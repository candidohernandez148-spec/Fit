package org.fit.rewrite
import androidx.compose.runtime.*
import androidx.compose.material3.*
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
@Composable fun SettingsScreen(connected:Boolean,allowAlerts:Boolean,packages:String,diagnostics:Boolean,log:String,onAlerts:(Boolean)->Unit,onPackages:(String)->Unit,onPermission:()->Unit,onTest:()->Unit,onClear:()->Unit,onDiagnostics:(Boolean)->Unit,onClearLog:()->Unit){
    val clipboard=LocalClipboardManager.current
    FitSection("Privacidad y avisos")
    Text("Datos almacenados únicamente en este teléfono")
    Row{Switch(checked=allowAlerts,onCheckedChange=onAlerts);Text("Reenviar avisos seleccionados")}
    Text("Reenvío opcional de título y texto al reloj. No se guardan los avisos ni se envían a Internet.")
    OutlinedTextField(value=packages,onValueChange=onPackages,label={Text("Paquetes permitidos, separados por coma")},modifier=Modifier.fillMaxWidth())
    OutlinedButton(onClick=onPermission){Text("Autorizar acceso a notificaciones")}
    Text("Si el canal está ocupado se omite el aviso. Compatibilidad del código de aviso pendiente de validar.")
    OutlinedButton(enabled=connected&&allowAlerts,onClick=onTest){Text("Probar aviso")}
    var clearConfirm by remember{mutableStateOf(false)}
    FitSection("Almacenamiento")
    OutlinedButton(onClick={clearConfirm=true}){Text("Eliminar registros locales")}
    if(clearConfirm)AlertDialog(onDismissRequest={clearConfirm=false},title={Text("Eliminar registros")},text={Text("Se borrarán los registros guardados en este teléfono.")},confirmButton={TextButton(onClick={onClear();clearConfirm=false}){Text("Eliminar")}},dismissButton={TextButton(onClick={clearConfirm=false}){Text("Cancelar")}})
    FitSection("Diagnóstico")
    OutlinedButton(onClick={onDiagnostics(!diagnostics)}){Text(if(diagnostics)"Ocultar diagnóstico" else "Mostrar diagnóstico")}
    if(diagnostics){
        OutlinedButton(onClick={clipboard.setText(AnnotatedString(log))}){Text("Copiar registro (puede incluir datos privados)")}
        OutlinedButton(onClick=onClearLog){Text("Limpiar registro")}
        Text(log)
    }
}
