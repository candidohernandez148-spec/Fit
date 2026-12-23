package org.fit.rewrite

import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.*
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import java.util.ArrayDeque

@SuppressLint("MissingPermission")
class BleConnection(private val context: Context, private val report: (String) -> Unit, private val onReady: (Boolean) -> Unit, private val onPacket: (ByteArray) -> Unit) {
    private val handler = Handler(Looper.getMainLooper())
    private val adapter get() = context.getSystemService(BluetoothManager::class.java).adapter
    private var gatt: BluetoothGatt? = null
    private var scanner: BluetoothLeScanner? = null
    private val queue = ArrayDeque<BluetoothGattCharacteristic>()
    private var pending: BluetoothGattCharacteristic? = null
    private var subscribed = 0
    private var dataReady = false
    var deviceMode:Int? = null; private set
    var dialMode:Int? = null; private set
    var displayWidth:Int = 0; private set
    var displayHeight:Int = 0; private set
    private val outgoing = ArrayDeque<ByteArray>()
    private var batchActive = false
    val idle:Boolean get()=dataReady && !queryPending && expectedReply==null && !batchActive && pending==null && queue.isEmpty() && commands.isEmpty() && retryPacket==null
    private val nextFrame = Runnable { pumpFrames() }
    private var queryPending = false
    private var expectedReply: Int? = null
    private var expectedMeasure:Pair<Int,Int>?=null
    private var syncFailures=0
    val failureCount:Int get()=syncFailures
    private val commands=ArrayDeque<ByteArray>()
    private var retryPacket:ByteArray?=null
    private var retryCount=0
    private val drain=Runnable { drainCommands() }
    private fun drainCommands(){if(!dataReady||queryPending||expectedReply!=null||batchActive||retryPacket!=null)return;val p=commands.pollFirst()?:return;send(p,queued=true);if(!queryPending&&expectedReply==null&&retryPacket==null&&commands.isNotEmpty())scheduleDrain()}
    private fun scheduleDrain(){handler.removeCallbacks(drain);handler.postDelayed(drain,100)}
    private var lastHistory: ByteArray? = null
    private var lastHistoryAt = 0L
    private val replyTimeout = Runnable { if(expectedReply==0xe0)FitSession.measurementTransportFailed();if(expectedReply==0x9b)FitSession.cancelSports();expectedReply = null;expectedMeasure=null;syncFailures++; report("Sin respuesta final del reloj; puedes reintentar");scheduleDrain() }
    private var mtu = 23
    private val timeout = Runnable { report("Tiempo de espera agotado"); stop() }
    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            handler.post {
                if (scanner == null) return@post
                val name = result.scanRecord?.deviceName ?: result.device.name
                if (name.equals("WAT-101", true) || name.equals("WAT-101-CALL", true)) {
                    stopScan()
                    report("Encontrado: " + name)
                    gatt = result.device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
                    arm()
                }
            }
        }
        override fun onScanFailed(errorCode: Int) { handler.post { report("Error de escaneo: $errorCode"); stop() } }
    }
    private fun arm() { handler.removeCallbacks(timeout); handler.postDelayed(timeout, 15000) }
    private fun stopScan() { scanner?.stopScan(scanCallback); scanner = null }
    fun start() {
        if (scanner != null || gatt != null) return
        if (adapter?.isEnabled != true) { report("Activa Bluetooth"); onReady(false); return }
        scanner = adapter.bluetoothLeScanner
        if (scanner == null) { report("Escáner no disponible"); onReady(false); return }
        report("Buscando WAT-101")
        scanner?.startScan(scanCallback)
        arm()
    }
    fun stop() {
        handler.removeCallbacks(replyTimeout)
        handler.removeCallbacks(drain);commands.clear();retryPacket=null;retryCount=0;expectedMeasure=null
        handler.removeCallbacks(nextFrame); outgoing.clear(); batchActive = false
        deviceMode=null;dialMode=null;displayWidth=0;displayHeight=0
        expectedReply = null; lastHistory = null; lastHistoryAt = 0L
        onReady(false)
        handler.removeCallbacks(timeout)
        stopScan()
        val old = gatt
        gatt = null
        old?.disconnect()
        old?.close()
        queue.clear(); pending = null; subscribed = 0; mtu = 23; dataReady = false; queryPending = false
    }
    private fun next(g: BluetoothGatt) {
        if (gatt !== g) return
        handler.removeCallbacks(timeout)
        val c = queue.pollFirst()
        if (c == null) {
            pending = null
            report("Suscripciones: $subscribed/2; MTU $mtu. Escuchando datos")
            if(dataReady){runCatching{g.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_BALANCED)};if(Build.VERSION.SDK_INT>=26)runCatching{g.readPhy()};onReady(true)}else stop()
            return
        }
        val d = c.getDescriptor(Wat101Profile.cccd)
        if (d == null || !g.setCharacteristicNotification(c, true)) {
            report("No se pudo suscribir: ${c.uuid}"); next(g); return
        }
        pending = c
        val value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        val accepted = if (Build.VERSION.SDK_INT >= 33) {
            g.writeDescriptor(d, value) == BluetoothStatusCodes.SUCCESS
        } else {
            @Suppress("DEPRECATION")
            d.value = value
            @Suppress("DEPRECATION")
            g.writeDescriptor(d)
        }
        if (accepted) arm() else {
            pending = null; report("Escritura CCCD rechazada: ${c.uuid}"); next(g)
        }
    }
    fun query(kind: Int) { if(kind !in listOf(0,1,3))return; send(runCatching { NativeCore.queryPacket(kind) }.getOrNull()) }
    fun history(kind: Int, year: Int, month: Int, day: Int) = send(runCatching { NativeCore.historyPacket(kind, year, month, day) }.getOrNull())
    fun control(kind: Int, enabled: Boolean, epoch: Long = 0, offset: Int = 0, format: Int = 1, lang: Int = 2) = send(runCatching { NativeCore.controlPacket(kind, enabled, epoch, offset, format, lang) }.getOrNull())
    fun alarms(values:List<WatchEvents.Alarm>){send(WatchEvents.alarmPacket(values))}
    fun settings(kind: Int, values: IntArray) = send(runCatching { NativeCore.settingsPacket(kind, values) }.getOrNull())
    fun measure(kind:Int,enable:Boolean):Boolean{if(kind !in 0..2||!idle)return false;send(runCatching{NativeCore.extraPacket(0,intArrayOf(kind,if(enable)1 else 0),"")}.getOrNull());return queryPending||retryPacket!=null}
    fun extra(kind: Int, values: IntArray, message: String = "") {if(kind!=6)send(runCatching { NativeCore.extraPacket(kind, values, message) }.getOrNull())}
    fun weather(values:IntArray):Boolean {
        if(!dataReady || queryPending || expectedReply!=null || batchActive) return false
        val p=runCatching { if(deviceMode==6) NativeCore.weatherJl(values) else if(deviceMode==0) NativeCore.extraPacket(2,intArrayOf(values[0],if(values[1]<=0)1 else 0,kotlin.math.abs(values[1])),"") else byteArrayOf() }.getOrNull() ?: return false
        if(p.isEmpty())return false;send(p);return queryPending
    }
    fun sendMessage(kind:Int, text:String):Boolean {
        return enqueueFrames(runCatching { if(dialMode==null) byteArrayOf() else if(dialMode!=0) NativeCore.messageFramesZk(kind,text) else NativeCore.messageFrames(kind,text) }.getOrNull())
    }
    fun sendContacts(text:String):Boolean = enqueueFrames(runCatching { NativeCore.contactFrames(text) }.getOrNull())
    private fun enqueueFrames(packed:ByteArray?):Boolean {
        if (!dataReady || queryPending || expectedReply != null || batchActive || pending != null || queue.isNotEmpty()) return false
        if(packed==null) return false
        if(packed.isEmpty()) return false
        val frames=ArrayDeque<ByteArray>()
        var i=0
        while(i<packed.size) {
            val n=packed[i++].toInt() and 255
            if(n !in 3..20 || i+n>packed.size) return false
            frames.add(packed.copyOfRange(i,i+n));i+=n
        }
        outgoing.addAll(frames);batchActive=true;pumpFrames();return true
    }
    private fun pumpFrames() {
        if(!batchActive) return
        val p=outgoing.pollFirst()
        if(p==null) { batchActive=false;report("Transmisión de paquetes finalizada localmente; recepción no confirmada");scheduleDrain();return }
        send(p,true)
        if(!queryPending) { outgoing.clear();batchActive=false;report("Envío interrumpido");scheduleDrain() }
    }
    fun continueGps(packet:ByteArray){
        if(expectedReply==0x9b && packet.size==9 && packet[0].toInt()==0x18)send(packet,gpsContinuation=true)
    }
    private fun send(packet: ByteArray?, fromBatch:Boolean=false,gpsContinuation:Boolean=false,queued:Boolean=false) {
        if(!fromBatch&&!gpsContinuation&&!queued&&dataReady&&packet!=null&&packet.isNotEmpty()&&(!idle)){
            if(commands.size>=32){report("Cola BLE llena");return}
            if(commands.none{it.contentEquals(packet)})commands.add(packet.copyOf())
            scheduleDrain();return
        }
        val g = gatt
        if (g == null || !dataReady || pending != null || queue.isNotEmpty() || queryPending || (expectedReply != null && !gpsContinuation) || ((batchActive) && !fromBatch)) {
            report("Canal de datos no listo u operación en curso"); return
        }
        if (packet == null || packet.isEmpty() || packet.size > mtu - 3) { report("Comando no disponible"); return }
        val opcode = packet[0].toInt() and 255
        if(opcode in listOf(0x18) && !gpsContinuation)return
        if(opcode in listOf(0xe4,0x98))return
        val isHistory = opcode in listOf(0x13, 0x15, 0x16)
        val now = android.os.SystemClock.elapsedRealtime()
        if (isHistory && lastHistory?.contentEquals(packet) == true && now - lastHistoryAt < 5000) { report("Consulta repetida reciente"); scheduleDrain();return }
        val c = g.getService(Wat101Profile.data.service)?.getCharacteristic(Wat101Profile.data.write)
        if (c == null) { report("FC20 no disponible"); return }
        queryPending = true
        val result = if (Build.VERSION.SDK_INT >= 33) {
            g.writeCharacteristic(c, packet, BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE)
        } else {
            @Suppress("DEPRECATION")
            c.writeType = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
            @Suppress("DEPRECATION")
            c.value = packet
            @Suppress("DEPRECATION")
            if(g.writeCharacteristic(c))0 else -1
        }
        if (result==BluetoothStatusCodes.SUCCESS) {
            retryPacket=null;retryCount=0
            if(opcode==0x9b)FitSession.resetSports()
            expectedMeasure=if(opcode==0x60&&packet.size>=3)Pair(packet[1].toInt(),packet[2].toInt())else null
            if (isHistory) { lastHistory = packet.copyOf(); lastHistoryAt = now }
            expectedReply = when(opcode) {
                0x18 -> if(gpsContinuation)0x9b else null
                0x02, 0x23, 0x52, 0x55, 0x73, 0x9a, 0x11, 0xb0 -> null // no confirmed direct acknowledgement
                0x9b -> opcode
                else -> opcode or 0x80
            }
            if (expectedReply != null) {handler.removeCallbacks(replyTimeout);handler.postDelayed(replyTimeout, 15000)}
            report(if (opcode == 0x23 || opcode == 0x73 || opcode == 0x9a) "TX datos privados: contenido omitido" else "TX consulta: " + NativeCore.packetHex(packet)); arm()
        }
        else {
            queryPending=false;report("Escritura BLE rechazada: código $result")
            if(!fromBatch&&!gpsContinuation&&result==BluetoothStatusCodes.ERROR_GATT_WRITE_REQUEST_BUSY&&retryCount<3){
                retryCount++;retryPacket=packet.copyOf();val delay=250L shl (retryCount-1)
                handler.postDelayed({val retry=retryPacket;if(gatt===g&&retry!=null){retryPacket=null;send(retry,queued=true)}},delay)
            }else{retryPacket=null;retryCount=0;syncFailures++;if(opcode==0x9b)FitSession.cancelSports();scheduleDrain();if(result!=BluetoothStatusCodes.ERROR_GATT_WRITE_REQUEST_BUSY)stop()}
        }
    }
    private val callback = object : BluetoothGattCallback() {
        override fun onPhyRead(g:BluetoothGatt,txPhy:Int,rxPhy:Int,status:Int){handler.post{if(gatt===g)report("PHY TX=$txPhy RX=$rxPhy estado=$status")}}

        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
            handler.post {
                if (gatt !== g || !queryPending || c.uuid != Wat101Profile.data.write) return@post
                queryPending = false
                handler.removeCallbacks(timeout)
                if (status != BluetoothGatt.GATT_SUCCESS) { if(expectedReply==0xe0)FitSession.measurementTransportFailed();expectedReply = null;expectedMeasure=null;syncFailures++; handler.removeCallbacks(replyTimeout) }
                report("Escritura local: $status; no confirma respuesta del reloj")
                if(batchActive) { if(status==BluetoothGatt.GATT_SUCCESS) handler.postDelayed(nextFrame,100) else {outgoing.clear();batchActive=false;scheduleDrain()} }else scheduleDrain()
            }
        }
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            handler.post {
                if (gatt !== g) return@post
                if (status == BluetoothGatt.GATT_SUCCESS && newState == BluetoothProfile.STATE_CONNECTED) {
                    report("GATT conectado")
                    if (g.discoverServices()) arm() else { report("No se pudo descubrir servicios"); stop() }
                } else { report("Conexión cerrada: $status"); stop() }
            }
        }
        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            handler.post {
                if (gatt !== g) return@post
                if (status != BluetoothGatt.GATT_SUCCESS) { report("Error servicios: $status"); stop(); return@post }
                for (channel in listOf(Wat101Profile.data, Wat101Profile.jl)) {
                    val service = g.getService(channel.service)
                    val rx = service?.getCharacteristic(channel.notify)
                    val tx = service?.getCharacteristic(channel.write)
                    if (rx != null && tx != null &&
                        rx.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0 &&
                        tx.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE != 0) {
                        queue.add(rx); report("Canal identificado: ${channel.service}")
                    }
                }
                if (queue.isEmpty()) { report("Perfil WAT-101 no encontrado"); stop(); return@post }
                if (g.requestMtu(512)) arm() else next(g)
            }
        }
        override fun onMtuChanged(g: BluetoothGatt, value: Int, status: Int) {
            handler.post {
                if (gatt !== g || pending != null || queue.isEmpty()) return@post
                if (status == BluetoothGatt.GATT_SUCCESS) mtu = value
                report("MTU: $mtu (estado $status)")
                next(g)
            }
        }
        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) {
            handler.post {
                if (gatt !== g || pending !== d.characteristic || d.uuid != Wat101Profile.cccd) return@post
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    subscribed++
                    if (d.characteristic.uuid == Wat101Profile.data.notify) dataReady = true
                }
                report("CCCD ${d.characteristic.uuid}: $status")
                pending = null; next(g)
            }
        }
        private fun receive(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) {
            val copy = value.copyOf()
            handler.post {
                if (gatt !== g) return@post
                val hex = runCatching { NativeCore.packetHex(copy) }.getOrElse {
                    copy.joinToString(" ") { "%02X".format(it.toInt() and 255) }
                }
                report(if(copy.firstOrNull()?.toInt()?.and(255) in listOf(0x9a,0x23,0x73,0xdd,0x54)) "RX datos privados: contenido omitido" else "RX ${c.uuid}: $hex")
                if(c.uuid==Wat101Profile.jl.notify&&copy.size==2&&copy[0].toInt().and(255)==0x99&&copy[1].toInt() in 0..6){report("Evento musical candidato en AE02");onPacket(copy)}
                if (c.uuid == Wat101Profile.data.notify) {
                    val code = copy.firstOrNull()?.toInt()?.and(255)
                    if(code==0x83 && copy.size>=10){deviceMode=copy[2].toInt() and 255;dialMode=copy.getOrNull(12)?.toInt()?.and(255)?:0}
                    if(code==0x98 && copy.size>=9 && copy[1].toInt()==0x55){displayWidth=((copy[3].toInt() and 255) shl 8)+(copy[4].toInt() and 255);displayHeight=((copy[5].toInt() and 255) shl 8)+(copy[6].toInt() and 255)}
                    if (code != null && code == expectedReply && WatchEvents.sportState(copy)==null) {
                        val terminal = when(code) {
                            0xe0 -> copy.size>=3 && expectedMeasure?.first==copy[1].toInt() && copy[2].toInt() in 0..1
                            0x9b -> copy.size >= 4 && copy.sliceArray(1..3).all { it.toInt() == -1 }
                            0x93 -> copy.size >= 15 && (copy[4].toInt() and 255) == 255
                            0x95, 0x96 -> copy.size >= (if(code==0x95) 15 else 19) && (copy[1].toInt() and 255) == 255 && (copy[2].toInt() and 255) == 255
                            else -> true
                        }
                        handler.removeCallbacks(replyTimeout)
                        if (terminal) {if(code==0xe0&&expectedMeasure?.second!=copy[2].toInt())report("El reloj no aceptó el estado de medición solicitado");expectedReply = null;expectedMeasure=null;scheduleDrain()} else handler.postDelayed(replyTimeout, 15000)
                    }
                    onPacket(copy)
                    runCatching { if(code==0xdd) "Puntos GPS recibidos (privados)" else NativeCore.describePacket(copy) }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { report("Interpretación candidata: $it") }
                }
            }
        }
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) {
            receive(g, c, value)
        }
        @Deprecated("Legacy Android callback")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            if (Build.VERSION.SDK_INT < 33) receive(g, c, c.value ?: byteArrayOf())
        }
    }
}
