package com.jarvis.android.device

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.jarvis.android.feature.intent.IntentAnalyzer
import com.jarvis.android.memory.db.AppShortcutEntity
import com.jarvis.android.memory.db.JarvisDao
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

data class InstalledAppInfo(
    val packageName: String,
    val appName: String,
    val versionName: String,
    val isSystemApp: Boolean,
    val isFavorite: Boolean = false,
    val customVoiceAlias: String = "",
    val launchCount: Int = 0
)

/**
 * App Manager handling app discovery (via Android 11-15 compliant <queries>),
 * fuzzy bilingual search, favorite pinning, custom voice aliases, App Info, and guided uninstall.
 */
@Singleton
class InstalledAppsManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: JarvisDao,
    private val intentAnalyzer: IntentAnalyzer
) {
    private val wellKnownAliases = mapOf(
        "youtube" to listOf("com.google.android.youtube"),
        "zalo" to listOf("com.zing.zalo"),
        "chrome" to listOf("com.android.chrome"),
        "delta force" to listOf("com.proximabeta.mf.uamo", "com.garena.game.df", "com.tencent.tmgp.dfm"),
        "facebook" to listOf("com.facebook.katana", "com.facebook.lite"),
        "messenger" to listOf("com.facebook.orca"),
        "tiktok" to listOf("com.ss.android.ugc.trill", "com.zhiliaoapp.musically"),
        "maps" to listOf("com.google.android.apps.maps"),
        "ban do" to listOf("com.google.android.apps.maps"),
        "gmail" to listOf("com.google.android.gm"),
        "spotify" to listOf("com.spotify.music"),
        "telegram" to listOf("org.telegram.messenger")
    )

    fun observeShortcuts(): Flow<List<AppShortcutEntity>> = dao.observeAppShortcuts()

    suspend fun listLaunchableApps(): List<InstalledAppInfo> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolves = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(mainIntent, 0)
        }

        val shortcutsByPkg = dao.getAppShortcutsOnce().associateBy { it.packageName }

        resolves
            .mapNotNull { ri ->
                val pkg = ri.activityInfo?.packageName ?: return@mapNotNull null
                if (pkg == context.packageName) return@mapNotNull null
                val label = ri.loadLabel(pm)?.toString()?.trim().orEmpty().ifBlank { pkg }
                val pkgInfo = runCatching { pm.getPackageInfo(pkg, 0) }.getOrNull()
                val isSys = (ri.activityInfo.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0
                val shortcut = shortcutsByPkg[pkg]
                InstalledAppInfo(
                    packageName = pkg,
                    appName = label,
                    versionName = pkgInfo?.versionName ?: "1.0",
                    isSystemApp = isSys,
                    isFavorite = shortcut?.isFavorite ?: false,
                    customVoiceAlias = shortcut?.customVoiceAlias.orEmpty(),
                    launchCount = shortcut?.launchCount ?: 0
                )
            }
            .distinctBy { it.packageName }
            .sortedWith(compareByDescending<InstalledAppInfo> { it.isFavorite }.thenBy { it.appName.lowercase() })
    }

    suspend fun findBestMatchingApp(query: String): InstalledAppInfo? {
        val normQuery = intentAnalyzer.normalizeForMatch(query)
        if (normQuery.isBlank()) return null
        val apps = listLaunchableApps()

        // 1. Custom voice alias match
        apps.firstOrNull { app ->
            app.customVoiceAlias.isNotBlank() &&
                intentAnalyzer.normalizeForMatch(app.customVoiceAlias) == normQuery
        }?.let { return it }

        // 2. Exact normalized app name or package match
        apps.firstOrNull { app ->
            intentAnalyzer.normalizeForMatch(app.appName) == normQuery ||
                app.packageName.equals(query.trim(), ignoreCase = true)
        }?.let { return it }

        // 3. Well-known package aliases
        wellKnownAliases[normQuery]?.let { candidates ->
            apps.firstOrNull { it.packageName in candidates }?.let { return it }
        }

        // 4. Contains / prefix fuzzy match
        return apps.firstOrNull { app ->
            val normName = intentAnalyzer.normalizeForMatch(app.appName)
            normName.contains(normQuery) || normQuery.contains(normName)
        }
    }

    suspend fun launchApp(packageName: String): Boolean {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(launchIntent)
            val existing = dao.getAppShortcutsOnce().firstOrNull { it.packageName == packageName }
            val label = existing?.displayName ?: packageName
            dao.upsertAppShortcut(
                (existing ?: AppShortcutEntity(packageName = packageName, displayName = label))
                    .copy(launchCount = (existing?.launchCount ?: 0) + 1)
            )
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun toggleFavorite(app: InstalledAppInfo) {
        val existing = dao.getAppShortcutsOnce().firstOrNull { it.packageName == app.packageName }
        dao.upsertAppShortcut(
            AppShortcutEntity(
                packageName = app.packageName,
                displayName = app.appName,
                customVoiceAlias = existing?.customVoiceAlias ?: app.customVoiceAlias,
                isFavorite = !(existing?.isFavorite ?: app.isFavorite),
                launchCount = existing?.launchCount ?: app.launchCount
            )
        )
    }

    suspend fun saveCustomAlias(app: InstalledAppInfo, alias: String) {
        val existing = dao.getAppShortcutsOnce().firstOrNull { it.packageName == app.packageName }
        dao.upsertAppShortcut(
            AppShortcutEntity(
                packageName = app.packageName,
                displayName = app.appName,
                customVoiceAlias = alias.trim(),
                isFavorite = existing?.isFavorite ?: app.isFavorite,
                launchCount = existing?.launchCount ?: app.launchCount
            )
        )
    }

    fun openAppInfo(packageName: String) {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", packageName, null)
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    fun requestSystemUninstallDialog(packageName: String) {
        // Opens official Android uninstall confirmation screen; never silently uninstalls.
        val intent = Intent(Intent.ACTION_DELETE, Uri.fromParts("package", packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
            .onFailure { openAppInfo(packageName) }
    }
}
