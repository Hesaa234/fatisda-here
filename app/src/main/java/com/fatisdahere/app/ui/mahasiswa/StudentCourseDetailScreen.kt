package com.fatisdahere.app.ui.mahasiswa

<<<<<<< HEAD
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
=======
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
>>>>>>> d636fee197218dab5d1d134914c86fb19adfbff2
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
<<<<<<< HEAD
=======
import androidx.compose.ui.graphics.Color
>>>>>>> d636fee197218dab5d1d134914c86fb19adfbff2
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fatisdahere.app.ui.theme.*
import com.fatisdahere.app.ui.components.*

<<<<<<< HEAD
=======
data class RingkasanKehadiran(val hadir: Int, val izin: Int, val sakit: Int, val alpa: Int) {
    val total get() = hadir + izin + sakit + alpa
    val persenHadir get() = if (total == 0) 0 else Math.round(hadir * 100f / total)

    companion object {
        fun dari(riwayat: List<AttendanceRecord>) = RingkasanKehadiran(
            hadir = riwayat.count { it.status == AttendanceStatus.Hadir },
            izin = riwayat.count { it.status == AttendanceStatus.Izin },
            sakit = riwayat.count { it.status == AttendanceStatus.Sakit },
            alpa = riwayat.count { it.status == AttendanceStatus.Alpa },
        )
    }
}

>>>>>>> d636fee197218dab5d1d134914c86fb19adfbff2
@Composable
fun StudentCourseDetailScreen(
    userName: String,
    session: SessionUi,
    currentStatus: AttendanceStatus,
    canAbsen: Boolean,
    history: List<AttendanceRecord>,
    onAbsenClick: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
<<<<<<< HEAD
    sudahAbsen: Boolean = false
) {
    Scaffold(
        modifier,
        topBar = { FatisdaTopBar(userName, onBack = onBack) },
=======
    sudahAbsen: Boolean = false,
    ringkasan: RingkasanKehadiran? = null,
    onProfileClick: () -> Unit = {}
) {
    Scaffold(
        modifier,
        topBar = {
            HeaderGradien(
                judul = session.name,
                subjudul = "${session.code} · ${session.lecturer}",
                onBack = onBack,
                userName = userName,
                onUserClick = onProfileClick
            ) {
                if (ringkasan != null && ringkasan.total > 0) RingkasanDetail(ringkasan)
            }
        },
>>>>>>> d636fee197218dab5d1d134914c86fb19adfbff2
        containerColor = PageBackground
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
<<<<<<< HEAD
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                SectionCard {
=======
            contentPadding = PaddingValues(16.dp)
        ) {
            item {
                SectionCard(modifier = Modifier.padding(bottom = 20.dp)) {
>>>>>>> d636fee197218dab5d1d134914c86fb19adfbff2
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Box(Modifier.weight(1f)) { SessionInfo(session) }
                        StatusPill(currentStatus.label, currentStatus.color)
                    }
                    if (canAbsen || sudahAbsen) PrimaryButton(
                        if (sudahAbsen) "Sudah Absen ✓" else "Absen",
                        onAbsenClick,
                        enabled = !sudahAbsen
                    )
                }
            }
            item {
<<<<<<< HEAD
                Text("Riwayat Absensi", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = UnsNavy)
            }
            items(history, key = { it.meeting }) { HistoryCard(it) }
=======
                SectionTitle("Riwayat Absensi", Modifier.padding(start = 2.dp, bottom = 12.dp))
            }
            if (history.isEmpty()) item {
                KartuKosong("Belum ada pertemuan yang selesai untuk mata kuliah ini.")
            }
            itemsIndexed(history, key = { _, r -> r.meeting }) { index, record ->
                BarisTimeline(
                    warna = record.status.color,
                    terisi = record.status != AttendanceStatus.BelumAbsen,
                    pertama = index == 0,
                    terakhir = index == history.lastIndex
                ) {
                    RiwayatCard(record)
                }
            }
>>>>>>> d636fee197218dab5d1d134914c86fb19adfbff2
        }
    }
}

@Composable
<<<<<<< HEAD
private fun HistoryCard(record: AttendanceRecord) {
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceWhite),
        elevation = CardDefaults.cardElevation(2.dp),
        border = BorderStroke(1.dp, record.status.color.copy(alpha = 0.25f))
    ) {
        Row(
            Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Pertemuan ${record.meeting}", fontWeight = FontWeight.Bold, color = UnsNavy)
                StatusPill(record.status.label, record.status.color)
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(record.room, fontSize = 13.sp, color = UnsBlue, textAlign = TextAlign.End)
                Text(record.time, fontSize = 13.sp, color = TextPrimary.copy(alpha = 0.7f), textAlign = TextAlign.End)
            }
=======
private fun RingkasanDetail(r: RingkasanKehadiran) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        CincinProgres(
            persen = r.persenHadir,
            ukuran = 84.dp,
            warna = Color.White,
            track = Color.White.copy(alpha = 0.3f),
            tebal = 9.dp,
            warnaTeks = Color.White,
            label = "Hadir"
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Hadir ${r.hadir} dari ${r.total} pertemuan", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text("Izin ${r.izin} · Sakit ${r.sakit} · Alpa ${r.alpa}", color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp)
>>>>>>> d636fee197218dab5d1d134914c86fb19adfbff2
        }
    }
}

<<<<<<< HEAD
=======
@Composable
private fun RiwayatCard(record: AttendanceRecord) {
    ItemCard {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Pertemuan ${record.meeting}", fontWeight = FontWeight.Bold, color = UnsNavy, fontSize = 15.sp)
            Text(record.time, fontSize = 12.sp, color = TextMuted)
            Text(record.room, fontSize = 12.sp, color = UnsBlue, fontWeight = FontWeight.Medium)
        }
        Spacer(Modifier.width(12.dp))
        StatusPill(record.status.label, record.status.color)
    }
}

>>>>>>> d636fee197218dab5d1d134914c86fb19adfbff2
@Preview(showBackground = true)
@Composable
private fun StudentCourseDetailPreview() {
    val history = listOf(
        AttendanceRecord(8, AttendanceStatus.Hadir, "Lab 3.2", "Sen, 20 Okt 08:00"),
        AttendanceRecord(7, AttendanceStatus.Izin, "Lab 3.2", "Sen, 13 Okt 08:00"),
        AttendanceRecord(6, AttendanceStatus.Alpa, "Lab 3.2", "Sen, 6 Okt 08:00"),
        AttendanceRecord(5, AttendanceStatus.Sakit, "Lab 3.2", "Sen, 29 Sep 08:00"),
        AttendanceRecord(4, AttendanceStatus.Hadir, "Lab 3.2", "Sen, 22 Sep 08:00")
    )
    FatisdaTheme {
<<<<<<< HEAD
        StudentCourseDetailScreen("Andi", sampleSession, AttendanceStatus.Hadir, true, history, {}, {})
=======
        StudentCourseDetailScreen(
            "Andi", sampleSession, AttendanceStatus.Hadir, true, history, {}, {},
            ringkasan = RingkasanKehadiran.dari(history)
        )
>>>>>>> d636fee197218dab5d1d134914c86fb19adfbff2
    }
}
