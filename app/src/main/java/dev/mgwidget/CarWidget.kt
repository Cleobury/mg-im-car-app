package dev.mgwidget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.text.format.DateFormat
import android.widget.RemoteViews
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Date
import java.util.concurrent.TimeUnit

const val ACTION_LOCK = "dev.mgwidget.LOCK"
const val ACTION_UNLOCK = "dev.mgwidget.UNLOCK"
const val ACTION_REFRESH = "dev.mgwidget.REFRESH"

class CarWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val views = WidgetRenderer.build(context)
        ids.forEach { manager.updateAppWidget(it, views) }
        BackgroundRefresh.schedule(context)
        // The system calls this every 30 minutes (updatePeriodMillis): a second trigger for when the
        // periodic work has been held back.
        BackgroundRefresh.runIfOverdue(context)
    }

    override fun onEnabled(context: Context) = BackgroundRefresh.schedule(context)

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_LOCK, ACTION_UNLOCK, ACTION_REFRESH -> CarCommands.run(context, intent.action!!)
        }
    }
}

object CarCommands {
    const val WORK_NAME = "car-command"

    fun run(context: Context, action: String) {
        val store = Store(context)
        if (!store.isConfigured) return
        store.setStatus(
            when (action) {
                ACTION_LOCK -> "Locking…"
                ACTION_UNLOCK -> "Unlocking…"
                else -> "Checking…"
            },
        )
        WidgetRenderer.updateAll(context)

        val request = OneTimeWorkRequestBuilder<CarCommandWorker>()
            .setInputData(workDataOf(CarCommandWorker.KEY_ACTION to action))
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        // KEEP: ignore extra taps while a command is already in flight.
        WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.KEEP, request)
    }
}

class CarCommandWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val action = inputData.getString(KEY_ACTION) ?: return@withContext Result.failure()
        val store = Store(applicationContext)
        val controller = CarController(applicationContext)
        val repo = CarRepository(applicationContext)
        try {
            when (action) {
                ACTION_LOCK, ACTION_UNLOCK -> {
                    val lock = action == ACTION_LOCK
                    repo.recordLockResult(controller.setLocked(lock) ?: if (lock) 1 else 0)
                    store.setStatus(if (lock) "Locked" else "Unlocked")
                    WidgetRenderer.updateAll(applicationContext)
                    // Then read the car back so the padlock, battery and range show its real state.
                    // A short pause gives the car time to report the new lock state.
                    delay(REFRESH_DELAY_MS)
                    runCatching { repo.refreshLive() }.getOrNull()?.let { store.setStatus(lockLine(it.lockStatus)) }
                }
                // Live status plus battery data, so battery % and range update too.
                else -> store.setStatus(lockLine(repo.refreshLive().lockStatus))
            }
        } catch (e: SaicApiException) {
            store.setStatus("Failed: ${e.message}")
        } catch (e: Exception) {
            store.setStatus("Failed: ${e.javaClass.simpleName}")
        }
        WidgetRenderer.updateAll(applicationContext)
        Result.success()
    }

    companion object {
        const val KEY_ACTION = "action"
        private const val REFRESH_DELAY_MS = 5_000L
    }
}

fun lockLine(lockStatus: Int?): String = when (lockStatus) {
    1 -> "Locked"
    0 -> "Unlocked"
    null -> "Lock state unknown"
    else -> "Lock state code $lockStatus"
}

/**
 * Periodic refresh so the widget stays current without a tap. By default it reads SAIC's cached status,
 * which doesn't wake the car; "wake the car" in Settings asks the car itself (more up to date, but it
 * wakes the car's modem each time). The interval is a setting (Off, 15, 30 or 60 minutes).
 */
object BackgroundRefresh {
    private const val WORK_NAME = "car-background-refresh"
    private const val OVERDUE_WORK_NAME = "car-background-refresh-overdue"

    fun schedule(context: Context) {
        val store = Store(context)
        val wm = WorkManager.getInstance(context)
        val minutes = store.refreshMinutes
        if (!store.isConfigured || minutes <= 0) {
            wm.cancelUniqueWork(WORK_NAME)
            wm.cancelUniqueWork(OVERDUE_WORK_NAME)
            return
        }
        val request = PeriodicWorkRequestBuilder<BackgroundRefreshWorker>(minutes.toLong(), TimeUnit.MINUTES)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build(),
            )
            .build()
        // UPDATE keeps the existing schedule when nothing changed, and applies a new interval.
        wm.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    /**
     * Refresh once now if the last background run is older than the chosen interval. The age check also
     * stops a loop: WorkManager enabling its receivers can itself trigger another widget onUpdate.
     */
    fun runIfOverdue(context: Context) {
        val store = Store(context)
        val minutes = store.refreshMinutes
        if (!store.isConfigured || minutes <= 0) return
        val age = System.currentTimeMillis() - store.lastBackgroundMillis
        if (age in 0 until TimeUnit.MINUTES.toMillis(minutes.toLong())) return
        val request = OneTimeWorkRequestBuilder<BackgroundRefreshWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(OVERDUE_WORK_NAME, ExistingWorkPolicy.KEEP, request)
    }
}

class BackgroundRefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val store = Store(applicationContext)
        if (!store.isConfigured) return@withContext Result.success()
        store.lastBackgroundMillis = System.currentTimeMillis()
        val repo = CarRepository(applicationContext)
        val clock = DateFormat.getTimeFormat(applicationContext)
        val now = clock.format(Date())
        val wake = store.refreshWakesCar
        // A failed background read leaves the last good status on the widget; the next run tries again.
        try {
            val s = if (wake) repo.refreshLive() else repo.refreshCached()
            store.setStatus(lockLine(s.lockStatus))
            val reported = s.statusTimeMillis?.let { ", car last reported ${clock.format(Date(it))}" } ?: ""
            store.lastBackgroundRun = "$now · ${if (wake) "live" else "cached"} read OK$reported" +
                " · ${s.socPercent?.let { "$it%" } ?: "no battery %"}"
        } catch (e: Exception) {
            store.lastBackgroundRun = "$now · failed: ${(e as? SaicApiException)?.message ?: e.javaClass.simpleName}"
        }
        WidgetRenderer.updateAll(applicationContext)
        Result.success()
    }
}

object WidgetRenderer {

    fun updateAll(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, CarWidgetProvider::class.java))
        if (ids.isEmpty()) return
        val views = build(context)
        ids.forEach { manager.updateAppWidget(it, views) }
    }

    fun build(context: Context): RemoteViews {
        val store = Store(context)
        val views = RemoteViews(context.packageName, R.layout.widget_car)
        val openApp = PendingIntent.getActivity(
            context, 0, Intent(context, dev.mgwidget.ui.MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        views.setOnClickPendingIntent(
            R.id.btn_key,
            PendingIntent.getActivity(
                context, 4,
                Intent(context, OpenKeyAppActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            ),
        )

        val snapshot = store.snapshot()
        views.setImageViewBitmap(
            R.id.car,
            WidgetArt.render(context, snapshot.socPercent, snapshot.rangeKm, store.distanceMiles),
        )
        views.setOnClickPendingIntent(R.id.car, openApp)

        if (!store.isConfigured) {
            views.setTextViewText(R.id.status, "Tap to sign in")
            setPadlock(views, null)
            listOf(R.id.status, R.id.btn_toggle).forEach { views.setOnClickPendingIntent(it, openApp) }
            return views
        }

        val time = if (store.statusTime > 0) " · " + DateFormat.getTimeFormat(context).format(Date(store.statusTime)) else ""
        views.setTextViewText(R.id.status, store.statusText + time)
        views.setOnClickPendingIntent(R.id.status, broadcast(context, ACTION_REFRESH, 1))

        // The padlock shows the last known state and toggles it: locked -> unlock (asking first if that's
        // on), anything else -> lock. Decided here, so the tap never has to start an activity from the
        // background.
        val locked = snapshot.lockStatus
        setPadlock(views, locked)
        views.setOnClickPendingIntent(
            R.id.btn_toggle,
            when {
                locked != 1 -> broadcast(context, ACTION_LOCK, 2)
                store.confirmUnlock -> PendingIntent.getActivity(
                    context, 3,
                    Intent(context, ConfirmUnlockActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
                else -> broadcast(context, ACTION_UNLOCK, 3)
            },
        )
        return views
    }

    private fun setPadlock(views: RemoteViews, lockStatus: Int?) {
        val (icon, bg, label) = when (lockStatus) {
            1 -> Triple(R.drawable.ic_lock, R.drawable.widget_lock_locked, "Locked: tap to unlock")
            0 -> Triple(R.drawable.ic_lock_open, R.drawable.widget_lock_unlocked, "Unlocked: tap to lock")
            else -> Triple(R.drawable.ic_lock, R.drawable.widget_lock_unknown, "Lock state unknown: tap to lock")
        }
        views.setImageViewResource(R.id.btn_toggle, icon)
        views.setInt(R.id.btn_toggle, "setBackgroundResource", bg)
        views.setContentDescription(R.id.btn_toggle, label)
    }

    private fun broadcast(context: Context, action: String, requestCode: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context, requestCode,
            Intent(context, CarWidgetProvider::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
}
