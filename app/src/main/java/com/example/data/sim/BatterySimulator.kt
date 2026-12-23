package com.example.data.sim

import com.example.model.BatteryTelemetry
import com.example.model.BmsProtocol
import com.example.model.ProtectionFlags
import com.example.model.SimScenario
import com.example.model.TemperatureProbe
import kotlin.math.sin

/**
 * Interactive 16S LiFePO4 51.2V 100Ah SAKO simulation engine used ONLY when Simulation Mode is
 * explicitly active (e.g., previewing on devices/emulators without physical BLE hardware).
 */
class BatterySimulator {

    private var tick: Long = 0L
    private var soc: Float = 76.4f
    private var currentAmps: Float = 26.8f
    private var mosTemp: Float = 32.1f
    private var cellTempA: Float = 27.9f
    private var cellTempB: Float = 28.4f
    private var chargeMos: Boolean = true
    private var dischargeMos: Boolean = true
    private var scenario: SimScenario = SimScenario.SOLAR_CHARGE

    private val cellOffsetsMv = IntArray(16) { idx ->
        when (idx) {
            2 -> -11
            5 -> 9
            9 -> 14
            12 -> -8
            14 -> 6
            else -> ((idx * 7) % 11) - 5
        }
    }

    fun setScenario(newScenario: SimScenario) {
        scenario = newScenario
        when (newScenario) {
            SimScenario.SOLAR_CHARGE -> {
                if (soc > 96f) soc = 72f
                chargeMos = true
                dischargeMos = true
            }
            SimScenario.HOME_DISCHARGE -> {
                if (soc < 18f) soc = 68f
                chargeMos = true
                dischargeMos = true
            }
            SimScenario.HEAVY_LOAD -> {
                if (soc < 24f) soc = 64f
                chargeMos = true
                dischargeMos = true
            }
            SimScenario.BALANCING -> {
                soc = 96.8f
                chargeMos = true
                dischargeMos = true
            }
            SimScenario.STANDBY -> {
                chargeMos = true
                dischargeMos = true
            }
            SimScenario.TEMP_ALERT -> {
                chargeMos = false
                dischargeMos = true
            }
        }
    }

    fun setMosfet(chargeEnabled: Boolean, dischargeEnabled: Boolean) {
        chargeMos = chargeEnabled
        dischargeMos = dischargeEnabled
    }

    fun currentScenario(): SimScenario = scenario

