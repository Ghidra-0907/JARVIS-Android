package com.jarvis.android.automation

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.jarvis.android.feature.automation.AutomationCondition
import com.jarvis.android.feature.automation.AutomationScenarioSpec
import com.jarvis.android.feature.automation.AutomationStepSpec
import com.jarvis.android.feature.automation.BuiltInScenarios
import com.jarvis.android.memory.MemoryRepository
import com.jarvis.android.memory.db.CustomScenarioEntity
import com.jarvis.android.memory.db.JarvisDao
import com.jarvis.android.monitor.SystemMonitorManager
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Calendar
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AutomationManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: JarvisDao,
    private val json: Json
) {
    val allScenariosFlow: Flow<List<AutomationScenarioSpec>> =
        dao.observeCustomScenarios().map { customEntities ->
            BuiltInScenarios.defaults() + customEntities.mapNotNull { decodeEntity(it) }
        }

    suspend fun getAllScenariosOnce(): List<AutomationScenarioSpec> {
        return BuiltInScenarios.defaults() + dao.getCustomScenariosOnce().mapNotNull { decodeEntity(it) }
    }

    suspend fun saveCustomScenario(
        existingId: String? = null,
        name: String,
        description: String,
        triggerPhrase: String,
        steps: List<AutomationStepSpec>,
        condition: AutomationCondition = AutomationCondition(),
        scheduleHour: Int? = null,
        scheduleMinute: Int? = null,
        enabled: Boolean = true
    ): AutomationScenarioSpec {
        val id = existingId ?: "custom_${UUID.randomUUID().toString().take(8)}"
        val spec = AutomationScenarioSpec(
            id = id,
            name = name.trim().ifBlank { "Kịch bản tự chọn" },
            description = description.trim(),
            triggerPhrase = triggerPhrase.trim().lowercase(),
            steps = steps.mapIndexed { index, step -> step.copy(order = index + 1) },
            condition = condition,
            scheduleHour = scheduleHour,
            scheduleMinute = scheduleMinute,
            isBuiltIn = false,
            enabled = enabled
        )
        dao.upsertCustomScenario(
            CustomScenarioEntity(
                id = spec.id,
                name = spec.name,
                description = spec.description,
                triggerPhrase = spec.triggerPhrase,
                stepsJson = json.encodeToString(spec.steps),
                conditionJson = json.encodeToString(spec.condition),
                scheduleHour = spec.scheduleHour,
                scheduleMinute = spec.scheduleMinute,
                enabled = spec.enabled
            )
        )
        syncWorkManagerSchedule(spec)
        return spec
    }

    suspend fun deleteCustomScenario(id: String) {
        dao.deleteCustomScenario(id)
        WorkManager.getInstance(context).cancelUniqueWork("jarvis_scenario_$id")
    }

    private fun syncWorkManagerSchedule(spec: AutomationScenarioSpec) {
        val wm = WorkManager.getInstance(context)
        val workName = "jarvis_scenario_${spec.id}"
        if (!spec.enabled || spec.scheduleHour == null || spec.scheduleMinute == null) {
            wm.cancelUniqueWork(workName)
            return
        }
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, spec.scheduleHour!!)
            set(Calendar.MINUTE, spec.scheduleMinute!!)
            set(Calendar.SECOND, 0)
            if (before(now)) add(Calendar.DAY_OF_YEAR, 1)
        }
        val initialDelayMs = (target.timeInMillis - now.timeInMillis).coerceAtLeast(60_000L)
        val request = PeriodicWorkRequestBuilder<AutomationWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(initialDelayMs, TimeUnit.MILLISECONDS)
            .setInputData(workDataOf("scenario_id" to spec.id))
            .build()
        wm.enqueueUniquePeriodicWork(workName, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    private fun decodeEntity(entity: CustomScenarioEntity): AutomationScenarioSpec? {
        return runCatching {
            AutomationScenarioSpec(
                id = entity.id,
                name = entity.name,
                description = entity.description,
                triggerPhrase = entity.triggerPhrase,
                steps = json.decodeFromString<List<AutomationStepSpec>>(entity.stepsJson),
                condition = json.decodeFromString<AutomationCondition>(entity.conditionJson),
                scheduleHour = entity.scheduleHour,
                scheduleMinute = entity.scheduleMinute,
                isBuiltIn = false,
                enabled = entity.enabled
            )
        }.getOrNull()
    }
}

@HiltWorker
class AutomationWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val automationManager: AutomationManager,
    private val systemMonitor: SystemMonitorManager,
    private val memoryRepository: MemoryRepository
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val scenarioId = inputData.getString("scenario_id") ?: return Result.failure()
        val scenario = automationManager.getAllScenariosOnce().firstOrNull { it.id == scenarioId }
            ?: return Result.failure()
        if (!scenario.enabled) return Result.success()

        val snap = systemMonitor.refresh()
        val (ok, reason) = BuiltInScenarios.checkCondition(
            condition = scenario.condition,
            batteryPercent = snap.batteryPercent,
            isCharging = snap.isCharging,
            isWifiConnected = snap.networkTypeLabel == "Wi-Fi"
        )

        memoryRepository.logAudit(
            actionType = "WORKMANAGER_AUTOMATION",
            toolName = scenario.name,
            autonomyMode = "SCHEDULED",
            status = if (ok) "TRIGGERED" else "SKIPPED_CONDITION",
            details = reason ?: "Đã kích hoạt lịch tự động nền cho kịch bản '${scenario.name}'."
        )
        return Result.success()
    }
}
