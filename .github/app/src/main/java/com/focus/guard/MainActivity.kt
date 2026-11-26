package com.focus.guard

import android.Manifest
import android.app.Activity
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.provider.Settings
import android.text.InputType
import android.view.ViewGroup
import android.widget.*

class MainActivity : Activity() {

    private fun hasUsageAccess(): Boolean {
        val ops = getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        return ops.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName
        ) == AppOpsManager.MODE_ALLOWED
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        val p = getSharedPreferences("cfg", MODE_PRIVATE)
        val pad = (16 * resources.displayMetrics.density).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad * 2, pad, pad)
        }
        fun label(t: String) = TextView(this).apply { text = t; setPadding(0, pad, 0, 0) }
        fun num(v: Int) = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER; setText(v.toString())
        }

        val status = TextView(this).apply { textSize = 16f }
        val limit = num(p.getInt("limit", 30))
        val every = num(p.getInt("every", 5))
        val phrases = EditText(this).apply {
            setText(p.getString("phrases", ""))
            hint = "По одной фразе в строке. Пусто = стандартные жёсткие"
            minLines = 4
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        }
        val save = Button(this).apply { text = "Сохранить и запустить" }
        val stop = Button(this).apply { text = "Остановить" }
        val access = Button(this).apply { text = "Выдать доступ к статистике" }

        root.addView(status)
        root.addView(access)
        root.addView(label("Лимит видео за день (минут)")); root.addView(limit)
        root.addView(label("Повторять уведомление каждые (минут)")); root.addView(every)
        root.addView(label("Свои фразы")); root.addView(phrases)
        root.addView(save); root.addView(stop)

        fun refresh() {
            status.text = if (hasUsageAccess()) "Доступ выдан ✔" else "Нет доступа к статистике ✖"
        }
        refresh()

        access.setOnClickListener {
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        }
        save.setOnClickListener {
            if (!hasUsageAccess()) {
                Toast.makeText(this, "Сначала выдай доступ к статистике", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            p.edit()
                .putInt("limit", limit.text.toString().toIntOrNull() ?: 30)
                .putInt("every", (every.text.toString().toIntOrNull() ?: 5).coerceAtLeast(1))
                .putString("phrases", phrases.text.toString())
                .putBoolean("enabled", true)
                .apply()
            startForegroundService(Intent(this, WatchService::class.java))
            Toast.makeText(this, "Работает. Попробуй не залипать.", Toast.LENGTH_SHORT).show()
        }
        stop.setOnClickListener {
            p.edit().putBoolean("enabled", false).apply()
            stopService(Intent(this, WatchService::class.java))
        }

        setContentView(ScrollView(this).apply {
            addView(root, ViewGroup.LayoutParams(-1, -2))
        })
    }
}
