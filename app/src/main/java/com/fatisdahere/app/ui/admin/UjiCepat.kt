package com.fatisdahere.app.ui.admin

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.fatisdahere.app.data.KalibrasiRuangan
import com.fatisdahere.app.data.KnnTest
import com.fatisdahere.app.data.RawScan
import com.fatisdahere.app.data.TestPosition
import com.fatisdahere.app.di.AppContainer
import com.fatisdahere.app.positioning.KnnPositioningEngine
import com.fatisdahere.app.positioning.ScanEvaluation
import com.fatisdahere.app.sensing.hasLocationPermission
import com.fatisdahere.app.sensing.wifiEnvironmentProblem
import com.fatisdahere.app.ui.components.*
import com.fatisdahere.app.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.roundToInt

private const val SCAN_UJI = 3
private const val BATAS_SCAN = 4
private const val JENDELA_MS = 120_000L

private class HasilUji(val test: KnnTest, val sesuai: Boolean)

private fun lolosScan(e: ScanEvaluation, rssiMin: Int, jarakMax: Double): Boolean {
    val terkuat = e.strongest ?: return false
    return e.fresh && e.enoughBssids && e.apDominant && terkuat.rssi >= rssiMin &&
        e.roomMajority && e.verdict.knnDistance <= jarakMax
}

private fun alasanScan(e: ScanEvaluation, rssiMin: Int, jarakMax: Double): String? = when {
    !e.fresh -> "STALE_SCAN"
    e.strongest == null -> "NO_SIGNAL"
    !e.enoughBssids -> "FEW_BSSID"
    !e.apDominant -> "ROOM_AP_NOT_DOMINANT"
    e.strongest.rssi < rssiMin -> "RSSI_TOO_WEAK"
    !e.roomMajority -> "WRONG_ROOM"
    e.verdict.knnDistance > jarakMax -> "TOO_FAR"
    else -> null
}

private fun jelaskan(alasan: String?): String = when (alasan) {
    "STALE_SCAN" -> "Scan basi karena Android membatasi frekuensi scan. Tunggu lalu ulangi."
    "NO_SIGNAL" -> "Tidak ada sinyal Wi-Fi yang terbaca."
    "FEW_BSSID" -> "Terlalu sedikit AP yang dikenal. Kemungkinan jauh dari area kalibrasi."
    "ROOM_AP_NOT_DOMINANT" -> "AP utama ruangan bukan yang terkuat di posisi ini."
    "RSSI_TOO_WEAK" -> "Sinyal terkuat lebih lemah dari RSSI minimal."
    "WRONG_ROOM" -> "Pola sinyal lebih mirip ruangan lain."
    "TOO_FAR" -> "Pola sinyal terlalu berbeda dari titik-titik ruangan (melewati batas jarak)."
    else -> "Tidak diketahui."
}

private fun persenTeks(a: Int, b: Int) = if (b == 0) "-" else "${(a * 100.0 / b).roundToInt()}%"

private fun angka1(v: Double?) = if (v == null) "-" else String.format(Locale.US, "%.1f", v)

private fun rataJarak(daftar: List<KnnTest>): Double? =
    daftar.mapNotNull { it.avgDistance }.takeIf { it.isNotEmpty() }?.average()

private fun susunRekap(namaRuangan: String, versi: String, riwayat: List<KnnTest>): String {
    val dalam = riwayat.filter { it.position == TestPosition.DALAM }
    val luar = riwayat.filter { it.position == TestPosition.LUAR }
    val dalamBenar = dalam.count { it.accepted }
    val luarBenar = luar.count { !it.accepted }
    val waktu = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
    val baris = StringBuilder()
    baris.appendLine("Ruangan: $namaRuangan")
    baris.appendLine("Versi data: $versi")
    baris.appendLine("Dalam diterima: $dalamBenar dari ${dalam.size}")
    baris.appendLine("Luar ditolak: $luarBenar dari ${luar.size}")
    baris.appendLine("Salah tolak: ${dalam.size - dalamBenar}")
    baris.appendLine("Salah terima: ${luar.size - luarBenar}")
    baris.appendLine("Akurasi: ${persenTeks(dalamBenar + luarBenar, riwayat.size)}")
    baris.appendLine("Rata-rata jarak dalam: ${angka1(rataJarak(dalam))}")
    baris.appendLine("Rata-rata jarak luar: ${angka1(rataJarak(luar))}")
    baris.appendLine()
    baris.appendLine("waktu,posisi,keputusan,scan_lolos,jarak_rata2,rssi_min,jarak_maks,hp,alasan")
    riwayat.sortedBy { it.createdAtMs }.forEach { t ->
        baris.appendLine(
            listOf(
                waktu.format(Date(t.createdAtMs)),
                t.position.label,
                if (t.accepted) "diterima" else "ditolak",
                "${t.validScans}/${t.scans.size}",
                angka1(t.avgDistance),
                t.rssiMin.toString(),
                angka1(t.distanceMax),
                t.deviceModel,
                t.reason ?: "-"
            ).joinToString(",")
        )
    }
    return baris.toString()
}