    fun nextFrame(nominalCapacityOverrideAh: Float = 0f): BatteryTelemetry {
        tick++
        val t = tick * 0.22
        val nominalAh = if (nominalCapacityOverrideAh > 0f) nominalCapacityOverrideAh else 100f

        val targetCurrent = when (scenario) {
            SimScenario.SOLAR_CHARGE -> 28.0f + (sin(t) * 4.8).toFloat()
            SimScenario.HOME_DISCHARGE -> -16.5f + (sin(t * 0.8) * 3.4).toFloat()
            SimScenario.HEAVY_LOAD -> -62.0f + (sin(t * 1.4) * 7.5).toFloat()
            SimScenario.BALANCING -> 4.2f + (sin(t * 0.5) * 0.8).toFloat()
            SimScenario.STANDBY -> (sin(t * 0.4) * 0.25).toFloat()
            SimScenario.TEMP_ALERT -> -44.0f + (sin(t) * 3.0).toFloat()
        }

        val gatedTarget = when {
            targetCurrent > 0f && !chargeMos -> 0f
            targetCurrent < 0f && !dischargeMos -> 0f
            else -> targetCurrent
        }

        currentAmps += (gatedTarget - currentAmps) * 0.35f
        // Gently evolve SOC for visible smooth rolling numbers
        soc = (soc + (currentAmps / nominalAh) * 0.08f).coerceIn(6f, 100f)

        val baseCellMv = estimateLiFePo4CellMv(soc)
        val sagMv = (currentAmps * 0.9f).toInt()
        val cells = List(16) { idx ->
            val extraSpread = when (scenario) {
                SimScenario.BALANCING -> when (idx) {
                    5 -> 38
                    9 -> 54
                    14 -> 26
                    2 -> -18
                    else -> 0
                }
                SimScenario.HEAVY_LOAD -> ((idx % 3) - 1) * 9
                else -> 0
            }
            val ripple = (sin(t * 1.1 + idx * 0.7) * 2.5).toInt()
            (baseCellMv + cellOffsetsMv[idx] + extraSpread + sagMv + ripple).coerceIn(2750, 3650)
        }

        val balancing = if (scenario == SimScenario.BALANCING || (soc > 94f && chargeMos)) {
            val avg = cells.average()
            cells.mapIndexedNotNull { idx, mv -> if (mv - avg > 14) idx else null }.toSet()
        } else {
            emptySet()
        }

        val targetMosTemp = when (scenario) {
            SimScenario.TEMP_ALERT -> 61.5f + (sin(t * 0.6) * 1.4).toFloat()
            SimScenario.HEAVY_LOAD -> 46.2f + (sin(t * 0.5) * 1.1).toFloat()
            SimScenario.SOLAR_CHARGE -> 33.5f + (sin(t * 0.4) * 0.7).toFloat()
            SimScenario.BALANCING -> 35.8f + (sin(t * 0.4) * 0.6).toFloat()
            SimScenario.HOME_DISCHARGE -> 30.8f + (sin(t * 0.4) * 0.5).toFloat()
            SimScenario.STANDBY -> 25.4f + (sin(t * 0.3) * 0.3).toFloat()
        }
        mosTemp += (targetMosTemp - mosTemp) * 0.2f
        cellTempA += ((targetMosTemp - 4.2f) - cellTempA) * 0.16f
        cellTempB += ((targetMosTemp - 3.6f) - cellTempB) * 0.16f

        val flags = if (scenario == SimScenario.TEMP_ALERT) {
            ProtectionFlags(chargeOverTemp = true)
        } else {
            ProtectionFlags()
        }

        val packVoltage = cells.sum() / 1000f
        val remainingAh = (nominalAh * soc / 100f).coerceIn(0f, nominalAh)

        return BatteryTelemetry(
            deviceName = "SAKO Li-Sun 51.2V",
            deviceAddress = "SIM-16S-100AH",
            socPercent = soc,
            sohPercent = 98.4f,
            packVoltage = packVoltage,
            currentAmps = currentAmps,
            remainingCapacityAh = remainingAh,
            nominalCapacityAh = nominalAh,
            cycleCount = 142,
            cellVoltagesMv = cells,
            balancingCells = balancing,
            temperatures = listOf(
                TemperatureProbe("MOSFET", mosTemp),
                TemperatureProbe("Celdas A", cellTempA),
                TemperatureProbe("Celdas B", cellTempB)
            ),
            chargeMosEnabled = chargeMos,
            dischargeMosEnabled = dischargeMos,
            protectionFlags = flags,
            firmwareVersion = "SAKO-BMS v3.2 · 16S",
            protocolUsed = BmsProtocol.JBD_XIAOXIANG,
            lastUpdatedMs = System.currentTimeMillis(),
            isSimulated = true
        )
    }

    private fun estimateLiFePo4CellMv(socPercent: Float): Int {
        return when {
            socPercent >= 98f -> 3460
            socPercent >= 92f -> (3360 + (socPercent - 92f) * 16f).toInt()
            socPercent >= 70f -> (3310 + (socPercent - 70f) * 2.2f).toInt()
            socPercent >= 30f -> (3260 + (socPercent - 30f) * 1.25f).toInt()
            socPercent >= 15f -> (3170 + (socPercent - 15f) * 6f).toInt()
            else -> (2950 + socPercent * 14f).toInt()
        }
    }
}
