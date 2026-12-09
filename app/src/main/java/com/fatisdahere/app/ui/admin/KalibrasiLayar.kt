package com.fatisdahere.app.ui.admin

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fatisdahere.app.data.BatasRuangan
import com.fatisdahere.app.data.KalibrasiRuangan
import com.fatisdahere.app.data.StatusRuangan
import com.fatisdahere.app.data.slugRuangan
import com.fatisdahere.app.di.AppContainer
import com.fatisdahere.app.positioning.HasilOlah
import com.fatisdahere.app.positioning.OlahKalibrasi
import com.fatisdahere.app.positioning.ReferencePoint
import com.fatisdahere.app.sensing.hasLocationPermission
import com.fatisdahere.app.sensing.wifiEnvironmentProblem
import com.fatisdahere.app.ui.components.*
import com.fatisdahere.app.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

private const val JARAK_MAKS_SLIDER = 70.0
private const val SCAN_PER_TITIK = 3
private const val BATAS_SCAN_ANDROID = 4
private const val JENDELA_THROTTLE_MS = 120_000L

@Composable
private fun LangkahWizard(aktif: Int) {
    val nama = listOf("Data", "Ukur", "Olah & Aktifkan")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        nama.forEachIndexed { i, n ->
            val warna = when {
                i + 1 < aktif -> StatusSuccess
                i + 1 == aktif -> UnsBlue
                else -> StatusGray
            }
            StatusPill("${i + 1}. $n", warna, Modifier.weight(1f))
        }
    }
}

@Composable
private fun KolomHalaman(padding: PaddingValues, isi: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(padding)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        content = isi
    )
}

private fun statusUi(k: KalibrasiRuangan): Pair<String, Color> = when {
    k.status == StatusRuangan.NONAKTIF -> "Nonaktif" to StatusGray
    k.live == null -> "Draft" to StatusWarning
    k.adaPerubahan -> "Ada perubahan" to StatusWarning
    else -> "Aktif" to StatusSuccess
}

@Composable
fun LayarDaftarKal(
    username: String,
    ruangan: List<KalibrasiRuangan>,
    pesan: String?,
    onTambah: () -> Unit,
    onBuka: (KalibrasiRuangan) -> Unit,
    onBack: () -> Unit,
    onProfileClick: () -> Unit
) {
    Scaffold(
        topBar = { HeaderHalaman("Kalibrasi Ruangan", "Tambah, ukur, dan atur ruangan", username, onProfileClick, onBack) },
        containerColor = PageBackground
    ) { padding ->
        KolomHalaman(padding) {
            if (pesan != null) SectionCard { HelperText(pesan, StatusSuccess) }
            PrimaryButton("+ Tambah Ruangan Baru", onTambah)
            if (ruangan.isEmpty()) KartuKosong("Belum ada ruangan. Tambahkan ruangan pertama.")
            ruangan.forEach { k ->
                val (teks, warna) = statusUi(k)
                val kerja = k.kerja
                ItemCard(onClick = { onBuka(k) }, inisial = k.name) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        ItemTitle(k.name)
                        ItemSubtitle("${kerja.dalam.size} titik dalam · ${kerja.luar.size} titik luar")
                        val ket = when {
                            k.live == null -> "Belum diaktifkan"
                            k.live.batas != null -> "Batas ${k.live.batas.rssiMin} dBm · jarak ${format1(k.live.batas.distanceMax)}"
                            else -> "Belum ada batas"
                        }
                        ItemSubtitle(ket)
                    }
                    StatusPill(teks, warna)
                }
            }
        }
    }
}

private fun format1(v: Double) = String.format(Locale.US, "%.1f", v)

