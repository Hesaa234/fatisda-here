package com.fatisdahere.app.ui.components

import com.fatisdahere.app.data.PresenceStatus
import com.fatisdahere.app.positioning.RejectReason
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val LocaleId = Locale("id", "ID")

private fun format(pattern: String, ms: Long): String = SimpleDateFormat(pattern, LocaleId).format(Date(ms))

fun formatJam(ms: Long): String = format("HH:mm", ms)

fun formatRentangJam(startMs: Long, endMs: Long): String = "${formatJam(startMs)} - ${formatJam(endMs)}"

fun formatTanggal(ms: Long): String = format("d MMM yyyy", ms)

fun formatHariJam(ms: Long): String = format("EEEE, HH:mm", ms)

fun formatHariTanggalJam(ms: Long): String = format("EEE, d MMM HH:mm", ms)

fun jamHariIni(hhmm: String, nowMs: Long = System.currentTimeMillis()): Long {
    val (jam, menit) = hhmm.split(":").map { it.toInt() }
    return Calendar.getInstance().apply {
        timeInMillis = nowMs
        set(Calendar.HOUR_OF_DAY, jam)
        set(Calendar.MINUTE, menit)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}

fun PresenceStatus.toUi(): AttendanceStatus = when (this) {
    PresenceStatus.HADIR -> AttendanceStatus.Hadir
    PresenceStatus.IZIN -> AttendanceStatus.Izin
    PresenceStatus.SAKIT -> AttendanceStatus.Sakit
}

fun AttendanceStatus.toPresence(): PresenceStatus? = when (this) {
    AttendanceStatus.Hadir -> PresenceStatus.HADIR
    AttendanceStatus.Izin -> PresenceStatus.IZIN
    AttendanceStatus.Sakit -> PresenceStatus.SAKIT
    AttendanceStatus.Alpa, AttendanceStatus.BelumAbsen -> null
}

fun RejectReason.pesan(namaRuang: String, ssid: String): String = when (this) {
    RejectReason.NO_SIGNAL -> "Wi-Fi $ssid tidak terdeteksi. Pastikan Wi-Fi dan lokasi aktif."
    RejectReason.STALE_SCAN -> "Android membatasi scan Wi-Fi (maks 4 kali per 2 menit). Tunggu sekitar 2 menit, lalu coba lagi."
    RejectReason.FEW_BSSID -> "Sinyal Wi-Fi $ssid yang terbaca terlalu sedikit. Pastikan kamu di dalam ruangan, lalu coba lagi."
    RejectReason.ROOM_AP_NOT_DOMINANT -> "Kamu tidak terdeteksi di ruangan $namaRuang."
    RejectReason.RSSI_TOO_WEAK -> "Sinyal ruangan terlalu lemah. Masuk lebih ke dalam ruangan."
    RejectReason.WRONG_ROOM -> "Kamu terdeteksi di ruangan lain."
    RejectReason.TOO_FAR -> "Posisimu belum terkonfirmasi di dalam ruangan. Coba lagi."
    RejectReason.MOVING -> "Tetap diam saat proses absen, lalu coba lagi."
}
