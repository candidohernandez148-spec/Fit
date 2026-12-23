package org.fit.rewrite
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.*
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

object NativeCore {
    init { System.loadLibrary("fit_core") }
    external fun heartRate(packet: ByteArray): Int
}
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val ready = runCatching { NativeCore.heartRate(byteArrayOf(0, 72)) == 72 }.getOrDefault(false)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text("Fit", style = MaterialTheme.typography.headlineLarge)
                        Text(if (ready) "Núcleo Rust disponible" else "Núcleo Rust no disponible")
                        Text("Sin reloj conectado")
                    }
                }
            }
        }
    }
}