@Composable
fun LayarUji(
    username: String,
    userId: String,
    k: KalibrasiRuangan,
    container: AppContainer,
    onBack: () -> Unit,
    onProfileClick: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    val params = container.positioningParams
    val fingerprint = container.fingerprint
    val batas = params.rooms[k.roomId]
    val engine = remember(fingerprint, params) { KnnPositioningEngine(fingerprint, params) }
    val repo = container.kalibrasiRepository

    var tab by remember { mutableStateOf(0) }
    var memindai by remember { mutableStateOf(false) }
    var progres by remember { mutableStateOf(0) }
    var galat by remember { mutableStateOf<String?>(null) }
    var pesanSimpan by remember { mutableStateOf<String?>(null) }
    var hasil by remember { mutableStateOf<HasilUji?>(null) }
    var riwayat by remember { mutableStateOf<List<KnnTest>>(emptyList()) }
    var versiRiwayat by remember { mutableStateOf(0) }
    var throttleMati by remember { mutableStateOf(false) }
    val waktuScan = remember { mutableStateListOf<Long>() }
    var sekarang by remember { mutableStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            sekarang = System.currentTimeMillis()
            delay(1000)
        }
    }

    LaunchedEffect(k.roomId, versiRiwayat) {
        try {
            riwayat = repo.testsForRoom(k.roomId)
                .filter { it.fingerprintVersion == fingerprint.version }
                .sortedByDescending { it.createdAtMs }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            galat = pesanGalat(e)
        }
    }

    val terakhir = waktuScan.filter { sekarang - it < JENDELA_MS }.sorted()
    val harusExpire = terakhir.size + SCAN_UJI - BATAS_SCAN
    val tunggu = if (!throttleMati && harusExpire > 0) {
        ((terakhir[harusExpire - 1] + JENDELA_MS - sekarang) / 1000).coerceAtLeast(1)
    } else 0L

    val posisi = if (tab == 0) TestPosition.DALAM else TestPosition.LUAR

    fun uji() {
        val b = batas ?: return
        val masalah = wifiEnvironmentProblem(context)
        if (masalah != null) {
            galat = masalah
            return
        }
        galat = null
        pesanSimpan = null
        scope.launch {
            memindai = true
            progres = 0
            try {
                val scans = container.wifiScanner.scan(SCAN_UJI) {
                    progres = it
                    waktuScan += System.currentTimeMillis()
                }
                val evals = scans.map { engine.evaluateScan(it, k.roomId) }
                val lolos = evals.count { lolosScan(it, b.rssiMin, b.distanceMax) }
                val diterima = lolos >= params.minValidScans
                val alasan = if (diterima) null else evals.mapNotNull { alasanScan(it, b.rssiMin, b.distanceMax) }
                    .groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
                val jarak = evals.map { it.verdict.knnDistance }.filter { !it.isNaN() }
                val test = KnnTest(
                    roomId = k.roomId,
                    position = posisi,
                    note = "",
                    scans = scans.map { s -> RawScan(s.timeMs, s.readings.associate { it.bssid to it.rssi }, s.fresh) },
                    accepted = diterima,
                    reason = alasan,
                    validScans = lolos,
                    avgDistance = jarak.takeIf { it.isNotEmpty() }?.average(),
                    rssiMin = b.rssiMin,
                    distanceMax = b.distanceMax,
                    staleScans = container.wifiScanner.staleScanCount,
                    summaries = emptyList(),
                    fingerprintVersion = fingerprint.version,
                    deviceModel = Build.MODEL,
                    testerId = userId
                )
                hasil = HasilUji(test, sesuai = diterima == (posisi == TestPosition.DALAM))
                try {
                    repo.saveTest(test)
                    versiRiwayat++
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    pesanSimpan = "Hasil tidak tersimpan: ${pesanGalat(e)}"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: SecurityException) {
                galat = "Izin lokasi ditolak sistem."
            } catch (e: Exception) {
                galat = pesanGalat(e)
            } finally {
                memindai = false
            }
        }
    }

    val izin = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { diberi ->
        if (diberi) uji() else galat = "Izin lokasi diperlukan untuk scan Wi-Fi."
    }

    val dalam = riwayat.filter { it.position == TestPosition.DALAM }
    val luar = riwayat.filter { it.position == TestPosition.LUAR }
    val dalamBenar = dalam.count { it.accepted }
    val luarBenar = luar.count { !it.accepted }
    val salahTolak = dalam.size - dalamBenar
    val salahTerima = luar.size - luarBenar
    val alasanTolak = riwayat.filter { !it.accepted }
        .groupingBy { it.reason ?: "-" }.eachCount().entries.sortedByDescending { it.value }
    val perBatas = riwayat.groupBy { it.rssiMin to it.distanceMax }
    val clipboard = LocalClipboardManager.current
    var tampilSemua by remember { mutableStateOf(false) }
    var tersalin by remember(riwayat) { mutableStateOf(false) }

    Scaffold(
        topBar = { HeaderHalaman("Uji Cepat", k.name, username, onProfileClick, onBack) },
        containerColor = PageBackground
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (batas == null) {
                SectionCard("Ruangan belum aktif") {
                    HelperText("Uji Cepat memakai data yang dipakai mahasiswa. Aktifkan ruangan atau terapkan perubahan dulu.")
                    SecondaryButton("Kembali", onBack)
                }
                return@Column
            }
            SectionCard("Cara uji") {
                HelperText("Berdiri di posisi yang ingin dicek, pilih apakah posisi itu di dalam atau di luar ruangan, lalu tekan Uji. Hasil dibandingkan dengan harapanmu.")
                TabPil(listOf("Saya di dalam", "Saya di luar"), tab, { tab = it })
                HelperText("Batas dipakai: RSSI ${batas.rssiMin} dBm · jarak ${String.format(Locale.US, "%.1f", batas.distanceMax)}")
                if (memindai) HelperText("Memindai... $progres dari $SCAN_UJI scan", UnsBlue)
                if (tunggu > 0 && !memindai) HelperText(
                    "Tunggu ±$tunggu detik. Android hanya mengizinkan $BATAS_SCAN scan per 2 menit.",
                    StatusWarning
                )
                if (galat != null) ErrorText(galat!!)
                PrimaryButton(
                    "Uji di sini",
                    {
                        if (hasLocationPermission(context)) uji()
                        else izin.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                    },
                    enabled = !memindai && tunggu == 0L
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = throttleMati, onCheckedChange = { throttleMati = it })
                    Spacer(Modifier.width(10.dp))
                    HelperText("Pembatasan scan sudah dimatikan di opsi pengembang")
                }
            }
            hasil?.let { h ->
                val t = h.test
                SectionCard(if (t.accepted) "Diterima" else "Ditolak") {
                    StatusPill(
                        if (h.sesuai) "Sesuai harapan" else "Tidak sesuai harapan",
                        if (h.sesuai) StatusSuccess else StatusDanger
                    )
                    if (!t.accepted) HelperText(jelaskan(t.reason))
                    HelperText(
                        "Scan lolos ${t.validScans} dari ${t.scans.size} (butuh ${params.minValidScans}). " +
                            "Rata-rata jarak ${t.avgDistance?.let { String.format(Locale.US, "%.1f", it) } ?: "-"}."
                    )
                    if (!h.sesuai) HelperText(
                        if (posisi == TestPosition.DALAM) "Kalau posisi ini memang di dalam, buka Setel batas dan longgarkan batas, atau tambah titik dalam di dekat posisi ini."
                        else "Kalau posisi ini memang di luar, buka Setel batas dan ketatkan batas, atau tambah titik luar di dekat posisi ini.",
                        StatusWarning
                    )
                    if (pesanSimpan != null) ErrorText(pesanSimpan!!)
                }
            }
            SectionCard("Rekap uji data ini") {
                StatistikBaris(
                    listOf(
                        ItemStat(persenTeks(dalamBenar, dalam.size), "Dalam diterima", UnsBlue),
                        ItemStat(persenTeks(luarBenar, luar.size), "Luar ditolak", StatusWarning)
                    )
                )
                StatistikBaris(
                    listOf(
                        ItemStat(persenTeks(dalamBenar + luarBenar, riwayat.size), "Akurasi", StatusSuccess),
                        ItemStat("$salahTolak", "Salah tolak", StatusDanger),
                        ItemStat("$salahTerima", "Salah terima", StatusDanger)
                    )
                )
                HelperText("Dalam diterima $dalamBenar dari ${dalam.size} uji; luar ditolak $luarBenar dari ${luar.size} uji. Hanya uji dengan data kalibrasi yang sama yang dihitung.")
                if (riwayat.isNotEmpty()) {
                    HelperText("Rata-rata jarak KNN: dalam ${angka1(rataJarak(dalam))} · luar ${angka1(rataJarak(luar))}")
                    if (perBatas.size > 1) {
                        HelperText("Per batas yang dipakai:")
                        perBatas.entries.sortedByDescending { e -> e.value.maxOf { it.createdAtMs } }.forEach { (b, daftar) ->
                            val d = daftar.filter { it.position == TestPosition.DALAM }
                            val l = daftar.filter { it.position == TestPosition.LUAR }
                            HelperText(
                                "RSSI ${b.first} · jarak ${angka1(b.second)}: dalam diterima ${d.count { it.accepted }}/${d.size} · luar ditolak ${l.count { !it.accepted }}/${l.size}"
                            )
                        }
                    }
                    if (alasanTolak.isNotEmpty()) {
                        HelperText("Alasan penolakan:")
                        alasanTolak.forEach { (alasan, jumlah) ->
                            HelperText("$jumlah× ${jelaskan(alasan)}")
                        }
                    }
                    SecondaryButton(
                        if (tersalin) "Rekap tersalin" else "Salin rekap",
                        {
                            clipboard.setText(AnnotatedString(susunRekap(k.name, fingerprint.version, riwayat)))
                            tersalin = true
                        }
                    )
                }
            }
            if (riwayat.isEmpty()) KartuKosong("Belum ada uji.")
            val format = remember { SimpleDateFormat("dd MMM HH:mm", Locale("id", "ID")) }
            val tampil = if (tampilSemua) riwayat else riwayat.take(15)
            tampil.forEach { t ->
                ItemCard {
                    Column(Modifier.weight(1f)) {
                        ItemTitle("${t.position.label} · ${if (t.accepted) "diterima" else "ditolak"}")
                        ItemSubtitle(format.format(Date(t.createdAtMs)) + (t.reason?.let { " · " + jelaskan(it) } ?: ""))
                        ItemSubtitle("Scan lolos ${t.validScans}/${t.scans.size} · jarak ${angka1(t.avgDistance)} · RSSI ${t.rssiMin} · maks ${angka1(t.distanceMax)}")
                        if (t.deviceModel.isNotBlank()) ItemSubtitle(t.deviceModel)
                    }
                    TombolMini(
                        "Hapus",
                        {
                            scope.launch {
                                try {
                                    repo.deleteTest(t.id)
                                    versiRiwayat++
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    galat = pesanGalat(e)
                                }
                            }
                        },
                        warna = StatusDanger,
                        terisi = false
                    )
                }
            }
            if (riwayat.size > 15) {
                SecondaryButton(
                    if (tampilSemua) "Tampilkan 15 terbaru" else "Tampilkan semua (${riwayat.size})",
                    { tampilSemua = !tampilSemua }
                )
            }
        }
    }
}
