package com.example.data.ble

import com.example.model.BatteryTelemetry
import com.example.model.BmsProtocol
import com.example.model.ProtectionFlags
import com.example.model.TemperatureProbe
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets

/**
 * Binary frame builder and decoder for JBD / Xiaoxiang smart BMS protocol
 * (used by SAKO LFP-BT and many compatible LiFePO4 Bluetooth modules).
 *
 * Frame format:
 * Request:  DD A5 [CMD] [LEN=00] [CHK_H] [CHK_L] 77
 * Write:    DD 5A [CMD] [LEN] [DATA...] [CHK_H] [CHK_L] 77
 * Response: DD [CMD] [STATUS=00] [LEN] [DATA...] [CHK_H] [CHK_L] 77
 */
object BmsProtocolParser {

    val CMD_BASIC_INFO: ByteArray = byteArrayOf(
        0xDD.toByte(), 0xA5.toByte(), 0x03, 0x00, 0xFF.toByte(), 0xFD.toByte(), 0x77
    )

    val CMD_CELL_VOLTAGES: ByteArray = byteArrayOf(
        0xDD.toByte(), 0xA5.toByte(), 0x04, 0x00, 0xFF.toByte(), 0xFC.toByte(), 0x77
    )

    val CMD_HW_VERSION: ByteArray = byteArrayOf(
        0xDD.toByte(), 0xA5.toByte(), 0x05, 0x00, 0xFF.toByte(), 0xFB.toByte(), 0x77
    )

    /**
     * Register 0xE1 MOS control bitmask (inverted logic in JBD protocol):
     * bit 0 (0x01) = lock Charge MOS (1 = OFF, 0 = ON)
     * bit 1 (0x02) = lock Discharge MOS (1 = OFF, 0 = ON)
     */
    fun buildMosfetControlCommand(chargeEnabled: Boolean, dischargeEnabled: Boolean): ByteArray {
        val flag = ((if (chargeEnabled) 0 else 0x01) or (if (dischargeEnabled) 0 else 0x02)).toByte()
        return buildWriteCommand(0xE1, byteArrayOf(0x00, flag))
    }

    private fun buildWriteCommand(cmd: Int, data: ByteArray): ByteArray {
        val sum = cmd + data.size + data.sumOf { it.toInt() and 0xFF }
        val checksum = (0x10000 - (sum and 0xFFFF)) and 0xFFFF
        val out = ByteArrayOutputStream()
        out.write(0xDD)
        out.write(0x5A)
        out.write(cmd)
        out.write(data.size)
        out.write(data)
        out.write((checksum shr 8) and 0xFF)
        out.write(checksum and 0xFF)
        out.write(0x77)
        return out.toByteArray()
    }

    fun verifyChecksum(frame: ByteArray): Boolean {
        if (frame.size < 7) return false
        if ((frame[0].toInt() and 0xFF) != 0xDD) return false
        if ((frame.last().toInt() and 0xFF) != 0x77) return false
        val payloadEnd = frame.size - 3
        var sum = 0
        // Status + Length + Data bytes contribute to checksum
        for (i in 2 until payloadEnd) {
            sum += frame[i].toInt() and 0xFF
        }
        val expected = (0x10000 - (sum and 0xFFFF)) and 0xFFFF
        val actual = ((frame[payloadEnd].toInt() and 0xFF) shl 8) or
            (frame[payloadEnd + 1].toInt() and 0xFF)
        return expected == actual
    }

    fun parseJbdFrame(
        frame: ByteArray,
        current: BatteryTelemetry
    ): BatteryTelemetry? {
        if (!verifyChecksum(frame)) return null
        val cmd = frame[1].toInt() and 0xFF
        val status = frame[2].toInt() and 0xFF
        val len = frame[3].toInt() and 0xFF
        if (status != 0 || 4 + len + 3 > frame.size) return null

        val data = frame.copyOfRange(4, 4 + len)
        return when (cmd) {
            0x03 -> parseBasicInfo(data, current)
            0x04 -> parseCellVoltages(data, current)
            0x05 -> parseHardwareVersion(data, current)
            else -> null
        }
    }

