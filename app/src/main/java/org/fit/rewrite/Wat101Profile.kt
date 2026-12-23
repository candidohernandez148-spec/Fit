package org.fit.rewrite

import java.util.UUID

/** Observed GATT endpoints; command semantics are not yet verified. */
object Wat101Profile {
    data class Channel(val service: UUID, val write: UUID, val notify: UUID)
    private fun short(id: String) = UUID.fromString("0000${id}-0000-1000-8000-00805f9b34fb")
    private fun custom(id: String) = UUID.fromString("6e40fc${id}-b5a3-f393-e0a9-e50e24dcca9e")
    val jl = Channel(short("ae00"), short("ae01"), short("ae02"))
    val data = Channel(custom("00"), custom("20"), custom("21"))
    val cccd = short("2902")
    val channels = listOf(jl, data)
    fun matchesName(name: String?): Boolean = name == "WAT-101" || name == "WAT-101-CALL"
}
