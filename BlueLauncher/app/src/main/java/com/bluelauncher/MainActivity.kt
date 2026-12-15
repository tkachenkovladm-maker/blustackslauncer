package com.bluelauncher

import android.app.Activity
import android.app.ActivityOptions
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.Settings
import android.view.View
import android.view.animation.AnimationUtils
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.util.concurrent.Executors

class MainActivity : Activity() {

    private lateinit var root: SheetRoot
    private lateinit var homeGrid: RecyclerView
    private lateinit var appList: RecyclerView
    private lateinit var dock: LinearLayout
    private lateinit var searchInput: EditText
    private lateinit var prefs: SharedPreferences
    private lateinit var homeAdapter: AppAdapter
    private lateinit var drawerAdapter: AppAdapter

    private var apps: List<AppInfo> = emptyList()
    private var introPlayed = false
    private val io = Executors.newSingleThreadExecutor()
    private val ui = Handler(Looper.getMainLooper())

    private val pkgReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            loadApps()
        }
    }

    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION

        prefs = getSharedPreferences("launcher", MODE_PRIVATE)
        root = findViewById(R.id.root)
        homeGrid = findViewById(R.id.homeGrid)
        appList = findViewById(R.id.appList)
        dock = findViewById(R.id.dock)
        searchInput = findViewById(R.id.searchInput)

        root.setOnApplyWindowInsetsListener { v, insets ->
            v.setPadding(
                insets.systemWindowInsetLeft, insets.systemWindowInsetTop,
                insets.systemWindowInsetRight, insets.systemWindowInsetBottom
            )
            insets
        }

        root.setup(findViewById(R.id.home), findViewById(R.id.drawer), appList)
        root.onReveal = { appList.scheduleLayoutAnimation() }
        root.onClosed = {
            searchInput.setText("")
            hideKeyboard()
        }

        homeAdapter = AppAdapter({ v, a -> launch(v, a) }, { v, a -> showMenu(v, a) })
        drawerAdapter = AppAdapter({ v, a -> launch(v, a) }, { v, a -> showMenu(v, a) })

        homeGrid.layoutManager = object : GridLayoutManager(this, spanFor(8)) {
            override fun canScrollVertically(): Boolean = false
        }
        homeGrid.adapter = homeAdapter
        homeGrid.layoutAnimation = AnimationUtils.loadLayoutAnimation(this, R.anim.layout_item)

        appList.layoutManager = GridLayoutManager(this, spanFor(12))
        appList.adapter = drawerAdapter
        appList.layoutAnimation = AnimationUtils.loadLayoutAnimation(this, R.anim.layout_item)

        findViewById<View>(R.id.search).setOnClickListener {
            root.settle(true)
            ui.postDelayed({
                searchInput.requestFocus()
                (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager)
                    .showSoftInput(searchInput, InputMethodManager.SHOW_IMPLICIT)
            }, 250)
        }
        searchInput.doAfterTextChanged { drawerAdapter.filter(it?.toString().orEmpty()) }
        searchInput.setOnEditorActionListener { _, _, _ ->
            drawerAdapter.first()?.let { launch(searchInput, it) }
            true
        }

        registerReceiver(pkgReceiver, IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        })
        loadApps()
    }

    override fun onDestroy() {
        super.onDestroy()
        unregisterReceiver(pkgReceiver)
        io.shutdown()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        if (root.progress > 0f) root.settle(false) // кнопка «Домой» закрывает шторку
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (root.progress > 0f) root.settle(false)
        // лаунчер не закрывается по «Назад»
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        (homeGrid.layoutManager as GridLayoutManager).spanCount = spanFor(8)
        (appList.layoutManager as GridLayoutManager).spanCount = spanFor(12)
    }

    // ---------- данные ----------

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    /** Колонки подбираются по ширине окна — BlueStacks часто запускается в альбомной ориентации. */
    private fun spanFor(max: Int): Int {
        val dm = resources.displayMetrics
        return (dm.widthPixels / dm.density / 92f).toInt().coerceIn(4, max)
    }

    private fun loadApps() {
        val iconPx = dp(60)
        io.execute {
            val pm = packageManager
            val q = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val list = pm.queryIntentActivities(q, 0)
                .filter { it.activityInfo.packageName != packageName }
                .map {
                    AppInfo(
                        it.loadLabel(pm).toString(),
                        android.content.ComponentName(it.activityInfo.packageName, it.activityInfo.name),
                        IconFactory.make(it.loadIcon(pm), iconPx)
                    )
                }
                .sortedBy { it.label.lowercase() }
            ui.post {
                apps = list
                refresh()
            }
        }
    }

    private fun readList(name: String): List<String>? =
        if (!prefs.contains(name)) null
        else prefs.getString(name, "").orEmpty().split('\n').filter { it.isNotEmpty() }

    private fun homeKeys(): List<String> = readList("home") ?: apps.take(8).map { it.key }

    private fun dockKeys(): List<String> = readList("dock") ?: defaultDock()

    private fun defaultDock(): List<String> {
        val pm = packageManager
        val intents = listOf(
            Intent(Intent.ACTION_DIAL),
            Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_BROWSER),
            Intent(MediaStore.ACTION_IMAGE_CAPTURE),
            Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MESSAGING)
        )
        val pkgs = intents.mapNotNull {
            pm.resolveActivity(it, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
        } + listOf("com.android.vending", "com.android.settings")
        return pkgs.distinct()
            .mapNotNull { pkg -> apps.firstOrNull { it.cn.packageName == pkg }?.key }
            .take(4)
    }

    private fun refresh() {
        drawerAdapter.submit(apps)
        homeAdapter.submit(homeKeys().mapNotNull { k -> apps.find { it.key == k } })
        buildDock()
        if (!introPlayed) {
            introPlayed = true
            homeGrid.scheduleLayoutAnimation()
        }
    }

    private fun buildDock() {
        dock.removeAllViews()
        dockKeys().mapNotNull { k -> apps.find { it.key == k } }.take(5).forEach { app ->
            val v = layoutInflater.inflate(R.layout.item_app, dock, false)
            v.layoutParams = LinearLayout.LayoutParams(dp(84), LinearLayout.LayoutParams.WRAP_CONTENT)
            v.findViewById<ImageView>(R.id.icon).setImageBitmap(app.icon)
            v.findViewById<TextView>(R.id.label).visibility = View.GONE
            Springs.attachPress(v)
            v.setOnClickListener { launch(v, app) }
            v.setOnLongClickListener { showMenu(v, app); true }
            dock.addView(v)
        }
        dock.visibility = if (dock.childCount > 0) View.VISIBLE else View.GONE
    }

    // ---------- действия ----------

    private fun launch(view: View, app: AppInfo) {
        val i = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(app.cn)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        try {
            val o = ActivityOptions.makeScaleUpAnimation(view, 0, 0, view.width, view.height)
            startActivity(i, o.toBundle())
        } catch (e: Exception) {
            Toast.makeText(this, "Не удалось открыть", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showMenu(v: View, app: AppInfo) {
        val inHome = homeKeys().contains(app.key)
        val inDock = dockKeys().contains(app.key)
        val pm = PopupMenu(this, v)
        pm.menu.add(0, 1, 0, if (inHome) "Убрать с главного экрана" else "На главный экран")
        pm.menu.add(0, 2, 1, if (inDock) "Убрать из дока" else "В док")
        pm.menu.add(0, 3, 2, "О приложении")
        pm.menu.add(0, 4, 3, "Удалить")
        pm.setOnMenuItemClickListener {
            val pkg = Uri.parse("package:${app.cn.packageName}")
            when (it.itemId) {
                1 -> toggle("home", homeKeys(), app.key, 24)
                2 -> toggle("dock", dockKeys(), app.key, 5)
                3 -> startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg))
                4 -> startActivity(Intent(Intent.ACTION_DELETE, pkg))
            }
            true
        }
        pm.show()
    }

    private fun toggle(name: String, current: List<String>, key: String, max: Int) {
        val list = current.toMutableList()
        if (!list.remove(key)) {
            if (list.size >= max) {
                Toast.makeText(this, "Максимум: $max", Toast.LENGTH_SHORT).show()
                return
            }
            list.add(key)
        }
        prefs.edit().putString(name, list.joinToString("\n")).apply()
        refresh()
    }

    private fun hideKeyboard() {
        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager)
            .hideSoftInputFromWindow(searchInput.windowToken, 0)
        searchInput.clearFocus()
    }
}
