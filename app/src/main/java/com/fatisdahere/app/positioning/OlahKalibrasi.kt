package com.fatisdahere.app.positioning

import kotlin.math.roundToInt

data class SkorScan(
    val jarak: Double,
    val apDominan: Boolean,
    val rssiTerkuat: Int,
    val mayoritas: Boolean,
)

data class RingkasanOlah(
    val dalamDiterima: Int,
    val dalamTotal: Int,
    val luarDitolak: Int,
    val luarTotal: Int,
) {
    val persenDalam: Int get() = if (dalamTotal == 0) 0 else (dalamDiterima * 100.0 / dalamTotal).roundToInt()
    val persenLuar: Int get() = if (luarTotal == 0) 0 else (luarDitolak * 100.0 / luarTotal).roundToInt()
}

class HasilOlah(
    val prefixAp: String,
    val dominasiAp: Double,
    val rssiMinSaran: Int,
    val jarakMaxSaran: Double,
    val skorDalam: List<List<SkorScan>>,
    val skorLuar: List<List<SkorScan>>,
    val peringatan: List<String>,
) {
    val jarakDalam: List<Double> = skorDalam.flatten().map { it.jarak }.filter { !it.isNaN() && it < JARAK_TAK_TERHINGGA }
    val jarakLuar: List<Double> = skorLuar.flatten().map { it.jarak }.filter { !it.isNaN() && it < JARAK_TAK_TERHINGGA }

    fun ringkas(rssiMin: Int, jarakMax: Double, minValid: Int = 2): RingkasanOlah {
        val dalam = skorDalam.count { titikDiterima(it, rssiMin, jarakMax, minValid) }
        val luar = skorLuar.count { !titikDiterima(it, rssiMin, jarakMax, minValid) }
        return RingkasanOlah(dalam, skorDalam.size, luar, skorLuar.size)
    }

    companion object {
        const val JARAK_TAK_TERHINGGA = 1.0e8
    }
}

fun scanLolos(s: SkorScan, rssiMin: Int, jarakMax: Double): Boolean =
    s.apDominan && s.rssiTerkuat >= rssiMin && s.mayoritas && s.jarak <= jarakMax

fun titikDiterima(scans: List<SkorScan>, rssiMin: Int, jarakMax: Double, minValid: Int): Boolean {
    if (scans.isEmpty()) return false
    val perlu = minOf(minValid, scans.size)
    return scans.count { scanLolos(it, rssiMin, jarakMax) } >= perlu
}

data class Penilaian(val siap: Boolean, val cukupData: Boolean, val pesan: String)

object OlahKalibrasi {
    const val MIN_TITIK_DALAM = 12
    const val MIN_TITIK_LUAR = 4
    private const val PANJANG_PREFIX = 14
    private const val K = 3

    fun persentil(nilai: List<Double>, p: Double): Double {
        if (nilai.isEmpty()) return Double.NaN
        val urut = nilai.sorted()
        val posisi = p / 100.0 * (urut.size - 1)
        val bawah = posisi.toInt()
        val atas = minOf(bawah + 1, urut.size - 1)
        return urut[bawah] + (urut[atas] - urut[bawah]) * (posisi - bawah)
    }

    private fun bulatSetengah(x: Double) = (x * 2).roundToInt() / 2.0

