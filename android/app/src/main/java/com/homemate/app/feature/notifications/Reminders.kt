package com.homemate.app.feature.notifications

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.homemate.app.MainActivity
import com.homemate.app.R
import com.homemate.app.core.auth.SessionStore
import com.homemate.app.core.money.formatRupees
import com.homemate.app.core.network.ApiResult
import com.homemate.app.feature.auth.data.AuthRepository
import com.homemate.app.feature.auth.ui.Relation
import com.homemate.app.feature.bills.data.BillsRepository
import com.homemate.app.feature.family.data.FamilyRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.time.LocalTime
import java.util.concurrent.TimeUnit

private const val CHANNEL = "reminders"
private const val WORK = "reminders"
private const val SENT = "sent"
private const val ASKED = "asked"

private fun preferences(context: Context) =
    context.getSharedPreferences("reminders", Context.MODE_PRIVATE)

/**
 * Reminders without a paid service: the phone itself checks now and then.
 * Android decides the exact time, so they can be some minutes late.
 */
object Reminders {
    fun start(context: Context) {
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(
                CHANNEL,
                context.getString(R.string.channel_reminders),
                NotificationManager.IMPORTANCE_DEFAULT,
            ),
        )
        // 15 minutes is the shortest Android allows.
        val work = PeriodicWorkRequestBuilder<ReminderWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED))
            .build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, work)
    }

    fun stop(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK)
        NotificationManagerCompat.from(context).cancelAll()
        preferences(context).edit { remove(SENT) }
    }

    fun allowed(context: Context) = NotificationManagerCompat.from(context).areNotificationsEnabled()

    /** Shows it once: [key] is remembered. */
    @SuppressLint("MissingPermission") // checked by allowed()
    fun show(context: Context, key: String, title: String, text: String) {
        val preferences = preferences(context)
        val sent = preferences.getStringSet(SENT, emptySet()).orEmpty()
        if (key in sent || !allowed(context)) return

        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_home)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(key.hashCode(), notification)
        preferences.edit { putStringSet(SENT, sent + key) }
    }
}

/** Asks for permission to notify, once, after signing in. */
@Composable
fun AskForNotifications() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val context = LocalContext.current
    val ask = rememberLauncherForActivityResult(RequestPermission()) {}
    LaunchedEffect(Unit) {
        val preferences = preferences(context)
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted && !preferences.getBoolean(ASKED, false)) {
            preferences.edit { putBoolean(ASKED, true) }
            ask.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

class ReminderWorker(context: Context, parameters: WorkerParameters) :
    CoroutineWorker(context, parameters) {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Services {
        fun sessions(): SessionStore
        fun auth(): AuthRepository
        fun bills(): BillsRepository
        fun families(): FamilyRepository
    }

    override suspend fun doWork(): Result {
        val context = applicationContext
        val services = EntryPointAccessors.fromApplication(context, Services::class.java)

        services.sessions().pending.value?.let { waiting ->
            if (!waiting.declined) checkRequest(services, waiting.familyName)
            return Result.success()
        }
        if (services.sessions().session.value == null) return Result.success()

        val family = services.families().family() as? ApiResult.Success ?: return Result.success()
        family.value.requests.forEach { request ->
            val name = request.name.ifEmpty {
                context.getString(
                    (Relation.entries.find { it.code == request.relation } ?: Relation.OTHER).label,
                )
            }
            Reminders.show(
                context,
                "join:${request.id}",
                context.getString(
                    if (request.newPhone) R.string.wants_to_sign_in else R.string.wants_to_join,
                    name,
                ),
                context.getString(R.string.notice_join_text),
            )
        }

        val me = family.value.members.find { it.you } ?: return Result.success()
        val bills = services.bills().list() as? ApiResult.Success ?: return Result.success()
        billNotices(bills.value.upcoming, me.id, LocalTime.now().hour).forEach { notice ->
            val title = when (notice.stage) {
                BillStage.DUE_TOMORROW -> R.string.notice_tomorrow
                BillStage.DUE_TODAY -> R.string.notice_today
                BillStage.OVERDUE -> R.string.notice_overdue
            }
            Reminders.show(
                context,
                notice.key,
                context.getString(title, notice.bill.name),
                formatRupees(notice.bill.amountPaise),
            )
        }
        return Result.success()
    }

    private suspend fun checkRequest(services: Services, familyName: String) {
        if (services.auth().checkJoin() !is ApiResult.Success) return
        val context = applicationContext
        val accepted = services.sessions().session.value != null
        val declined = services.sessions().pending.value?.declined == true
        if (accepted || declined) {
            Reminders.show(
                context,
                "answer:$familyName:$accepted",
                context.getString(
                    if (accepted) R.string.notice_accepted else R.string.title_declined,
                ),
                familyName,
            )
        }
    }
}
