package com.example.ilauncher

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable

data class AppEntry(
    val pkg: String,
    val cls: String,
    val label: String,
    val sysIcon: Drawable,
    val key: String?,
    val resId: Int,
    val category: Int
) {
    /** Fresh drawable each call so one icon can sit in several views. */
    fun drawable(ctx: Context): Drawable =
        if (resId != 0) ctx.getDrawable(resId)!!
        else (sysIcon.constantState?.newDrawable(ctx.resources) ?: sysIcon)

    fun intent(): Intent = Intent(Intent.ACTION_MAIN)
        .addCategory(Intent.CATEGORY_LAUNCHER)
        .setClassName(pkg, cls)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
}

object IconPack {
    private val rules: List<Pair<Regex, String>> = listOf(
        "\\b(phone|dialer)\\b" to "phone",
        "\\b(messages|messaging|sms|chat)\\b" to "messages",
        "\\b(chrome|browser|firefox|internet|brave|edge|opera|duckduckgo)\\b" to "safari",
        "\\bcamera\\b" to "camera",
        "\\b(photos|gallery)\\b" to "photos",
        "\\bsettings\\b" to "settings",
        "\\bclock\\b" to "clock",
        "\\bcalendar\\b" to "calendar",
        "\\bcalculator\\b" to "calculator",
        "\\bcontacts?\\b" to "contacts",
        "\\bmaps\\b" to "maps",
        "\\b(gmail|mail|email|outlook)\\b" to "mail",
        "\\b(music|spotify)\\b" to "music",
        "\\b(files|file manager|my files)\\b" to "files",
        "\\b(notes|keep|notepad)\\b" to "notes",
        "\\b(play store|galaxy store|app store)\\b" to "appstore",
        "\\bweather\\b" to "weather",
        "\\b(wallet|pay)\\b" to "wallet",
        "\\bhealth\\b" to "health",
        "\\bpodcasts?\\b" to "podcasts",
        "\\b(tv|netflix|prime video|disney|youtube)\\b" to "tv",
        "\\btranslate\\b" to "translate",
        "\\b(recorder|voice memos?)\\b" to "voicememos",
        "\\bstocks?\\b" to "stocks",
        "\\b(reminders?|tasks|to-?do)\\b" to "reminders",
        "\\b(assistant|bixby|gemini|siri)\\b" to "siri",
        "\\b(wear|watch)\\b" to "watch",
        "\\b(smartthings|google home)\\b" to "home",
        "\\b(find|find my device|find hub)\\b" to "findmy",
        "\\bnews\\b" to "news",
        "\\bbooks?\\b" to "books",
        "\\bgames?\\b" to "games",
        "\\b(freeform|drawing|sketch)\\b" to "freeform",
        "\\bfitness\\b" to "fitness",
        "\\b(measure|ruler)\\b" to "measure",
        "\\bshortcuts?\\b" to "shortcuts",
        "\\bpasswords?\\b" to "passwords",
        "\\b(slides|keynote|powerpoint)\\b" to "keynote",
        "\\b(sheets|excel|numbers)\\b" to "numbers",
        "\\b(docs|word|pages)\\b" to "pages",
        "\\b(quick share|nearby share|airdrop)\\b" to "airdrop",
        "\\b(duo|meet|facetime|zoom)\\b" to "facetime"
    ).map { Regex(it.first) to it.second }

    private val order = listOf(
        "facetime", "calendar", "photos", "camera", "mail", "clock", "reminders", "maps", "tv", "news",
        "appstore", "games", "health", "wallet", "siri", "settings", "notes", "files", "calculator",
        "contacts", "weather", "stocks", "translate", "voicememos", "podcasts", "books", "home", "findmy"
    )

    fun keyFor(label: String): String? {
        val l = label.lowercase()
        for ((re, k) in rules) if (re.containsMatchIn(l)) return k
        return null
    }

    fun orderOf(key: String?): Int {
        val i = order.indexOf(key)
        return if (i < 0) 999 else i
    }
}

object Repo {
    fun load(ctx: Context): List<AppEntry> {
        val pm = ctx.packageManager
        val q = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(q, 0)
            .filter { it.activityInfo.packageName != ctx.packageName }
            .map { ri ->
                val ai = ri.activityInfo
                val label = ri.loadLabel(pm).toString()
                val key = IconPack.keyFor(label)
                val resId = if (key != null) ctx.resources.getIdentifier("ic_$key", "drawable", ctx.packageName) else 0
                AppEntry(ai.packageName, ai.name, label, ri.loadIcon(pm), key, resId, ai.applicationInfo.category)
            }
            .distinctBy { it.pkg + "/" + it.cls }
    }
}
