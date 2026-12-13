package com.tinta.printer

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/** All app state lives on the phone. No account, no server. */
object Store {

    const val FILE = "tinta"
    const val KEY_LANG = "lang"

    private const val KEY_HOST = "host"
    private const val KEY_NAME = "name"
    private const val KEY_PAPER = "paper"
    private const val KEY_COPIES = "copies"
    private const val KEY_MARGIN = "margin"
    private const val KEY_MODE = "mode"
    private const val KEY_AUTOCHECK = "autocheck"
    private const val KEY_JOBS = "jobs"

    const val MODE_LAN = "lan"
    const val MODE_DIRECT = "direct"

    data class Job(val time: Long, val label: String, val ok: Boolean)

    fun init(context: Context) {
        prefs(context)
    }

    fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun host(context: Context): String? = prefs(context).getString(KEY_HOST, null)

    fun printerName(context: Context): String? = prefs(context).getString(KEY_NAME, null)

    fun setPrinter(context: Context, host: String, name: String?) {
        prefs(context).edit()
            .putString(KEY_HOST, host)
            .putString(KEY_NAME, name ?: context.getString(R.string.home_printer_unknown))
            .apply()
    }

    fun forgetPrinter(context: Context) {
        prefs(context).edit().remove(KEY_HOST).remove(KEY_NAME).apply()
    }

    fun paper(context: Context): String = prefs(context).getString(KEY_PAPER, "A4") ?: "A4"

    fun setPaper(context: Context, paper: String) {
        prefs(context).edit().putString(KEY_PAPER, paper).apply()
    }

    fun copies(context: Context): Int = prefs(context).getInt(KEY_COPIES, 1).coerceIn(1, 20)

    fun setCopies(context: Context, copies: Int) {
        prefs(context).edit().putInt(KEY_COPIES, copies.coerceIn(1, 20)).apply()
    }

    fun margin(context: Context): Int = prefs(context).getInt(KEY_MARGIN, 10).coerceIn(0, 20)

    fun setMargin(context: Context, margin: Int) {
        prefs(context).edit().putInt(KEY_MARGIN, margin.coerceIn(0, 20)).apply()
    }

    fun mode(context: Context): String = prefs(context).getString(KEY_MODE, MODE_LAN) ?: MODE_LAN

    fun setMode(context: Context, mode: String) {
        prefs(context).edit().putString(KEY_MODE, mode).apply()
    }

    fun autoCheck(context: Context): Boolean = prefs(context).getBoolean(KEY_AUTOCHECK, true)

    fun setAutoCheck(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTOCHECK, enabled).apply()
    }

    fun jobs(context: Context): List<Job> {
        val raw = prefs(context).getString(KEY_JOBS, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                Job(
                    time = item.optLong("t", 0L),
                    label = item.optString("l", ""),
                    ok = item.optBoolean("o", false),
                )
            }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun addJob(context: Context, label: String, ok: Boolean) {
        val list = ArrayList<Job>()
        list.add(Job(System.currentTimeMillis(), label, ok))
        list.addAll(jobs(context).take(7))
        val array = JSONArray()
        for (job in list) {
            array.put(
                JSONObject()
                    .put("t", job.time)
                    .put("l", job.label)
                    .put("o", job.ok),
            )
        }
        prefs(context).edit().putString(KEY_JOBS, array.toString()).apply()
    }

    fun clearJobs(context: Context) {
        prefs(context).edit().remove(KEY_JOBS).apply()
    }
}
