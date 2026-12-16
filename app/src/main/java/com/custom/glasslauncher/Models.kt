package com.custom.glasslauncher

import android.content.Context
import android.graphics.Bitmap
import org.json.JSONArray
import org.json.JSONObject

data class AppEntry(
    val label: String,
    val packageName: String,
    val icon: Bitmap
)

sealed class HomeItem {
    abstract val stableId: String

    data class App(val packageName: String) : HomeItem() {
        override val stableId: String get() = "app_$packageName"
    }

    data class Folder(
        val id: String,
        val name: String,
        val packages: List<String>
    ) : HomeItem() {
        override val stableId: String get() = "folder_$id"
    }
}

data class LauncherSettings(
    val gridColumns: Int = 4,
    val iconCornerDp: Int = 18,
    val iconSizeDp: Int = 56,
    val showLabels: Boolean = true,
    val wallpaperDimAlpha: Float = 0.16f
)

data class LauncherLayout(
    val dockPackages: List<String>,
    val pages: List<List<HomeItem>>
)

object LauncherStorage {
    private const val PREFS_NAME = "glass_launcher_prefs"
    private const val KEY_LAYOUT = "layout_json"
    private const val KEY_GRID_COLS = "grid_cols"
    private const val KEY_CORNER_DP = "corner_dp"
    private const val KEY_ICON_SIZE = "icon_size"
    private const val KEY_SHOW_LABELS = "show_labels"
    private const val KEY_DIM_ALPHA = "dim_alpha"

    fun saveSettings(context: Context, settings: LauncherSettings) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_GRID_COLS, settings.gridColumns)
            .putInt(KEY_CORNER_DP, settings.iconCornerDp)
            .putInt(KEY_ICON_SIZE, settings.iconSizeDp)
            .putBoolean(KEY_SHOW_LABELS, settings.showLabels)
            .putFloat(KEY_DIM_ALPHA, settings.wallpaperDimAlpha)
            .apply()
    }

    fun loadSettings(context: Context): LauncherSettings {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return LauncherSettings(
            gridColumns = prefs.getInt(KEY_GRID_COLS, 4).coerceIn(4, 5),
            iconCornerDp = prefs.getInt(KEY_CORNER_DP, 18).coerceIn(8, 28),
            iconSizeDp = prefs.getInt(KEY_ICON_SIZE, 56).coerceIn(46, 66),
            showLabels = prefs.getBoolean(KEY_SHOW_LABELS, true),
            wallpaperDimAlpha = prefs.getFloat(KEY_DIM_ALPHA, 0.16f).coerceIn(0f, 0.55f)
        )
    }

    fun saveLayout(context: Context, layout: LauncherLayout) {
        val root = JSONObject()
        val dockArr = JSONArray()
        layout.dockPackages.forEach { dockArr.put(it) }
        root.put("dock", dockArr)

        val pagesArr = JSONArray()
        layout.pages.forEach { page ->
            val itemsArr = JSONArray()
            page.forEach { item ->
                val obj = JSONObject()
                when (item) {
                    is HomeItem.App -> {
                        obj.put("type", "app")
                        obj.put("pkg", item.packageName)
                    }
                    is HomeItem.Folder -> {
                        obj.put("type", "folder")
                        obj.put("id", item.id)
                        obj.put("name", item.name)
                        val pkgs = JSONArray()
                        item.packages.forEach { pkgs.put(it) }
                        obj.put("pkgs", pkgs)
                    }
                }
                itemsArr.put(obj)
            }
            pagesArr.put(itemsArr)
        }
        root.put("pages", pagesArr)

        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LAYOUT, root.toString())
            .apply()
    }

    fun loadLayout(context: Context): LauncherLayout? {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LAYOUT, null) ?: return null

        return runCatching {
            val root = JSONObject(raw)
            val dock = mutableListOf<String>()
            val dockArr = root.optJSONArray("dock") ?: JSONArray()
            for (i in 0 until dockArr.length()) {
                dock.add(dockArr.getString(i))
            }

            val pages = mutableListOf<List<HomeItem>>()
            val pagesArr = root.optJSONArray("pages") ?: JSONArray()
            for (p in 0 until pagesArr.length()) {
                val itemsArr = pagesArr.getJSONArray(p)
                val pageItems = mutableListOf<HomeItem>()
                for (i in 0 until itemsArr.length()) {
                    val obj = itemsArr.getJSONObject(i)
                    when (obj.optString("type")) {
                        "app" -> {
                            val pkg = obj.optString("pkg")
                            if (pkg.isNotEmpty()) pageItems.add(HomeItem.App(pkg))
                        }
                        "folder" -> {
                            val id = obj.optString("id")
                            val name = obj.optString("name", "Folder")
                            val pkgsArr = obj.optJSONArray("pkgs") ?: JSONArray()
                            val pkgs = mutableListOf<String>()
                            for (k in 0 until pkgsArr.length()) {
                                pkgs.add(pkgsArr.getString(k))
                            }
                            if (id.isNotEmpty()) {
                                pageItems.add(HomeItem.Folder(id, name, pkgs))
                            }
                        }
                    }
                }
                pages.add(pageItems)
            }

            if (pages.isEmpty()) pages.add(emptyList())
            LauncherLayout(dockPackages = dock, pages = pages)
        }.getOrNull()
    }

    fun clearLayout(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_LAYOUT)
            .apply()
    }
}