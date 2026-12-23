package org.fit.rewrite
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
