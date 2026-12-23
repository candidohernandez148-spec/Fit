package org.fit.rewrite
import android.Manifest
import android.os.Build
import android.os.Bundle
import android.content.pm.PackageManager
import androidx.activity.ComponentActivity
import androidx.lifecycle.ViewModelProvider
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

class MainActivity : ComponentActivity() {
    private val model by lazy { ViewModelProvider(this)[FitViewModel::class.java] }
    private var log: String
        get()=model.log
        set(value){model.log=value}
    private var connected: Boolean
        get()=model.connected
        set(value){model.connected=value}
    private var battery: String
        get()=model.battery
        set(value){model.battery=value}
    private var version: String
        get()=model.version
        set(value){model.version=value}
    private var activity: String
        get()=model.activity
        set(value){model.activity=value}
    private var sleep: String
        get()=model.sleep
        set(value){model.sleep=value}
    private var health: String
        get()=model.health
        set(value){model.health=value}
    private var live: String
        get()=model.live
        set(value){model.live=value}
    private var capabilities: String
        get()=model.capabilities
        set(value){model.capabilities=value}
    private var alarmState: String
        get()=model.alarmState
        set(value){model.alarmState=value}
    private var deviceReply: String
        get()=model.deviceReply
        set(value){model.deviceReply=value}
    private var allowMedia: Boolean
        get()=model.allowMedia
        set(value){model.allowMedia=value}
    private var allowCamera: Boolean
        get()=model.allowCamera
        set(value){model.allowCamera=value}
    private var weatherStatus: String
        get()=model.weatherStatus
        set(value){model.weatherStatus=value}
    private var allowCalls: Boolean
        get()=model.allowCalls
        set(value){model.allowCalls=value}
    private var gpsStatus: String
        get()=model.gpsStatus
        set(value){model.gpsStatus=value}
    private var allowAlerts: Boolean
        get()=model.allowAlerts
        set(value){model.allowAlerts=value}
    private var alertPackages: String
        get()=model.alertPackages
        set(value){model.alertPackages=value}
    private var section: Int
        get()=model.section
        set(value){model.section=value}
    private var syncStatus: String
        get()=model.syncStatus
        set(value){model.syncStatus=value}
    private var confirmClock: Boolean
        get()=model.confirmClock
        set(value){model.confirmClock=value}
    private var sportStatus: String
        get()=model.sportStatus
        set(value){model.sportStatus=value}
    private var pulseSeries: List<Int>
        get()=model.pulseSeries
        set(value){model.pulseSeries=value}
    private var historyRevision: Int
        get()=model.historyRevision
        set(value){model.historyRevision=value}
    private var saved: List<String>
        get()=model.saved
        set(value){model.saved=value}
    private var diagnostics: Boolean
        get()=model.diagnostics
        set(value){model.diagnostics=value}
    private var dayOffset: Int
        get()=model.dayOffset
        set(value){model.dayOffset=value}
    private var sleepRecords: Int
        get()=model.sleepRecords
        set(value){model.sleepRecords=value}
    private var healthRecords: Int
        get()=model.healthRecords
        set(value){model.healthRecords=value}
    private var activeMeasure: Int?
        get()=model.activeMeasure
        set(value){model.activeMeasure=value}
    private var measureStatus: String
        get()=model.measureStatus
        set(value){model.measureStatus=value}

