package com.fatisdahere.app.data.fake

import com.fatisdahere.app.data.AppUser
import com.fatisdahere.app.data.Attempt
import com.fatisdahere.app.data.Attendance
import com.fatisdahere.app.data.AttendanceMethod
import com.fatisdahere.app.data.AttendanceRepository
import com.fatisdahere.app.data.AttendanceSession
import com.fatisdahere.app.data.AuthRepository
import com.fatisdahere.app.data.Course
import com.fatisdahere.app.data.CourseRepository
import com.fatisdahere.app.data.KalibrasiRepository
import com.fatisdahere.app.data.KalibrasiRuangan
import com.fatisdahere.app.data.KalibrasiRuanganRepository
import com.fatisdahere.app.data.KnnTest
import com.fatisdahere.app.data.NewAccount
import com.fatisdahere.app.data.PresenceStatus
import com.fatisdahere.app.data.Proof
import com.fatisdahere.app.data.Role
import com.fatisdahere.app.data.Room
import com.fatisdahere.app.data.RoomRepository
import com.fatisdahere.app.data.SessionRepository
import com.fatisdahere.app.data.UserRepository
import com.fatisdahere.app.data.attendanceId
import kotlinx.coroutines.delay

/*
 * Versi dummy dari semua repository. Perilakunya dibuat mirip Firestore
 * (misalnya absen dua kali di sesi yang sama ditolak) supaya saat ditukar ke Firebase
 * tidak ada kejutan di layar.
 */

/** Jeda kecil supaya indikator loading di layar ikut teruji. */
private suspend fun simulasiJaringan() = delay(250)

class FakeAuthRepository(private val db: FakeDatabase) : AuthRepository {
    override suspend fun signIn(email: String, password: String): Result<AppUser> {
        simulasiJaringan()
        if (email.isBlank() || password.isBlank()) {
            return Result.failure(IllegalArgumentException("Email dan kata sandi wajib diisi."))
        }
        // Domain email bebas: yang dicocokkan hanya bagian sebelum "@" (mahasiswa1, dosen1, admin, ...).
        val nama = email.trim().substringBefore('@').lowercase()
        val user = db.users.firstOrNull { it.email.substringBefore('@').lowercase() == nama }
            ?: return Result.failure(IllegalArgumentException("Akun tidak ditemukan. Coba mahasiswa1, dosen1, atau admin."))
        return Result.success(user)
    }

    override suspend fun signOut() {}

    /** Mode demo: tidak ada login yang diingat. */
    override suspend fun currentUser(): AppUser? = null

    override suspend fun sendPasswordReset(email: String): Result<Unit> {
        simulasiJaringan()
        return Result.success(Unit)
    }
}

class FakeUserRepository(private val db: FakeDatabase) : UserRepository {
    override suspend fun usersByIds(uids: Collection<String>): List<AppUser> {
        simulasiJaringan()
        val set = uids.toSet()
        return db.users.filter { it.uid in set }
    }

    override suspend fun students(): List<AppUser> {
        simulasiJaringan()
        return db.users.filter { it.role == Role.MAHASISWA }
    }

    override suspend fun allUsers(): List<AppUser> {
        simulasiJaringan()
        return db.users.toList()
    }

    override suspend fun createAccount(account: NewAccount): Result<AppUser> {
        simulasiJaringan()
        val email = account.email.trim().lowercase()
        if (db.users.any { it.email.lowercase() == email }) {
            return Result.failure(IllegalArgumentException("Email sudah dipakai akun lain."))
        }
        if (account.password.length < 6) {
            return Result.failure(IllegalArgumentException("Kata sandi minimal 6 karakter."))
        }
        val user = AppUser(
            uid = "user${db.users.size + 1}",
            name = account.name.trim(),
            email = email,
            role = account.role,
            nim = account.nim,
            nip = account.nip,
        )
        db.users += user
        return Result.success(user)
    }

    override suspend fun updateUser(user: AppUser) {
        simulasiJaringan()
        val idx = db.users.indexOfFirst { it.uid == user.uid }
        if (idx >= 0) db.users[idx] = user
    }
}

class FakeRoomRepository(private val db: FakeDatabase) : RoomRepository {
    override suspend fun rooms(): List<Room> {
        simulasiJaringan()
        return db.rooms.toList()
    }

