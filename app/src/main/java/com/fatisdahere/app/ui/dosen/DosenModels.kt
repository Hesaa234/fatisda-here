package com.fatisdahere.app.ui.dosen

import com.fatisdahere.app.ui.components.AttendanceStatus

data class MataKuliah(
    val kode: String,
    val nama: String,
    val ruang: String,
    val jumlahPeserta: Int,
    val id: String = ""
) {
    val judul get() = "($kode) - $nama"
}

data class SesiAktif(
    val kodeMatkul: String,
    val namaMatkul: String,
    val waktu: String,
    val ruang: String,
    val hadir: Int,
    val totalMahasiswa: Int,
    val sessionId: String = ""
) {
    val judul get() = "($kodeMatkul) - $namaMatkul"
}

data class Pertemuan(
    val nomor: Int,
    val hadir: Int,
    val total: Int,
    val tanggal: String,
    val waktu: String,
    val sessionId: String = "",
    val terjadwal: Boolean = false
)

data class RekapMahasiswa(
    val nama: String,
    val nim: String,
    val hadir: Int,
    val izin: Int,
    val sakit: Int,
    val alpa: Int
) {
    val total get() = hadir + izin + sakit + alpa
    val persenHadir get() = if (total == 0) 0 else Math.round(hadir * 100f / total)
}

data class Peserta(
    val nama: String,
    val nim: String,
    val uid: String = ""
)

data class KehadiranMahasiswa(
    val nama: String,
    val nim: String,
    val status: AttendanceStatus = AttendanceStatus.BelumAbsen,
    val jam: String? = null,
    val uid: String = "",
    val keterangan: String? = null,
    val adaBukti: Boolean = false
)

data class CatatanKehadiran(
    val nama: String,
    val nim: String,
    val status: AttendanceStatus,
    val manual: Boolean = false,
    val uid: String = "",
    val keterangan: String? = null,
    val adaBukti: Boolean = false
)
