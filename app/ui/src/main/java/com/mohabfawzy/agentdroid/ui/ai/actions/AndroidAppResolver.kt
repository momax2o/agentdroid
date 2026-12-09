package com.mohabfawzy.agentdroid.ui.ai.actions

import android.content.Context
import android.content.pm.LauncherApps
import android.os.Process
import com.mohabfawzy.agentdroid.ai.model.AppMatch
import com.mohabfawzy.agentdroid.ai.model.AppResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** [apps] are (label, packageName). An exact label wins, then names starting with the query, then containing it. */
fun pickApp(apps: List<Pair<String, String>>, query: String): AppMatch {
    val q = query.trim().lowercase()
    if (q.isEmpty()) return AppMatch.None
    val distinct = apps.distinct()
    val levels = listOf<(String) -> Boolean>({ it == q }, { it.startsWith(q) }, { it.contains(q) })
    for (matches in levels) {
        val found = distinct.filter { matches(it.first.trim().lowercase()) }
        when {
            found.isEmpty() -> continue
            found.size == 1 -> return AppMatch.One(found.single().first, found.single().second)
            else -> return AppMatch.Several(found.take(3).map { it.first })
        }
    }
    return AppMatch.None
}

class AndroidAppResolver(private val context: Context) : AppResolver {
    override suspend fun resolve(name: String): AppMatch {
        val apps = withContext(Dispatchers.IO) {
            val launcherApps = context.getSystemService(LauncherApps::class.java) ?: return@withContext emptyList()
            launcherApps.getActivityList(null, Process.myUserHandle())
                .map { it.label.toString() to it.applicationInfo.packageName }
        }
        return pickApp(apps, name)
    }
}