@Composable
fun LayarBaru(
    username: String,
    ssid: String,
    idTerpakai: Set<String>,
    sibuk: Boolean,
    onLanjut: (String) -> Unit,
    onBack: () -> Unit,
    onProfileClick: () -> Unit
) {
    var nama by remember { mutableStateOf("") }
    val id = slugRuangan(nama)
    val duplikat = id.isNotEmpty() && id in idTerpakai
    Scaffold(
        topBar = { HeaderHalaman("Ruangan Baru", "Langkah 1 dari 3", username, onProfileClick, onBack) },
        containerColor = PageBackground
    ) { padding ->
        KolomHalaman(padding) {
            LangkahWizard(1)
            SectionCard("Data ruangan") {
                FieldLabel("Nama ruangan")
                AppTextField(nama, { nama = it }, "contoh: Lab Jaringan")
                if (id.isNotEmpty()) HelperText("ID ruangan: $id")
                if (duplikat) ErrorText("Nama ini sudah dipakai ruangan lain.")
                FieldLabel("Jaringan Wi-Fi yang diukur")
                HelperText(if (ssid.isBlank()) "-" else ssid)
                HelperText("Nama jaringan berlaku sama untuk semua ruangan.")
            }
            PrimaryButton(
                "Lanjut: Ukur Titik",
                { onLanjut(nama.trim()) },
                enabled = id.isNotEmpty() && !duplikat && !sibuk
            )
        }
    }
}

@Composable
fun HubRuangan(
    username: String,
    k: KalibrasiRuangan,
    sibuk: Boolean,
    onTerapkan: () -> Unit,
    onBuang: () -> Unit,
    onUji: () -> Unit,
    onSetelBatas: () -> Unit,
    onUkur: () -> Unit,
    onUkurUlang: () -> Unit,
    onEdit: () -> Unit,
    pesan: String?,
    onBack: () -> Unit,
    onProfileClick: () -> Unit
) {
    var konfirmasiUlang by remember { mutableStateOf(false) }
    var konfirmasiBuang by remember { mutableStateOf(false) }
    val kerja = k.kerja
    val (teks, warna) = statusUi(k)
    val bisaTerapkan = kerja.batas != null && kerja.dalam.size >= OlahKalibrasi.MIN_TITIK_DALAM

    if (konfirmasiUlang) ConfirmDialog(
        title = "Ukur ulang total?",
        text = "Semua titik pada draft dihapus. Data yang dipakai mahasiswa tidak berubah sampai kamu menerapkan perubahan baru.",
        confirmText = "Hapus titik",
        onConfirm = { konfirmasiUlang = false; onUkurUlang() },
        onDismiss = { konfirmasiUlang = false }
    )
    if (konfirmasiBuang) ConfirmDialog(
        title = "Buang perubahan?",
        text = "Draft dikembalikan ke data yang sedang dipakai mahasiswa.",
        confirmText = "Buang",
        onConfirm = { konfirmasiBuang = false; onBuang() },
        onDismiss = { konfirmasiBuang = false }
    )

    Scaffold(
        topBar = { HeaderHalaman(k.name, "Kelola kalibrasi ruangan", username, onProfileClick, onBack) },
        containerColor = PageBackground
    ) { padding ->
        KolomHalaman(padding) {
            if (pesan != null) SectionCard { HelperText(pesan, StatusSuccess) }
            SectionCard("Kondisi ruangan") {
                StatusPill(teks, warna)
                StatistikBaris(
                    listOf(
                        ItemStat("${kerja.dalam.size}", "Titik dalam", UnsBlue),
                        ItemStat("${kerja.luar.size}", "Titik luar", StatusWarning),
                        ItemStat("${k.version}", "Versi", StatusSuccess)
                    )
                )
                val batas = kerja.batas
                HelperText(
                    if (batas == null) "Batas belum dihitung."
                    else "Batas: RSSI minimal ${batas.rssiMin} dBm, jarak maksimal ${format1(batas.distanceMax)}."
                )
            }
            if (k.adaPerubahan) SectionCard("Ada perubahan belum diterapkan") {
                HelperText("Mahasiswa masih memakai data lama. Perubahan baru berlaku setelah kamu menerapkannya.")
                if (!bisaTerapkan) HelperText(
                    "Belum bisa diterapkan: butuh minimal ${OlahKalibrasi.MIN_TITIK_DALAM} titik dalam dan batas yang sudah disimpan.",
                    StatusWarning
                )
                PrimaryButton("Terapkan Perubahan", onTerapkan, enabled = bisaTerapkan && !sibuk)
                SecondaryButton("Buang Perubahan", { konfirmasiBuang = true }, enabled = !sibuk)
            }
            SectionCard("Pilih tindakan") {
                if (k.dipakai) OpsiTindakan("Uji Cepat", "Cek di lapangan apakah posisi dalam dan luar dinilai benar", onUji)
                OpsiTindakan("Setel batas", "Ubah batas RSSI dan jarak dari data yang ada", onSetelBatas)
                OpsiTindakan("Tambah / perbaiki titik", "Ukur titik baru atau hapus titik yang salah", onUkur)
                OpsiTindakan("Ukur ulang total", "Hapus semua titik di draft lalu ukur dari awal") { konfirmasiUlang = true }
                OpsiTindakan("Edit data", "Ganti nama, nonaktifkan, atau hapus ruangan", onEdit)
            }
        }
    }
}

