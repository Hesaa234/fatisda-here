package com.fatisdahere.app.data

interface AuthRepository {
    suspend fun signIn(email: String, password: String): Result<AppUser>
    suspend fun signOut()

    suspend fun currentUser(): AppUser?

    suspend fun sendPasswordReset(email: String): Result<Unit>
}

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

    suspend fun students(): List<AppUser>

    suspend fun allUsers(): List<AppUser>

    suspend fun createAccount(account: NewAccount): Result<AppUser>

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

    suspend fun allCourses(): List<Course>

    suspend fun addCourse(course: Course): Course
    suspend fun updateCourse(course: Course)
    suspend fun setStudents(courseId: String, studentIds: List<String>)
    suspend fun addStudent(courseId: String, studentId: String)
    suspend fun removeStudent(courseId: String, studentId: String)

    suspend fun deleteCourse(courseId: String)
}

interface SessionRepository {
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

    suspend fun deleteSession(sessionId: String)

    fun listenSessions(courseIds: List<String>, onChange: (List<AttendanceSession>) -> Unit): () -> Unit
}

interface AttendanceRepository {
    suspend fun hasAttended(sessionId: String, uid: String): Boolean

    suspend fun save(attendance: Attendance, proof: Proof? = null): Result<Unit>

    suspend fun proofOf(sessionId: String, studentId: String): Proof?
    suspend fun saveAttempt(attempt: Attempt)
    suspend fun forSessions(sessionIds: List<String>): List<Attendance>
    suspend fun forStudent(uid: String): List<Attendance>

    suspend fun setManualStatus(sessionId: String, courseId: String, studentId: String, status: PresenceStatus?)
}

interface KalibrasiRepository {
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
