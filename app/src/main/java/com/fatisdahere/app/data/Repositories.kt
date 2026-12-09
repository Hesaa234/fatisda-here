package com.fatisdahere.app.data

/*
 * "Pintu" data aplikasi. Layar hanya memanggil fungsi di sini, tidak pernah langsung ke Firebase.
 *
 * Sekarang semua interface diisi versi dummy di folder data/fake/ (data di memori, hilang
 * saat aplikasi ditutup). Nanti dibuat versi Firebase (data/firestore/ dan data/auth/) dengan
 * fungsi yang sama persis, lalu cukup ditukar di di/AppContainer.kt. Layar tidak perlu diubah.
 */

interface AuthRepository {
    /** Berhasil: data user (termasuk role). Gagal: Result.failure dengan pesan yang bisa ditampilkan. */
    suspend fun signIn(email: String, password: String): Result<AppUser>
    suspend fun signOut()

    /** User yang masih login dari pembukaan aplikasi sebelumnya (login diingat), null kalau tidak ada. */
    suspend fun currentUser(): AppUser?

    /** Kirim email reset kata sandi (dipakai admin). */
    suspend fun sendPasswordReset(email: String): Result<Unit>
}

/** Data untuk membuat akun baru dari halaman admin. */
data class NewAccount(
    val name: String,
    val email: String,
    val password: String,
    val role: Role,
    val nim: String? = null,
    val nip: String? = null,
)

interface UserRepository {
    suspend fun usersByIds(uids: Collection<String>): List<AppUser>

    /** Semua user dengan role mahasiswa (untuk Kelola Peserta). */
    suspend fun students(): List<AppUser>

    /** Semua user (untuk admin). */
    suspend fun allUsers(): List<AppUser>

    /** Admin: buat akun login + dokumen users/{uid}. Admin tetap login. */
    suspend fun createAccount(account: NewAccount): Result<AppUser>

    /** Ubah nama dan NIM/NIP (email dan peran tidak diubah). Khusus admin. */
    suspend fun updateUser(user: AppUser)
}

interface RoomRepository {
    suspend fun rooms(): List<Room>

    suspend fun simpanRuangan(id: String, nama: String, mainApPrefix: String)

    suspend fun hapusRuangan(id: String)
}

interface CourseRepository {
    suspend fun coursesForStudent(uid: String): List<Course>
    suspend fun coursesForLecturer(uid: String): List<Course>

    /** Semua mata kuliah (untuk admin). */
    suspend fun allCourses(): List<Course>

    /** id kosong akan dibuatkan. Mengembalikan course yang tersimpan (dengan id). */
    suspend fun addCourse(course: Course): Course
    suspend fun updateCourse(course: Course)
    suspend fun setStudents(courseId: String, studentIds: List<String>)
    suspend fun addStudent(courseId: String, studentId: String)
    suspend fun removeStudent(courseId: String, studentId: String)

    /** Hapus mata kuliah beserta semua sesi, kehadiran, dan foto buktinya. */
    suspend fun deleteCourse(courseId: String)
}

interface SessionRepository {
    /** Sesi yang sedang terbuka (bisa diabsen) untuk daftar matkul. */
    suspend fun openSessionsFor(courseIds: List<String>, nowMs: Long): List<AttendanceSession>
    suspend fun sessionsOfCourse(courseId: String): List<AttendanceSession>
    suspend fun openSession(
        courseId: String,
        lecturerId: String,
        roomId: String,
        startAtMs: Long,
        endAtMs: Long,
    ): AttendanceSession
    suspend fun closeSession(sessionId: String, nowMs: Long)

    /** Hapus satu sesi (pertemuan) beserta kehadiran dan foto buktinya. */
    suspend fun deleteSession(sessionId: String)

    /**
     * Pantau perubahan sesi matkul secara realtime (dipakai notifikasi sesi dibuka).
     * Mengembalikan fungsi untuk berhenti memantau.
     */
    fun listenSessions(courseIds: List<String>, onChange: (List<AttendanceSession>) -> Unit): () -> Unit
}

interface AttendanceRepository {
    suspend fun hasAttended(sessionId: String, uid: String): Boolean

    /**
     * Gagal kalau mahasiswa sudah absen di sesi itu.
     * proof (foto bukti Izin/Sakit) disimpan bersamaan: tersimpan keduanya atau tidak sama sekali.
     */
    suspend fun save(attendance: Attendance, proof: Proof? = null): Result<Unit>

    /** Foto bukti Izin/Sakit seorang mahasiswa di satu sesi, null kalau tidak ada. */
    suspend fun proofOf(sessionId: String, studentId: String): Proof?
    suspend fun saveAttempt(attempt: Attempt)
    suspend fun forSessions(sessionIds: List<String>): List<Attendance>
    suspend fun forStudent(uid: String): List<Attendance>

    /** Dipakai dosen di Rekap Kehadiran. status null = Alpa (dokumen dihapus). */
    suspend fun setManualStatus(sessionId: String, courseId: String, studentId: String, status: PresenceStatus?)
}

/** Hasil uji KNN di lapangan (menu Tes KNN admin). */
interface KalibrasiRepository {
    /** Mengembalikan id dokumen yang dibuat. */
    suspend fun saveTest(test: KnnTest): String
    suspend fun testsForRoom(roomId: String): List<KnnTest>
    suspend fun deleteTest(id: String)
}

interface KalibrasiRuanganRepository {
    suspend fun semuaAktif(): List<KalibrasiRuangan>

    suspend fun semuaLengkap(): List<KalibrasiRuangan>

    suspend fun simpan(data: KalibrasiRuangan)

    suspend fun hapus(roomId: String)
}
