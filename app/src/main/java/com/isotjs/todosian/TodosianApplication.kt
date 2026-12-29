package com.isotjs.todosian

import android.app.Application
import com.isotjs.todosian.data.FileRepository
import com.isotjs.todosian.data.PreferencesManager
import com.isotjs.todosian.data.SafFileRepository
import com.isotjs.todosian.data.VaultSettings
import com.isotjs.todosian.data.settings.AppSettingsRepository
import com.isotjs.todosian.data.settings.SharedPrefsAppSettingsRepository
import com.isotjs.todosian.notifications.DailyAlarms
import com.isotjs.todosian.notifications.DueReminderScheduler
import com.isotjs.todosian.notifications.TaskReminderScheduler
import com.isotjs.todosian.sync.DeepCheckWorker
import com.isotjs.todosian.sync.FolderWatchScheduler
import com.isotjs.todosian.ui.widget.WidgetDayChange
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class TodosianApplication : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val preferencesManager: PreferencesManager by lazy {
        PreferencesManager(applicationContext)
    }

    val fileRepository: FileRepository by lazy {
        SafFileRepository(
            appContext = applicationContext,
            preferencesManager = preferencesManager,
            appSettingsRepository = appSettingsRepository,
        )
    }

    val appSettingsRepository: AppSettingsRepository by lazy {
        SharedPrefsAppSettingsRepository(applicationContext)
    }

    override fun onCreate() {
        super.onCreate()
        com.isotjs.todosian.data.ai.AiCleanup.init(this)

        // A save cut off by a crash or a killed app is repaired before anything else reads the note.
        appScope.launch { fileRepository.recoverInterruptedWrites() }

        appScope.launch { WidgetDayChange.schedule(applicationContext) }

        appScope.launch {
            // Re-plan ⏰ alarms on start and whenever a setting that affects them changes.
            appSettingsRepository.settings
                .map {
                    listOf(
                        it.reminderRepeat, it.toTaskMarkers(), it.profileRemindersEnabled, it.timedRemindersEnabled,
                        it.enableTasksPluginSupport, it.untimedRemindersEnabled, it.untimedReminderHour, it.untimedReminderMinute,
                        it.unblockedAlerts,
                    )
                }
                .distinctUntilChanged()
                .combine(VaultSettings.get(this@TodosianApplication).version) { values, version -> values to version }
                .collect { TaskReminderScheduler.sync(applicationContext) }
        }

        appScope.launch {
            appSettingsRepository.settings
                .distinctUntilChangedBy {
                    listOf(
                        it.enableTasksPluginSupport, it.dailyQuestionEnabled, it.dailyQuestionHour, it.dailyQuestionMinute,
                        it.weekReviewEnabled, it.weekReviewDay, it.weekReviewHour, it.weekReviewMinute,
                        it.eveningMessage, it.eveningHour, it.eveningMinute, it.dailyOverviewEnabled,
                    )
                }
                .collect { DailyAlarms.apply(applicationContext, it) }
        }

        appScope.launch {
            // Notice notes changed by other apps: 15-minute check, plus the watch service if chosen.
            appSettingsRepository.settings
                .map { it.folderWatchMode }
                .distinctUntilChanged()
                .combine(VaultSettings.get(this@TodosianApplication).version) { mode, version -> mode to version }
                .collect { (mode, _) -> FolderWatchScheduler.apply(applicationContext, mode) }
        }

        appScope.launch {
            // Reads every note now and then to find anything the note index missed.
            appSettingsRepository.settings
                .map { it.deepCheckMode }
                .distinctUntilChanged()
                .collect { DeepCheckWorker.apply(applicationContext, it) }
        }

        appScope.launch {
            appSettingsRepository.settings
                .map { settings ->
                    ReminderSchedule(
                        enabled = settings.enableTasksPluginSupport,
                        hour = settings.reminderTimeHour,
                        minute = settings.reminderTimeMinute,
                    )
                }
                .distinctUntilChanged()
                .collect { schedule ->
                    DueReminderScheduler.sync(
                        applicationContext,
                        schedule.enabled,
                        schedule.hour,
                        schedule.minute,
                    )
                }
        }
    }

    private data class ReminderSchedule(
        val enabled: Boolean,
        val hour: Int,
        val minute: Int,
    )

    override fun onTerminate() {
        super.onTerminate()
        appScope.cancel()
    }
}