    override suspend fun simpanRuangan(id: String, nama: String, mainApPrefix: String) {
        simulasiJaringan()
        val index = db.rooms.indexOfFirst { it.id == id }
        if (index >= 0) {
            db.rooms[index] = db.rooms[index].copy(name = nama, mainApPrefix = mainApPrefix)
        } else {
            db.rooms += Room(id, nama, "", 0, mainApPrefix)
        }
    }

    override suspend fun hapusRuangan(id: String) {
        simulasiJaringan()
        db.rooms.removeAll { it.id == id }
    }
}

class FakeKalibrasiRuanganRepository(private val db: FakeDatabase) : KalibrasiRuanganRepository {
    override suspend fun semuaAktif(): List<KalibrasiRuangan> {
        simulasiJaringan()
        return db.kalibrasiRuangan.map { it.copy(draft = null) }
    }

    override suspend fun semuaLengkap(): List<KalibrasiRuangan> {
        simulasiJaringan()
        return db.kalibrasiRuangan.toList()
    }

    override suspend fun simpan(data: KalibrasiRuangan) {
        simulasiJaringan()
        val index = db.kalibrasiRuangan.indexOfFirst { it.roomId == data.roomId }
        if (index >= 0) db.kalibrasiRuangan[index] = data else db.kalibrasiRuangan += data
    }

    override suspend fun hapus(roomId: String) {
        simulasiJaringan()
        db.kalibrasiRuangan.removeAll { it.roomId == roomId }
    }
}

class FakeCourseRepository(private val db: FakeDatabase) : CourseRepository {
    override suspend fun coursesForStudent(uid: String): List<Course> {
        simulasiJaringan()
        return db.courses.filter { uid in it.studentIds }
    }

    override suspend fun coursesForLecturer(uid: String): List<Course> {
        simulasiJaringan()
        return db.courses.filter { it.lecturerId == uid }
    }

    override suspend fun allCourses(): List<Course> {
        simulasiJaringan()
        return db.courses.toList()
    }

    override suspend fun addCourse(course: Course): Course {
        simulasiJaringan()
        val dasar = course.code.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifEmpty { "matkul" }
        var id = dasar
        var n = 2
        while (db.courses.any { it.id == id }) id = "$dasar-${n++}"
        val baru = course.copy(id = id)
        db.courses += baru
        return baru
    }

    override suspend fun updateCourse(course: Course) {
        simulasiJaringan()
        val idx = db.courses.indexOfFirst { it.id == course.id }
        if (idx >= 0) db.courses[idx] = course
    }

    override suspend fun setStudents(courseId: String, studentIds: List<String>) {
        simulasiJaringan()
        val idx = db.courses.indexOfFirst { it.id == courseId }
        if (idx >= 0) db.courses[idx] = db.courses[idx].copy(studentIds = studentIds.distinct())
    }

    override suspend fun addStudent(courseId: String, studentId: String) {
        simulasiJaringan()
        val idx = db.courses.indexOfFirst { it.id == courseId }
        if (idx >= 0) {
            val list = db.courses[idx].studentIds.toMutableList()
            if (!list.contains(studentId)) list.add(studentId)
            db.courses[idx] = db.courses[idx].copy(studentIds = list)
        }
    }

    override suspend fun removeStudent(courseId: String, studentId: String) {
        simulasiJaringan()
        val idx = db.courses.indexOfFirst { it.id == courseId }
        if (idx >= 0) {
            val list = db.courses[idx].studentIds.toMutableList()
            list.remove(studentId)
            db.courses[idx] = db.courses[idx].copy(studentIds = list)
        }
    }

    override suspend fun deleteCourse(courseId: String) {
        simulasiJaringan()
        val sesi = db.sessions.filter { it.courseId == courseId }.map { it.id }.toSet()
        db.courses.removeAll { it.id == courseId }
        db.sessions.removeAll { it.id in sesi }
        db.attendances.removeAll { it.sessionId in sesi }
        db.proofs.removeAll { it.sessionId in sesi }
    }
}

class FakeSessionRepository(private val db: FakeDatabase) : SessionRepository {
    override suspend fun openSessionsFor(courseIds: List<String>, nowMs: Long): List<AttendanceSession> {
        simulasiJaringan()
        return db.sessions.filter { it.courseId in courseIds && it.isOpen(nowMs) }
    }