    fun hitung(
        roomId: String,
        lain: List<ReferencePoint>,
        dalam: List<ReferencePoint>,
        luar: List<ReferencePoint>,
        missingRssi: Int = -100,
    ): HasilOlah? {
        if (dalam.size < 2) return null
        val scanDalam = dalam.flatMap { it.scans }.filter { it.isNotEmpty() }
        if (scanDalam.isEmpty()) return null

        val terkuat = scanDalam.map { s -> s.maxByOrNull { it.value }!! }
        val hitungPrefix = terkuat.groupingBy { it.key.lowercase().take(PANJANG_PREFIX) }.eachCount()
        val prefix = hitungPrefix.maxByOrNull { it.value }!!.key
        val dominasi = hitungPrefix.getValue(prefix).toDouble() / terkuat.size

        val rssiDominan = terkuat.filter { it.key.lowercase().startsWith(prefix) }.map { it.value.toDouble() }
            .ifEmpty { terkuat.map { it.value.toDouble() } }
        val rssiMin = (persentil(rssiDominan, 5.0) - 3).roundToInt().coerceIn(-95, -50)

        val skorDalam = dalam.indices.map { i ->
            val referensi = lain + dalam.filterIndexed { j, _ -> j != i }
            val mesin = buatMesin(roomId, prefix, referensi, missingRssi)
            dalam[i].scans.filter { it.isNotEmpty() }.map { skor(mesin, roomId, it) }
        }
        val mesinPenuh = buatMesin(roomId, prefix, lain + dalam, missingRssi)
        val skorLuar = luar.map { titik ->
            titik.scans.filter { it.isNotEmpty() }.map { skor(mesinPenuh, roomId, it) }
        }

        val dalamRelevan = skorDalam.flatten()
            .filter { it.apDominan && it.rssiTerkuat >= rssiMin && it.mayoritas }.map { it.jarak }
            .ifEmpty { skorDalam.flatten().map { it.jarak } }
            .filter { !it.isNaN() && it < HasilOlah.JARAK_TAK_TERHINGGA }
        val luarRelevan = skorLuar.flatten()
            .filter { it.apDominan && it.rssiTerkuat >= rssiMin && it.mayoritas }.map { it.jarak }
            .filter { !it.isNaN() && it < HasilOlah.JARAK_TAK_TERHINGGA }

        val peringatan = mutableListOf<String>()
        val p95 = persentil(dalamRelevan, 95.0)
        val saran: Double = when {
            dalamRelevan.isEmpty() -> 30.0
            luar.isEmpty() -> p95 * 1.15
            luarRelevan.isEmpty() -> p95 * 1.10
            else -> {
                val minLuar = persentil(luarRelevan, 10.0)
                if (minLuar > p95) {
                    (p95 + minLuar) / 2
                } else {
                    peringatan += "Jarak titik luar dan dalam saling tumpang tindih. Tambah titik luar atau titik dalam agar batas lebih jelas."
                    persentil(dalamRelevan, 90.0)
                }
            }
        }

        if (dalam.size < MIN_TITIK_DALAM) {
            peringatan += "Titik dalam baru ${dalam.size} dari minimal $MIN_TITIK_DALAM. Hasil hitung belum bisa diandalkan."
        }
        if (luar.isEmpty()) {
            peringatan += "Belum ada titik luar. Batas hanya diperkirakan dari titik dalam, jadi penolakan orang di luar ruangan belum teruji."
        } else if (luar.size < MIN_TITIK_LUAR) {
            peringatan += "Titik luar baru ${luar.size} dari minimal $MIN_TITIK_LUAR."
        }
        if (dominasi < 0.6) {
            val persen = (dominasi * 100).roundToInt()
            peringatan += "AP utama hanya terkuat di $persen% scan. Sinyal ruangan ini mungkin bercampur dengan ruang sebelah."
        }

        return HasilOlah(
            prefixAp = prefix,
            dominasiAp = dominasi,
            rssiMinSaran = rssiMin,
            jarakMaxSaran = bulatSetengah(saran.coerceIn(1.0, 150.0)),
            skorDalam = skorDalam,
            skorLuar = skorLuar,
            peringatan = peringatan,
        )
    }

    fun nilai(hasil: HasilOlah, rssiMin: Int, jarakMax: Double, jumlahDalam: Int): Penilaian {
        val r = hasil.ringkas(rssiMin, jarakMax)
        val cukup = jumlahDalam >= MIN_TITIK_DALAM
        val luarBaik = r.luarTotal == 0 || r.persenLuar >= 90
        val dalamBaik = r.persenDalam >= 85
        return when {
            !cukup -> Penilaian(false, false, "Titik dalam masih kurang dari $MIN_TITIK_DALAM.")
            dalamBaik && luarBaik && r.luarTotal > 0 -> Penilaian(true, true, "Data cukup dan batas memisahkan titik dalam dan luar dengan baik.")
            dalamBaik && luarBaik -> Penilaian(false, true, "Titik dalam sudah baik, tetapi belum ada titik luar untuk menguji penolakan.")
            !dalamBaik -> Penilaian(false, true, "Terlalu banyak titik dalam yang ditolak. Longgarkan batas atau perbaiki titik.")
            else -> Penilaian(false, true, "Terlalu banyak titik luar yang lolos. Ketatkan batas atau tambah titik.")
        }
    }

    private fun buatMesin(roomId: String, prefix: String, referensi: List<ReferencePoint>, missingRssi: Int): KnnPositioningEngine {
        val bssids = referensi.flatMap { p -> p.scans.flatMap { it.keys.map { b -> b.lowercase() } } }.distinct()
        val fingerprint = FingerprintData(
            version = "olah",
            device = "",
            ssid = "",
            missingRssi = missingRssi,
            rooms = referensi.map { it.roomId }.plus(roomId).distinct().map { RoomInfo(it, it) },
            bssids = bssids,
            points = referensi,
        )
        val params = PositioningParams(
            k = K,
            minValidScans = 1,
            maxDisplacementM = 1000.0,
            rooms = mapOf(roomId to RoomParams(prefix, -200, 1.0e9)),
            minKnownBssids = 0,
        )
        return KnnPositioningEngine(fingerprint, params)
    }

    private fun skor(mesin: KnnPositioningEngine, roomId: String, scan: Map<String, Int>): SkorScan {
        val e = mesin.evaluateScan(WifiScan(scan.map { WifiReading(it.key, it.value) }, 0L, true), roomId)
        val jarak = e.verdict.knnDistance
        return SkorScan(
            jarak = if (jarak.isNaN()) HasilOlah.JARAK_TAK_TERHINGGA else jarak,
            apDominan = e.apDominant,
            rssiTerkuat = e.strongest?.rssi ?: -127,
            mayoritas = e.roomMajority,
        )
    }
}