@Composable
private fun OpsiTindakan(judul: String, ket: String, onClick: () -> Unit) {
    ItemCard(onClick = onClick) {
        Column(Modifier.weight(1f)) {
            ItemTitle(judul)
            ItemSubtitle(ket)
        }
    }
}

@Composable
fun LayarUkur(
    username: String,
    k: KalibrasiRuangan,
    wizard: Boolean,
    container: AppContainer,
    onTambah: (Boolean, List<Map<String, Int>>) -> Unit,
    onHapus: (Boolean, String) -> Unit,
    onLanjut: () -> Unit,
    onEdit: () -> Unit,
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

    var tab by remember { mutableStateOf(0) }
    var memindai by remember { mutableStateOf(false) }
    var progres by remember { mutableStateOf(0) }
    var galat by remember { mutableStateOf<String?>(null) }
    var throttleMati by remember { mutableStateOf(false) }
    val waktuScan = remember { mutableStateListOf<Long>() }
    var sekarang by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            sekarang = System.currentTimeMillis()
            delay(1000)
        }
    }
    val terakhir = waktuScan.filter { sekarang - it < JENDELA_THROTTLE_MS }.sorted()
    val harusExpire = terakhir.size + SCAN_PER_TITIK - BATAS_SCAN_ANDROID
    val tunggu = if (!throttleMati && harusExpire > 0) {
        ((terakhir[harusExpire - 1] + JENDELA_THROTTLE_MS - sekarang) / 1000).coerceAtLeast(1)
    } else 0L

    val luar = tab == 1
    val kerja = k.kerja
    val daftar = if (luar) kerja.luar else kerja.dalam
    val target = if (luar) OlahKalibrasi.MIN_TITIK_LUAR else OlahKalibrasi.MIN_TITIK_DALAM

    var hapusLabel by remember { mutableStateOf<String?>(null) }
    hapusLabel?.let { label ->
        ConfirmDialog(
            title = "Hapus titik $label?",
            text = "Titik ini dihapus dari draft.",
            confirmText = "Hapus",
            onConfirm = { hapusLabel = null; onHapus(luar, label) },
            onDismiss = { hapusLabel = null }
        )
    }

    fun ukur() {
        val masalah = wifiEnvironmentProblem(context)
        if (masalah != null) {
            galat = masalah
            return
        }
        galat = null
        scope.launch {
            memindai = true
            progres = 0
            try {
                val hasil = container.wifiScanner.scan(SCAN_PER_TITIK) {
                    progres = it
                    waktuScan += System.currentTimeMillis()
                }
                val layak = hasil.filter { it.fresh && it.readings.isNotEmpty() }
                if (layak.size < 2) {
                    galat = "Scan basi karena Android membatasi frekuensi scan. Tunggu hitung mundur lalu ulangi."
                } else {
                    val peta = layak.map { s ->
                        s.readings.groupBy { it.bssid.lowercase() }.mapValues { e -> e.value.maxOf { it.rssi } }
                    }
                    onTambah(luar, peta)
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
        if (diberi) ukur() else galat = "Izin lokasi diperlukan untuk scan Wi-Fi."
    }

    Scaffold(
        topBar = {
            HeaderHalaman(k.name, if (wizard) "Langkah 2 dari 3" else "Tambah / perbaiki titik", username, onProfileClick, onBack)
        },
        containerColor = PageBackground
    ) { padding ->
        KolomHalaman(padding) {
            if (wizard) LangkahWizard(2)
            TabPil(
                listOf("Titik dalam (${kerja.dalam.size})", "Titik luar (${kerja.luar.size})"),
                tab,
                { tab = it }
            )
            SectionCard(if (luar) "Ukur titik luar" else "Ukur titik dalam") {
                HelperText(
                    if (luar) "Berdiri tepat di luar ruangan (lorong, ruang sebelah, tangga). Titik luar dipakai untuk menguji bahwa batas menolak orang yang tidak di dalam."
                    else "Berdiri di dalam ruangan dan sebarkan titik ke sudut, tengah, dan dekat pintu. Pakai HP yang sama untuk semua titik."
                )
                BatangProgres((daftar.size * 100 / target).coerceAtMost(100), if (daftar.size >= target) StatusSuccess else UnsBlue)
                HelperText("${daftar.size} dari minimal $target titik")
                if (memindai) HelperText("Memindai... $progres dari $SCAN_PER_TITIK scan", UnsBlue)
                if (tunggu > 0 && !memindai) HelperText(
                    "Tunggu ±$tunggu detik. Android hanya mengizinkan $BATAS_SCAN_ANDROID scan per 2 menit.",
                    StatusWarning
                )
                if (galat != null) ErrorText(galat!!)
                PrimaryButton(
                    "Ukur titik ini ($SCAN_PER_TITIK scan)",
                    {
                        if (hasLocationPermission(context)) ukur()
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
            if (daftar.isEmpty()) KartuKosong("Belum ada titik ${if (luar) "luar" else "dalam"}.")
            daftar.forEach { t ->
                ItemCard {
                    Column(Modifier.weight(1f)) {
                        ItemTitle(t.label)
                        val terkuat = t.scans.flatMap { it.values }.maxOrNull()
                        ItemSubtitle("${t.scans.size} scan · ${t.scans.flatMap { it.keys }.distinct().size} AP · terkuat ${terkuat ?: "-"} dBm")
                    }
                    TombolMini("Hapus", { hapusLabel = t.label }, warna = StatusDanger, terisi = false)
                }
            }
            if (kerja.dalam.size >= OlahKalibrasi.MIN_TITIK_DALAM) {
                PrimaryButton(if (wizard) "Lanjut: Olah & Aktifkan" else "Lanjut: Cek Batas", onLanjut)
            } else {
                HelperText("Lanjut ke Olah setelah ${OlahKalibrasi.MIN_TITIK_DALAM} titik dalam terkumpul. Kamu bisa keluar dulu, draft tersimpan otomatis.")
            }
            if (wizard) SecondaryButton("Edit data / hapus ruangan", onEdit)
        }
    }
}

@Composable
private fun Histogram(dalam: List<Double>, luar: List<Double>, batas: Double, maks: Double) {
    val bin = 35
    val lebar = maks / bin
    fun hitung(n: List<Double>): IntArray {
        val a = IntArray(bin)
        n.forEach { a[(it / lebar).toInt().coerceIn(0, bin - 1)]++ }
        return a
    }
    val d = hitung(dalam)
    val l = hitung(luar)
    val puncak = max(1, max(d.maxOrNull() ?: 0, l.maxOrNull() ?: 0))
    Canvas(Modifier.fillMaxWidth().height(110.dp)) {
        val w = size.width / bin
        for (i in 0 until bin) {
            val hd = size.height * d[i] / puncak
            val hl = size.height * l[i] / puncak
            drawRect(UnsBlue.copy(alpha = 0.75f), Offset(i * w, size.height - hd), Size(w * 0.46f, hd))
            drawRect(StatusDanger.copy(alpha = 0.75f), Offset(i * w + w * 0.5f, size.height - hl), Size(w * 0.46f, hl))
        }
        val x = (batas / maks).toFloat().coerceIn(0f, 1f) * size.width
        drawRect(UnsNavy, Offset(x - 1.5f, 0f), Size(3f, size.height))
    }
}

@Composable
fun LayarOlah(
    username: String,
    k: KalibrasiRuangan,
    wizard: Boolean,
    container: AppContainer,
    sibuk: Boolean,
    onSimpan: (BatasRuangan) -> Unit,
    onAktifkan: (BatasRuangan) -> Unit,
    onKembali: () -> Unit,
    onProfileClick: () -> Unit
) {
    val kerja = k.kerja
    var hasil by remember { mutableStateOf<HasilOlah?>(null) }
    var selesai by remember { mutableStateOf(false) }
    var rssiMin by remember { mutableStateOf(-80f) }
    var jarakMax by remember { mutableStateOf(10f) }
    var konfirmasi by remember { mutableStateOf(false) }

    LaunchedEffect(k.roomId, kerja.dalam.size, kerja.luar.size) {
        selesai = false
        val lain = container.fingerprint.points.filter { it.roomId != k.roomId }
        val dalam = kerja.dalam.map { ReferencePoint(k.roomId, it.label, it.scans) }
        val luar = kerja.luar.map { ReferencePoint(k.roomId, it.label, it.scans) }
        val h = withContext(Dispatchers.Default) {
            OlahKalibrasi.hitung(k.roomId, lain, dalam, luar, container.fingerprint.missingRssi)
        }
        hasil = h
        if (h != null) {
            val awal = kerja.batas
            rssiMin = (awal?.rssiMin ?: h.rssiMinSaran).toFloat()
            jarakMax = (awal?.distanceMax ?: h.jarakMaxSaran).toFloat().coerceIn(1f, JARAK_MAKS_SLIDER.toFloat())
        }
        selesai = true
    }

    val h = hasil
    val batasSekarang = h?.let {
        BatasRuangan(it.prefixAp, rssiMin.roundToInt(), (jarakMax * 2).roundToInt() / 2.0)
    }
    val ringkas = if (h != null && batasSekarang != null) h.ringkas(batasSekarang.rssiMin, batasSekarang.distanceMax) else null
    val nilai = if (h != null && batasSekarang != null)
        OlahKalibrasi.nilai(h, batasSekarang.rssiMin, batasSekarang.distanceMax, kerja.dalam.size) else null

    if (konfirmasi && batasSekarang != null) ConfirmDialog(
        title = "Aktifkan dengan peringatan?",
        text = (nilai?.pesan ?: "") + " Tetap aktifkan?",
        confirmText = "Tetap aktifkan",
        onConfirm = { konfirmasi = false; onAktifkan(batasSekarang) },
        onDismiss = { konfirmasi = false },
        danger = false
    )

    Scaffold(
        topBar = {
            HeaderHalaman(k.name, if (wizard) "Langkah 3 dari 3" else "Setel batas", username, onProfileClick, onKembali)
        },
        containerColor = PageBackground
    ) { padding ->
        KolomHalaman(padding) {
            if (wizard) LangkahWizard(3)
            if (!selesai) {
                SectionCard { HelperText("Mengolah data...") }
            } else if (h == null || batasSekarang == null) {
                SectionCard("Data belum cukup") {
                    HelperText("Ukur titik dalam lebih banyak (minimal ${OlahKalibrasi.MIN_TITIK_DALAM}) lalu kembali ke sini.")
                    SecondaryButton("Kembali ke Ukur", onKembali)
                }
            } else {
                SectionCard("Hasil olah otomatis") {
                    HelperText("AP utama ruangan: ${h.prefixAp} (dominan di ${(h.dominasiAp * 100).roundToInt()}% scan)")
                    HelperText("Saran: RSSI minimal ${h.rssiMinSaran} dBm, jarak maksimal ${format1(h.jarakMaxSaran)}")
                    h.peringatan.forEach { HelperText(it, StatusWarning) }
                }
                SectionCard("Atur batas") {
                    FieldLabel("RSSI minimal: ${batasSekarang.rssiMin} dBm")
                    Slider(rssiMin, { rssiMin = it }, valueRange = -95f..-50f)
                    val maks = JARAK_MAKS_SLIDER
                    FieldLabel("Batas jarak: ${format1(batasSekarang.distanceMax)}")
                    Slider(jarakMax.coerceAtMost(maks.toFloat()), { jarakMax = it }, valueRange = 1f..maks.toFloat())
                    Histogram(h.jarakDalam, h.jarakLuar, batasSekarang.distanceMax, maks)
                    HelperText("Biru: titik dalam · Merah: titik luar · Garis: batas jarak")
                    if (ringkas != null) {
                        StatistikBaris(
                            listOf(
                                ItemStat("${ringkas.persenDalam}%", "Dalam diterima", UnsBlue),
                                ItemStat(
                                    if (ringkas.luarTotal == 0) "-" else "${ringkas.persenLuar}%",
                                    "Luar ditolak",
                                    StatusWarning
                                )
                            )
                        )
                        HelperText("Titik dalam diterima ${ringkas.dalamDiterima} dari ${ringkas.dalamTotal}; titik luar ditolak ${ringkas.luarDitolak} dari ${ringkas.luarTotal}.")
                    }
                    if (nilai != null) HelperText(nilai.pesan, if (nilai.siap) StatusSuccess else StatusWarning)
                }
                if (wizard) {
                    PrimaryButton(
                        "Aktifkan Ruangan",
                        { if (nilai?.siap == true) onAktifkan(batasSekarang) else konfirmasi = true },
                        enabled = nilai?.cukupData == true && !sibuk
                    )
                } else {
                    PrimaryButton("Simpan Batas", { onSimpan(batasSekarang) }, enabled = !sibuk)
                }
                SecondaryButton("Kembali", onKembali)
            }
        }
    }
}

@Composable
fun LayarEdit(
    username: String,
    k: KalibrasiRuangan,
    dipakaiMatkul: Boolean,
    sibuk: Boolean,
    onGanti: (String) -> Unit,
    onUbahStatus: (Boolean) -> Unit,
    onHapus: () -> Unit,
    onBack: () -> Unit,
    onProfileClick: () -> Unit
) {
    var nama by remember(k.roomId) { mutableStateOf(k.name) }
    var konfirmasiHapus by remember { mutableStateOf(false) }
    val bisaHapus = !k.bawaan && !dipakaiMatkul && k.status != StatusRuangan.AKTIF

    if (konfirmasiHapus) ConfirmDialog(
        title = "Hapus ruangan?",
        text = "Ruangan ${k.name} beserta semua titik ukurnya dihapus permanen.",
        confirmText = "Hapus",
        onConfirm = { konfirmasiHapus = false; onHapus() },
        onDismiss = { konfirmasiHapus = false }
    )

    Scaffold(
        topBar = { HeaderHalaman("Edit Data", k.name, username, onProfileClick, onBack) },
        containerColor = PageBackground
    ) { padding ->
        KolomHalaman(padding) {
            SectionCard("Nama ruangan") {
                AppTextField(nama, { nama = it }, "Nama ruangan")
                PrimaryButton("Simpan Nama", { onGanti(nama) }, enabled = nama.isNotBlank() && nama.trim() != k.name && !sibuk)
            }
            if (k.live != null) SectionCard("Status") {
                if (k.status == StatusRuangan.NONAKTIF) {
                    HelperText("Ruangan nonaktif tidak bisa dipilih dosen dan absen di ruangan ini ditolak.")
                    PrimaryButton("Aktifkan Kembali", { onUbahStatus(true) }, enabled = !sibuk)
                } else {
                    HelperText("Menonaktifkan ruangan menghentikan absen di ruangan ini. Data tidak hilang.")
                    SecondaryButton("Nonaktifkan Ruangan", { onUbahStatus(false) }, enabled = !sibuk)
                }
            }
            SectionCard("Hapus ruangan") {
                when {
                    k.bawaan -> HelperText("Ruangan bawaan aplikasi tidak bisa dihapus. Gunakan nonaktifkan.")
                    dipakaiMatkul -> HelperText("Masih dipakai mata kuliah. Pindahkan mata kuliahnya ke ruangan lain dulu.")
                    k.status == StatusRuangan.AKTIF -> HelperText("Nonaktifkan ruangan dulu sebelum menghapus.")
                    else -> HelperText("Penghapusan tidak bisa dibatalkan.")
                }
                DangerButton("Hapus Ruangan", { if (bisaHapus && !sibuk) konfirmasiHapus = true })
            }
        }
    }
}
