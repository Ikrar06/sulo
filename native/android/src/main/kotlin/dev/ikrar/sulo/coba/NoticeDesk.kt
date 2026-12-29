package dev.ikrar.sulo.coba

import android.Manifest
import android.app.ActivityManager
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import dev.ikrar.sulo.core.notify.Channel
import dev.ikrar.sulo.core.notify.ChannelKind
import dev.ikrar.sulo.core.notify.NotifySound
import dev.ikrar.sulo.core.notify.channelChanges
import dev.ikrar.sulo.core.notify.channelsFor
import dev.ikrar.sulo.core.notify.numericId
import dev.ikrar.sulo.shared.NoticeSound
import dev.ikrar.sulo.shared.live.AndroidSulo
import dev.ikrar.sulo.shared.live.NoticeAct
import dev.ikrar.sulo.shared.live.NoticeBoard
import dev.ikrar.sulo.shared.live.NoticePlace
import dev.ikrar.sulo.shared.live.NoticeTap
import dev.ikrar.sulo.shared.live.PhoneNotice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private const val TO = "sulo.to"
private const val ID = "sulo.id"
private const val HANDS_IN = "sulo.handsIn"
private const val SEAL = "sulo.seal"
private const val REMIND = "dev.ikrar.sulo.REMIND"
/** The shortest that Android grants without a permission. */
private const val LATE_MS = 600_000L
private const val TIED_MOST = 28
private const val SUMMARY = "semua|"

/** Longer than a reminder needs; Android gives a receiver about ten seconds. */
private const val RECEIVER_MS = 8_000L

/** What follows the last comma goes to the next line whole, not its last word alone. */
private fun tied(text: String): String {
    val from = text.lastIndexOf(", ") + 2
    return if (from < 2 || text.length - from > TIED_MOST) text else text.take(from) + text.drop(from).replace(' ', '\u00A0')
}

/**
 * What a tap on a notification asks for; null for every other start. Any app may start Sulo with words of its own,
 * but only Sulo can make a pending intent that Android says is Sulo's.
 */
fun Intent.noticeTap(own: String): NoticeTap? {
    @Suppress("DEPRECATION")
    val seal = runCatching { getParcelableExtra<PendingIntent>(SEAL) }.getOrNull()
    if (seal?.creatorPackage != own) return null
    val to = getStringExtra(TO) ?: return null
    return NoticePlace.entries.firstOrNull { it.name == to }?.let { NoticeTap(it, getStringExtra(ID).orEmpty()) }
}

val Intent.handsIn: Boolean get() = getBooleanExtra(HANDS_IN, false)

