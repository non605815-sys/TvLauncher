package com.example.tvlauncher

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.ResolveInfo
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.*

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("launcher", MODE_PRIVATE) }
    private var lastFocused: String? = null
    private var focusTarget: View? = null

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onResume() {
        super.onResume()
        render()
    }

    // Лаунчер — домашний экран, «Назад» из него никуда не ведёт
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {}

    private fun loadApps(): List<ResolveInfo> {
        // TV-приложения идут первыми, затем обычные (установленные вручную)
        return listOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER)
            .flatMap { packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(it), 0) }
            .distinctBy { it.activityInfo.packageName }
            .filter { it.activityInfo.packageName != packageName }
            .sortedBy { it.loadLabel(packageManager).toString().lowercase() }
    }

    private fun favorites(): Set<String> = prefs.getStringSet("fav", emptySet())!!.toSet()

    private fun render() {
        focusTarget = null
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(48), dp(27), dp(48), dp(27))
            clipChildren = false
            clipToPadding = false
        }

        val top = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        top.addView(TextClock(this).apply {
            format24Hour = "HH:mm"
            format12Hour = "HH:mm"
            textSize = 36f
            setTextColor(Color.WHITE)
        }, LinearLayout.LayoutParams(0, -2, 1f))
        top.addView(button("Главный экран") { open(Intent(Settings.ACTION_HOME_SETTINGS)) })
        top.addView(button("Настройки") { open(Intent(Settings.ACTION_SETTINGS)) })
        root.addView(top)

        val apps = loadApps()
        val fav = apps.filter { it.activityInfo.packageName in favorites() }
        if (fav.isNotEmpty()) {
            root.addView(header("Избранное"))
            val row = LinearLayout(this).apply { clipChildren = false }
            fav.forEach { row.addView(card(it)) }
            root.addView(HorizontalScrollView(this).apply {
                clipChildren = false
                addView(row)
            })
        }
        root.addView(header("Все приложения"))
        val grid = GridLayout(this).apply { columnCount = 5; clipChildren = false }
        apps.forEach { grid.addView(card(it)) }
        root.addView(grid)

        setContentView(ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#101218"))
            clipChildren = false
            addView(root)
        })
        focusTarget?.let { v -> v.post { v.requestFocus() } }
    }

    private fun header(title: String) = TextView(this).apply {
        text = title
        textSize = 20f
        setTextColor(Color.LTGRAY)
        setPadding(dp(6), dp(20), 0, dp(8))
    }

    private fun button(title: String, action: () -> Unit) = Button(this).apply {
        text = title
        setOnClickListener { action() }
    }

    private fun background(focused: Boolean) = GradientDrawable().apply {
        cornerRadius = dp(12).toFloat()
        setColor(Color.parseColor(if (focused) "#343A4D" else "#1C1F2A"))
        if (focused) setStroke(dp(3), Color.WHITE)
    }

    private fun card(app: ResolveInfo): View {
        val pkg = app.activityInfo.packageName
        val label = app.loadLabel(packageManager).toString()
        val image = ImageView(this).apply {
            val banner = app.activityInfo.loadBanner(packageManager)
            setImageDrawable(banner ?: app.loadIcon(packageManager))
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            isFocusable = true
            isClickable = true
            background = background(false)
            setPadding(dp(8), dp(8), dp(8), dp(8))
            addView(image, LinearLayout.LayoutParams(-1, dp(68)))
            addView(TextView(context).apply {
                text = label
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(Color.WHITE)
            })
        }
        card.layoutParams = LinearLayout.LayoutParams(dp(160), dp(112)).apply { setMargins(dp(6), dp(6), dp(6), dp(6)) }
        card.setOnFocusChangeListener { v, focused ->
            v.background = background(focused)
            val scale = if (focused) 1.08f else 1f
            v.animate().scaleX(scale).scaleY(scale).setDuration(120).start()
            if (focused) lastFocused = pkg
        }
        card.setOnClickListener {
            val intent = packageManager.getLeanbackLaunchIntentForPackage(pkg)
                ?: packageManager.getLaunchIntentForPackage(pkg)
            intent?.let { open(it) }
        }
        card.setOnLongClickListener { menu(pkg, label); true }
        if (focusTarget == null && (lastFocused == null || lastFocused == pkg)) focusTarget = card
        return card
    }

    private fun menu(pkg: String, label: String) {
        val isFav = pkg in favorites()
        val items = arrayOf(if (isFav) "Убрать из избранного" else "В избранное", "О приложении", "Удалить")
        AlertDialog.Builder(this).setTitle(label).setItems(items) { _, i ->
            val uri = Uri.parse("package:$pkg")
            when (i) {
                0 -> {
                    val set = if (isFav) favorites() - pkg else favorites() + pkg
                    prefs.edit().putStringSet("fav", set).apply()
                    render()
                }
                1 -> open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri))
                2 -> open(Intent(Intent.ACTION_DELETE, uri))
            }
        }.show()
    }

    private fun open(intent: Intent) {
        try {
            startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(this, "Не удалось открыть на этом устройстве", Toast.LENGTH_SHORT).show()
        }
    }
}
