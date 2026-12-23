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
    private var diagnostics by mutableStateOf(false)
    private lateinit var ble: BleConnection
    private fun receive(packet: ByteArray) {
        val decoded = runCatching { NativeCore.describePacket(packet) }.getOrDefault("")
        when (packet.firstOrNull()?.toInt()?.and(255)) {
            0x94 -> if (decoded.isNotEmpty()) battery = decoded.removePrefix("Batería: ")
            0x9f -> if (decoded.isNotEmpty()) version = decoded.removePrefix("Versión: ")
            0x93, 0xb2, 0xb3 -> if (decoded.isNotEmpty()) activity = decoded
            0x95 -> if (decoded.isNotEmpty()) sleep = decoded
            0x96 -> if (decoded.isNotEmpty()) health = decoded
            0xe1 -> if (decoded.isNotEmpty()) live = decoded
        }
    }
    private fun history(kind: Int) {
        val now = java.util.Calendar.getInstance()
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
    private fun connect() { runCatching { ble.start() }.onFailure { append("Error: ${it.javaClass.simpleName}") } }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ble = BleConnection(this, ::append, { connected = it; if (!it) { battery = "—"; version = "—"; activity = "Sin datos"; sleep = "Sin consultar"; health = "Sin consultar"; live = "Sin medición disponible" } }, ::receive)
        val ready = runCatching { NativeCore.packetHex(byteArrayOf(0, 127)) == "00 7F" }.getOrDefault(false)
        setContent {
            val clipboard = LocalClipboardManager.current
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    Column(modifier = Modifier.padding(20.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Fit · WAT-101", style = MaterialTheme.typography.headlineLarge)
                        Text(if (ready) "Rust disponible" else "Rust no disponible; registro Kotlin")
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
                        Button(onClick = {
                            if (permissions().all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }) connect()
                            else request.launch(permissions())
                        }) { Text("Buscar y conectar") }
                        OutlinedButton(enabled = connected, onClick = { runCatching { ble.query(0) }.onFailure { append("Error de consulta") } }) { Text("Consultar batería") }
                        OutlinedButton(enabled = connected, onClick = { runCatching { ble.query(1) }.onFailure { append("Error de consulta") } }) { Text("Consultar versión") }
                        OutlinedButton(onClick = { runCatching { ble.stop() }; append("Desconectado") }) { Text("Desconectar") }
                        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp)) {
                                Text("Sueño: $sleep")
                                Text("Salud: $health")
                                Text(live)
                                Text("Estimaciones del reloj; no son mediciones clínicas", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        Text("Consultas de historial (experimentales)")
                        OutlinedButton(enabled = connected, onClick = { history(0) }) { Text("Consultar actividad de hoy") }
                        OutlinedButton(enabled = connected, onClick = { sleep = "Consultando"; history(1) }) { Text("Consultar sueño de hoy") }
                        OutlinedButton(enabled = connected, onClick = { health = "Consultando"; history(2) }) { Text("Consultar mediciones de hoy") }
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
    override fun onDestroy() { if (::ble.isInitialized) runCatching { ble.stop() }; super.onDestroy() }
}
