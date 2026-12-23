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
}
class MainActivity : ComponentActivity() {
    private var log by mutableStateOf("Diagnóstico local WAT-101")
    private lateinit var ble: BleConnection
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
        ble = BleConnection(this, ::append)
        val ready = runCatching { NativeCore.packetHex(byteArrayOf(0, 127)) == "00 7F" }.getOrDefault(false)
        setContent {
            val clipboard = LocalClipboardManager.current
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    Column(modifier = Modifier.padding(20.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Fit · WAT-101", style = MaterialTheme.typography.headlineLarge)
                        Text(if (ready) "Rust disponible" else "Rust no disponible; registro Kotlin")
                        Text("Diagnóstico BLE. Consultas experimentales de solo lectura; protocolo pendiente de validar.")
                        Button(onClick = {
                            if (permissions().all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }) connect()
                            else request.launch(permissions())
                        }) { Text("Buscar y conectar") }
                        OutlinedButton(onClick = { runCatching { ble.query(0) }.onFailure { append("Error de consulta") } }) { Text("Consultar batería") }
                        OutlinedButton(onClick = { runCatching { ble.query(1) }.onFailure { append("Error de consulta") } }) { Text("Consultar versión") }
                        OutlinedButton(onClick = { runCatching { ble.stop() }; append("Desconectado") }) { Text("Desconectar") }
                        OutlinedButton(onClick = { clipboard.setText(AnnotatedString(log)) }) { Text("Copiar registro (puede incluir datos privados)") }
                        OutlinedButton(onClick = { log = "" }) { Text("Limpiar registro") }
                        Text(log)
                    }
                }
            }
        }
    }
    override fun onDestroy() { if (::ble.isInitialized) runCatching { ble.stop() }; super.onDestroy() }
}
