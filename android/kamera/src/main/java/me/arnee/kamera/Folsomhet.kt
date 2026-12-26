package me.arnee.kamera

import org.json.JSONArray
import org.json.JSONObject

enum class Folsomhet(val navn: String, val min: Int, val maks: Int, private val type: String?) {
    BEVEGELSE("All bevegelse", 1, 50, null),
    PERSON("Person", 0, 100, "people"),
    KJORETOY("Kjøretøy", 0, 100, "vehicle"),
    DYR("Dyr", 0, 100, "dog_cat");

    private val objekt get() = if (type == null) "MdAlarm" else "AiAlarm"
    val les get() = "Get$objekt"
    val sett get() = "Set$objekt"

    fun sporsmal(): JSONObject = JSONObject().put("channel", 0).apply { if (type != null) put("ai_type", type) }

    fun verdi(svar: JSONObject): Int? {
        val o = svar.optJSONObject("value")?.optJSONObject(objekt) ?: return null
        val tall = when {
            type != null -> o.opt("sensitivity") as? Int
            o.optInt("useNewSens") == 1 -> o.optJSONObject("newSens")?.opt("sensDef") as? Int
            else -> snitt(o.optJSONArray("sens"))
        } ?: return null
        return (if (type == null) SNUDD - tall else tall).coerceIn(min, maks)
    }

    fun endring(ny: Int): JSONObject = JSONObject().put(
        objekt,
        if (type == null) {
            JSONObject().put("channel", 0).put("useNewSens", 1).put("newSens", JSONObject().put("sensDef", SNUDD - ny))
        } else {
            sporsmal().put("sensitivity", ny)
        },
    )

    private fun snitt(sens: JSONArray?): Int? {
        val tall = (0 until (sens?.length() ?: 0)).mapNotNull { sens?.optJSONObject(it)?.opt("sensitivity") as? Int }
        return if (tall.isEmpty()) null else Math.round(tall.average()).toInt()
    }

    private companion object {
        const val SNUDD = 51
    }
}
