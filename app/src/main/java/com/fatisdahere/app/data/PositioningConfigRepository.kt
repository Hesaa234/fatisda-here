package com.fatisdahere.app.data

import com.fatisdahere.app.positioning.PositioningParams

interface PositioningConfigRepository {
    suspend fun load(base: PositioningParams): PositioningParams?

    suspend fun saveRoom(roomId: String, rssiMin: Int, distanceMax: Double)
}

fun terapkanConfig(base: PositioningParams, data: Map<String, Any?>): PositioningParams {
    fun angka(key: String) = data[key] as? Number
    fun peta(key: String) = (data[key] as? Map<*, *>).orEmpty()

    val rssiMin = peta("rssiMin")
    val distanceMax = peta("distanceMax")
    val prefix = peta("mainApPrefix")

    return base.copy(
        k = angka("k")?.toInt()?.takeIf { it > 0 } ?: base.k,
        minValidScans = angka("minValidScans")?.toInt()?.takeIf { it > 0 } ?: base.minValidScans,
        minKnownBssids = angka("minKnownBssids")?.toInt()?.takeIf { it >= 0 } ?: base.minKnownBssids,
        maxDisplacementM = angka("maxDisplacementM")?.toDouble()?.takeIf { it > 0 } ?: base.maxDisplacementM,
        rooms = base.rooms.mapValues { (roomId, room) ->
            room.copy(
                rssiMin = (rssiMin[roomId] as? Number)?.toInt() ?: room.rssiMin,
                distanceMax = (distanceMax[roomId] as? Number)?.toDouble() ?: room.distanceMax,
                mainApPrefix = (prefix[roomId] as? String)?.takeIf { it.isNotBlank() } ?: room.mainApPrefix,
            )
        },
    )
}
