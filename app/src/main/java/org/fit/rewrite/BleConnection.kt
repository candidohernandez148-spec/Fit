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
    private var dial: ByteArray? = null
    private var zkGroups: List<List<ByteArray>>? = null
    private var zkGroup=0
    private var zkIndex=0
    private var zkAck:Int?=null
    private var zkPacketSize=0
    private var zkStoreId=false
    private var zkHideDate=false
    private val zkTimeout=Runnable { finishZk("Esfera avanzada: tiempo de espera agotado") }
    private var dialIndex = 0
    private var dialRetries = 0
    private var dialAck: Int? = null
    private val dialTimeout = Runnable { finishDial("Sin acuse de esfera; transferencia detenida") }
    private val nextFrame = Runnable { pumpFrames() }
    private var queryPending = false
    private var expectedReply: Int? = null
    private var lastHistory: ByteArray? = null
    private var lastHistoryAt = 0L
    private val replyTimeout = Runnable { if(expectedReply==0x9b)FitSession.cancelSports();expectedReply = null; report("Sin respuesta final del reloj; puedes reintentar") }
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
        if (scanner != null || gatt != null) { report("Conexión o búsqueda ya activa"); return }
        stop()
        if (adapter?.isEnabled != true) { report("Activa Bluetooth"); onReady(false); return }
        scanner = adapter.bluetoothLeScanner
        if (scanner == null) { report("Escáner no disponible"); onReady(false); return }
        report("Buscando WAT-101")
        scanner?.startScan(scanCallback)
        arm()
    }
    fun stop() {
        handler.removeCallbacks(replyTimeout)
        handler.removeCallbacks(dialTimeout); dial=null;dialAck=null
        handler.removeCallbacks(zkTimeout);zkGroups=null;zkAck=null;zkPacketSize=0;zkStoreId=false;zkHideDate=false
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
            if(dataReady)onReady(true)else stop()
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
    fun query(kind: Int) { if(kind==3 && dataReady && !queryPending && expectedReply==null && !batchActive && dial==null && zkGroups==null) FitSession.resetSports();send(runCatching { NativeCore.queryPacket(kind) }.getOrNull()) }
    fun history(kind: Int, year: Int, month: Int, day: Int) = send(runCatching { NativeCore.historyPacket(kind, year, month, day) }.getOrNull())
    fun control(kind: Int, enabled: Boolean, epoch: Long = 0, offset: Int = 0, format: Int = 1, lang: Int = 2) = send(runCatching { NativeCore.controlPacket(kind, enabled, epoch, offset, format, lang) }.getOrNull())
    fun settings(kind: Int, values: IntArray) = send(runCatching { NativeCore.settingsPacket(kind, values) }.getOrNull())
    fun extra(kind: Int, values: IntArray, message: String = "") = send(runCatching { NativeCore.extraPacket(kind, values, message) }.getOrNull())
    fun weather(values:IntArray):Boolean {
        if(!dataReady || queryPending || expectedReply!=null || batchActive || dial!=null || zkGroups!=null) return false
        val p=runCatching { if(deviceMode==6) NativeCore.weatherJl(values) else if(deviceMode==0) NativeCore.extraPacket(2,intArrayOf(values[0],if(values[1]<=0)1 else 0,kotlin.math.abs(values[1])),"") else byteArrayOf() }.getOrNull() ?: return false
        if(p.isEmpty())return false;send(p);return queryPending
    }
    fun sendZkDial(data:ByteArray,id:String,custom:Boolean=false,direction:Int=5,color:Int=65535,showDate:Boolean=true):Boolean {
        if(!dataReady || dialMode==null || dialMode==0 || zkPacketSize<21 || queryPending || expectedReply!=null || batchActive || dial!=null || zkGroups!=null || pending!=null || queue.isNotEmpty()) return false
        if(!custom && zkStoreId && id.isBlank()) {report("Esfera: identificador requerido");return false}
        val packed=runCatching{NativeCore.zkDial(data,minOf(zkPacketSize,mtu-3),if(zkStoreId&&!custom)id else "")}.getOrNull() ?: return false
        val groups=mutableListOf<List<ByteArray>>();var group=mutableListOf<ByteArray>();var i=0
        while(i+2<=packed.size){
            val n=((packed[i].toInt() and 255) shl 8)+(packed[i+1].toInt() and 255);i+=2
            if(n==0){if(group.isEmpty())return false;groups.add(group);group=mutableListOf();continue}
            if(n>mtu-3 || i+n>packed.size)return false
            group.add(packed.copyOfRange(i,i+n));i+=n
        }
        if(i!=packed.size || group.isNotEmpty() || groups.size<2)return false
        if(custom){
            if(dialMode!=3 || direction !in 0..255 || color !in 0..65535)return false
            val header=groups[0].single().let{if(zkHideDate)it.copyOf(22)else it.copyOf()}
            val payload=minOf(zkPacketSize,mtu-3)-14;val count=(data.size+payload-1)/payload
            header[4]=(count shr 8).toByte();header[5]=count.toByte();header[13]=1;header[15]=direction.toByte();header[17]=(color shr 8).toByte();header[18]=color.toByte()
            if(zkHideDate)header[21]=if(showDate)1 else 0
            groups[0]=listOf(header)
        }
        zkGroups=groups;zkGroup=0;zkIndex=0;zkAck=null
        pumpZk();return queryPending
    }
    private fun finishZk(message:String){handler.removeCallbacks(zkTimeout);zkGroups=null;zkAck=null;report(message)}
    private fun pumpZk(){
        val groups=zkGroups?:return
        val group=groups[zkGroup]
        if(queryPending)return
        if(zkIndex>=group.size){
            val ack=zkAck
            if(ack==null){handler.removeCallbacks(zkTimeout);handler.postDelayed(zkTimeout,10000);return}
            handler.removeCallbacks(zkTimeout)
            if(ack!=0){finishZk("Esfera avanzada rechazada: estado $ack");return}
            zkGroup++;zkIndex=0;zkAck=null
            if(zkGroup>=groups.size){finishZk("Esfera avanzada: todos los grupos confirmados");return}
            report("Esfera avanzada: grupo $zkGroup de ${groups.size-1}")
            pumpZk();return
        }
        send(group[zkIndex],true)
        if(!queryPending)finishZk("Escritura de esfera avanzada rechazada")
    }
    fun sendDial(data:ByteArray):Boolean {
        if(dialMode!=0 || deviceMode!=0) {report("Esfera: variante avanzada requiere otro transporte");return false}
        if(!dataReady || queryPending || expectedReply!=null || batchActive || dial!=null || zkGroups!=null || pending!=null || queue.isNotEmpty() || mtu<151) return false
        val p=runCatching { NativeCore.dialFrames(data) }.getOrNull() ?: return false
        if(p.isEmpty() || p.size%148!=0) return false
        dial=p;dialIndex=0;dialRetries=0;dialAck=null;sendDialBlock();return queryPending
    }
    private fun finishDial(message:String) {
        handler.removeCallbacks(dialTimeout);dial=null;dialAck=null;report(message)
    }
    private fun sendDialBlock() {
        val data=dial ?: return
        if(dialIndex>=data.size/148) {finishDial("Transferencia sin confirmación final");return}
        dialAck=null
        send(data.copyOfRange(dialIndex*148,(dialIndex+1)*148),true)
        if(!queryPending) finishDial("Escritura de esfera rechazada")
    }
    private fun advanceDial() {
        if(queryPending || dial==null) return
        val ack=dialAck ?: return
        dialAck=null;handler.removeCallbacks(dialTimeout)
        when(ack) {
            2 -> finishDial("Confirmación final de esfera recibida")
            1 -> {dialIndex++;dialRetries=0;sendDialBlock()}
            0 -> {if(++dialRetries>2) finishDial("Esfera: límite de reintentos") else sendDialBlock()}
        }
    }
    fun sendMessage(kind:Int, text:String):Boolean {
        return enqueueFrames(runCatching { if(dialMode==null) byteArrayOf() else if(dialMode!=0) NativeCore.messageFramesZk(kind,text) else NativeCore.messageFrames(kind,text) }.getOrNull())
    }
    fun sendContacts(text:String):Boolean = enqueueFrames(runCatching { NativeCore.contactFrames(text) }.getOrNull())
    private fun enqueueFrames(packed:ByteArray?):Boolean {
        if (!dataReady || queryPending || expectedReply != null || batchActive || dial != null || zkGroups!=null || pending != null || queue.isNotEmpty()) return false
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
        if(p==null) { batchActive=false;report("Transmisión de paquetes finalizada localmente; recepción no confirmada");return }
        send(p,true)
        if(!queryPending) { outgoing.clear();batchActive=false;report("Envío interrumpido") }
    }
    fun continueGps(packet:ByteArray){
        if(expectedReply==0x9b && packet.size==9 && packet[0].toInt()==0x18)send(packet,gpsContinuation=true)
    }
    private fun send(packet: ByteArray?, fromBatch:Boolean=false,gpsContinuation:Boolean=false) {
        val g = gatt
        if (g == null || !dataReady || pending != null || queue.isNotEmpty() || queryPending || (expectedReply != null && !gpsContinuation) || ((batchActive || dial != null || zkGroups!=null) && !fromBatch)) {
            report("Canal de datos no listo u operación en curso"); return
        }
        if (packet == null || packet.isEmpty() || packet.size > mtu - 3) { report("Comando no disponible"); return }
        val opcode = packet[0].toInt() and 255
        val isHistory = opcode in listOf(0x13, 0x15, 0x16)
        val now = android.os.SystemClock.elapsedRealtime()
        if (isHistory && lastHistory?.contentEquals(packet) == true && now - lastHistoryAt < 5000) { report("Consulta repetida; espera cinco segundos"); return }
        val c = g.getService(Wat101Profile.data.service)?.getCharacteristic(Wat101Profile.data.write)
        if (c == null) { report("FC20 no disponible"); return }
        queryPending = true
        val accepted = if (Build.VERSION.SDK_INT >= 33) {
            g.writeCharacteristic(c, packet, BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE) == BluetoothStatusCodes.SUCCESS
        } else {
            @Suppress("DEPRECATION")
            c.writeType = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
            @Suppress("DEPRECATION")
            c.value = packet
            @Suppress("DEPRECATION")
            g.writeCharacteristic(c)
        }
        if (accepted) {
            if (isHistory) { lastHistory = packet.copyOf(); lastHistoryAt = now }
            expectedReply = when(opcode) {
                0x18 -> if(gpsContinuation)0x9b else null
                0x02, 0x23, 0x52, 0x55, 0x73, 0x9a, 0x11, 0xb0 -> null // no confirmed direct acknowledgement
                0x98 -> if (dial != null) null else opcode
                0xe4 -> if(zkGroups!=null) null else opcode
                0x9b -> opcode
                else -> opcode or 0x80
            }
            if (expectedReply != null) {handler.removeCallbacks(replyTimeout);handler.postDelayed(replyTimeout, 15000)}
            report(if(opcode==0xe4 && zkGroups!=null) "TX esfera avanzada: grupo $zkGroup, paquete $zkIndex" else if (opcode == 0x98 && dial != null) "TX esfera: bloque ${dialIndex+1}" else if (opcode == 0x23 || opcode == 0x73 || opcode == 0x9a) "TX datos privados: contenido omitido" else "TX consulta: " + NativeCore.packetHex(packet)); arm()
        }
        else { queryPending = false; if(opcode==0x9b)FitSession.cancelSports();report("Consulta rechazada") }
    }
    private val callback = object : BluetoothGattCallback() {
        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
            handler.post {
                if (gatt !== g || !queryPending || c.uuid != Wat101Profile.data.write) return@post
                queryPending = false
                handler.removeCallbacks(timeout)
                if (status != BluetoothGatt.GATT_SUCCESS) { expectedReply = null; handler.removeCallbacks(replyTimeout) }
                report("Escritura local: $status; no confirma respuesta del reloj")
                if(zkGroups!=null){if(status!=BluetoothGatt.GATT_SUCCESS)finishZk("Error de escritura avanzada") else {zkIndex++;handler.postDelayed({pumpZk()},10)}}
                if(dial!=null) { if(status!=BluetoothGatt.GATT_SUCCESS) finishDial("Error de escritura de esfera") else {handler.postDelayed(dialTimeout,15000);advanceDial()} }
                if(batchActive) { if(status==BluetoothGatt.GATT_SUCCESS) handler.postDelayed(nextFrame,100) else {outgoing.clear();batchActive=false} }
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
                report(if(copy.firstOrNull()?.toInt()?.and(255) in listOf(0x9a,0x23,0x73,0xdd)) "RX datos privados: contenido omitido" else "RX ${c.uuid}: $hex")
                if (c.uuid == Wat101Profile.data.notify) {
                    val code = copy.firstOrNull()?.toInt()?.and(255)
                    if(code==0x83 && copy.size>=10){deviceMode=copy[2].toInt() and 255;dialMode=copy.getOrNull(12)?.toInt()?.and(255)?:0;zkStoreId=(copy.getOrNull(28)?.toInt()?.and(64)?:0)!=0;zkHideDate=(copy.getOrNull(30)?.toInt()?.and(1)?:0)!=0}
                    if(code==0x98 && copy.size>=9 && copy[1].toInt()==0x55){displayWidth=((copy[3].toInt() and 255) shl 8)+(copy[4].toInt() and 255);displayHeight=((copy[5].toInt() and 255) shl 8)+(copy[6].toInt() and 255)}
                    if(code==0xe4 && copy.size>=17 && copy[1].toInt()==0x53){zkPacketSize=((copy[11].toInt() and 255) shl 8)+(copy[12].toInt() and 255);displayWidth=((copy[13].toInt() and 255) shl 8)+(copy[14].toInt() and 255);displayHeight=((copy[15].toInt() and 255) shl 8)+(copy[16].toInt() and 255)}
                    if(code==0xe4 && zkGroups!=null && copy.size>=3){
                        if(zkGroup==0 && copy[1].toInt()==0x51)zkAck=if((copy[2].toInt() and 255)<=2)0 else copy[2].toInt() and 255
                        else if(zkGroup>0 && copy[1].toInt()==0x52 && copy.size>=10)zkAck=copy[9].toInt() and 255
                        if(zkAck!=null && !queryPending && zkIndex>=(zkGroups?.getOrNull(zkGroup)?.size?:Int.MAX_VALUE))pumpZk()
                    }
                    if (code==0x98 && dial!=null && copy.size>=2) {
                        val sub=copy[1].toInt() and 255
                        if(sub==0x53 && dialIndex==(dial!!.size/148)-1) dialAck=2
                        else if(sub==0x52 && copy.size>=3 && copy[2].toInt() in 0..1) dialAck=copy[2].toInt()
                        advanceDial()
                    }
                    if (code != null && code == expectedReply) {
                        val terminal = when(code) {
                            0x9b -> copy.size >= 4 && copy.sliceArray(1..3).all { it.toInt() == -1 }
                            0x98 -> copy.size >= 9 && copy[1].toInt() == 0x55
                            0xe4 -> copy.size>=4 && copy[1].toInt() in listOf(0x53,0x56)
                            0x93 -> copy.size >= 15 && (copy[4].toInt() and 255) == 255
                            0x95, 0x96 -> copy.size >= (if(code==0x95) 15 else 19) && (copy[1].toInt() and 255) == 255 && (copy[2].toInt() and 255) == 255
                            else -> true
                        }
                        handler.removeCallbacks(replyTimeout)
                        if (terminal) expectedReply = null else handler.postDelayed(replyTimeout, 15000)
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
