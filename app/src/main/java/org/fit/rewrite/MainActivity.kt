package org.fit.rewrite
import android.Manifest
import android.os.Build
import android.os.Bundle
import android.content.pm.PackageManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp

object NativeCore {
    init { System.loadLibrary("fit_core") }
    external fun heartRate(packet: ByteArray): Int
    external fun packetHex(packet: ByteArray): String
    external fun queryPacket(kind: Int): ByteArray
    external fun describePacket(packet: ByteArray): String
    external fun controlPacket(kind: Int, enabled: Boolean, epoch: Long, offset: Int, format: Int, lang: Int): ByteArray
    external fun settingsPacket(kind: Int, values: IntArray): ByteArray
    external fun extraPacket(kind: Int, values: IntArray, message: String): ByteArray
    external fun messageFramesZk(kind:Int,message:String):ByteArray
    external fun messageFrames(kind:Int, message:String):ByteArray
    external fun contactFrames(contacts:String):ByteArray
    external fun weatherJl(values:IntArray):ByteArray
    external fun historyPacket(kind: Int, year: Int, month: Int, day: Int): ByteArray
}
class MainActivity : ComponentActivity() {
    private var log by mutableStateOf("Diagnóstico local WAT-101")
    private var connected by mutableStateOf(false)
    private var battery by mutableStateOf("—")
    private var version by mutableStateOf("—")
    private var activity by mutableStateOf("Sin datos")
    private var sleep by mutableStateOf("Sin consultar")
    private var health by mutableStateOf("Sin consultar")
    private var live by mutableStateOf("Sin medición disponible")
    private var capabilities by mutableStateOf("Consulta las capacidades del reloj")
    private var alarmState by mutableStateOf("Sin configuración recibida")
    private var deviceReply by mutableStateOf("Sin respuesta de configuración")
    private var allowMedia by mutableStateOf(false)
    private var allowCamera by mutableStateOf(false)
    private var weatherStatus by mutableStateOf("Desactivado")
    private var allowCalls by mutableStateOf(false)
    private var gpsStatus by mutableStateOf("Sin ruta recibida")
    private val callPermission=registerForActivityResult(ActivityResultContracts.RequestPermission()) { allowCalls=it;FitSession.allowCalls=it }
    private val callReceiver=object:android.content.BroadcastReceiver(){override fun onReceive(context:android.content.Context?,intent:android.content.Intent?){if(!allowCalls||!connected)return;when(intent?.getStringExtra(android.telephony.TelephonyManager.EXTRA_STATE)){android.telephony.TelephonyManager.EXTRA_STATE_RINGING->ble.extra(3,intArrayOf(1));android.telephony.TelephonyManager.EXTRA_STATE_IDLE,android.telephony.TelephonyManager.EXTRA_STATE_OFFHOOK->ble.extra(3,intArrayOf(0))}}}
    private var allowAlerts by mutableStateOf(false)
    private var alertPackages by mutableStateOf("com.whatsapp")
    private var section by mutableStateOf(0)
    private var syncStatus by mutableStateOf("Sin sincronizar")
    private var confirmClock by mutableStateOf(false)
    private var sportStatus by mutableStateOf("Sin consultar")
    private var pulseSeries by mutableStateOf(emptyList<Int>())
    private var historyRevision by mutableStateOf(0)
    private var saved by mutableStateOf(emptyList<String>())
    private lateinit var store: LocalRecords
    private var diagnostics by mutableStateOf(false)
    private var dayOffset by mutableStateOf(0)
    private var sleepRecords = 0
    private var healthRecords = 0
    private var activeMeasure by mutableStateOf<Int?>(null)
    private var measureStatus by mutableStateOf("Selecciona una medición")
    private fun selectedDate() = java.util.Calendar.getInstance().apply { add(java.util.Calendar.DAY_OF_MONTH, -dayOffset) }
    private lateinit var ble: BleConnection
    private fun receive(packet: ByteArray) {
        val decoded = runCatching { NativeCore.describePacket(packet) }.getOrDefault("")
        val code = packet.firstOrNull()?.toInt()?.and(255)
        if(code in listOf(0x95,0x9b,0xdd,0x96,0xe1))historyRevision++
        if (decoded.isNotEmpty() && code in listOf(0x93,0x95,0x96,0xe1,0xb2,0xb3,0x9b,0xdd) && !decoded.startsWith("Fin de") && decoded != "Sin medición disponible") {
            saved = store.recent()
            pulseSeries = store.pulseSeries()
        }
        when (packet.firstOrNull()?.toInt()?.and(255)) {
            0xdd -> if(decoded.isNotEmpty()) gpsStatus=decoded
            0x99 -> Unit
            0xa2 -> if(packet.getOrNull(1)?.toInt()==3 && allowCamera && lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) { allowCamera=false;PhoneIntegrations.camera(this) }
            0x9b -> if (decoded.isNotEmpty()) sportStatus = if(decoded.startsWith("Fin de")) "Sin sesiones nuevas o consulta finalizada" else decoded
            0x83 -> {if(decoded.isNotEmpty()) capabilities=decoded}
            0x02 -> if (packet.getOrNull(1)?.toInt() == 3) alarmState = decoded
            0x85, 0x90, 0xe0, 0x81, 0xd1, 0xb1 -> if (decoded.isNotEmpty()) deviceReply = decoded
            0x94 -> if (decoded.isNotEmpty()) battery = decoded.removePrefix("Batería: ")
            0x9f -> if (decoded.isNotEmpty()) version = decoded.removePrefix("Versión: ")
            0x93, 0xb2, 0xb3 -> if (decoded.isNotEmpty()) activity = decoded
            0x95 -> if (decoded == "Fin de historial de sueño") sleep = if (sleepRecords == 0) "Sin registros recibidos" else "$sleepRecords paquetes recibidos; consultar registros locales" else { sleepRecords++; sleep = "$sleepRecords paquetes recibidos" }
            0x96 -> if (decoded == "Fin de historial de salud") health = if (healthRecords == 0) "Sin registros recibidos" else "$healthRecords paquetes recibidos; consultar registros locales" else { healthRecords++; health = "$healthRecords paquetes recibidos" }
            0xe1 -> if (decoded.isNotEmpty()) live = decoded
        }
    }
    private fun history(kind: Int) {
        val now = selectedDate()
        runCatching { ble.history(kind, now.get(java.util.Calendar.YEAR), now.get(java.util.Calendar.MONTH) + 1, now.get(java.util.Calendar.DAY_OF_MONTH)) }
            .onFailure { append("Error de consulta") }
    }
    private fun append(message: String) { log = (log + "\n" + message).takeLast(24000) }
    private fun permissions() = if (Build.VERSION.SDK_INT >= 31)
        arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    private val request = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (permissions().all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }) connect()
        else append("Permisos Bluetooth denegados")
    }
    private fun connect() { runCatching { FitConnectionService.start(this) }.onFailure { append("Error: ${it.javaClass.simpleName}") } }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = LocalRecords(this)
        saved = store.recent()
        pulseSeries = store.pulseSeries()
        ble = FitSession.ensure(applicationContext)
        FitSession.onLog=::append
        FitSession.onSync={syncStatus=it}
        syncStatus=FitSession.syncStatus
        FitSession.onPacket=::receive
        FitSession.onReady={ connected = it; if(!it){sleepRecords=0;healthRecords=0;activeMeasure=null;measureStatus="Reloj desconectado"}; if (!it) { capabilities = "Consulta las capacidades del reloj"; alarmState = "Sin configuración recibida"; deviceReply = "Sin respuesta de configuración"; battery = "—"; version = "—"; activity = "Sin datos"; sleep = "Sin consultar"; health = "Sin consultar"; live = "Sin medición disponible" } }
        connected=FitSession.connected
        FitSession.replay()
        weatherStatus=FitSession.weather.status
        allowAlerts=FitSession.allowAlerts;alertPackages=FitSession.alertPackages
        allowMedia=FitSession.allowMedia;allowCalls=FitSession.allowCalls
        val ready = runCatching { NativeCore.packetHex(byteArrayOf(0, 127)) == "00 7F" }.getOrDefault(false)
        setContent {
            val clipboard = LocalClipboardManager.current
            FitTheme {
                Scaffold(
                    containerColor=MaterialTheme.colorScheme.background,
                    topBar={FitHeader(section,connected)},
                    bottomBar={NavigationBar{listOf("Inicio","Salud","Reloj","Ajustes").forEachIndexed{i,label->
                        NavigationBarItem(selected=section==i,onClick={section=i},icon={FitNavIcon(i)},label={Text(label)})
                    }}}
                ){padding->
                    Column(modifier=Modifier.fillMaxSize().padding(padding).padding(horizontal=18.dp).verticalScroll(rememberScrollState()).padding(top=8.dp,bottom=20.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
                        if(!ready)Text("Motor Rust no disponible",color=MaterialTheme.colorScheme.error)
                        if(section==0){
                            FitOverview(connected,battery,version,activity,syncStatus)
                            Button(enabled=connected,onClick={FitSession.synchronize()},modifier=Modifier.fillMaxWidth()){Text("Sincronizar ahora")}
                            if(!connected)Button(onClick={if(permissions().all{checkSelfPermission(it)==PackageManager.PERMISSION_GRANTED})connect()else request.launch(permissions())},modifier=Modifier.fillMaxWidth()){Text("Conectar reloj")}
                            FitSection("Tu bienestar")
                            FitSummary("Sueño",sleep)
                            FitSummary("Salud",health)
                            FitSummary("Deporte",sportStatus)
                            OutlinedButton(onClick={section=1},modifier=Modifier.fillMaxWidth()){Text("Ver historial completo")}
                        }
                        if (section == 2) {
                        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(if (connected) "WAT-101 · Conectado" else "WAT-101 · Sin conexión", style = MaterialTheme.typography.titleLarge)
                                Text("Batería: $battery", style = MaterialTheme.typography.headlineMedium)
                                Text("Firmware: $version")
                            }
                        }
                        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp)) {
                                Text("Actividad", style = MaterialTheme.typography.titleLarge)
                                Text(activity)
                                Text("Interpretación experimental; unidades sin verificar", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        }
                        if (section == 0 || section == 2) {
                        Button(enabled = !connected, onClick = {
                            if (permissions().all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }) connect()
                            else request.launch(permissions())
                        }) { Text("Buscar y conectar") }
                        OutlinedButton(enabled = connected, onClick = { runCatching { ble.query(0) }.onFailure { append("Error de consulta") } }) { Text("Consultar batería") }
                        OutlinedButton(enabled = connected, onClick = { runCatching { ble.query(1) }.onFailure { append("Error de consulta") } }) { Text("Consultar versión") }
                        OutlinedButton(onClick = { FitConnectionService.stop(this@MainActivity); append("Desconectando") }) { Text("Desconectar") }
                        }
                        if (section == 2) {
                            FitSection("Controles del reloj")
                            Text(deviceReply)
                            Text(capabilities)
                            Text(alarmState)
                            MusicPanel(allowMedia){allowMedia=it;FitSession.allowMedia=it}
                            Row {Switch(checked=allowCamera,onCheckedChange={allowCamera=it});Text("Abrir cámara del sistema con evento")}
                            OutlinedButton(enabled=connected,onClick={startActivity(android.content.Intent(this@MainActivity,RemoteCameraActivity::class.java))}) {Text("Cámara remota con captura")}
                            Row {Switch(checked=allowCalls,onCheckedChange={if(it)callPermission.launch(Manifest.permission.READ_PHONE_STATE) else {allowCalls=false;FitSession.allowCalls=false}});Text("Avisar llamadas entrantes")}
                            WeatherSettings(connected) { lat,lon -> FitSession.weather.configure(lat,lon);weatherStatus="Configuración meteorológica guardada" }
                            Text(weatherStatus)
                            ContactSettings(connected) { text -> ble.sendContacts(text) }
                            WatchSettings(connected) { kind, values -> ble.settings(kind, values) }
                            ExtraModules(connected) { kind, values, message -> if(kind==7) { if(!ble.sendMessage(values[0],message)) append("Aviso no enviado: canal ocupado") } else ble.extra(kind, values, message) }
                            OutlinedButton(enabled = connected, onClick = { ble.control(0, true) }) { Text("Consultar capacidades") }
                            OutlinedButton(enabled = connected, onClick = { confirmClock = true }) { Text("Sincronizar fecha y hora") }
                            OutlinedButton(enabled = connected, onClick = { ble.control(1, true) }) { Text("Buscar reloj") }
                            OutlinedButton(enabled = connected, onClick = { ble.control(1, false) }) { Text("Detener búsqueda") }
                            OutlinedButton(enabled = connected, onClick = { ble.control(2, true) }) { Text("Activar pasos en vivo") }
                            OutlinedButton(enabled = connected, onClick = { ble.control(2, false) }) { Text("Desactivar pasos en vivo") }
                        }
                        if (confirmClock) AlertDialog(onDismissRequest = { confirmClock = false }, title = { Text("Sincronizar hora") }, text = { Text("Ajustará la hora del reloj a la del teléfono y el idioma a español.") }, confirmButton = { TextButton(onClick = {
                            confirmClock = false
                            val now = System.currentTimeMillis()
                            ble.control(3,true,now/1000,java.util.TimeZone.getDefault().getOffset(now)/1000,if(android.text.format.DateFormat.is24HourFormat(this@MainActivity)) 1 else 2,2)
                        }) { Text("Sincronizar") } }, dismissButton = { TextButton(onClick = { confirmClock = false }) { Text("Cancelar") } })
                        if (section == 1) {
                        HealthCards(store,historyRevision,connected,activeMeasure,measureStatus){kind,start->
                            if(ble.measure(kind,start)){activeMeasure=if(start)kind else null;measureStatus=if(start)"Solicitud de medición enviada; esperando datos" else "Solicitud de detención enviada"}else measureStatus="Canal ocupado; reintenta al terminar la sincronización"
                        }
                        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp)) {
                                FitSummary("Sueño",sleep)
                                FitSummary("Salud",health)
                                FitSummary("Medición en vivo",live)
                                Text("Estimaciones del reloj; no son mediciones clínicas", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        FitSection("Historial por fecha")
                        val date = selectedDate()
                        Text("Fecha: %04d-%02d-%02d".format(date.get(java.util.Calendar.YEAR), date.get(java.util.Calendar.MONTH)+1, date.get(java.util.Calendar.DAY_OF_MONTH)))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(enabled = dayOffset < 30, onClick = { dayOffset++; activity = "Sin consultar"; sleep = "Sin consultar"; health = "Sin consultar" }) { Text("Anterior") }
                            OutlinedButton(enabled = dayOffset > 0, onClick = { dayOffset--; activity = "Sin consultar"; sleep = "Sin consultar"; health = "Sin consultar" }) { Text("Siguiente") }
                        }
                        OutlinedButton(enabled = connected, onClick = { history(0) }) { Text("Consultar actividad") }
                        OutlinedButton(enabled = connected, onClick = { sleepRecords = 0; sleep = "Consultando"; history(1) }) { Text("Consultar sueño") }
                        OutlinedButton(enabled = connected, onClick = { healthRecords = 0; health = "Consultando"; history(2) }) { Text("Consultar mediciones") }
                        }
                        if (section == 1) {
                            FitSection("Deportes y rutas")
                            Text(sportStatus)
                            OutlinedButton(enabled=connected,onClick={ble.query(3)}) {Text("Consultar sesiones del reloj")}
                            Text("Ruta GPS recibida")
                            Text(gpsStatus)
                            Text("Los paquetes GPS se guardan localmente. No se combinan rutas de distintas sesiones.")
                            StructuredHistoryPanel(store,dayOffset,historyRevision)
                            PulseChart(pulseSeries)
                            Text("Registros locales recientes", style = MaterialTheme.typography.titleLarge)
                            if (saved.isEmpty()) Text("Sin registros guardados")
                            OutlinedButton(enabled = saved.isNotEmpty(), onClick = { clipboard.setText(AnnotatedString(saved.joinToString("\n"))) }) { Text("Copiar últimos registros (datos privados)") }
                            saved.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
                        }
                        if (section == 3) {
                        FitSection("Privacidad y avisos")
                        Text("Datos almacenados únicamente en este teléfono")
                        Text("Avisos del teléfono (experimental)")
                        Row { Switch(checked=allowAlerts,onCheckedChange={allowAlerts=it;FitSession.allowAlerts=it});Text("Reenviar avisos seleccionados con conexión activa") }
                        Text("Reenvío opcional de título y texto al reloj mientras Fit mantiene la sesión. No se guardan los avisos ni se envían a Internet.")
                        OutlinedTextField(value=alertPackages,onValueChange={alertPackages=it;FitSession.alertPackages=it},label={Text("Paquetes permitidos, separados por coma")},singleLine=true)
                        OutlinedButton(onClick={startActivity(android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))}) {Text("Autorizar acceso a notificaciones en Android")}
                        Text("Solo se reenvían paquetes de la lista; si el canal está ocupado se omite el aviso. El código de tipo 1 requiere validación física.")
                        OutlinedButton(enabled=connected && allowAlerts,onClick={PhoneAlerts.deliver?.invoke(1,"Fit: aviso de prueba")}) {Text("Probar aviso")}
                        
                        var clearConfirm by remember { mutableStateOf(false) }
                        OutlinedButton(onClick = { clearConfirm = true }) { Text("Eliminar registros locales") }
                        if (clearConfirm) AlertDialog(onDismissRequest = { clearConfirm = false }, title = { Text("Eliminar registros") }, text = { Text("Se borrarán los registros guardados en este teléfono.") }, confirmButton = { TextButton(onClick = { store.clear(); FitSession.cancelSports(); historyRevision++; saved = emptyList(); pulseSeries = emptyList(); clearConfirm = false }) { Text("Eliminar") } }, dismissButton = { TextButton(onClick = { clearConfirm = false }) { Text("Cancelar") } })
                        OutlinedButton(onClick = { diagnostics = !diagnostics }) { Text(if (diagnostics) "Ocultar diagnóstico" else "Mostrar diagnóstico") }
                        if (diagnostics) {
                        OutlinedButton(onClick = { clipboard.setText(AnnotatedString(log)) }) { Text("Copiar registro (puede incluir datos privados)") }
                        OutlinedButton(onClick = { log = "" }) { Text("Limpiar registro") }
                        Text(log)
                        }
                        }
                    }
                }
            }
        }
    }
    override fun onDestroy() { FitSession.onLog=null;FitSession.onReady=null;FitSession.onPacket=null;FitSession.onSync=null; if (::store.isInitialized) store.close(); super.onDestroy() }
}
