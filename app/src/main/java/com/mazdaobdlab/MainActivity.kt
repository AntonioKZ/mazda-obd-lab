package com.mazdaobdlab

import com.antonio.skydcockpit.BuildConfig

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.os.Build
import android.os.Bundle
import java.io.File
import org.json.JSONObject
import android.os.SystemClock
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.Alignment
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import kotlinx.coroutines.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        runCatching { AppSessionLog.start(this) }
        runCatching {
            setContent {
                MaterialTheme(colorScheme = darkColorScheme(
                    primary = Color(0xFF67E6CE), background = Color(0xFF0B151D)
                )) { Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { Lab() } }
            }
        }.onFailure { error ->
            runCatching { AppSessionLog.log("startup_ui_error", mapOf("error" to (error.message ?: error.javaClass.simpleName))) }
            setContentView(TextView(this).apply {
                text = "Sky-D Cockpit v${BuildConfig.VERSION_NAME}\n\nErrore di avvio interfaccia:\n${error.javaClass.simpleName}: ${error.message ?: "errore sconosciuto"}\n\nChiudi e riapri l'app; se persiste, invia questo messaggio a Giacomina."
                textSize = 18f
                setPadding(48, 64, 48, 48)
            })
        }
    }

    override fun onStart() { super.onStart(); runCatching { AppSessionLog.log("app_foreground") } }
    override fun onStop() { runCatching { AppSessionLog.log("app_background"); AppSessionLog.flush(sync = true) }; super.onStop() }
    override fun onDestroy() { runCatching { AppSessionLog.log("activity_destroyed", mapOf("finishing" to isFinishing)); AppSessionLog.flush(sync = true) }; super.onDestroy() }

    @SuppressLint("MissingPermission")
    @Composable
    private fun Lab() {
        var devices by remember { mutableStateOf(emptyList<Pair<String,BluetoothDevice>>()) }
        var status by remember { mutableStateOf("Offline • veicolo fermo prima di interagire") }
        var session by remember { mutableStateOf<Job?>(null) }
        var transport by remember { mutableStateOf<Elm?>(null) }
        var source by remember { mutableStateOf("") }
        var values by remember { mutableStateOf(emptyMap<Int,Double>()) }
        var timedValues by remember { mutableStateOf(emptyMap<Int,TimedValue>()) }
        var adapterVoltage by remember { mutableStateOf<Double?>(null) }
        var adapterVoltageAt by remember { mutableLongStateOf(0L) }
        var showLogDetails by rememberSaveable { mutableStateOf(false) }
        var supported by remember { mutableStateOf(emptySet<Int>()) }
        var signals by remember { mutableStateOf(emptyMap<String, Double>()) }
        var signalTimed by remember { mutableStateOf(emptyMap<String, TimedValue>()) }
        var dieselTimed by remember { mutableStateOf(emptyMap<Diesel, TimedValue>()) }
        var dieselIssues by remember { mutableStateOf(emptyMap<Diesel, String>()) }
        var dieselFresh by remember { mutableStateOf(emptyMap<Diesel, Double>()) }
        var dieselFreshTick by remember { mutableLongStateOf(0L) }
        var dieselPollOk by remember { mutableStateOf(false) }
        var detail by remember { mutableStateOf(emptyMap<Int, String>()) }
        var tab by rememberSaveable { mutableIntStateOf(6) }
        var focus by rememberSaveable { mutableStateOf(false) }
        var coreOnly by rememberSaveable { mutableStateOf(false) }
        var guideProcedureName by rememberSaveable { mutableStateOf(GuideProcedure.BASELINE.name) }
        var guideProcedureChosen by rememberSaveable { mutableStateOf(false) }
        var incompleteExportWarning by remember { mutableStateOf(false) }
        var pendingExportTarget by rememberSaveable { mutableStateOf("current") }
        var period by remember { mutableLongStateOf(0L) }
        var sessionStamp by remember { mutableLongStateOf(0L) }
        var tick by remember { mutableLongStateOf(0L) }
        var request by remember { mutableStateOf(false) }
        var dtc by remember { mutableStateOf("") }
        var observations by remember { mutableStateOf(emptyMap<Int, PidObservation>()) }
        var benchmark by remember { mutableStateOf(BenchmarkSummary()) }
        var benchmarkSource by remember { mutableStateOf("") }
        var category by remember { mutableStateOf(PidCatalog.ALL) }
        var categoryMenu by remember { mutableStateOf(false) }
        var sessionScans by remember { mutableStateOf(emptyList<Scan>()) }
        var guideDtcDone by remember { mutableStateOf(false) }
        var guideTripRecorded by remember { mutableStateOf(false) }
        var guideTripActive by remember { mutableStateOf(false) }
        var guideBaselineSaved by remember { mutableStateOf(false) }
        var diagnosticSamples by remember { mutableStateOf(emptyList<TimedSample>()) }
        var diagnosticSummary by remember { mutableStateOf("") }
        var duplicateExportWarning by remember { mutableStateOf(false) }
        val consumptionPrefs = remember { getSharedPreferences("sky-d-consumption", MODE_PRIVATE) }
        fun encodeSummary(v: ConsumptionSummary) = listOf(v.distanceKm, v.elapsedMs, v.movingMs,
            v.maxSpeedKmh, v.litresUsed, v.pairedDistanceKm, v.pairedLitres, v.stops, v.samples)
            .joinToString(",")
        fun decodeSummary(raw: String?): ConsumptionSummary? {
            val parts = raw?.split(",")?.mapNotNull { it.toDoubleOrNull() } ?: return null
            if (parts.size != 9) return null
            return ConsumptionSummary(parts[0], parts[1].toLong(), parts[2].toLong(), parts[3],
                parts[4], parts[5], parts[6], parts[7].toInt(), parts[8].toInt())
        }
        val sessionConsumption = remember { ConsumptionAccumulator() }
        val tripConsumption = remember { ConsumptionAccumulator(
            decodeSummary(consumptionPrefs.getString("trip", null)) ?: ConsumptionSummary()) }
        val refuelConsumption = remember { ConsumptionAccumulator(
            decodeSummary(consumptionPrefs.getString("refuel", null)) ?: ConsumptionSummary()) }
        var previousTrip by remember { mutableStateOf(decodeSummary(consumptionPrefs.getString("previous_trip", null))) }
        var consumptionVersion by remember { mutableIntStateOf(0) }
        var fuelPrice by remember { mutableStateOf(
            consumptionPrefs.getFloat("price", -1f).takeIf { it > 0 }?.toDouble()) }
        var tankCapacity by remember { mutableDoubleStateOf(
            consumptionPrefs.getFloat("capacity", 48f).toDouble()) }
        var lastFuelLevel by remember { mutableStateOf<Double?>(null) }
        var lastFlowLph by remember { mutableStateOf<Double?>(null) }
        var lastFlowSource by remember { mutableStateOf("portata non disponibile") }
        var vehicleMassKg by remember { mutableDoubleStateOf(
            consumptionPrefs.getFloat("vehicle_mass_kg", PowerModel.DEFAULT_MASS_KG.toFloat()).toDouble()) }
        var powerCalibration by remember { mutableDoubleStateOf(
            consumptionPrefs.getFloat("power_calibration", 1f).toDouble()) }
        val powerTracker = remember { PowerTracker() }
        var powerEstimate by remember { mutableStateOf<PowerEstimate?>(null) }
        var powerPeakSessionKw by remember { mutableStateOf<Double?>(null) }
        var powerPeakTripKw by remember { mutableStateOf<Double?>(null) }
        var chartSamples by remember { mutableStateOf(emptyList<ChartSample>()) }
        var chartMarkers by remember { mutableStateOf(emptyList<ChartMarker>()) }
        var previousSpeedForAccel by remember { mutableStateOf<Double?>(null) }
        var previousSpeedAt by remember { mutableLongStateOf(0L) }
        var smoothedAcceleration by remember { mutableStateOf<Double?>(null) }
        var lastRegenCountSeen by remember { mutableStateOf<Double?>(null) }
        var lastRegenActiveSeen by remember { mutableStateOf(false) }
        var accelerationStartKmh by rememberSaveable { mutableIntStateOf(0) }
        var accelerationFinalKmh by rememberSaveable { mutableIntStateOf(100) }
        val accelerationEngine = remember { AccelerationEngine() }
        var accelerationRefresh by remember { mutableIntStateOf(0) }
        var accelerationMessage by remember { mutableStateOf("") }
        val accelerationHistoryStore = remember {
            AccelerationHistoryStore(File(noBackupFilesDir, "accelerazioni/storico.json"))
        }
        var accelerationHistory by remember { mutableStateOf(accelerationHistoryStore.load()) }
        var accelerationSimulator by remember { mutableStateOf<Simulator?>(null) }
        var lastAccelerationSampleAt by remember { mutableLongStateOf(0L) }
        var savedAccelerationReportId by remember { mutableStateOf("") }
        fun accelerationConfig() = AccelerationConfig(accelerationStartKmh, accelerationFinalKmh)
        fun accelerationProfileLabel() = when {
            coreOnly -> "Core rapido"
            focus -> "Diagnostico rapido"
            else -> "Completo"
        }
        fun saveAccelerationReport(report: AccelerationReport) {
            if (!report.completed || savedAccelerationReportId == report.id) return
            savedAccelerationReportId = report.id
            runCatching {
                val dir = File(noBackupFilesDir, "accelerazioni").apply { mkdirs() }
                val jsonFile = File(dir, report.id + ".json")
                val csvFile = File(dir, report.id + ".csv")
                jsonFile.writeText(AccelerationExport.json(report), Charsets.UTF_8)
                csvFile.writeText(AccelerationExport.csv(report), Charsets.UTF_8)
                AppSessionLog.attach("acceleration", jsonFile,
                    "Report accelerazione ${report.config.label}", "acceleration_completed")
                AppSessionLog.attach("acceleration", csvFile,
                    "Campioni accelerazione ${report.config.label}", "acceleration_completed")
                accelerationHistory = accelerationHistoryStore.add(report)
                AppSessionLog.log("acceleration_report_saved", mapOf(
                    "report_id" to report.id, "range" to report.config.label,
                    "duration_s" to report.durationSec, "distance_m" to report.distanceM,
                    "source" to report.source, "profile" to report.profile,
                    "sample_rate_hz" to report.sampleRateHz,
                    "timing_uncertainty_s" to report.timingUncertaintySec,
                    "peak_power_cv_estimate" to report.peakPowerCv))
            }.onFailure { error ->
                AppSessionLog.log("ui_error", mapOf("action" to "acceleration_report_save",
                    "error" to (error.message ?: "save failed")))
                accelerationMessage = "Report completato, ma salvataggio storico/export non riuscito."
            }
        }
        val gearEstimator = remember {
            val centers = GearEstimator.DEFAULT_CENTERS.toMutableMap()
            centers.keys.forEach { gear ->
                consumptionPrefs.getFloat("gear_center_$gear", -1f).takeIf { it > 0 }
                    ?.let { centers[gear] = it.toDouble() }
            }
            GearEstimator(centers)
        }
        fun persistConsumption() {
            consumptionPrefs.edit()
                .putString("trip", encodeSummary(tripConsumption.current()))
                .putString("refuel", encodeSummary(refuelConsumption.current()))
                .putString("previous_trip", previousTrip?.let { encodeSummary(it) })
                .apply()
            consumptionVersion++
        }
        fun logConsumption(reason: String) {
            fun fields(v: ConsumptionSummary) = mapOf(
                "distance_km" to v.distanceKm, "elapsed_ms" to v.elapsedMs,
                "average_speed_kmh" to v.averageSpeedKmh, "max_speed_kmh" to v.maxSpeedKmh,
                "litres_used_estimate" to v.litresUsed,
                "average_l_100km_estimate" to v.averageConsumptionL100, "stops" to v.stops)
            AppSessionLog.log("consumption_summary", mapOf(
                "reason" to reason, "session" to fields(sessionConsumption.current()),
                "trip" to fields(tripConsumption.current()),
                "refuel" to fields(refuelConsumption.current()),
                "fuel_level_percent" to lastFuelLevel, "price_per_litre" to fuelPrice,
                "tank_capacity_litres" to tankCapacity))
        }
        val scope = rememberCoroutineScope()
        var rawFile by remember { mutableStateOf<File?>(null) }
        var logs by remember { mutableStateOf(emptyList<File>()) }
        var logMenu by remember { mutableStateOf(false) }
        var pendingLog by rememberSaveable { mutableStateOf("") }
        LaunchedEffect(session) {
            if (session == null) {
                logs = withContext(Dispatchers.IO) {
                    noBackupFilesDir.listFiles().orEmpty().filter {
                        it.name.startsWith("diagnostic-") && it.extension == "jsonl"
                    }.sortedByDescending { it.name }
                }
                rawFile = logs.firstOrNull()
            }
        }
        var exportMessage by remember { mutableStateOf("") }
        val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/x-ndjson")) { uri ->
            val file = File(noBackupFilesDir, pendingLog)
            if (uri != null && pendingLog.isNotEmpty()) scope.launch {
                exportMessage = withContext(Dispatchers.IO) { runCatching {
                    requireNotNull(contentResolver.openOutputStream(uri)).use { out -> file.inputStream().use { it.copyTo(out) } }
                    "Log esportato"
                }.getOrDefault("Errore esportazione log") }
            }
        }

        var sessionLogTick by remember { mutableLongStateOf(0L) }
        var pendingSessionExport by rememberSaveable { mutableStateOf("current") }
        var sessionExportMessage by remember { mutableStateOf("") }
        LaunchedEffect(Unit) { while (true) { sessionLogTick++; delay(1000L) } }
        LaunchedEffect(tick, source) {
            if (tick == 0L || source.isEmpty()) return@LaunchedEffect
            val speed = timedValues[0x0D]?.value
            val directFlow = timedValues[0x5E]?.takeIf {
                (it.ageMs(tick) ?: Long.MAX_VALUE) <= 20_000 }?.value
            val gpsFlow = signalTimed["019D_engine_fuel_gps"]?.takeIf {
                (it.ageMs(tick) ?: Long.MAX_VALUE) <= 20_000 }?.value
                ?: signalTimed["019D_vehicle_fuel_gps"]?.takeIf {
                    (it.ageMs(tick) ?: Long.MAX_VALUE) <= 20_000 }?.value
            val flow = directFlow ?: ConsumptionMath.litresPerHourFromGramsPerSecond(gpsFlow)
            lastFlowLph = flow
            lastFlowSource = when {
                directFlow != null -> "015E L/h"
                gpsFlow != null -> "019D g/s · densità 0,835 kg/L assunta"
                else -> "portata non disponibile"
            }
            timedValues[0x2F]?.value?.let { lastFuelLevel = it }
            sessionConsumption.add(tick, speed, flow)
            tripConsumption.add(tick, speed, flow)
            refuelConsumption.add(tick, speed, flow)
            val actualGear = signalTimed["01A4_gear_actual"]?.takeIf {
                (it.ageMs(tick) ?: Long.MAX_VALUE) <= 20_000 }?.value?.toInt()
            if (actualGear != null) {
                gearEstimator.learn(actualGear, timedValues[0x0C]?.value, speed)
                consumptionPrefs.edit().apply {
                    gearEstimator.centers().forEach { (gear, center) ->
                        putFloat("gear_center_$gear", center.toFloat())
                    }
                }.apply()
            }
            fun freshBasic(id: Int): Double? = timedValues[id]?.takeIf {
                (it.ageMs(tick) ?: Long.MAX_VALUE) <= 20_000 &&
                    it.effectiveQuality(tick) != ValueQuality.INVALID }?.value
            fun freshSignal(key: String, maxAgeMs: Long = 20_000): Double? = signalTimed[key]?.takeIf {
                (it.ageMs(tick) ?: Long.MAX_VALUE) <= maxAgeMs &&
                    it.effectiveQuality(tick) != ValueQuality.INVALID }?.value
            fun freshDiesel(channel: Diesel): Double? = dieselTimed[channel]?.takeIf {
                (it.ageMs(tick) ?: Long.MAX_VALUE) <= 45_000 &&
                    it.effectiveQuality(tick) != ValueQuality.INVALID }?.value
            val previousSpeed = previousSpeedForAccel
            if (speed != null && previousSpeed != null && previousSpeedAt > 0) {
                val dtSec = (tick - previousSpeedAt) / 1000.0
                if (dtSec in 0.2..5.0) {
                    val rawAccel = ((speed - previousSpeed) / 3.6 / dtSec).coerceIn(-6.0, 6.0)
                    smoothedAcceleration = smoothedAcceleration?.let { it * 0.65 + rawAccel * 0.35 } ?: rawAccel
                }
            }
            if (speed != null) { previousSpeedForAccel = speed; previousSpeedAt = tick }
            val fuelGps = gpsFlow ?: directFlow?.let { it * 835.0 / 3600.0 }
            val gearForPower = actualGear ?: gearEstimator.estimate(
                freshBasic(0x0C), speed, freshBasic(0x49)).gear
            val powerInput = PowerInput(
                fuelGramsPerSecond = fuelGps,
                mafGramsPerSecond = freshSignal("0166_maf_gps"),
                rpm = freshBasic(0x0C), pedalPercent = freshBasic(0x49),
                coolantC = freshBasic(0x05), speedKmh = speed,
                accelerationMps2 = smoothedAcceleration,
                mapKpa = freshSignal("0187_map_a_kpa"),
                boostRequestedKpa = freshSignal("0170_cmd_kpa"),
                railBar = freshSignal("016D_act_kpa")?.div(100.0),
                gear = gearForPower, vehicleMassKg = vehicleMassKg,
                calibrationFactor = powerCalibration
            )
            val rawPower = PowerModel.estimate(powerInput)
            val smoothedPower = powerTracker.add(tick, rawPower)
            powerEstimate = smoothedPower
            powerPeakSessionKw = powerTracker.peakSessionKw
            powerPeakTripKw = powerTracker.peakTripKw
            AppSessionLog.log("power_estimate", rawPower.logFields() + mapOf(
                "smoothed_engine_kw" to smoothedPower.engineKw,
                "smoothed_engine_cv" to smoothedPower.engineCv,
                "peak_session_kw" to powerTracker.peakSessionKw,
                "peak_trip_kw" to powerTracker.peakTripKw,
                "vehicle_mass_kg" to vehicleMassKg,
                "calibration_factor" to powerCalibration,
                "fuel_gps_input" to fuelGps,
                "maf_gps_input" to powerInput.mafGramsPerSecond,
                "rpm_input" to powerInput.rpm,
                "pedal_percent_input" to powerInput.pedalPercent,
                "coolant_c_input" to powerInput.coolantC,
                "speed_kmh_input" to speed,
                "acceleration_mps2_input" to smoothedAcceleration,
                "map_kpa_input" to powerInput.mapKpa,
                "boost_requested_kpa_input" to powerInput.boostRequestedKpa,
                "rail_bar_input" to powerInput.railBar,
                "gear_input" to gearForPower
            ))
            val regenCount = freshDiesel(Diesel.COUNT)
            val regenActive = (freshSignal("018B_regen_active") ?: 0.0) > 0.0 ||
                (freshDiesel(Diesel.FLAG) ?: 0.0) > 0.0
            val newMarkers = mutableListOf<ChartMarker>()
            if (regenActive && !lastRegenActiveSeen) newMarkers += ChartMarker(tick, "rigenerazione")
            if (regenCount != null && lastRegenCountSeen != null && regenCount > lastRegenCountSeen!!)
                newMarkers += ChartMarker(tick, "rigenerazione +1")
            if (regenCount != null) lastRegenCountSeen = regenCount
            lastRegenActiveSeen = regenActive
            if (newMarkers.isNotEmpty()) chartMarkers = (chartMarkers + newMarkers).takeLast(200)
            chartSamples = (chartSamples + ChartSample(tick, mapOf(
                "power_kw" to smoothedPower.engineKw,
                "power_cv" to smoothedPower.engineCv,
                "wheel_kw" to smoothedPower.wheelKw,
                "torque_nm" to smoothedPower.torqueNm,
                "speed_kmh" to speed, "rpm" to freshBasic(0x0C),
                "pedal_pct" to freshBasic(0x49), "gear" to gearForPower?.toDouble(),
                "map_kpa" to freshSignal("0187_map_a_kpa"),
                "boost_kpa" to freshSignal("0170_cmd_kpa"),
                "rail_bar" to freshSignal("016D_act_kpa")?.div(100.0),
                "egt_c" to freshSignal("0178_egt1_c"),
                "coolant_c" to freshBasic(0x05), "oil_c" to freshBasic(0x5C),
                "maf_gps" to freshSignal("0166_maf_gps"), "fuel_gps" to fuelGps,
                "dpf_trigger_pct" to freshSignal("018B_regen_trigger_pct"),
                "dpf_pm_g_l" to freshDiesel(Diesel.PM),
                "dpf_distance_km" to freshDiesel(Diesel.DISTANCE)
            ))).takeLast(20000)
            if (accelerationEngine.active && speed != null) {
                val speedSample = diagnosticSamples.lastOrNull { it.command == "010D" }
                val sampleAt = speedSample?.elapsedMs ?: tick
                if (sampleAt > lastAccelerationSampleAt) {
                    lastAccelerationSampleAt = sampleAt
                    val estimate = gearEstimator.estimate(freshBasic(0x0C), speed, freshBasic(0x49))
                    val gear = actualGear ?: estimate.gear
                    val gearSource = if (actualGear != null) "letta da 01A4"
                        else estimate.source + " (${estimate.confidencePercent}%)"
                    val before = accelerationEngine.state
                    accelerationEngine.add(AccelerationSample(
                        elapsedMs = sampleAt,
                        utcMs = speedSample?.utcMs ?: System.currentTimeMillis(),
                        speedKmh = speed,
                        rpm = freshBasic(0x0C),
                        gear = gear,
                        gearSource = gearSource,
                        pedalPct = freshBasic(0x49),
                        powerKw = smoothedPower.engineKw,
                        powerCv = smoothedPower.engineCv,
                        wheelPowerKw = smoothedPower.wheelKw,
                        torqueNm = smoothedPower.torqueNm,
                        powerUncertaintyPct = smoothedPower.uncertaintyPercent,
                        powerSource = smoothedPower.source + " · " + smoothedPower.confidence,
                        mapKpa = freshSignal("0187_map_a_kpa"),
                        boostRequestedKpa = freshSignal("0170_cmd_kpa"),
                        railBar = freshSignal("016D_act_kpa")?.div(100.0),
                        mafGps = freshSignal("0166_maf_gps"),
                        egtC = freshSignal("0178_egt1_c"),
                        coolantC = freshBasic(0x05),
                        oilC = freshBasic(0x5C),
                        ecuVoltage = freshBasic(0x42),
                        adapterVoltage = adapterVoltage,
                        dpfTriggerPct = freshSignal("018B_regen_trigger_pct"),
                        dpfPmGL = freshDiesel(Diesel.PM),
                        dpfDistanceKm = freshDiesel(Diesel.DISTANCE),
                        dpfRegenCount = freshDiesel(Diesel.COUNT),
                        dpfRegenFlag = freshDiesel(Diesel.FLAG),
                        dpfDeltaPKpa = freshDiesel(Diesel.PRESSURE) ?: freshSignal("017A_delta_kpa"),
                        source = source,
                        profile = accelerationProfileLabel(),
                        cyclePeriodMs = period.takeIf { it > 0 },
                        speedLatencyMs = benchmark.meanMs?.toLong()
                    ))
                    accelerationRefresh++
                    if (before == AccelerationState.ARMED &&
                        accelerationEngine.state == AccelerationState.RUNNING) {
                        AppSessionLog.log("acceleration_started", mapOf(
                            "range" to accelerationEngine.config.label, "source" to source,
                            "profile" to accelerationProfileLabel(),
                            "start_method" to if (accelerationEngine.config.rolling)
                                "rolling_interpolated" else "standing_1kmh_interpolated"))
                    }
                    accelerationEngine.report?.let { report ->
                        when (report.state) {
                            AccelerationState.COMPLETED -> saveAccelerationReport(report)
                            AccelerationState.INCOMPLETE -> AppSessionLog.log("acceleration_incomplete", mapOf(
                                "range" to report.config.label, "reason" to report.reason,
                                "source" to report.source, "profile" to report.profile))
                            else -> Unit
                        }
                    }
                }
            }
            persistConsumption()
        }
        val allExporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
            if (uri == null) {
                AppSessionLog.log("export_all_cancelled", mapOf("target" to pendingSessionExport))
            } else scope.launch {
                sessionExportMessage = withContext(Dispatchers.IO) { runCatching {
                    val baseline = AppSessionLog.baselineFallback()
                    if (pendingSessionExport == "memory") {
                        val memory = requireNotNull(AppSessionLog.memoryFallback()) { "Log in memoria non disponibile" }
                        requireNotNull(contentResolver.openOutputStream(uri, "wt")).use {
                            memory.exportZip(it, baseline?.first, baseline?.second.orEmpty())
                        }
                        "ZIP esportato: ${SessionLogger.exportFileName(memory.startedUtcMs)} · invia a Giacomina solo questo ZIP"
                    } else {
                        val target = if (pendingSessionExport == "previous") AppSessionLog.openPrevious() else AppSessionLog.current()
                        requireNotNull(target) { "Sessione non disponibile" }
                        try {
                            requireNotNull(contentResolver.openOutputStream(uri, "wt")).use {
                                target.exportZip(it, baseline?.first, baseline?.second.orEmpty())
                            }
                        } finally {
                            if (pendingSessionExport == "previous") target.close()
                        }
                        "ZIP esportato: ${SessionLogger.exportFileName(target.startedUtcMs)} · invia a Giacomina solo questo ZIP"
                    }
                }.getOrElse { error ->
                    AppSessionLog.log("ui_error", mapOf("action" to "export_all", "error" to (error.message ?: "export failed")))
                    "Errore esportazione ZIP"
                } }
            }
        }
        fun stop(message: String) {
            if (accelerationEngine.active) {
                accelerationEngine.invalidate(SystemClock.elapsedRealtime(),
                    "Connessione interrotta durante il test")
                accelerationRefresh++
                AppSessionLog.log("acceleration_incomplete", mapOf(
                    "range" to accelerationEngine.config.label,
                    "reason" to "disconnect", "message" to message))
            }
            accelerationSimulator?.stopAccelerationDemo()
            AppSessionLog.log("live_disconnect_requested", mapOf("message" to message, "source" to source))
            session?.cancel()
            transport?.close()
            transport = null
            session = null
            source = ""
            values = emptyMap()
            timedValues = emptyMap()
            adapterVoltage = null
            adapterVoltageAt = 0L
            supported = emptySet()
            signals = emptyMap()
            signalTimed = emptyMap()
            dieselTimed = emptyMap()
            dieselIssues = emptyMap()
            dieselFresh = emptyMap()
            dieselFreshTick = 0L
            dieselPollOk = false
            detail = emptyMap()
            period = 0
            tick = 0
            request = false
            dtc = ""
            observations = emptyMap()
            category = PidCatalog.ALL
            diagnosticSamples = emptyList()
            diagnosticSummary = ""
            status = message
        }
        LifecycleStartEffect(Unit) {
            onStopOrDispose { AppSessionLog.log("live_lifecycle_stop"); stop("Sessione chiusa") }
        }
        DisposableEffect(session, tab, accelerationRefresh) {
            if (session != null && (tab == 0 || tab == 10 || accelerationEngine.active))
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            onDispose { window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
        }
        fun refresh() {
            AppSessionLog.log("bluetooth_device_list_requested")
            devices = emptyList()
            status = try {
                val adapter = getSystemService(BluetoothManager::class.java)?.adapter
                if (adapter?.isEnabled != true) "Bluetooth spento o assente"
                else {
                    devices = adapter.bondedDevices.map { (it.name.orEmpty() + " • " + it.address.takeLast(5)) to it }
                    AppSessionLog.log("bluetooth_bonded_devices", mapOf("count" to devices.size, "adapter_enabled" to true))
                    if (devices.isEmpty()) "Associa ELM327 nelle impostazioni Android" else "Seleziona ELM327"
                }
            } catch (_: SecurityException) {
                AppSessionLog.log("ui_error", mapOf("action" to "bluetooth_list", "error" to "permission_revoked"))
                "Permesso Bluetooth revocato"
            }
        }
        val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            AppSessionLog.log("bluetooth_permission_result", mapOf("granted" to it))
            if (it) refresh() else status = "Accesso Bluetooth negato"
        }
        fun start(device: BluetoothDevice?) {
            AppSessionLog.log(if (device == null) "simulator_start_requested" else "bluetooth_connect_requested",
                if (device == null) mapOf("source" to "SIM") else mapOf("device" to LogRedaction.maskDevice(device.name, device.address)))
            stop("Inizializzazione e scansione PID…")
            devices = emptyList()
            val elm = device?.let { Elm(it) }
            transport = elm
            val simulator = if (elm == null) Simulator(extended = true) else null
            accelerationSimulator = simulator
            val underlying: (String) -> String = elm?.let { it::query } ?: simulator!!::query
            val stamp = System.currentTimeMillis()
            sessionStamp = stamp
            sessionConsumption.reset()
            consumptionVersion++
            val origin = if (elm == null) "SIM" else "OBD"
            val fast = focus || coreOnly
            val profileName = when { coreOnly -> "diagnostic_core"; fast -> "diagnostic_fast"; else -> "full" }
            val log = File(noBackupFilesDir, "diagnostic-$stamp-$origin.jsonl")
            fun rawRow() = JSONObject().put("source", origin).put("version", BuildConfig.VERSION_NAME)
                .put("session_utc_ms", stamp).put("profile", profileName)
                .put("utc_ms", System.currentTimeMillis())
            rawFile = log
            AppSessionLog.attach("raw", log, "RAW connessione $origin")
            AppSessionLog.log("live_start", mapOf("source" to origin, "profile" to profileName, "raw_file" to log.name))
            val stats = mutableMapOf<Int, PidObservation>()
            var measured = BenchmarkSummary()
            benchmark = measured
            benchmarkSource = if (elm == null) "SIM" else "OBD"
            val query: (String) -> String = { cmd ->
                val start = SystemClock.elapsedRealtime()
                fun record(raw: String?, error: String?) {
                    val latency = SystemClock.elapsedRealtime() - start
                    if (cmd.startsWith("01") && cmd.length == 4) measured = measured.add(latency, raw, error)
                    AppSessionLog.log("obd_command", mapOf(
                        "source" to origin, "phase" to if (LiveDiesel.permitted(cmd)) "mazda_dpf_live" else "live",
                        "command" to cmd, "raw" to raw, "error" to error, "latency_ms" to latency,
                        "command_elapsed_ms" to start
                    ))
                    if (log.length() < 20_000_000L) log.appendText(rawRow().put("elapsed_ms", start).put("latency_ms", latency).put("command", cmd).put("raw", raw ?: JSONObject.NULL).put("error", error ?: JSONObject.NULL).also { if (LiveDiesel.permitted(cmd)) it.put("phase", "mazda_dpf_live") }.toString()+"\n")
                }
                val raw = try { underlying(cmd) } catch (e: Exception) { record(null, e.message ?: "Errore"); throw e }
                record(raw, null)
                if (cmd.startsWith("01") && cmd.length == 4) {
                    val id = cmd.drop(2).toInt(16)
                    stats[id] = (stats[id] ?: PidObservation()).add(id, raw, SystemClock.elapsedRealtime()-start)
                }
                raw
            }
            session = scope.launch(start = CoroutineStart.LAZY) {
                try {
                    val (ids, voltage) = withContext(Dispatchers.IO) {
                        elm?.connect { cmd, reply ->
                            AppSessionLog.log("obd_command", mapOf("source" to origin, "phase" to "setup",
                                "command" to cmd, "raw" to reply, "error" to null))
                            log.appendText(rawRow().put("elapsed_ms", SystemClock.elapsedRealtime()).put("command", cmd).put("raw", reply).put("phase", "setup").toString()+"\n")
                        }
                        if (elm != null) query("ATI")
                        val voltage = parseAdapterVoltage(query("ATRV"))
                        val found = Obd.scan(query).also { if (elm != null) query("ATDP") }
                        found to voltage
                    }
                    adapterVoltage = voltage
                    adapterVoltageAt = SystemClock.elapsedRealtime()
                    check(ids.isNotEmpty()) { "Nessuna bitmap PID valida" }
                    supported = ids
                    AppSessionLog.log("supported_pids", mapOf("source" to origin, "count" to ids.size,
                        "pids" to ids.sorted().map { "%02X".format(it) }, "adapter_voltage" to voltage))
                    source = if (elm == null) "SIM" else "OBD"
                    status = "Scansione • ${ids.size} PID"
                    val plan = ScanPlan(ids, fast, coreOnly)
                    var cycle = 0
                    var nextDieselAt = 0L
                    while (isActive) {
                        if (request) {
                            AppSessionLog.log("dtc_read_started")
                            dtc = withContext(Dispatchers.IO) {
                                val lines = mutableListOf<String>()
                                val allCodes = mutableListOf<String>()
                                mapOf("03" to "Memorizzati", "07" to "Pendenti", "0A" to "Permanenti")
                                    .forEach { (cmd, label) ->
                                        val codes = Obd.dtcs(cmd, query(cmd))
                                        if (codes != null) allCodes += codes
                                        lines += label + " • " + (codes?.joinToString()?.ifEmpty { "nessuno" } ?: "risposta non disponibile (NO DATA non prova assenza)")
                                    }
                                if (allCodes.any { it == "P1140" }) lines += "⚠ P1140: acqua nel filtro/separatore gasolio (sedimentor switch). Non cancellarlo prima di registrarlo/scaricare campione."
                                val freezeCode = Obd.freezeDtc(query("020200"))
                                when {
                                    freezeCode == null -> lines += "Freeze frame 02 • risposta non disponibile"
                                    freezeCode.isEmpty() -> lines += "Freeze frame 02 • nessun DTC associato"
                                    else -> {
                                        lines += "Freeze frame 02 • DTC $freezeCode"
                                        listOf(0x04 to "Carico %", 0x05 to "Refrigerante °C", 0x0C to "Regime rpm",
                                            0x0D to "Velocità km/h", 0x11 to "Farfalla %", 0x23 to "Rail kPa")
                                            .forEach { (pid, label) ->
                                                val cmd = "02%02X00".format(pid)
                                                Obd.freezeValue(pid, query(cmd))?.let { lines += "  $label • ${it.fmt(1)}" }
                                            }
                                    }
                                }
                                lines.joinToString("\n")
                            }
                            AppSessionLog.log("dtc_read_completed", mapOf("result" to dtc))
                            guideDtcDone = true
                            request = false
                        }
                        val batch = withContext(Dispatchers.IO) {
                            val basic = mutableMapOf<Int, Double>()
                            val timed = timedValues.toMutableMap()
                            val advanced = mutableMapOf<String, Double>()
                            val unreliableSignals = mutableSetOf<String>()
                            val details = mutableMapOf<Int, String>()
                            val cycleSamples = mutableListOf<TimedSample>()
                            val responseTimes = linkedMapOf<String, Long>()
                            val contextValues = linkedMapOf<String, Double>()
                            timed.forEach { (id, timedValue) -> timedValue.value?.let { contextValues[Obd.command(id)] = it } }
                            signalTimed.forEach { (key, timedValue) -> timedValue.value?.let { contextValues[key] = it } }
                            for (id in plan.cycle(cycle++)) {
                                ensureActive()
                                val raw = query(Obd.command(id))
                                val responseElapsed = SystemClock.elapsedRealtime()
                                val responseUtc = System.currentTimeMillis()
                                responseTimes[Obd.command(id)] = responseElapsed
                                if (id in Obd.metrics) {
                                    val decoded = Obd.decode(id, raw)
                                    decoded?.let { basic[id] = it }
                                    timed[id] = TimedValue.merge(timed[id], decoded, raw, SystemClock.elapsedRealtime())
                                }
                                val sampleValues = contextValues.toMutableMap()
                                val freshKeys = linkedSetOf<String>()
                                if (id in Powertrain.groups) {
                                    val reading = Powertrain.read(id, raw)
                                    advanced.putAll(reading.values)
                                    unreliableSignals += reading.unreliable
                                    details[id] = reading.detail
                                    sampleValues.putAll(reading.values)
                                    contextValues.putAll(reading.values)
                                    freshKeys += reading.values.keys
                                }
                                basic[id]?.let {
                                    sampleValues[Obd.command(id)] = it; contextValues[Obd.command(id)] = it
                                    freshKeys += Obd.command(id)
                                }
                                cycleSamples += TimedSample(Obd.command(id), responseElapsed, responseUtc, sampleValues, freshKeys)
                            }
                            var refreshedAdapterVoltage: Double? = null
                            var atrvAttempted = false
                            if (elm != null && SystemClock.elapsedRealtime() - adapterVoltageAt >= 30_000L) {
                                atrvAttempted = true
                                refreshedAdapterVoltage = parseAdapterVoltage(query("ATRV"))
                            }
                            var dieselNext = dieselTimed
                            var dieselIssueNext = dieselIssues
                            var fresh = emptyMap<Diesel, Double>()
                            var polled = false
                            var pollOk = false
                            var restoreIssue = ""
                            val dieselNow = SystemClock.elapsedRealtime()
                            if (dieselNow >= nextDieselAt) {
                                polled = true
                                nextDieselAt = dieselNow + LiveDiesel.INTERVAL_MS
                                val batchDiesel = try {
                                    LiveDiesel.poll(query)
                                } catch (e: LiveDiesel.RestoreException) {
                                    restoreIssue = e.message ?: "Ripristino non confermato"
                                    e.batch
                                }
                                pollOk = batchDiesel.restoreOk
                                fresh = batchDiesel.freshValues
                                val timedDiesel = dieselTimed.toMutableMap()
                                val issues = dieselIssues.toMutableMap()
                                for (reading in batchDiesel.readings) {
                                    timedDiesel[reading.channel] = TimedValue.merge(
                                        timedDiesel[reading.channel], reading.value,
                                        reading.raw.ifEmpty { reading.issue }, SystemClock.elapsedRealtime()
                                    )
                                    if (reading.issue.isEmpty()) issues.remove(reading.channel)
                                    else issues[reading.channel] = reading.issue
                                }
                                dieselNext = timedDiesel.toMap()
                                dieselIssueNext = issues.toMap()
                            }
                            listOf<Any>(basic, timed.toMap(), advanced, details, dieselNext,
                                dieselIssueNext, fresh, polled, pollOk, restoreIssue, unreliableSignals.toSet(), refreshedAdapterVoltage ?: -1.0, atrvAttempted,
                                cycleSamples.toList(), responseTimes.toMap())
                        }
                        @Suppress("UNCHECKED_CAST")
                        values = batch[0] as Map<Int, Double>
                        @Suppress("UNCHECKED_CAST")
                        timedValues = batch[1] as Map<Int, TimedValue>
                        @Suppress("UNCHECKED_CAST")
                        signals = batch[2] as Map<String, Double>
                        @Suppress("UNCHECKED_CAST")
                        val unreliableSignals = batch[10] as Set<String>
                        val refreshedVoltage = batch[11] as Double
                        if (batch[12] as Boolean) adapterVoltageAt = SystemClock.elapsedRealtime()
                        if (refreshedVoltage >= 0.0) adapterVoltage = refreshedVoltage
                        val signalNow = SystemClock.elapsedRealtime()
                        signalTimed = signalTimed + signals.mapValues { (key, v) ->
                            TimedValue(v, signalNow, signalNow,
                                if (key in unreliableSignals) ValueQuality.INVALID else ValueQuality.FRESH)
                        }
                        @Suppress("UNCHECKED_CAST")
                        val cycleSamples = batch[13] as List<TimedSample>
                        @Suppress("UNCHECKED_CAST")
                        val responseTimes = batch[14] as Map<String, Long>
                        diagnosticSamples = (diagnosticSamples + cycleSamples).takeLast(12000)
                        val boostError = Diagnostics.sustainedError(diagnosticSamples, "0170_cmd_kpa", "0187_map_a_kpa", 20.0, minPedalPercent = 20.0)
                        val railError = Diagnostics.sustainedError(diagnosticSamples, "016D_cmd_kpa", "016D_act_kpa", 20000.0, minPedalPercent = 20.0)
                        val idleStats = Diagnostics.warmIdleStats(diagnosticSamples)
                        val dpfCurve = Diagnostics.dpfCurve(diagnosticSamples)
                        diagnosticSummary = buildString {
                            append("Turbo/MAP: ${boostError.interpolatedSamples} richieste reali confrontate con MAP interpolata, scarto medio ${boostError.meanError?.fmt(1) ?: "n/d"} kPa, peggiore ${boostError.worstError?.fmt(1) ?: "n/d"} kPa, sotto −20 kPa per max ${boostError.longestBelowThresholdMs} ms consecutivi. ")
                            append("Rail interpolato: scarto medio ${railError.meanError?.div(100)?.fmt(1) ?: "n/d"} bar, peggiore ${railError.worstError?.div(100)?.fmt(1) ?: "n/d"} bar, sotto −200 bar per max ${railError.longestBelowThresholdMs} ms. ")
                            idleStats["0166_maf_gps"]?.let { append("Minimo caldo MAF mediana ${it.median?.fmt(2)} g/s (p10 ${it.p10?.fmt(2)}, p90 ${it.p90?.fmt(2)}, n=${it.count}). ") }
                            if (dpfCurve.isNotEmpty()) append("Curva Δp DPF/MAF: " + dpfCurve.joinToString("; ") {
                                "${it.mafBinGps} g/s→${it.deltaMedianKpa.fmt(2)} kPa (n=${it.count}, EGT ${it.egtMedianC?.fmt(0) ?: "n/d"}°C)"
                            })
                        }
                        @Suppress("UNCHECKED_CAST")
                        detail = batch[3] as Map<Int, String>
                        @Suppress("UNCHECKED_CAST")
                        dieselTimed = batch[4] as Map<Diesel, TimedValue>
                        @Suppress("UNCHECKED_CAST")
                        dieselIssues = batch[5] as Map<Diesel, String>
                        @Suppress("UNCHECKED_CAST")
                        dieselFresh = batch[6] as Map<Diesel, Double>
                        dieselPollOk = batch[8] as Boolean
                        val now = SystemClock.elapsedRealtime()
                        AppSessionLog.log("decoded_snapshot", mapOf(
                            "source" to source, "cycle" to cycle,
                            "values" to values.mapKeys { Obd.command(it.key) },
                            "signals" to signals,
                            "diesel_fresh" to dieselFresh.mapKeys { it.key.name },
                            "diesel_issues" to dieselIssues.mapKeys { it.key.name },
                            "diesel_poll_ok" to dieselPollOk,
                            "period_ms" to period, "adapter_voltage" to adapterVoltage,
                            "adapter_voltage_age_ms" to if (adapterVoltageAt > 0) now - adapterVoltageAt else null,
                            "quality" to timedValues.mapKeys { Obd.command(it.key) }.mapValues { it.value.effectiveQuality(now).name },
                            "age_ms" to timedValues.mapKeys { Obd.command(it.key) }.mapValues { it.value.ageMs(now) },
                            "signal_quality" to signalTimed.mapValues { it.value.effectiveQuality(now).name },
                            "signal_age_ms" to signalTimed.mapValues { it.value.ageMs(now) },
                            "unreliable_signals" to unreliableSignals.toList(),
                            "profile" to profileName,
                            "response_elapsed_ms" to responseTimes,
                            "diagnostic_summary" to diagnosticSummary,
                            "gear_actual_01a4" to signals["01A4_gear_actual"],
                            "gear_estimate" to gearEstimator.estimate(values[0x0C], values[0x0D], values[0x49]).let {
                                mapOf("gear" to it.gear, "label" to it.label,
                                    "confidence_percent" to it.confidencePercent,
                                    "rpm_per_kmh" to it.rpmPerKmh, "source" to it.source)
                            },
                            "consumption_session" to mapOf(
                                "distance_km" to sessionConsumption.current().distanceKm,
                                "litres_used_estimate" to sessionConsumption.current().litresUsed,
                                "average_l_100km_estimate" to sessionConsumption.current().averageConsumptionL100)
                        ))
                        observations = stats.toMap()
                        benchmark = measured
                        dieselFreshTick = if (batch[7] as Boolean) now else 0L
                        val restoreIssue = batch[9] as String
                        if (restoreIssue.isNotEmpty()) throw IllegalStateException(restoreIssue)
                        if (tick != 0L) period = now - tick
                        tick = now
                        delay(if (elm == null) plan.delayMs.coerceAtLeast(if (coreOnly) 50L else if (fast) 100L else 1000L) else plan.delayMs)
                    }
                } catch (e: Exception) {
                    if (isActive) {
                        AppSessionLog.log("live_error", mapOf("error" to (e.message ?: "Connessione interrotta")))
                        stop(e.message ?: "Connessione interrotta")
                    }
                } finally { elm?.close() }
            }
            session?.start()
        }
        fun armAcceleration() {
            if (source.isEmpty()) {
                accelerationMessage = "Collega OBD in Core rapido o avvia SIM prima di armare."
                return
            }
            val config = accelerationConfig()
            val error = accelerationEngine.arm(config, SystemClock.elapsedRealtime(), timedValues[0x0D]?.value)
            if (error != null) {
                accelerationMessage = error
                accelerationRefresh++
                return
            }
            lastAccelerationSampleAt = 0L
            savedAccelerationReportId = ""
            accelerationMessage = if (source == "SIM")
                "SIM armato: partenza simulata tra circa 2 s; report automatico al traguardo."
            else if (coreOnly) "Armato in Core rapido. Nessuna interazione in movimento."
            else "Armato con profilo ${accelerationProfileLabel()}: qualità inferiore a Core rapido; nessuna interazione in movimento."
            if (source == "SIM") accelerationSimulator?.startAccelerationDemo()
            AppSessionLog.log("acceleration_armed", mapOf(
                "range" to config.label, "start_kmh" to config.startKmh,
                "final_kmh" to config.finalKmh, "source" to source,
                "profile" to accelerationProfileLabel(),
                "safety" to "closed_legal_area_passenger_no_interaction"))
            accelerationRefresh++
        }
        fun cancelAcceleration() {
            accelerationEngine.cancel(SystemClock.elapsedRealtime())
            accelerationSimulator?.stopAccelerationDemo()
            accelerationMessage = "Test annullato. Riarma solo da fermo o da passeggero in area chiusa/legale."
            AppSessionLog.log("acceleration_cancelled", mapOf(
                "range" to accelerationEngine.config.label, "source" to source,
                "profile" to accelerationProfileLabel()))
            accelerationRefresh++
        }
        fun repeatAcceleration() {
            accelerationEngine.reset()
            accelerationMessage = ""
            accelerationRefresh++
            armAcceleration()
        }
        fun useCoreForAcceleration() {
            if (session == null) {
                focus = true
                coreOnly = true
                accelerationMessage = "Core rapido impostato per la prossima connessione OBD/SIM."
                AppSessionLog.log("live_profile_changed", mapOf(
                    "profile" to "diagnostic_core", "reason" to "acceleration_tab_offline"))
            } else {
                accelerationMessage = "Per Core rapido disconnetti e ricollega da fermo: nessun cambio profilo in movimento."
            }
            accelerationRefresh++
        }
        fun currentGuideState(): GuideState {
            val logger = AppSessionLog.current()
            return GuideState(
                connected = source.isNotEmpty() || sessionScans.isNotEmpty(),
                ecuDone = sessionScans.map { it.kind.name }.toSet(),
                dtcDone = guideDtcDone,
                liveStopped = source.isNotEmpty() && (values[0x0D] ?: -1.0) == 0.0,
                tripRecorded = guideTripRecorded || guideTripActive,
                baselineSaved = guideBaselineSaved,
                exportedWithoutNewData = logger != null && !logger.hasNewDataSinceExport()
            )
        }
        fun requestExport(force: Boolean = false, target: String = "current") {
            pendingExportTarget = target
            logConsumption("before_export")
            if (target == "current" || target == "memory") AppSessionLog.prepareBaselineForCurrent()
            val logger = AppSessionLog.current()
            val memory = AppSessionLog.memoryFallback()
            val duplicate = when (target) {
                "previous" -> {
                    val previous = AppSessionLog.openPrevious()
                    val dup = previous != null && !previous.hasNewDataSinceExport()
                    previous?.close(); dup
                }
                "memory" -> memory != null && !memory.hasNewDataSinceExport()
                else -> logger != null && !logger.hasNewDataSinceExport()
            }
            if (!force && duplicate) {
                duplicateExportWarning = true
                AppSessionLog.log("export_duplicate_warning", mapOf("target" to target))
                return
            }
            if (!force && target != "previous") {
                val procedure = GuideProcedure.valueOf(guideProcedureName)
                val missing = GuideLogic.missingBeforeExport(procedure, currentGuideState())
                if (!guideProcedureChosen || missing.isNotEmpty()) {
                    incompleteExportWarning = true
                    AppSessionLog.log("export_incomplete_procedure_warning", mapOf(
                        "target" to target, "procedure" to procedure.name,
                        "procedure_chosen" to guideProcedureChosen, "missing" to missing))
                    return
                }
            }
            when {
                target == "previous" && AppSessionLog.previousDirectory() != null -> {
                    pendingSessionExport = "previous"
                    AppSessionLog.log("export_all_button", mapOf("target" to "previous", "forced" to force))
                    allExporter.launch("SkyD-Sessione-precedente.zip")
                }
                target == "memory" && memory != null -> {
                    pendingSessionExport = "memory"
                    AppSessionLog.log("export_all_button", mapOf("target" to "memory", "forced" to force))
                    allExporter.launch(SessionLogger.exportFileName(memory.startedUtcMs))
                }
                logger != null -> {
                    pendingSessionExport = "current"
                    AppSessionLog.log("export_all_button", mapOf("target" to "current", "forced" to force))
                    allExporter.launch(SessionLogger.exportFileName(logger.startedUtcMs))
                }
                memory != null -> {
                    pendingSessionExport = "memory"
                    AppSessionLog.log("export_all_button", mapOf("target" to "memory", "forced" to force))
                    allExporter.launch(SessionLogger.exportFileName(memory.startedUtcMs))
                }
                else -> showLogDetails = true
            }
        }
        @Composable
        fun ExportDialogs() {
        if (incompleteExportWarning) {
            val procedure = GuideProcedure.valueOf(guideProcedureName)
            val missing = GuideLogic.missingBeforeExport(procedure, currentGuideState())
            AlertDialog(
                onDismissRequest = { incompleteExportWarning = false },
                title = { Text("Procedura non completa") },
                text = { Text(buildString {
                    if (!guideProcedureChosen) appendLine("Non hai scelto esplicitamente la procedura A, B o C.")
                    if (missing.isNotEmpty()) {
                        appendLine("Mancano prima dell’unico ZIP finale:")
                        missing.forEach { appendLine("• $it") }
                    }
                    appendLine()
                    append("La baseline selezionata/ultima salvata (o il riferimento iniziale) sarà comunque allegata automaticamente. Se esporti ora, invia solo questo ZIP e dichiara che la procedura è incompleta.")
                }) },
                confirmButton = {
                    Button(onClick = { incompleteExportWarning = false; tab = 6 }) { Text("Continua procedura") }
                },
                dismissButton = {
                    Row {
                        TextButton(onClick = { incompleteExportWarning = false }) { Text("Annulla") }
                        TextButton(onClick = {
                            incompleteExportWarning = false
                            requestExport(force = true, target = pendingExportTarget)
                        }) { Text("Esporta comunque") }
                    }
                }
            )
        }
        if (duplicateExportWarning) {
            AlertDialog(
                onDismissRequest = { duplicateExportWarning = false },
                title = { Text("ZIP già esportato") },
                text = { Text("Non risultano nuovi dati rilevanti dall'ultimo export. Un altro ZIP sarebbe quasi identico. Vuoi esportarlo comunque?") },
                confirmButton = {
                    Button(onClick = { duplicateExportWarning = false; requestExport(force = true, target = pendingExportTarget) }) { Text("Esporta comunque") }
                },
                dismissButton = {
                    TextButton(onClick = { duplicateExportWarning = false }) { Text("Annulla") }
                }
            )
        }
        }


        val latestTripValues by rememberUpdatedState(values)
        val latestTripSignals by rememberUpdatedState(signals)
        val latestTripSource by rememberUpdatedState(source)
        val latestTripTick by rememberUpdatedState(tick)
        val latestTripStamp by rememberUpdatedState(sessionStamp)
        val latestTripFocus by rememberUpdatedState(focus)
        val latestDieselFresh by rememberUpdatedState(dieselFresh)
        val latestDieselFreshTick by rememberUpdatedState(dieselFreshTick)
        val latestDieselPollOk by rememberUpdatedState(dieselPollOk)
        // Movable content preserves recording state when Sport/Consumi enter/leave fullscreen.
        val tripsContent = remember {
            movableContentOf<Boolean, Boolean> { visible, compact ->
                Trips(latestTripValues, latestTripSignals, latestTripSource, latestTripTick,
                    latestTripStamp, latestTripFocus, visible, latestDieselFresh,
                    latestDieselFreshTick, latestDieselPollOk, compactControl = compact,
                    onTripState = { active, recorded ->
                        guideTripActive = active
                        if (recorded) guideTripRecorded = true
                    })
            }
        }
        LaunchedEffect(tab) {
            if (tab == 10 && session == null && !coreOnly) {
                focus = true
                coreOnly = true
                accelerationMessage = "Core rapido impostato automaticamente per Accelerazioni (sei offline)."
                AppSessionLog.log("live_profile_changed", mapOf(
                    "profile" to "diagnostic_core", "reason" to "acceleration_tab_offline_auto"))
            }
        }
        DisposableEffect(tab) {
            val immersive = tab == 7 || tab == 8 || tab == 9 || tab == 10
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                window.insetsController?.let { controller ->
                    if (immersive) {
                        controller.systemBarsBehavior =
                            WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                        controller.hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
                    } else {
                        controller.show(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
                    }
                }
            } else {
                @Suppress("DEPRECATION")
                window.decorView.systemUiVisibility = if (immersive) {
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_FULLSCREEN or
                        View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                        View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                } else View.SYSTEM_UI_FLAG_VISIBLE
            }
            AppSessionLog.log("fullscreen_panel", mapOf("tab" to tab, "immersive" to immersive))
            onDispose {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    window.insetsController?.show(
                        WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
                } else {
                    @Suppress("DEPRECATION")
                    window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_VISIBLE
                }
            }
        }
        if (tab == 7 || tab == 8 || tab == 9 || tab == 10) {
            // Keep Trips composed (invisible) so an armed/active recording continues in fullscreen.
            tripsContent(false, false)
            Column(Modifier.fillMaxSize().safeDrawingPadding().padding(4.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)) {
                // Compact weighted bar: every destination/status/export stays visible
                // at HONOR portrait width; no FilterChip minimum widths or overflow.
                Row(Modifier.fillMaxWidth().height(34.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    val navItems = listOf(
                        Triple("‹", -1, 0.55f), Triple("Sport", 7, 1f),
                        Triple("Cons.", 8, 1f), Triple("Grafici", 9, 1.15f),
                        Triple("Accel.", 10, 1f)
                    )
                    navItems.forEach { (label, destination, weight) ->
                        val selected = tab == destination
                        Surface(
                            modifier = Modifier.weight(weight).fillMaxHeight()
                                .clickable { tab = if (destination < 0) 0 else destination },
                            shape = RoundedCornerShape(17.dp),
                            color = if (selected) Color(0xFF35505E) else Color.Transparent,
                            border = androidx.compose.foundation.BorderStroke(1.dp,
                                if (selected) Color(0xFF67E6CE) else Color(0xFF5B7180))
                        ) {
                            Box(Modifier.fillMaxSize().padding(horizontal = 2.dp),
                                contentAlignment = Alignment.Center) {
                                Text(label, color = if (selected) Color.White else Color(0xFFB9CBD6),
                                    fontSize = 11.sp, lineHeight = 12.sp,
                                    fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                                    maxLines = 1, softWrap = false)
                            }
                        }
                    }
                    Text(when {
                        source == "SIM" -> "SIM"
                        source == "OBD" -> "OBD·" + when { coreOnly -> "Core"; focus -> "Diag."; else -> "Full" }
                        else -> "Offline"
                    }, color = muted, fontSize = 10.sp, lineHeight = 11.sp,
                        fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                        modifier = Modifier.weight(0.85f), maxLines = 1, softWrap = false)
                    Button(onClick = { requestExport() },
                        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 1.dp),
                        modifier = Modifier.weight(0.62f).fillMaxHeight()) {
                        Text("⇪", fontSize = 15.sp, lineHeight = 16.sp,
                            fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
                    }
                }
                Box(Modifier.fillMaxWidth().weight(1f)) {
                    if (tab == 7) {
                        val nowMs = SystemClock.elapsedRealtime()
                        val actualTimed = signalTimed["01A4_gear_actual"]
                        val actualFresh = actualTimed?.value != null &&
                            (actualTimed.ageMs(nowMs) ?: Long.MAX_VALUE) <= 20_000 &&
                            actualTimed.effectiveQuality(nowMs) != ValueQuality.INVALID
                        SportPanel(timedValues, signalTimed, dieselTimed, adapterVoltage,
                            gearEstimator.estimate(timedValues[0x0C]?.value, timedValues[0x0D]?.value,
                                timedValues[0x49]?.value),
                            actualTimed?.value?.toInt(), actualFresh,
                            ConsumptionMath.instantL100(lastFlowLph, timedValues[0x0D]?.value),
                            powerEstimate, powerPeakSessionKw)
                    } else if (tab == 8) {
                        val baselineStore = remember { BaselineStore(File(noBackupFilesDir, "baselines")) }
                        val baseline = remember(consumptionVersion) {
                            val all = baselineStore.list()
                            all.firstOrNull { it.id == baselineStore.selectedId() } ?: all.firstOrNull()
                                ?: BaselineSnapshot.initial141()
                        }
                        ConsumptionPanel(
                            session = sessionConsumption.current(),
                            trip = tripConsumption.current(),
                            refuel = refuelConsumption.current(),
                            previousTrip = previousTrip,
                            baselineAverageL100 = baseline.metrics["trip_fuel_l_100km_estimate"],
                            baselineLabel = baseline.label,
                            instantL100 = ConsumptionMath.instantL100(lastFlowLph, timedValues[0x0D]?.value),
                            flowLph = lastFlowLph, flowSource = lastFlowSource,
                            fuelLevelPercent = lastFuelLevel,
                            pricePerLitre = fuelPrice, tankCapacityLitres = tankCapacity,
                            dpfDistanceKm = dieselTimed[Diesel.DISTANCE]?.value,
                            dpfRegenCount = dieselTimed[Diesel.COUNT]?.value,
                            onPriceChanged = { value ->
                                fuelPrice = value
                                consumptionPrefs.edit().putFloat("price", value?.toFloat() ?: -1f).apply()
                                AppSessionLog.log("fuel_price_changed", mapOf("price_per_litre" to value))
                            },
                            onCapacityChanged = { value ->
                                tankCapacity = value
                                consumptionPrefs.edit().putFloat("capacity", value.toFloat()).apply()
                                AppSessionLog.log("tank_capacity_changed", mapOf("capacity_litres" to value))
                            },
                            onResetSession = {
                                logConsumption("before_session_reset"); sessionConsumption.reset(); consumptionVersion++
                            },
                            onResetTrip = {
                                logConsumption("before_trip_reset")
                                previousTrip = tripConsumption.current()
                                tripConsumption.reset(); powerTracker.resetTripPeak(); powerPeakTripKw = null; persistConsumption()
                            },
                            onResetRefuel = {
                                logConsumption("before_refuel_reset"); refuelConsumption.reset(); persistConsumption()
                            },
                            power = powerEstimate,
                            peakSessionKw = powerPeakSessionKw,
                            peakTripKw = powerPeakTripKw,
                            vehicleMassKg = vehicleMassKg,
                            powerCalibration = powerCalibration,
                            onPowerSettingsChanged = { mass, calibration ->
                                vehicleMassKg = mass; powerCalibration = calibration
                                consumptionPrefs.edit()
                                    .putFloat("vehicle_mass_kg", mass.toFloat())
                                    .putFloat("power_calibration", calibration.toFloat()).apply()
                                AppSessionLog.log("power_settings_changed", mapOf(
                                    "vehicle_mass_kg" to mass, "calibration_factor" to calibration))
                            }
                        )
                    } else if (tab == 9) {
                        ChartsPanel(chartSamples, chartMarkers, powerEstimate,
                            powerPeakSessionKw, powerPeakTripKw) {
                            val at = chartSamples.lastOrNull()?.elapsedMs ?: SystemClock.elapsedRealtime()
                            chartMarkers = (chartMarkers + ChartMarker(at, "evento")).takeLast(200)
                            AppSessionLog.log("symptom_marker", mapOf(
                                "source" to "charts_panel", "chart_elapsed_ms" to at,
                                "note" to "preventive_generic_marker"))
                        }
                    } else {
                        val nowMs = SystemClock.elapsedRealtime()
                        val actualTimed = signalTimed["01A4_gear_actual"]
                        val actualFresh = actualTimed?.value != null &&
                            (actualTimed.ageMs(nowMs) ?: Long.MAX_VALUE) <= 20_000 &&
                            actualTimed.effectiveQuality(nowMs) != ValueQuality.INVALID
                        val estimate = gearEstimator.estimate(timedValues[0x0C]?.value,
                            timedValues[0x0D]?.value, timedValues[0x49]?.value)
                        AccelerationPanel(
                            config = accelerationConfig(),
                            onConfig = { config ->
                                accelerationStartKmh = config.startKmh
                                accelerationFinalKmh = config.finalKmh
                                accelerationMessage = ""
                            },
                            engine = accelerationEngine,
                            refresh = accelerationRefresh,
                            currentSpeedKmh = timedValues[0x0D]?.value,
                            currentRpm = timedValues[0x0C]?.value,
                            currentGear = if (actualFresh) actualTimed?.value?.toInt() else estimate.gear,
                            currentGearSource = if (actualFresh) "letta da 01A4"
                                else estimate.source,
                            currentPowerKw = powerEstimate?.engineKw,
                            currentPowerCv = powerEstimate?.engineCv,
                            currentTorqueNm = powerEstimate?.torqueNm,
                            sourceLabel = when (source) {
                                "SIM" -> "SIM simulatore"
                                "OBD" -> "OBD veicolo"
                                else -> "Offline"
                            },
                            profileLabel = accelerationProfileLabel(),
                            connected = source.isNotEmpty(),
                            coreActiveOrNext = coreOnly,
                            message = accelerationMessage,
                            history = accelerationHistory,
                            onArm = { armAcceleration() },
                            onCancel = { cancelAcceleration() },
                            onRepeat = { repeatAcceleration() },
                            onUseCoreNext = { useCoreForAcceleration() }
                        )
                    }
                }
            }
            ExportDialogs()
            return
        }
        Column(Modifier.safeDrawingPadding().padding(horizontal = 10.dp)) {
            val sessionLogger = AppSessionLog.current()
            val memoryLogger = if (sessionLogger == null) AppSessionLog.memoryFallback() else null
            Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Sky-D Cockpit v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleLarge,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, maxLines = 1)
                    Text(when {
                        sessionLogger != null -> "Log attivo · ${sessionLogger.durationMs() / 60000}:${((sessionLogger.durationMs() / 1000) % 60).toString().padStart(2, '0')} · codice ${BuildConfig.VERSION_CODE}"
                        memoryLogger != null -> "Log in memoria · codice ${BuildConfig.VERSION_CODE}"
                        else -> "Log non disponibile · codice ${BuildConfig.VERSION_CODE}"
                    }, color = muted, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                }
                Button(onClick = { requestExport() }, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) { Text("⇪ Esporta") }
                OutlinedButton(onClick = { showLogDetails = !showLogDetails },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)) {
                    Text(if (showLogDetails) "Log ▴" else "Log ▾")
                }
            }
            if (sessionExportMessage.isNotEmpty()) Text(sessionExportMessage, color = muted,
                style = MaterialTheme.typography.labelSmall, maxLines = 2)
            run {
                val procedure = GuideProcedure.valueOf(guideProcedureName)
                val missing = GuideLogic.missingBeforeExport(procedure, currentGuideState())
                Text(when {
                    !guideProcedureChosen -> "Guida: scegli A/B/C in Guida · alla fine un solo ZIP"
                    missing.isEmpty() -> "Procedura ${procedure.title}: pronta · esporta un solo ZIP finale"
                    else -> "Procedura ${procedure.title}: mancano ${missing.size} passaggi · prossimo: ${missing.first()}"
                }, color = if (guideProcedureChosen && missing.isEmpty()) aqua else amber,
                    style = MaterialTheme.typography.labelSmall, maxLines = 2)
            }
            if (showLogDetails) {
                if (sessionLogger != null) {
                    val summary = remember(sessionLogTick) { sessionLogger.summary() }
                    val durationSec = sessionLogger.durationMs() / 1000
                    LabCard {
                        Text("Dettagli log sessione", style = MaterialTheme.typography.titleMedium)
                        Text("Build ${BuildConfig.BUILD_NUMBER} · ${BuildConfig.COMMIT} · codice ${BuildConfig.VERSION_CODE}",
                            color = muted, style = MaterialTheme.typography.bodySmall)
                        Text("Durata ${durationSec / 60}:${(durationSec % 60).toString().padStart(2, '0')} · ${summary.eventCount} eventi · ${summary.bytes / 1024} KB · ${AppSessionLog.sessionCount()} sessioni (${AppSessionLog.totalBytes() / 1024} KB)",
                            color = muted, style = MaterialTheme.typography.bodySmall)
                        Button(onClick = { requestExport(target = "current") },
                            modifier = Modifier.fillMaxWidth()) { Text("Esporta tutto per Giacomina") }
                        if (AppSessionLog.previousDirectory() != null) {
                            OutlinedButton(onClick = { requestExport(target = "previous") },
                                modifier = Modifier.fillMaxWidth()) { Text("Esporta ultima sessione precedente") }
                        }
                        TextButton(onClick = {
                            val deleted = AppSessionLog.deleteOld()
                            sessionExportMessage = if (deleted > 0) "Eliminate $deleted sessioni vecchie" else "Nessuna sessione vecchia da eliminare"
                        }) { Text("Cancella log vecchi") }
                        Text("ZIP con eventi, RAW, viaggio a segmenti + tratti snapshot mancanti, ECU e baseline automatica (selezionata/ultima/riferimento iniziale). Niente GPS/VIN/MAC completo; il RAW contiene dati del veicolo.",
                            color = muted, style = MaterialTheme.typography.bodySmall)
                    }
                } else {
                    LabCard {
                        Text("Log su file non disponibile", style = MaterialTheme.typography.titleMedium)
                        Text("L'app resta utilizzabile. Errore: ${AppSessionLog.startupError ?: "sconosciuto"}",
                            color = muted, style = MaterialTheme.typography.bodySmall)
                        if (memoryLogger != null) {
                            Text("Fallback in memoria: ${memoryLogger.eventCount()} eventi · ${memoryLogger.durationMs() / 1000} s",
                                color = muted, style = MaterialTheme.typography.bodySmall)
                            Button(onClick = { requestExport(target = "memory") },
                                modifier = Modifier.fillMaxWidth()) { Text("Esporta log in memoria") }
                        }
                    }
                }
            }
            Text(when (source) {
                "SIM" -> "SIMULAZIONE • dati sintetici"
                "OBD" -> "OBD  ·  sola lettura"
                else -> "CX-3   /   1.8 SKYACTIV-D   /   2018"
            }, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium, maxLines = 1)
            if (session != null) Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text((when { coreOnly -> "Core rapido"; focus -> "Diagnostico rapido"; else -> "Completo" }) + (if (period > 0) "  ·  $period ms/ciclo" else ""),
                    Modifier.weight(1f), color = muted, style = MaterialTheme.typography.labelMedium)
                TextButton(onClick = { AppSessionLog.log("disconnect_button"); stop("Disconnesso") }) { Text("Disconnetti") }
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(6 to "Guida", 0 to "Live", 7 to "Sport", 8 to "Consumi", 9 to "Grafici", 10 to "Accelerazioni", 5 to "ECU", 1 to "Motore", 2 to "Viaggi", 3 to "Diagnosi", 4 to "PID").forEach { (i, name) ->
                    FilterChip(selected = tab == i, onClick = { AppSessionLog.log("tab_changed", mapOf("from" to tab, "to" to i, "name" to name)); tab = i }, label = { Text(name) })
                }
            }
            val scroll = rememberScrollState()
            LaunchedEffect(tab) { scroll.scrollTo(0) }
            Column(Modifier.fillMaxWidth().verticalScroll(scroll).padding(vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)) {
                if (tab == 0 || (session == null && tab in listOf(1, 4))) {
                    Text(status)
                }
                if (session == null && tab == 0) {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        FilterChip(selected = !focus && !coreOnly, onClick = { focus = false; coreOnly = false; AppSessionLog.log("live_profile_changed", mapOf("profile" to "full")) }, label = { Text("Completo") })
                        FilterChip(selected = focus && !coreOnly, onClick = { focus = true; coreOnly = false; AppSessionLog.log("live_profile_changed", mapOf("profile" to "diagnostic_fast")) }, label = { Text("Diagnostico rapido") })
                        FilterChip(selected = coreOnly, onClick = { focus = true; coreOnly = true; AppSessionLog.log("live_profile_changed", mapOf("profile" to "diagnostic_core")) }, label = { Text("Core rapido") })
                        Button(onClick = {
                            AppSessionLog.log("bluetooth_button", mapOf("permission" to Elm.hasPermission(this@MainActivity)))
                            if (Elm.hasPermission(this@MainActivity)) refresh()
                            else permission.launch(Manifest.permission.BLUETOOTH_CONNECT)
                        }, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)) { Text("Bluetooth") }
                        OutlinedButton(onClick = { start(null) },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)) { Text("Simulatore") }
                    }
                    Text(when {
                        coreOnly -> "Core rapido in marcia: solo 0170→0187→016D→010C→0149→010D, refrigerante ogni 10 cicli, niente PID rotanti; DPF Mazda ogni 20 s resta attivo."
                        focus -> "Diagnostico rapido: 0170→0187→016D→010C→0149→010D→0105 ogni ciclo; altri PID a rotazione ridotta."
                        else -> "Completo: tutti i canali decodificabili, uno extra a rotazione."
                    },
                        color = muted, style = MaterialTheme.typography.labelSmall)
                    devices.forEach { (name, device) ->
                        TextButton(onClick = { start(device) }) { Text(name) }
                    }
                }
                if (tab == 5) {
                    if (session == null) WorkshopPanel { scan ->
                        sessionScans = (sessionScans + scan).takeLast(12)
                        if (scan.rows.any { it.step.request == Inspection.DTC && it.reply.faults() != null }) guideDtcDone = true
                    }
                    else Text("Termina il viaggio e disconnetti Live per accedere alle letture ECU.")
                }
                if (tab == 6) {
                    val metrics = linkedMapOf<String, Double>()
                    values.forEach { (id, value) -> metrics[Obd.command(id)] = value }
                    signals.forEach { (key, value) -> metrics[key] = value }
                    signals["018B_regen_trigger_pct"]?.let { metrics["dpf_trigger_percent"] = it }
                    signals["018B_regen_trigger_raw_byte"]?.let { metrics["dpf_trigger_raw_byte"] = it }
                    val idle = Diagnostics.warmIdleStats(diagnosticSamples)
                    idle["010C"]?.median?.let { metrics["idle_rpm_median"] = it }
                    idle["0166_maf_gps"]?.let { st ->
                        st.median?.let { metrics["idle_maf_median_gps"] = it }
                        st.p10?.let { metrics["idle_maf_p10_gps"] = it }
                        st.p90?.let { metrics["idle_maf_p90_gps"] = it }
                    }
                    idle["016D_act_kpa"]?.median?.let { metrics["idle_rail_median_kpa"] = it }
                    idle["0187_map_a_kpa"]?.median?.let { metrics["idle_map_median_kpa"] = it }
                    idle["0169_act_pct"]?.median?.let { metrics["idle_egr_a_median_pct"] = it }
                    idle["0171_act_pct"]?.median?.let { metrics["idle_vgt_median_pct"] = it }
                    Diagnostics.dpfCurve(diagnosticSamples).forEach { point ->
                        metrics["dpf_delta_median_maf_${point.mafBinGps}_kpa"] = point.deltaMedianKpa
                    }
                    dieselTimed.forEach { (channel, timed) -> timed.value?.let { metrics["diesel_" + channel.name.lowercase()] = it } }
                    dieselTimed[Diesel.ODO]?.value?.let { metrics["pcm_odometer_km"] = it }
                    dieselTimed[Diesel.PM]?.value?.let { metrics["dpf_pm_acc_g_l"] = it }
                    dieselTimed[Diesel.PM_GEN]?.value?.let { metrics["dpf_pm_gen_g_l"] = it }
                    dieselTimed[Diesel.COUNT]?.value?.let { metrics["dpf_regen_count"] = it }
                    dieselTimed[Diesel.DISTANCE]?.value?.let { metrics["dpf_distance_since_regen_km"] = it }
                    sessionScans.lastOrNull()?.let { scan ->
                        scan.measure(Diesel.ODO).value?.let { metrics["pcm_odometer_km"] = it }
                        scan.measure(Diesel.PM).value?.let { metrics["dpf_pm_acc_g_l"] = it }
                        scan.measure(Diesel.PM_GEN).value?.let { metrics["dpf_pm_gen_g_l"] = it }
                        scan.measure(Diesel.COUNT).value?.let { metrics["dpf_regen_count"] = it }
                        scan.measure(Diesel.DISTANCE).value?.let { metrics["dpf_distance_since_regen_km"] = it }
                    }
                    val logger = AppSessionLog.current()
                    HealthPanel(
                        guideState = currentGuideState(),
                        currentMetrics = metrics,
                        scans = sessionScans,
                        source = source.ifBlank { sessionScans.lastOrNull()?.origin.orEmpty() },
                        exportFileName = logger?.let { SessionLogger.exportFileName(it.startedUtcMs) } ?: "SkyD-Sessione.zip",
                        onGoTab = { tab = it },
                        onExport = { requestExport() },
                        onBaselineSaved = { guideBaselineSaved = true }, diagnosticSummary = diagnosticSummary,
                        procedure = GuideProcedure.valueOf(guideProcedureName),
                        procedureChosen = guideProcedureChosen,
                        onProcedureChanged = { guideProcedureName = it.name; guideProcedureChosen = true }
                    )
                }
                if (tab == 7) {
                    val nowMs = SystemClock.elapsedRealtime()
                    val actualTimed = signalTimed["01A4_gear_actual"]
                    val actualFresh = actualTimed?.value != null &&
                        (actualTimed.ageMs(nowMs) ?: Long.MAX_VALUE) <= 20_000 &&
                        actualTimed.effectiveQuality(nowMs) != ValueQuality.INVALID
                    SportPanel(timedValues, signalTimed, dieselTimed, adapterVoltage,
                        gearEstimator.estimate(timedValues[0x0C]?.value, timedValues[0x0D]?.value,
                            timedValues[0x49]?.value),
                        actualTimed?.value?.toInt(), actualFresh,
                        ConsumptionMath.instantL100(lastFlowLph, timedValues[0x0D]?.value),
                        powerEstimate, powerPeakSessionKw)
                    if (source.isEmpty()) Text("Collegati in Live o avvia il simulatore per alimentare il quadro Sport.", color = amber)
                }
                if (tab == 8) {
                    val baselineStore = remember { BaselineStore(File(noBackupFilesDir, "baselines")) }
                    val baseline = remember(consumptionVersion) {
                        val all = baselineStore.list()
                        all.firstOrNull { it.id == baselineStore.selectedId() } ?: all.firstOrNull()
                            ?: BaselineSnapshot.initial141()
                    }
                    ConsumptionPanel(
                        session = sessionConsumption.current(),
                        trip = tripConsumption.current(),
                        refuel = refuelConsumption.current(),
                        previousTrip = previousTrip,
                        baselineAverageL100 = baseline.metrics["trip_fuel_l_100km_estimate"],
                        baselineLabel = baseline.label,
                        instantL100 = ConsumptionMath.instantL100(lastFlowLph, timedValues[0x0D]?.value),
                        flowLph = lastFlowLph, flowSource = lastFlowSource,
                        fuelLevelPercent = lastFuelLevel,
                        pricePerLitre = fuelPrice, tankCapacityLitres = tankCapacity,
                        dpfDistanceKm = dieselTimed[Diesel.DISTANCE]?.value,
                        dpfRegenCount = dieselTimed[Diesel.COUNT]?.value,
                        onPriceChanged = { value ->
                            fuelPrice = value
                            consumptionPrefs.edit().putFloat("price", value?.toFloat() ?: -1f).apply()
                            AppSessionLog.log("fuel_price_changed", mapOf("price_per_litre" to value))
                        },
                        onCapacityChanged = { value ->
                            tankCapacity = value
                            consumptionPrefs.edit().putFloat("capacity", value.toFloat()).apply()
                            AppSessionLog.log("tank_capacity_changed", mapOf("capacity_litres" to value))
                        },
                        onResetSession = {
                            logConsumption("before_session_reset"); sessionConsumption.reset(); consumptionVersion++
                        },
                        onResetTrip = {
                            logConsumption("before_trip_reset")
                            previousTrip = tripConsumption.current()
                            tripConsumption.reset(); powerTracker.resetTripPeak(); powerPeakTripKw = null; persistConsumption()
                        },
                        onResetRefuel = {
                            logConsumption("before_refuel_reset"); refuelConsumption.reset(); persistConsumption()
                        },
                        power = powerEstimate,
                        peakSessionKw = powerPeakSessionKw,
                        peakTripKw = powerPeakTripKw,
                        vehicleMassKg = vehicleMassKg,
                        powerCalibration = powerCalibration,
                        onPowerSettingsChanged = { mass, calibration ->
                            vehicleMassKg = mass; powerCalibration = calibration
                            consumptionPrefs.edit()
                                .putFloat("vehicle_mass_kg", mass.toFloat())
                                .putFloat("power_calibration", calibration.toFloat()).apply()
                            AppSessionLog.log("power_settings_changed", mapOf(
                                "vehicle_mass_kg" to mass, "calibration_factor" to calibration))
                        }
                    )
                }
                tripsContent(tab == 2, tab == 0 && source.isNotEmpty())
                if (tab == 0 && supported.isNotEmpty()) Dashboard(timedValues, supported, focus, source, period, benchmark, adapterVoltage, dieselTimed, dieselIssues, signalTimed, detail)
                if (session == null && (tab == 1 || tab == 4)) Text("Seleziona Bluetooth o Simulatore in Live.")
                if (tab == 1 && supported.isNotEmpty()) EnginePanel(supported, values, signals, detail, focus)
                if (tab == 4 && supported.isNotEmpty()) {
                    val filtered = PidCatalog.filter(supported, category)
                    Box {
                        OutlinedButton(onClick = { categoryMenu = true }) { Text("$category • ${filtered.size}/${supported.size}") }
                        DropdownMenu(expanded = categoryMenu, onDismissRequest = { categoryMenu = false }) {
                            PidCatalog.categories(supported).forEach { item ->
                                DropdownMenuItem(text = { Text(item) }, onClick = { category = item; categoryMenu = false; AppSessionLog.log("pid_category_changed", mapOf("category" to item)) })
                            }
                        }
                    }
                    for (id in filtered) {
                        val o = observations[id]
                        val info = PidCatalog.info(id)
                        Text("PID %02X".format(id) + " • " + info.name)
                        Text(info.category, style = MaterialTheme.typography.labelSmall)
                        val metric = Obd.metrics[id]
                        val value = values[id]
                        Text(when {
                            id in detail -> detail.getValue(id)
                            id in Powertrain.rawOnly -> detail[id] ?: "RAW · layout non decodificato"
                            id in Powertrain.groups -> detail[id] ?: "Canali raggruppati in dashboard/Motore"
                            metric == null -> "RAW • decoder non disponibile"
                            value == null -> "Nessun dato in questo ciclo"
                            else -> "${value.fmt(2)} ${metric.second}"
                        }, style = MaterialTheme.typography.bodyMedium)
                        Text(o?.let { "${it.status} • ${it.replies}/${it.attempts} risposte • ${it.latencyMs} ms\n${it.raw}" } ?: "In attesa", style = MaterialTheme.typography.bodySmall)
                        HorizontalDivider()
                    }
                }
                if (tab == 3) {
                    if (session == null) ScannerPanel()
                    else Text("Disconnettiti per analizzare il testo di Car Scanner.", color = muted)
                    if (benchmarkSource.isNotEmpty()) LabCard {
                        Text("Comunicazione $benchmarkSource  ·  Mode 01")
                        Text("${benchmark.attempts} richieste  ·  ${benchmark.noData} NO DATA  ·  ${benchmark.errors} errori")
                        Text("Tempo medio per richiesta  ·  ${benchmark.meanMs.fmt()} ms", color = muted)
                    }
                    if (session == null && logs.isNotEmpty()) {
                        LabCard {
                            Text("Archivio RAW  ·  ${logs.size} sessioni")
                            Box {
                                OutlinedButton(onClick = { logMenu = true }) { Text(rawFile?.name ?: "Scegli sessione") }
                                DropdownMenu(expanded = logMenu, onDismissRequest = { logMenu = false }) {
                                    logs.forEach { log ->
                                        DropdownMenuItem(text = { Text(log.name) }, onClick = {
                                            rawFile = log
                                            logMenu = false
                                            exportMessage = ""
                                        })
                                    }
                                }
                            }
                            Button(onClick = { rawFile?.let { AppSessionLog.log("export_single_requested", mapOf("kind" to "raw", "file_name" to it.name)); pendingLog = it.name; exporter.launch(it.name) } }) { Text("Esporta RAW JSONL") }
                            Text("Può includere dati diagnostici identificativi. Limite 20 MB per sessione.",
                                color = muted, style = MaterialTheme.typography.bodySmall)
                            if (exportMessage.isNotEmpty()) Text(exportMessage)
                        }
                    }
                    Text("DTC standard  ·  03 / 07 / 0A", style = MaterialTheme.typography.titleMedium)
                    Button(enabled = source.isNotEmpty() && !request, onClick = {
                        AppSessionLog.log("dtc_button")
                        dtc = "Lettura in corso…"
                        request = true
                    }) { Text("Leggi codici DTC") }
                    if (dtc.isNotEmpty()) Text(dtc)
                }
                if (tab == 4 && supported.isNotEmpty()) Text("PID 01 • " + supported.sorted().joinToString(" ") { "%02X".format(it) })
                ExportDialogs()

            }
        }
    }
}
