package com.example.mygrill.data

import com.example.mygrill.core.CookMode
import com.example.mygrill.core.CookRequest
import org.json.JSONObject

/**
 * The cook under way, as it survives the app's process being killed: what was sent, what stops it
 * and since when. Without it a thermometer cook would silently lose its stop with the process.
 */
data class SavedCook(val request: CookRequest?, val autoStop: AutoStop?, val startedAt: Long?, val probeKey: String?, val savedAt: Long)

/** The last plan sent, to prefill the next one. */
data class SavedPlan(val request: CookRequest, val targetC: Int?)

object CookStore {
    fun toJson(c: SavedCook): String = JSONObject()
        .putOpt("request", c.request?.let(::request))
        .putOpt("probe", c.autoStop?.probeKey).putOpt("target", c.autoStop?.targetC).putOpt("pull", c.autoStop?.pullC)
        .putOpt("startedAt", c.startedAt).putOpt("cookProbe", c.probeKey)
        .put("savedAt", c.savedAt)
        .toString()

    fun cook(text: String?): SavedCook? = text?.let {
        runCatching {
            val o = JSONObject(it)
            SavedCook(
                request = o.optJSONObject("request")?.let(::request),
                autoStop = if (o.has("probe")) AutoStop(o.getString("probe"), o.getInt("target"), o.getInt("pull")) else null,
                startedAt = if (o.has("startedAt")) o.getLong("startedAt") else null,
                probeKey = if (o.has("cookProbe")) o.getString("cookProbe") else null,
                savedAt = o.getLong("savedAt"),
            )
        }.getOrNull()
    }

    fun toJson(p: SavedPlan): String = request(p.request).putOpt("target", p.targetC).toString()

    fun plan(text: String?): SavedPlan? = text?.let {
        runCatching {
            val o = JSONObject(it)
            SavedPlan(request(o)!!, if (o.has("target")) o.getInt("target") else null)
        }.getOrNull()
    }

    private fun request(r: CookRequest): JSONObject = JSONObject()
        .put("mode", r.mode.name).put("temp", r.temp).put("seconds", r.seconds).put("smoke", r.smoke)
        .putOpt("p0", r.probeTargetsC[0]).putOpt("p1", r.probeTargetsC[1])

    private fun request(o: JSONObject): CookRequest? = runCatching {
        CookRequest(
            mode = CookMode.valueOf(o.getString("mode")),
            temp = o.getInt("temp"),
            seconds = o.getInt("seconds"),
            smoke = o.getBoolean("smoke"),
            skipPreheat = false,
            probeTargetsC = listOf("p0", "p1").map { k -> if (o.has(k)) o.getInt(k) else null },
        ).validate()
    }.getOrNull()
}
