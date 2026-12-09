package com.fatisdahere.app.data

import com.fatisdahere.app.positioning.FingerprintData
import com.fatisdahere.app.positioning.PositioningParams
import com.fatisdahere.app.positioning.ReferencePoint
import com.fatisdahere.app.positioning.RoomInfo
import com.fatisdahere.app.positioning.RoomParams

enum class StatusRuangan(val value: String) {
    DRAFT("draft"),
    AKTIF("aktif"),
    NONAKTIF("nonaktif");

    companion object {
        fun from(value: String?): StatusRuangan = values().firstOrNull { it.value == value } ?: DRAFT
    }
}

data class TitikUkur(
    val label: String,
    val scans: List<Map<String, Int>>,
    val deviceModel: String = "",
    val timeMs: Long = 0L,
)

data class BatasRuangan(val mainApPrefix: String, val rssiMin: Int, val distanceMax: Double)

data class DataKalibrasi(
    val dalam: List<TitikUkur> = emptyList(),
    val luar: List<TitikUkur> = emptyList(),
    val batas: BatasRuangan? = null,
    val updatedAtMs: Long = 0L,
)

data class KalibrasiRuangan(
    val roomId: String,
    val name: String,
    val status: StatusRuangan,
    val live: DataKalibrasi? = null,
    val draft: DataKalibrasi? = null,
    val version: Int = 0,
    val bawaan: Boolean = false,
) {
    val dipakai: Boolean get() = status == StatusRuangan.AKTIF && live?.batas != null

    val kerja: DataKalibrasi get() = draft ?: live ?: DataKalibrasi()

    val adaPerubahan: Boolean
        get() {
            val d = draft ?: return false
            val l = live ?: return d.dalam.isNotEmpty() || d.luar.isNotEmpty()
            return d.dalam != l.dalam || d.batas != l.batas
        }
}

private const val PANJANG_PREFIX_AP = 14

fun slugRuangan(nama: String): String =
    nama.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')

fun ruanganBawaan(
    fingerprint: FingerprintData,
    params: PositioningParams,
): List<KalibrasiRuangan> = fingerprint.rooms.mapNotNull { info ->
    val batas = params.rooms[info.roomId] ?: return@mapNotNull null
    val titik = fingerprint.points.filter { it.roomId == info.roomId }
        .map { TitikUkur(it.label, it.scans, fingerprint.device) }
    KalibrasiRuangan(
        roomId = info.roomId,
        name = info.name,
        status = StatusRuangan.AKTIF,
        live = DataKalibrasi(titik, emptyList(), BatasRuangan(batas.mainApPrefix, batas.rssiMin, batas.distanceMax)),
        bawaan = true,
    )
}

fun gabungkanKalibrasi(
    dasar: FingerprintData,
    paramsDasar: PositioningParams,
    daftar: List<KalibrasiRuangan>,
): Pair<FingerprintData, PositioningParams> {
    val aktif = daftar.filter { it.dipakai && it.live != null && it.live.dalam.isNotEmpty() }
    val nonaktif = daftar.filter { it.status == StatusRuangan.NONAKTIF }.map { it.roomId }
    val diganti = aktif.map { it.roomId }.toSet() + nonaktif

    val titikBaru = aktif.flatMap { k ->
        k.live!!.dalam.map { ReferencePoint(k.roomId, it.label, it.scans) }
    }
    val points = dasar.points.filter { it.roomId !in diganti } + titikBaru

    val namaBaru = aktif.associate { it.roomId to it.name }
    val rooms = dasar.rooms.filter { it.roomId !in nonaktif }
        .map { RoomInfo(it.roomId, namaBaru[it.roomId] ?: it.name) } +
        aktif.filter { k -> dasar.rooms.none { it.roomId == k.roomId } }.map { RoomInfo(it.roomId, it.name) }

    val bssids = (dasar.bssids.map { it.lowercase() } +
        titikBaru.flatMap { p -> p.scans.flatMap { it.keys.map { b -> b.lowercase() } } }).distinct()

    val fingerprint = FingerprintData(
        version = if (aktif.isEmpty() && nonaktif.isEmpty()) dasar.version else "${dasar.version}-k${aktif.sumOf { it.version }}",
        device = dasar.device,
        ssid = dasar.ssid,
        missingRssi = dasar.missingRssi,
        rooms = rooms,
        bssids = bssids,
        points = points,
    )

    val paramRuangan = paramsDasar.rooms.filterKeys { it !in nonaktif } +
        aktif.associate { k ->
            val b = k.live!!.batas!!
            k.roomId to RoomParams(b.mainApPrefix, b.rssiMin, b.distanceMax)
        }
    return fingerprint to paramsDasar.copy(rooms = paramRuangan)
}

fun prefixAp(bssid: String): String = bssid.lowercase().take(PANJANG_PREFIX_AP)