fun Context.mayNotify(): Boolean = getSystemService(NotificationManager::class.java).areNotificationsEnabled() &&
    (Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

/** The student, or the phone's maker, forbids Sulo to do anything while it is closed. */
fun Context.mayWorkClosed(): Boolean = Build.VERSION.SDK_INT < 28 || !getSystemService(ActivityManager::class.java).isBackgroundRestricted

/** Sulo's notifications on Android, in the phone's own form. */
class NoticeDesk(private val context: Context, private val sound: suspend () -> NoticeSound) : NoticeBoard {
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val pictures by lazy { NoticePictures(context) }

    @Volatile
    override var isOpen: Boolean = false

    override suspend fun show(notice: PhoneNotice) {
        if (!context.mayNotify()) return
        val channel = channels(sound()).first { it.kind == notice.channel }
        val built = withContext(Dispatchers.Default) { build(notice, channel) }
        manager.notify(notice.id, numericId(notice.id), built)
        gather()
    }

    /**
     * Late by some minutes is fine, so no exact alarm is asked for. Two, because each lacks something: the first
     * comes within ten minutes but waits while the phone sleeps deeply, the second wakes it and may be an hour late.
     */
    override fun wakeAt(at: Long?) {
        val (near, asleep) = listOf(0, 1).map {
            PendingIntent.getBroadcast(context, it, Intent(REMIND, null, context, NoticeReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
        if (at == null) {
            alarms.cancel(near)
            alarms.cancel(asleep)
            return
        }
        alarms.setWindow(AlarmManager.RTC_WAKEUP, at * 1_000, LATE_MS, near)
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at * 1_000, asleep)
    }

    override fun remove(isOver: (id: String) -> Boolean) {
        val over = shown().filter { isOver(it.tag) }
        if (over.isEmpty()) return
        over.forEach { manager.cancel(it.tag, it.id) }
        gather(gone = over.map { it.tag }.toSet())
    }

    private fun shown() = manager.activeNotifications.filter { it.tag != null && !it.tag.startsWith(SUMMARY) }

    /** One heading over two or more of a kind. Android keeps it when the others go, so it is taken away here. */
    private fun gather(gone: Set<String> = emptySet()) {
        val here = shown().filter { it.tag !in gone }.groupBy { it.notification.group }
        val headings = manager.activeNotifications.filter { it.tag?.startsWith(SUMMARY) == true }
        headings.filter { (here[it.notification.group]?.size ?: 0) < 2 }.forEach { manager.cancel(it.tag, it.id) }
        for ((group, all) in here) {
            if (group == null || all.size < 2 || headings.any { it.notification.group == group }) continue
            val heading = Notification.Builder(context, all.first().notification.channelId).setSmallIcon(R.drawable.notice_flame).setColor(ACCENT)
                .setGroup(group).setGroupSummary(true).setGroupAlertBehavior(Notification.GROUP_ALERT_CHILDREN).setAutoCancel(true)
                .setContentIntent(toSulo(NoticeTap(NoticePlace.TODAY), SUMMARY + group)).build()
            manager.notify(SUMMARY + group, numericId(SUMMARY + group), heading)
        }
    }

    private fun build(notice: PhoneNotice, channel: Channel): Notification {
        val short = if (notice.lines.size <= 2) notice.lines.joinToString(", ") else notice.lines.first()
        fun plain() = Notification.Builder(context, channel.id).setSmallIcon(R.drawable.notice_flame).setColor(ACCENT)
        val tile = notice.tile?.let { Icon.createWithBitmap(pictures.tile(it)) }
        val card = notice.card?.let(pictures::card)
        val builder = plain().setContentTitle(tied(notice.title)).setContentText(short).setAutoCancel(true)
            .setGroup("sulo.${notice.channel.name}").setGroupAlertBehavior(Notification.GROUP_ALERT_CHILDREN)
            .setContentIntent(toSulo(notice.tap, notice.id))
            .setCategory(if (notice.taskId != null) Notification.CATEGORY_REMINDER else Notification.CATEGORY_STATUS)
            .setVisibility(Notification.VISIBILITY_PRIVATE).setPublicVersion(plain().setContentTitle(notice.covered).build())
            .setStyle(
                if (card != null) Notification.BigPictureStyle().bigPicture(card).setSummaryText(tied(short)) else Notification.BigTextStyle().bigText(notice.body),
            )
        tile?.let(builder::setLargeIcon)
        notice.until?.let { builder.setTimeoutAfter(maxOf(1L, it * 1_000 - System.currentTimeMillis())) }
        notice.taskId?.let { task -> notice.acts.forEach { builder.addAction(Notification.Action.Builder(null as Icon?, it.label, intentOf(it, task, notice)).build()) } }
        return builder.build()
    }

    private fun intentOf(act: NoticeAct, task: String, notice: PhoneNotice): PendingIntent {
        if (act == NoticeAct.SUBMIT) return toSulo(notice.tap, notice.id, handsIn = true)
        val intent = Intent(act.name, Uri.fromParts("sulo", notice.id, null), context, NoticeReceiver::class.java).putExtra(ID, task)
        return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    /** The address tells the intents apart; Android would take them for one otherwise. */
    private fun toSulo(tap: NoticeTap, id: String, handsIn: Boolean = false): PendingIntent {
        val intent = Intent(Intent.ACTION_VIEW, Uri.fromParts("sulo", id, if (handsIn) "kirim" else null), context, MainActivity::class.java)
            .putExtra(TO, tap.to.name).putExtra(ID, tap.id).putExtra(HANDS_IN, handsIn)
            .putExtra(SEAL, PendingIntent.getBroadcast(context, 2, Intent(SEAL).setPackage(context.packageName), PendingIntent.FLAG_IMMUTABLE))
        return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun channels(chosen: NoticeSound): List<Channel> {
        val sound = SOUNDS.getValue(chosen)
        val changes = channelChanges(manager.notificationChannels.map { it.id }, sound)
        changes.create.forEach { manager.createNotificationChannel(made(it)) }
        changes.remove.forEach(manager::deleteNotificationChannel)
        return channelsFor(sound)
    }

    private fun made(channel: Channel): NotificationChannel {
        val importance = if (channel.isLoud) NotificationManager.IMPORTANCE_DEFAULT else NotificationManager.IMPORTANCE_LOW
        return NotificationChannel(channel.id, NAMES.getValue(channel.kind), importance).apply {
            val file = channel.sound
            when {
                file == null -> setSound(null, null)
                file != NotifySound.DEVICE.file -> setSound(
                    Uri.parse("android.resource://${context.packageName}/raw/$file"),
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
                )
            }
            enableVibration(channel.isLoud)
        }
    }

    private companion object {
        const val ACCENT = 0xFFD8430F.toInt()
        val SOUNDS = mapOf(
            NoticeSound.ONE to NotifySound.SOUND_1, NoticeSound.TWO to NotifySound.SOUND_2, NoticeSound.THREE to NotifySound.SOUND_3,
            NoticeSound.FOUR to NotifySound.SOUND_4, NoticeSound.DEVICE to NotifySound.DEVICE, NoticeSound.SILENT to NotifySound.SILENT,
        )

        /** As in 1.2.0, for the phone's own settings page. */
        val NAMES = mapOf(
            ChannelKind.DUE to "Pengingat tenggat", ChannelKind.NEWS to "Tugas dan kabar baru", ChannelKind.MORNING to "Ringkasan pagi",
            ChannelKind.SESSION to "Masuk lagi", ChannelKind.PAUSED to "Pemantauan dijeda",
        )
    }
}

@Volatile
private var desk: NoticeDesk? = null

/** One per app, like Sulo itself. */
fun noticeDesk(context: Context, sulo: AndroidSulo): NoticeDesk =
    desk ?: NoticeDesk(context.applicationContext) { sulo.live.settings().sound }.also { desk = it }

/** An alarm, a button of a notification, or a phone that was restarted, set to another time or given a new Sulo. */
class NoticeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val sulo = openSulo(context.applicationContext) ?: return
        val task = intent.getStringExtra(ID)?.toLongOrNull()
        val pending = goAsync()
        MainScope().launch {
            try {
                withTimeoutOrNull(RECEIVER_MS) {
                    when {
                        task != null && intent.action == NoticeAct.SNOOZE.name -> sulo.snooze(task)
                        task != null && intent.action == NoticeAct.DONE.name -> sulo.tick(task)
                        else -> sulo.remind()
                    }
                }
                // Tapped, so it goes, also when the task itself could not be written down.
                if (task != null) intent.data?.schemeSpecificPart?.let { context.getSystemService(NotificationManager::class.java).cancel(it, numericId(it)) }
            } finally {
                pending.finish()
            }
        }
    }
}
