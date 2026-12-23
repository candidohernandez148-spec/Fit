package org.fit.rewrite
import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
class FitViewModel:ViewModel(){
    var log by mutableStateOf("Diagnóstico local WAT-101")
    var connected by mutableStateOf(false)
    var battery by mutableStateOf("—")
    var version by mutableStateOf("—")
    var activity by mutableStateOf("Sin datos")
    var sleep by mutableStateOf("Sin consultar")
    var health by mutableStateOf("Sin consultar")
    var live by mutableStateOf("Sin medición disponible")
    var capabilities by mutableStateOf("Consulta las capacidades del reloj")
    var alarmState by mutableStateOf("Sin configuración recibida")
    var deviceReply by mutableStateOf("Sin respuesta de configuración")
    var allowMedia by mutableStateOf(false)
    var allowCamera by mutableStateOf(false)
    var weatherStatus by mutableStateOf("Desactivado")
    var allowCalls by mutableStateOf(false)
    var gpsStatus by mutableStateOf("Sin ruta recibida")
    var allowAlerts by mutableStateOf(false)
    var alertPackages by mutableStateOf("com.whatsapp")
    var section by mutableStateOf(0)
    var syncStatus by mutableStateOf("Sin sincronizar")
    var confirmClock by mutableStateOf(false)
    var sportStatus by mutableStateOf("Sin consultar")
    var pulseSeries by mutableStateOf(emptyList<Int>())
    var historyRevision by mutableStateOf(0)
    var saved by mutableStateOf(emptyList<String>())
    var diagnostics by mutableStateOf(false)
    var dayOffset by mutableStateOf(0)
    var sleepRecords=0
    var healthRecords=0
    var activeMeasure by mutableStateOf<Int?>(null)
    var measureStatus by mutableStateOf("Selecciona una medición")
}
