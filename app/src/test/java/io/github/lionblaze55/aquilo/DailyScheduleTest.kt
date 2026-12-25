/*
 * Checks the morning notification's schedule in a real WorkManager: starting the app must not push
 * a waiting one to tomorrow, changed settings must move it, and each run books the next.
 */
package io.github.lionblaze55.aquilo

import android.content.Context
import android.content.ContextWrapper
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import io.github.lionblaze55.aquilo.work.Scheduler
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Scheduling of the daily forecast notification. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class DailyScheduleTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()

    /** A WorkManager that only runs work when a test says so. */
    @Before fun setUp() = WorkManagerTestInitHelper.initializeTestWorkManager(
        ctx, Configuration.Builder().setExecutor(SynchronousExecutor()).setTaskExecutor(SynchronousExecutor()).build())

    /** The one scheduled daily job. */
    private fun job(): WorkInfo = WorkManager.getInstance(ctx).getWorkInfosForUniqueWork("aquilo-daily").get().single()

    /** The next [hour] o'clock in epoch milliseconds. */
    private fun next(hour: Int) =
        Scheduler.nextDaily(LocalDateTime.now(), hour).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    /** The hour that's already here or past today means tomorrow. */
    @Test fun nextDaily() {
        val day = LocalDateTime.of(2026, 12, 22, 0, 0)
        assertEquals(day.withHour(7), Scheduler.nextDaily(day.withHour(6).withMinute(59), 7))
        assertEquals(day.plusDays(1).withHour(7), Scheduler.nextDaily(day.withHour(7), 7))
        assertEquals(day.plusDays(1).withHour(7), Scheduler.nextDaily(day.withHour(7).withMinute(20), 7))
    }

    /** An app start leaves the waiting job alone; a settings change moves it. */
    @Test fun startKeepsAndSettingsMove() {
        Scheduler.scheduleDaily(ctx, 7, move = false)
        val first = job()
        assertEquals(next(7), first.nextScheduleTimeMillis)
        Scheduler.scheduleDaily(ctx, 9, move = false)
        assertEquals(first.id, job().id)
        assertEquals(next(7), job().nextScheduleTimeMillis)
        Scheduler.scheduleDaily(ctx, 9, move = true)
        assertEquals(next(9), job().nextScheduleTimeMillis)
    }

    /** Running the job books the next one for the exact hour. */
    @Test fun runBooksTheNext() {
        // The worker reads its settings from AquiloApp, so stand one up without its start-up work.
        val app = AquiloApp()
        ContextWrapper::class.java.getDeclaredMethod("attachBaseContext", Context::class.java).apply { isAccessible = true }.invoke(app, ctx)
        AquiloApp::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, app)
        AquiloApp.settings.update { it.copy(dailyNotification = true, dailyNotificationHour = 8) }
        Scheduler.scheduleDaily(ctx, 7, move = false)
        assertNotEquals(next(8), job().nextScheduleTimeMillis)
        val driver = WorkManagerTestInitHelper.getTestDriver(ctx)!!
        driver.setInitialDelayMet(job().id); driver.setPeriodDelayMet(job().id)
        assertEquals(WorkInfo.State.ENQUEUED, job().state)
        assertEquals(next(8), job().nextScheduleTimeMillis)
    }
}
