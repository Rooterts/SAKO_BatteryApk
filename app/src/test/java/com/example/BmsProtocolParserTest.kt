package com.example

import com.example.data.ble.BmsProtocolParser
import com.example.data.ble.JbdFrameAssembler
import com.example.model.BatteryTelemetry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BmsProtocolParserTest {

    @Test
    fun mosfetCommandChecksumIsValid() {
        val bothOn = BmsProtocolParser.buildMosfetControlCommand(chargeEnabled = true, dischargeEnabled = true)
        assertEquals(0xDD, bothOn[0].toInt() and 0xFF)
        assertEquals(0x5A, bothOn[1].toInt() and 0xFF)
        assertEquals(0xE1, bothOn[2].toInt() and 0xFF)
        assertEquals(0x00, bothOn[5].toInt() and 0xFF)
        assertEquals(0x77, bothOn.last().toInt() and 0xFF)

        val bothOff = BmsProtocolParser.buildMosfetControlCommand(chargeEnabled = false, dischargeEnabled = false)
        assertEquals(0x03, bothOff[5].toInt() and 0xFF)
    }

    @Test
    fun parsesBasicInfoFrameAccurately() {
        // 53.20V (5320 = 0x14C8), +12.50A (1250 = 0x04E2), 80.00Ah (0x1F40), 100.00Ah (0x2710)
        // Cycles 42 (0x002A), SOC 80%, MOS=0x03 (both on), 1 NTC at 29.9C (3030 = 0x0BD6)
        val payload = byteArrayOf(
            0x14, 0xC8.toByte(), // Pack V = 53.20V
            0x04, 0xE2.toByte(), // Current = +12.50A
            0x1F, 0x40,          // Remaining = 80.00Ah
            0x27, 0x10,          // Nominal = 100.00Ah
            0x00, 0x2A,          // Cycles = 42
            0x00, 0x00,          // Prod date
            0x00, 0x05,          // Balance low (cells 0 and 2)
            0x00, 0x00,          // Balance high
            0x00, 0x10,          // Protection: chargeOverTemp (bit 4)
            0x24,                // SW version
            80,                  // SOC = 80%
            0x03,                // FET: charge & discharge ON
            16,                  // Cell count
            1,                   // 1 NTC probe
            0x0B, 0xD6.toByte()  // 3030 -> 29.9C
        )
        val sum = 0x00 + payload.size + payload.sumOf { it.toInt() and 0xFF }
        val chk = (0x10000 - (sum and 0xFFFF)) and 0xFFFF
        val frame = byteArrayOf(0xDD.toByte(), 0x03, 0x00, payload.size.toByte()) +
            payload +
            byteArrayOf(((chk shr 8) and 0xFF).toByte(), (chk and 0xFF).toByte(), 0x77)

        val decoded = BmsProtocolParser.parseJbdFrame(frame, BatteryTelemetry(isSimulated = true))
        assertNotNull(decoded)
        decoded!!
        assertEquals(53.20f, decoded.packVoltage, 0.01f)
        assertEquals(12.50f, decoded.currentAmps, 0.01f)
        assertEquals(80f, decoded.socPercent, 0.1f)
        assertEquals(42, decoded.cycleCount)
        assertEquals(setOf(0, 2), decoded.balancingCells)
        assertTrue(decoded.protectionFlags.chargeOverTemp)
        assertTrue(decoded.chargeMosEnabled)
        assertTrue(decoded.dischargeMosEnabled)
        assertEquals(29.9f, decoded.temperatures.first().celsius, 0.15f)
        assertFalse(decoded.isSimulated)
    }

    @Test
    fun reassemblesFragmentedCellVoltageFrames() {
        val cellsPayload = byteArrayOf(
            0x0C, 0xF8.toByte(), // 3320 mV
            0x0C, 0xFE.toByte(), // 3326 mV
            0x0D, 0x02,          // 3330 mV
            0x0C, 0xF5.toByte()  // 3317 mV
        )
        val sum = 0x00 + cellsPayload.size + cellsPayload.sumOf { it.toInt() and 0xFF }
        val chk = (0x10000 - (sum and 0xFFFF)) and 0xFFFF
        val fullFrame = byteArrayOf(0xDD.toByte(), 0x04, 0x00, cellsPayload.size.toByte()) +
            cellsPayload +
            byteArrayOf(((chk shr 8) and 0xFF).toByte(), (chk and 0xFF).toByte(), 0x77)

        val assembler = JbdFrameAssembler()
        val firstChunk = fullFrame.copyOfRange(0, 6)
        val secondChunk = fullFrame.copyOfRange(6, fullFrame.size)
        assertTrue(assembler.append(firstChunk).isEmpty())
        val frames = assembler.append(secondChunk)
        assertEquals(1, frames.size)
        val decoded = BmsProtocolParser.parseJbdFrame(frames.first(), BatteryTelemetry())
        assertNotNull(decoded)
        assertEquals(listOf(3320, 3326, 3330, 3317), decoded!!.cellVoltagesMv)
        assertEquals(13, decoded.deltaCellMv)
    }
}