    override suspend fun sessionsOfCourse(courseId: String): List<AttendanceSession> {
        simulasiJaringan()
        return db.sessions.filter { it.courseId == courseId }.sortedBy { it.startAtMs }
    }

    override suspend fun openSession(
        courseId: String,
        lecturerId: String,
        roomId: String,
        startAtMs: Long,
        endAtMs: Long,
    ): AttendanceSession {
        simulasiJaringan()
        val nomor = db.sessions.count { it.courseId == courseId } + 1
        var id = "$courseId-p$nomor"
        var n = nomor
        while (db.sessions.any { it.id == id }) id = "$courseId-p${++n}"
        val sesi = AttendanceSession(id, courseId, lecturerId, roomId, startAtMs, endAtMs)
        db.sessions += sesi
        return sesi
    }

    override suspend fun closeSession(sessionId: String, nowMs: Long) {
        simulasiJaringan()
        val idx = db.sessions.indexOfFirst { it.id == sessionId }
        if (idx >= 0) db.sessions[idx] = db.sessions[idx].copy(closedAtMs = nowMs)
    }

    override suspend fun deleteSession(sessionId: String) {
        simulasiJaringan()
        db.sessions.removeAll { it.id == sessionId }
        db.attendances.removeAll { it.sessionId == sessionId }
        db.proofs.removeAll { it.sessionId == sessionId }
    }

    /** Mode demo tidak punya realtime. */
    override fun listenSessions(courseIds: List<String>, onChange: (List<AttendanceSession>) -> Unit): () -> Unit = {}
}

class FakeAttendanceRepository(private val db: FakeDatabase) : AttendanceRepository {
    override suspend fun hasAttended(sessionId: String, uid: String): Boolean {
        simulasiJaringan()
        return db.attendances.any { it.id == attendanceId(sessionId, uid) }
    }

    override suspend fun save(attendance: Attendance, proof: Proof?): Result<Unit> {
        simulasiJaringan()
        if (db.attendances.any { it.id == attendance.id }) {
            return Result.failure(IllegalStateException("Kamu sudah absen di sesi ini."))
        }
        db.attendances += attendance
        if (proof != null) {
            db.proofs.removeAll { it.id == proof.id }
            db.proofs += proof
        }
        return Result.success(Unit)
    }

    override suspend fun proofOf(sessionId: String, studentId: String): Proof? {
        simulasiJaringan()
        return db.proofs.firstOrNull { it.id == attendanceId(sessionId, studentId) }
    }

    override suspend fun saveAttempt(attempt: Attempt) {
        simulasiJaringan()
        db.attempts += attempt
    }

    override suspend fun forSessions(sessionIds: List<String>): List<Attendance> {
        simulasiJaringan()
        val set = sessionIds.toSet()
        return db.attendances.filter { it.sessionId in set }
    }

    override suspend fun forStudent(uid: String): List<Attendance> {
        simulasiJaringan()
        return db.attendances.filter { it.studentId == uid }
    }

    override suspend fun setManualStatus(sessionId: String, courseId: String, studentId: String, status: PresenceStatus?) {
        simulasiJaringan()
        val id = attendanceId(sessionId, studentId)
        val idx = db.attendances.indexOfFirst { it.id == id }
        when {
            status == null -> {
                if (idx >= 0) db.attendances.removeAt(idx)
                db.proofs.removeAll { it.id == id }
            }
            idx >= 0 -> db.attendances[idx] = db.attendances[idx].copy(status = status, method = AttendanceMethod.MANUAL)
            else -> db.attendances += Attendance(sessionId, courseId, studentId, status, AttendanceMethod.MANUAL)
        }
    }
}

class FakeKalibrasiRepository(private val db: FakeDatabase) : KalibrasiRepository {
    override suspend fun saveTest(test: KnnTest): String {
        simulasiJaringan()
        val id = "tes${db.knnTests.size + 1}"
        db.knnTests += test.copy(id = id)
        return id
    }

    override suspend fun testsForRoom(roomId: String): List<KnnTest> {
        simulasiJaringan()
        return db.knnTests.filter { it.roomId == roomId }
    }

    override suspend fun deleteTest(id: String) {
        simulasiJaringan()
        db.knnTests.removeAll { it.id == id }
    }
}