    private fun parseBasicInfo(data: ByteArray, current: BatteryTelemetry): BatteryTelemetry? {
        if (data.size < 23) return null
        val packVoltage = readUInt16BE(data, 0) / 100f
        val currentRaw = readInt16BE(data, 2)
        val currentAmps = currentRaw / 100f
        val remainingAh = readUInt16BE(data, 4) / 100f
        val nominalAh = readUInt16BE(data, 6) / 100f
        val cycles = readUInt16BE(data, 8)
        // balance bytes: 12..13 (cells 1..16), 14..15 (cells 17..32)
        val balLow = readUInt16BE(data, 12)
        val balHigh = readUInt16BE(data, 14)
        val balancing = mutableSetOf<Int>()
        for (i in 0 until 16) {
            if ((balLow and (1 shl i)) != 0) balancing.add(i)
            if ((balHigh and (1 shl i)) != 0) balancing.add(i + 16)
        }
        val prot = readUInt16BE(data, 16)
        val flags = ProtectionFlags(
            cellOverVoltage = (prot and 0x0001) != 0,
            cellUnderVoltage = (prot and 0x0002) != 0,
            packOverVoltage = (prot and 0x0004) != 0,
            packUnderVoltage = (prot and 0x0008) != 0,
            chargeOverTemp = (prot and 0x0010) != 0,
            chargeUnderTemp = (prot and 0x0020) != 0,
            dischargeOverTemp = (prot and 0x0040) != 0,
            dischargeUnderTemp = (prot and 0x0080) != 0,
            chargeOverCurrent = (prot and 0x0100) != 0,
            dischargeOverCurrent = (prot and 0x0200) != 0,
            shortCircuit = (prot and 0x0400) != 0,
            icFrontEndError = (prot and 0x0800) != 0,
            softwareLock = (prot and 0x1000) != 0
        )
        val soc = (data[19].toInt() and 0xFF).toFloat().coerceIn(0f, 100f)
        val mosByte = data[20].toInt() and 0xFF
        val chgMos = (mosByte and 0x01) != 0
        val dsgMos = (mosByte and 0x02) != 0
        val ntcCount = data[22].toInt() and 0xFF
        val probes = mutableListOf<TemperatureProbe>()
        for (i in 0 until ntcCount) {
            val offset = 23 + i * 2
            if (offset + 1 < data.size) {
                val kelvinTenths = readUInt16BE(data, offset)
                val celsius = (kelvinTenths - 2731) / 10f
                val label = when (i) {
                    0 -> "MOSFET"
                    1 -> "Celdas A"
                    2 -> "Celdas B"
                    else -> "Sonda ${i + 1}"
                }
                probes.add(TemperatureProbe(label, celsius.coerceIn(-40f, 120f)))
            }
        }
        val sohEstimate = (100f - (cycles / 400f) * 2f).coerceIn(70f, 100f)
        return current.copy(
            packVoltage = packVoltage,
            currentAmps = currentAmps,
            remainingCapacityAh = remainingAh,
            nominalCapacityAh = if (nominalAh > 0f) nominalAh else current.nominalCapacityAh,
            cycleCount = cycles,
            balancingCells = balancing,
            protectionFlags = flags,
            socPercent = soc,
            sohPercent = sohEstimate,
            chargeMosEnabled = chgMos,
            dischargeMosEnabled = dsgMos,
            temperatures = if (probes.isNotEmpty()) probes else current.temperatures,
            protocolUsed = BmsProtocol.JBD_XIAOXIANG,
            lastUpdatedMs = System.currentTimeMillis(),
            isSimulated = false
        )
    }

    private fun parseCellVoltages(data: ByteArray, current: BatteryTelemetry): BatteryTelemetry? {
        if (data.size < 2 || data.size % 2 != 0) return null
        val cellCount = data.size / 2
        val cells = List(cellCount) { idx ->
            readUInt16BE(data, idx * 2)
        }
        return current.copy(
            cellVoltagesMv = cells,
            lastUpdatedMs = System.currentTimeMillis(),
            isSimulated = false
        )
    }

    private fun parseHardwareVersion(data: ByteArray, current: BatteryTelemetry): BatteryTelemetry {
        val version = String(data, StandardCharsets.US_ASCII)
            .filter { it.code in 32..126 }
            .trim()
        return if (version.isNotEmpty()) {
            current.copy(firmwareVersion = version, lastUpdatedMs = System.currentTimeMillis(), isSimulated = false)
        } else {
            current
        }
    }

    private fun readUInt16BE(bytes: ByteArray, offset: Int): Int {
        return ((bytes[offset].toInt() and 0xFF) shl 8) or (bytes[offset + 1].toInt() and 0xFF)
    }

    private fun readInt16BE(bytes: ByteArray, offset: Int): Int {
        val value = readUInt16BE(bytes, offset)
        return if (value >= 0x8000) value - 0x10000 else value
    }

    fun toHex(bytes: ByteArray): String =
        bytes.joinToString(" ") { "%02X".format(it.toInt() and 0xFF) }
}

/**
 * Reassembles fragmented BLE notification packets into complete JBD frames (0xDD ... 0x77).
 */
class JbdFrameAssembler {
    private val buffer = ByteArrayOutputStream()

    fun append(chunk: ByteArray): List<ByteArray> {
        val frames = mutableListOf<ByteArray>()
        val existing = buffer.toByteArray() + chunk
        buffer.reset()

        var i = 0
        while (i < existing.size) {
            if ((existing[i].toInt() and 0xFF) == 0xDD) {
                if (i + 3 >= existing.size) {
                    buffer.write(existing, i, existing.size - i)
                    break
                }
                val len = existing[i + 3].toInt() and 0xFF
                val expectedTotal = 4 + len + 3
                if (expectedTotal > 128) {
                    // False header byte; skip forward
                    i++
                    continue
                }
                if (i + expectedTotal > existing.size) {
                    buffer.write(existing, i, existing.size - i)
                    break
                }
                val candidate = existing.copyOfRange(i, i + expectedTotal)
                if ((candidate.last().toInt() and 0xFF) == 0x77) {
                    frames.add(candidate)
                    i += expectedTotal
                } else {
                    i++
                }
            } else {
                i++
            }
        }
        return frames
    }

    fun clear() {
        buffer.reset()
    }
}
