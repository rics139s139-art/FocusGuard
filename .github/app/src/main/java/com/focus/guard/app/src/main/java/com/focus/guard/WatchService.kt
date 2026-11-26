package com.focus.guard

import android.app.*
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import java.util.Calendar

val VIDEO_APPS = setOf(
    "com.google.android.youtube",
    "app.revanced.android.youtube",
    "com.zhiliaoapp.musically",
    "com.ss.android.ugc.trill",
    "com.instagram.android",
    "tv.twitch.android.app",
    "com.netflix.mediaclient",
    "com.vk.vkvideo",
    "ru.rutube.app",
    "com.vkontakte.android",
    "com.google.android.apps.youtube.mango"
)

private val SOFT = listOf(
    "Лимит видео пройден. Закрывай и возвращайся к работе.",
    "Ты уже достаточно насмотрелся. Пора делом заняться."
)
private val HARD = listOf(
    "Хватит тупить! Работа сама себя не сделает.",
    "Какого хрена ты всё ещё в видосах? Закрывай!",
    "Ты обещал себе сосредоточиться. Не будь тряпкой."
)
private val BRUTAL = listOf(
    "Ты что, совсем охренел? Выходи из этого дерьма и работай!",
    "Каждая лишняя минута здесь — это проёбанное будущее. Закрой, блин!",
    "Хватит страдать хернёй, лентяй! Работать, живо!"
)

class WatchService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private var lastNotify = 0L

    private val loop = object : Runnable {
        override fun run() {
            try { check() } catch (_: Exception) {}
            handler.postDelayed(this, 30_000)
        }
    }

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel("bg", "Фон", NotificationManager.IMPORTANCE_MIN)
        )
        nm.createNotificationChannel(
            NotificationChannel("alert", "Пинки", NotificationManager.IMPORTANCE_HIGH).apply {
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 400, 200, 400, 200, 800)
            }
        )
        startForeground(
            1,
            Notification.Builder(this, "bg")
                .setSmallIcon(android.R.drawable.ic_menu_view)
                .setContentTitle("Focus Guard следит за тобой")
                .build()
        )
        handler.removeCallbacks(loop)
        handler.post(loop)
        return START_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacks(loop)
        super.onDestroy()
    }

    private fun check() {
        val p = getSharedPreferences("cfg", MODE_PRIVATE)
        val limitMin = p.getInt("limit", 30)
        val everyMin = p.getInt("every", 5)
        val now = System.currentTimeMillis()

        val midnight = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val ev = usm.queryEvents(midnight, now)
        val e = UsageEvents.Event()
        val starts = HashMap<String, Long>()
        var total = 0L
        while (ev.hasNextEvent()) {
            ev.getNextEvent(e)
            if (e.packageName !in VIDEO_APPS) continue
            when (e.eventType) {
                UsageEvents.Event.MOVE_TO_FOREGROUND -> starts[e.packageName] = e.timeStamp
                UsageEvents.Event.MOVE_TO_BACKGROUND ->
                    starts.remove(e.packageName)?.let { total += e.timeStamp - it }
            }
        }
        val active = starts.isNotEmpty()
        starts.values.forEach { total += now - it }
        val minutes = (total / 60_000).toInt()

        if (!active || minutes < limitMin) return
        if (now - lastNotify < everyMin * 60_000L) return
        lastNotify = now

        val over = minutes - limitMin
        val custom = (p.getString("phrases", "") ?: "")
            .lines().map { it.trim() }.filter { it.isNotEmpty() }
        val pool = if (custom.isNotEmpty()) custom else when {
            over < 15 -> SOFT
            over < 30 -> HARD
            else -> BRUTAL
        }
        val msg = pool.random()

        val n = Notification.Builder(this, "alert")
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("Уже $minutes мин в видео (лимит $limitMin)")
            .setContentText(msg)
            .setStyle(Notification.BigTextStyle().bigText(msg))
            .setAutoCancel(true)
            .build()
        getSystemService(NotificationManager::class.java).notify(2, n)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (c.getSharedPreferences("cfg", Context.MODE_PRIVATE).getBoolean("enabled", false)) {
            c.startForegroundService(Intent(c, WatchService::class.java))
        }
    }
}
