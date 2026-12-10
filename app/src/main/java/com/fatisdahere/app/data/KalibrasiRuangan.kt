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

fun fingerprintKosong() = FingerprintData(
    version = VERSI_DASAR,
    device = "",
    ssid = SSID_KAMPUS,
    missingRssi = RSSI_HILANG,
    rooms = emptyList(),
    bssids = emptyList(),
    points = emptyList(),
)

fun bangunDariKalibrasi(
    paramsDasar: PositioningParams,
    daftar: List<KalibrasiRuangan>,
): Pair<FingerprintData, PositioningParams> {
    val aktif = daftar.filter { it.dipakai && it.live != null && it.live.dalam.isNotEmpty() }
    val adaNonaktif = daftar.any { it.status == StatusRuangan.NONAKTIF }

    val points = aktif.flatMap { k ->
        k.live!!.dalam.map { ReferencePoint(k.roomId, it.label, it.scans) }
    }
    val rooms = aktif.map { RoomInfo(it.roomId, it.name) }
    val bssids = points.flatMap { p -> p.scans.flatMap { it.keys.map { b -> b.lowercase() } } }.distinct()

    val fingerprint = FingerprintData(
        version = if (aktif.isEmpty() && !adaNonaktif) VERSI_DASAR else "$VERSI_DASAR-k${aktif.sumOf { it.version }}",
        device = "",
        ssid = SSID_KAMPUS,
        missingRssi = RSSI_HILANG,
        rooms = rooms,
        bssids = bssids,
        points = points,
    )

    val paramRuangan = aktif.associate { k ->
        val b = k.live!!.batas!!
        k.roomId to RoomParams(b.mainApPrefix, b.rssiMin, b.distanceMax)
    }
    return fingerprint to paramsDasar.copy(rooms = paramRuangan)
}

fun prefixAp(bssid: String): String = bssid.lowercase().take(PANJANG_PREFIX_AP)
