package com.fatisdahere.app.ui.admin

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.fatisdahere.app.data.BatasRuangan
import com.fatisdahere.app.data.DataKalibrasi
import com.fatisdahere.app.data.KalibrasiRuangan
import com.fatisdahere.app.data.StatusRuangan
import com.fatisdahere.app.data.TitikUkur
import com.fatisdahere.app.data.ruanganBawaan
import com.fatisdahere.app.data.slugRuangan
import com.fatisdahere.app.di.AppContainer
import com.fatisdahere.app.positioning.OlahKalibrasi
import com.fatisdahere.app.ui.components.*
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

private enum class LayarKal { DAFTAR, BARU, HUB, UKUR, OLAH, EDIT, UJI }

private class DataKal(val ruangan: List<KalibrasiRuangan>, val dipakaiMatkul: Set<String>)

@Composable
fun KalibrasiApp(
    username: String,
    userId: String,
    container: AppContainer,
    onBack: () -> Unit,
    onProfileClick: () -> Unit,
    onBerubah: () -> Unit
) {
    var layar by rememberSaveable { mutableStateOf(LayarKal.DAFTAR) }
    var roomId by rememberSaveable { mutableStateOf<String?>(null) }
    var versi by remember { mutableStateOf(0) }
    var data by remember { mutableStateOf<DataKal?>(null) }
    var galatMuat by remember { mutableStateOf<String?>(null) }
    var galat by remember { mutableStateOf<String?>(null) }
    var sibuk by remember { mutableStateOf(false) }
    var pesan by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val repo = container.kalibrasiRuanganRepository

    LaunchedEffect(versi) {
        try {
            val remote = repo.semuaLengkap()
            val ada = remote.map { it.roomId }.toSet()
            val bawaan = ruanganBawaan(container.fingerprintBawaan, container.positioningParams)
                .filter { it.roomId !in ada }
            val matkul = container.courseRepository.allCourses().map { it.roomId }.toSet()
            data = DataKal((remote + bawaan).sortedBy { it.name.lowercase() }, matkul)
            galatMuat = null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            galatMuat = pesanGalat(e)
        }
    }

    galat?.let { ErrorDialog(it) { galat = null } }

    val d = data
    if (d == null) {
        val m = galatMuat
        if (m != null) {
            ErrorContent(m, onRetry = { galatMuat = null; versi++ })
        } else {
            LoadingContent()
        }
        return
    }

    val terpilih = d.ruangan.firstOrNull { it.roomId == roomId }
    val baru = terpilih?.live == null

    BackHandler(enabled = layar != LayarKal.DAFTAR) {
        layar = when (layar) {
            LayarKal.OLAH, LayarKal.EDIT -> if (baru) LayarKal.UKUR else LayarKal.HUB
            LayarKal.UJI -> LayarKal.HUB
            LayarKal.UKUR -> if (baru) LayarKal.DAFTAR else LayarKal.HUB
            else -> LayarKal.DAFTAR
        }
    }

    fun jalankan(sukses: String? = null, setelah: () -> Unit = {}, aksi: suspend () -> Unit) {
        if (sibuk) return
        scope.launch {
            sibuk = true
            try {
                aksi()
                if (sukses != null) pesan = sukses
                setelah()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                galat = pesanGalat(e)
            }
            versi++
            sibuk = false
        }
    }

    suspend fun simpanDraft(k: KalibrasiRuangan, draft: DataKalibrasi?) {
        repo.simpan(k.copy(draft = draft, bawaan = false))
    }

    suspend fun terapkanPerubahan(k: KalibrasiRuangan) {
        val kerja = k.kerja
        val batas = kerja.batas ?: error("Batas belum dihitung. Buka Olah dulu.")
        val sekarang = System.currentTimeMillis()
        val live = DataKalibrasi(kerja.dalam, emptyList(), batas, sekarang)
        repo.simpan(
            k.copy(
                status = if (k.status == StatusRuangan.NONAKTIF) StatusRuangan.NONAKTIF else StatusRuangan.AKTIF,
                live = live,
                draft = kerja.copy(updatedAtMs = sekarang),
                version = k.version + 1,
                bawaan = false
            )
        )
        container.roomRepository.simpanRuangan(k.roomId, k.name, batas.mainApPrefix)
        container.muatParameterKnn()
        onBerubah()
    }

    fun labelBerikut(titik: List<TitikUkur>, awalan: String): String {
        val maks = titik.mapNotNull { it.label.removePrefix(awalan).toIntOrNull() }.maxOrNull() ?: 0
        return "$awalan${maks + 1}"
    }

    TransisiLayar(
        target = layar,
        kedalaman = { when (it) { LayarKal.DAFTAR -> 0; LayarKal.BARU, LayarKal.HUB -> 1; else -> 2 } }
    ) { tujuan ->
        when {
            tujuan == LayarKal.BARU -> LayarBaru(
                username = username,
                ssid = container.fingerprintBawaan.ssid,
                idTerpakai = d.ruangan.map { it.roomId }.toSet(),
                sibuk = sibuk,
                onLanjut = { nama ->
                    val id = slugRuangan(nama)
                    jalankan(setelah = { roomId = id; layar = LayarKal.UKUR }) {
                        repo.simpan(
                            KalibrasiRuangan(id, nama.trim(), StatusRuangan.DRAFT, null, DataKalibrasi(), 0)
                        )
                    }
                },
                onBack = { layar = LayarKal.DAFTAR },
                onProfileClick = onProfileClick
            )

            tujuan == LayarKal.HUB && terpilih != null -> HubRuangan(
                username = username,
                k = terpilih,
                sibuk = sibuk,
                onTerapkan = {
                    jalankan(sukses = "Perubahan ${terpilih.name} diterapkan. Semua HP akan memakai data baru.") {
                        terapkanPerubahan(terpilih)
                    }
                },
                onBuang = {
                    jalankan(sukses = "Perubahan dibuang.") { simpanDraft(terpilih, null) }
                },
                onUji = { layar = LayarKal.UJI },
                onSetelBatas = { layar = LayarKal.OLAH },
                onUkur = { layar = LayarKal.UKUR },
                onUkurUlang = {
                    jalankan {
                        simpanDraft(terpilih, DataKalibrasi(emptyList(), emptyList(), terpilih.kerja.batas, System.currentTimeMillis()))
                    }
                    layar = LayarKal.UKUR
                },
                onEdit = { layar = LayarKal.EDIT },
                pesan = pesan,
                onBack = { pesan = null; layar = LayarKal.DAFTAR },
                onProfileClick = onProfileClick
            )

            tujuan == LayarKal.UJI && terpilih != null -> LayarUji(
                username = username,
                userId = userId,
                k = terpilih,
                container = container,
                onBack = { layar = LayarKal.HUB },
                onProfileClick = onProfileClick
            )

            tujuan == LayarKal.UKUR && terpilih != null -> LayarUkur(
                username = username,
                k = terpilih,
                wizard = baru,
                container = container,
                onTambah = { luar, scans ->
                    val kerja = terpilih.kerja
                    val model = Build.MODEL
                    val sekarang = System.currentTimeMillis()
                    val titik = TitikUkur(
                        label = if (luar) labelBerikut(kerja.luar, "L") else labelBerikut(kerja.dalam, "D"),
                        scans = scans,
                        deviceModel = model,
                        timeMs = sekarang
                    )
                    val baruKerja = if (luar) kerja.copy(luar = kerja.luar + titik, updatedAtMs = sekarang)
                    else kerja.copy(dalam = kerja.dalam + titik, updatedAtMs = sekarang)
                    jalankan { simpanDraft(terpilih, baruKerja) }
                },
                onHapus = { luar, label ->
                    val kerja = terpilih.kerja
                    val baruKerja = if (luar) kerja.copy(luar = kerja.luar.filter { it.label != label })
                    else kerja.copy(dalam = kerja.dalam.filter { it.label != label })
                    jalankan { simpanDraft(terpilih, baruKerja) }
                },
                onLanjut = { layar = LayarKal.OLAH },
                onEdit = { layar = LayarKal.EDIT },
                onBack = { layar = if (baru) LayarKal.DAFTAR else LayarKal.HUB },
                onProfileClick = onProfileClick
            )

            tujuan == LayarKal.OLAH && terpilih != null -> LayarOlah(
                username = username,
                k = terpilih,
                wizard = baru,
                container = container,
                sibuk = sibuk,
                onSimpan = { batas: BatasRuangan ->
                    jalankan(sukses = "Batas disimpan sebagai draft.", setelah = { layar = LayarKal.HUB }) {
                        simpanDraft(terpilih, terpilih.kerja.copy(batas = batas, updatedAtMs = System.currentTimeMillis()))
                    }
                },
                onAktifkan = { batas: BatasRuangan ->
                    jalankan(
                        sukses = "${terpilih.name} aktif. Dosen sudah bisa memakainya. Buka ruangan ini lalu pilih Uji Cepat untuk mengecek di lapangan.",
                        setelah = { layar = LayarKal.DAFTAR }
                    ) {
                        val dengan = terpilih.copy(draft = terpilih.kerja.copy(batas = batas))
                        terapkanPerubahan(dengan)
                    }
                },
                onKembali = { layar = if (baru) LayarKal.UKUR else LayarKal.HUB },
                onProfileClick = onProfileClick
            )

            tujuan == LayarKal.EDIT && terpilih != null -> LayarEdit(
                username = username,
                k = terpilih,
                dipakaiMatkul = terpilih.roomId in d.dipakaiMatkul,
                sibuk = sibuk,
                onGanti = { nama ->
                    jalankan(sukses = "Nama ruangan diperbarui.") {
                        repo.simpan(terpilih.copy(name = nama.trim(), bawaan = false))
                        val prefix = terpilih.live?.batas?.mainApPrefix
                        if (prefix != null) container.roomRepository.simpanRuangan(terpilih.roomId, nama.trim(), prefix)
                        container.muatParameterKnn()
                        onBerubah()
                    }
                },
                onUbahStatus = { aktif ->
                    jalankan(sukses = if (aktif) "Ruangan diaktifkan." else "Ruangan dinonaktifkan.") {
                        repo.simpan(
                            terpilih.copy(
                                status = if (aktif) StatusRuangan.AKTIF else StatusRuangan.NONAKTIF,
                                bawaan = false
                            )
                        )
                        container.muatParameterKnn()
                        onBerubah()
                    }
                },
                onHapus = {
                    jalankan(
                        sukses = "Ruangan ${terpilih.name} dihapus.",
                        setelah = { roomId = null; layar = LayarKal.DAFTAR }
                    ) {
                        repo.hapus(terpilih.roomId)
                        container.roomRepository.hapusRuangan(terpilih.roomId)
                        container.muatParameterKnn()
                        onBerubah()
                    }
                },
                onBack = { layar = if (baru) LayarKal.UKUR else LayarKal.HUB },
                onProfileClick = onProfileClick
            )

            else -> LayarDaftarKal(
                username = username,
                ruangan = d.ruangan,
                pesan = pesan,
                onTambah = { pesan = null; layar = LayarKal.BARU },
                onBuka = {
                    pesan = null
                    roomId = it.roomId
                    layar = if (it.live == null) LayarKal.UKUR else LayarKal.HUB
                },
                onBack = onBack,
                onProfileClick = onProfileClick
            )
        }
    }
}