    private val callPermission=registerForActivityResult(ActivityResultContracts.RequestPermission()) { allowCalls=it;FitSession.allowCalls=it }
    private val callReceiver=object:android.content.BroadcastReceiver(){override fun onReceive(context:android.content.Context?,intent:android.content.Intent?){if(!allowCalls||!connected)return;when(intent?.getStringExtra(android.telephony.TelephonyManager.EXTRA_STATE)){android.telephony.TelephonyManager.EXTRA_STATE_RINGING->ble.extra(3,intArrayOf(1));android.telephony.TelephonyManager.EXTRA_STATE_IDLE,android.telephony.TelephonyManager.EXTRA_STATE_OFFHOOK->ble.extra(3,intArrayOf(0))}}}
    private lateinit var store: LocalRecords
    private fun selectedDate() = java.util.Calendar.getInstance().apply { add(java.util.Calendar.DAY_OF_MONTH, -dayOffset) }
    private lateinit var ble: BleConnection
    private fun receive(packet: ByteArray) {
        val decoded = runCatching { NativeCore.describePacket(packet) }.getOrDefault("")
        val code = packet.firstOrNull()?.toInt()?.and(255)
        if(code in listOf(0x93,0xb3,0x95,0x9b,0xdd,0x96,0xe1))historyRevision++
        if (decoded.isNotEmpty() && code in listOf(0x93,0x95,0x96,0xe1,0xb2,0xb3,0x9b,0xdd) && !decoded.startsWith("Fin de") && decoded != "Sin medición disponible") {
            saved = store.recent()
            pulseSeries = store.pulseSeries()
        }
        when (packet.firstOrNull()?.toInt()?.and(255)) {
            0xdd -> if(decoded.isNotEmpty()) gpsStatus=decoded
            0x99 -> Unit
            0xa2 -> if(packet.getOrNull(1)?.toInt()?.and(255)==0xa1 && allowCamera && FitSession.cameraEvent==null && lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) { startActivity(android.content.Intent(this,RemoteCameraActivity::class.java)) }
            0x9b -> if (decoded.isNotEmpty()) sportStatus = if(decoded.startsWith("Fin de")) "Sin sesiones nuevas o consulta finalizada" else decoded
            0x83 -> {if(decoded.isNotEmpty()) capabilities=decoded}
            0x02 -> if (packet.getOrNull(1)?.toInt() == 3) {alarmState=decoded+" · "+FitSession.alarmRevision;historyRevision++}
            0xe0 -> if(decoded.isNotEmpty())deviceReply=decoded
            0x85, 0x90, 0x81, 0xd1, 0xb1 -> if (decoded.isNotEmpty()) deviceReply = decoded
            0x94 -> if (decoded.isNotEmpty()) battery = decoded.removePrefix("Batería: ")
            0x9f -> if (decoded.isNotEmpty()) version = decoded.removePrefix("Versión: ")
            0x93, 0xb2, 0xb3 -> if (decoded.isNotEmpty() && (code!=0x93 || DailyHistory.parse(packet)?.day==DailyHistory.today())) activity = decoded
            0x95 -> if (decoded == "Fin de historial de sueño") sleep = if (sleepRecords == 0) "Sin registros recibidos" else "$sleepRecords paquetes recibidos; consultar registros locales" else { sleepRecords++; sleep = "$sleepRecords paquetes recibidos" }
            0x96 -> if (decoded == "Fin de historial de salud") health = if (healthRecords == 0) "Sin registros recibidos" else "$healthRecords paquetes recibidos; consultar registros locales" else { healthRecords++; health = "$healthRecords paquetes recibidos" }
            0xe1 -> if (decoded.isNotEmpty() && decoded!="Sin medición disponible") live = decoded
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
        DailyHistory.recent(store.readableDatabase,1).firstOrNull{it.day==DailyHistory.today()}?.let{activity=it.summary()}
        FitSession.lastSuccessfulSync().takeIf{it>0}?.let{syncStatus="Última sincronización · "+java.text.DateFormat.getDateTimeInstance().format(java.util.Date(it))}
        FitSession.onSync={syncStatus=it}
        FitSession.onMeasurement={kind,status->activeMeasure=kind;measureStatus=status}
        activeMeasure=FitSession.measurementKind;measureStatus=FitSession.measurementStatus
        syncStatus=FitSession.syncStatus
        FitSession.onPacket=::receive
        FitSession.onReady={ connected = it; if(!it){sleepRecords=0;healthRecords=0;activeMeasure=null;measureStatus="Reloj desconectado"}; if (!it) { capabilities = "Consulta las capacidades del reloj"; alarmState = "Sin configuración recibida"; deviceReply = "Sin respuesta de configuración"; battery = "—"; version = "—"; activity = DailyHistory.recent(store.readableDatabase,1).firstOrNull{it.day==DailyHistory.today()}?.summary()?:"Sin datos"; sleep = "Sin consultar"; health = "Sin consultar"; live = "Sin medición disponible" } }
        connected=FitSession.connected
        FitSession.replay()
        weatherStatus=FitSession.weather.status
        allowAlerts=FitSession.allowAlerts;alertPackages=FitSession.alertPackages
        allowMedia=FitSession.allowMedia;allowCalls=FitSession.allowCalls
        if(!connected&&FitSession.autoConnectEnabled()&&permissions().all{checkSelfPermission(it)==PackageManager.PERMISSION_GRANTED})connect()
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
                        if(section==0)HomeScreen(connected,battery,version,activity,syncStatus,sleep,health,sportStatus,onSync={FitSession.synchronize()},onConnect={if(permissions().all{checkSelfPermission(it)==PackageManager.PERMISSION_GRANTED})connect()else request.launch(permissions())},onHistory={section=1})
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
                            Row {Switch(checked=allowCamera,onCheckedChange={allowCamera=it});Text("Permitir abrir cámara remota desde el reloj")}
                            OutlinedButton(enabled=connected,onClick={startActivity(android.content.Intent(this@MainActivity,RemoteCameraActivity::class.java))}) {Text("Cámara remota con captura")}
                            Row {Switch(checked=allowCalls,onCheckedChange={if(it)callPermission.launch(Manifest.permission.READ_PHONE_STATE) else {allowCalls=false;FitSession.allowCalls=false}});Text("Avisar llamadas entrantes")}
                            WeatherSettings(connected) { lat,lon -> FitSession.weather.configure(lat,lon);weatherStatus="Configuración meteorológica guardada" }
                            Text(weatherStatus)
                            ContactSettings(connected) { text -> ble.sendContacts(text) }
                            AlarmEditor(connected,FitSession.alarmValues){FitSession.setAlarms(it)}
                            var findPhoneEnabled by remember{mutableStateOf(FitSession.allowFindPhone)}
                            Row{Switch(checked=findPhoneEnabled,onCheckedChange={findPhoneEnabled=it;FitSession.allowFindPhone=it});Text("Permitir buscar teléfono desde reloj")}
                            OutlinedButton(onClick={WatchEvents.stopPhone()}){Text("Silenciar búsqueda de teléfono")}
                            WatchSettings(connected) { kind, values -> ble.settings(kind, values) }
                            ExtraModules(connected) { kind, values, message -> if(kind==7) { if(!ble.sendMessage(values[0],message)) append("Aviso no enviado: canal ocupado") } else ble.extra(kind, values, message) }
                            OutlinedButton(enabled = connected, onClick = { ble.control(0, true) }) { Text("Consultar capacidades") }
                            OutlinedButton(enabled = connected, onClick = { confirmClock = true }) { Text("Sincronizar fecha y hora") }
                            OutlinedButton(enabled = connected, onClick = { FitSession.findWatch(true) }) { Text("Buscar reloj") }
                            OutlinedButton(enabled = connected, onClick = { FitSession.findWatch(false) }) { Text("Detener búsqueda") }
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
                            FitSession.measure(kind,start)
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
                        if(section==3)SettingsScreen(connected,allowAlerts,alertPackages,diagnostics,log,
                            onAlerts={allowAlerts=it;FitSession.allowAlerts=it},onPackages={alertPackages=it;FitSession.alertPackages=it},
                            onPermission={startActivity(android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))},
                            onTest={PhoneAlerts.deliver?.invoke(1,"Fit: aviso de prueba")},
                            onClear={store.clear();FitSession.cancelSports();historyRevision++;saved=emptyList();pulseSeries=emptyList()},
                            onDiagnostics={diagnostics=it},onClearLog={log=""})

                    }
                }
            }
        }
    }
    override fun onDestroy() { FitSession.onLog=null;FitSession.onReady=null;FitSession.onPacket=null;FitSession.onSync=null;FitSession.onMeasurement=null; if (::store.isInitialized) store.close(); super.onDestroy() }
}
