package com.leonidshutov.purga

import org.json.JSONArray
import org.json.JSONObject

data class MixSoundState(
    val key: String,
    val volume: Float = 1.0f,
    val pan: Float = 0.0f
)

data class SavedMix(
    val id: String,
    val name: String,
    val sounds: List<MixSoundState>,
    val isBuiltIn: Boolean = false
)

data class PurgaBackup(
    val favorites: Set<String>,
    val volumes: Map<String, Float>,
    val pans: Map<String, Float>,
    val masterVolume: Float,
    val savedMixes: List<SavedMix>
)

internal object SavedMixCodec {
    const val MAX_BACKUP_BYTES = 2 * 1024 * 1024 // 2 MB

    fun encodeMixes(mixes: List<SavedMix>): String {
        val array = JSONArray()
        mixes.filterNot { it.isBuiltIn }.forEach { mix ->
            val soundsArray = JSONArray()
            mix.sounds.forEach { s ->
                soundsArray.put(
                    JSONObject()
                        .put("key", s.key)
                        .put("volume", s.volume.coerceIn(0f, 1f).toDouble())
                        .put("pan", s.pan.coerceIn(-1f, 1f).toDouble())
                )
            }
            array.put(
                JSONObject()
                    .put("id", mix.id)
                    .put("name", mix.name)
                    .put("sounds", soundsArray)
            )
        }
        return array.toString()
    }

    fun decodeMixes(json: String?): List<SavedMix> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(json)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    val name = obj.optString("name").trim()
                    val soundsArr = obj.optJSONArray("sounds") ?: continue
                    if (id.isBlank() || name.isBlank()) continue
                    val sounds = buildList {
                        for (j in 0 until soundsArr.length()) {
                            val s = soundsArr.optJSONObject(j) ?: continue
                            val key = s.optString("key")
                            if (key.isBlank()) continue
                            val vol = s.optDouble("volume", 1.0).let { if (it.isFinite()) it else 1.0 }
                            val pan = s.optDouble("pan", 0.0).let { if (it.isFinite()) it else 0.0 }
                            add(
                                MixSoundState(
                                    key = key,
                                    volume = vol.toFloat().coerceIn(0f, 1f),
                                    pan = pan.toFloat().coerceIn(-1f, 1f)
                                )
                            )
                        }
                    }
                    if (sounds.isNotEmpty()) {
                        add(SavedMix(id = id, name = name, sounds = sounds, isBuiltIn = false))
                    }
                }
            }
        }.getOrElse { emptyList() }
    }

    fun encodeBackup(backup: PurgaBackup): String {
        val root = JSONObject()
        root.put("version", 1)
        root.put("masterVolume", backup.masterVolume.coerceIn(0f, 1f).toDouble())
        root.put("favorites", JSONArray(backup.favorites.sorted()))

        val volumesObj = JSONObject()
        backup.volumes.forEach { (k, v) -> volumesObj.put(k, v.coerceIn(0f, 1f).toDouble()) }
        root.put("volumes", volumesObj)

        val pansObj = JSONObject()
        backup.pans.forEach { (k, v) -> pansObj.put(k, v.coerceIn(-1f, 1f).toDouble()) }
        root.put("pans", pansObj)

        root.put("savedMixes", JSONArray(encodeMixes(backup.savedMixes)))
        return root.toString(2)
    }

    fun decodeBackup(json: String?): PurgaBackup? {
        if (json.isNullOrBlank() || json.toByteArray(Charsets.UTF_8).size > MAX_BACKUP_BYTES) {
            return null
        }
        return runCatching {
            val root = JSONObject(json)
            val masterVol = root.optDouble("masterVolume", 1.0)
                .let { if (it.isFinite()) it else 1.0 }
                .toFloat()
                .coerceIn(0f, 1f)

            val favorites = buildSet {
                val arr = root.optJSONArray("favorites")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val key = arr.optString(i)
                        if (key.isNotBlank()) add(key)
                    }
                }
            }

            val volumes = decodeFloatMap(root.optJSONObject("volumes"), 0f, 1f)
            val pans = decodeFloatMap(root.optJSONObject("pans"), -1f, 1f)
            val mixes = decodeMixes(root.optJSONArray("savedMixes")?.toString())

            PurgaBackup(
                favorites = favorites,
                volumes = volumes,
                pans = pans,
                masterVolume = masterVol,
                savedMixes = mixes
            )
        }.getOrNull()
    }

    private fun decodeFloatMap(obj: JSONObject?, min: Float, max: Float): Map<String, Float> {
        if (obj == null) return emptyMap()
        return buildMap {
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val raw = (obj.opt(key) as? Number)?.toDouble() ?: continue
                if (raw.isFinite()) {
                    put(key, raw.toFloat().coerceIn(min, max))
                }
            }
        }
    }
}
