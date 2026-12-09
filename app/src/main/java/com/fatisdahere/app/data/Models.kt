package com.fatisdahere.app.data

enum class Role(val value: String) {
    MAHASISWA("mahasiswa"),
    DOSEN("dosen"),
    ADMIN("admin");

    companion object {
        fun from(value: String?): Role? = values().firstOrNull { it.value == value }
    }
}

data class AppUser(
    val uid: String,
    val name: String,
    val email: String,
    val role: Role,
    val nim: String? = null,
    val nip: String? = null,
)

data class Room(
    val id: String,
    val name: String,
    val building: String,
    val floor: Int,
    val mainApPrefix: String,
)

data class Course(
    val id: String,
    val code: String,
    val name: String,
    val lecturerId: String,
    val roomId: String,
    val studentIds: List<String>,
)

data class AttendanceSession(
    val id: String,
    val courseId: String,
    val lecturerId: String,
    val roomId: String,
    val startAtMs: Long,
    val endAtMs: Long,
    val closedAtMs: Long? = null,
) {
    fun isOpen(nowMs: Long): Boolean = closedAtMs == null && nowMs in startAtMs..endAtMs

    fun isActive(nowMs: Long): Boolean = closedAtMs == null && nowMs <= endAtMs

    fun hasEnded(nowMs: Long): Boolean = closedAtMs != null || nowMs > endAtMs
}

enum class PresenceStatus(val value: String) {
    HADIR("hadir"),
    IZIN("izin"),
    SAKIT("sakit");

    companion object {
        fun from(value: String?): PresenceStatus? = values().firstOrNull { it.value == value }
    }
}

enum class AttendanceMethod(val value: String) {
    AUTO("auto"),
    MANUAL("manual");

    companion object {
        fun from(value: String?): AttendanceMethod? = values().firstOrNull { it.value == value }
    }
}

data class Attendance(
    val sessionId: String,
    val courseId: String,
    val studentId: String,
    val status: PresenceStatus,
    val method: AttendanceMethod,
    val detectedRoomId: String? = null,
    val knnDistance: Double? = null,
    val validScans: Int? = null,
    val displacementM: Double? = null,
    val fingerprintVersion: String? = null,
    val deviceModel: String? = null,
    val note: String? = null,
    val hasProof: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis(),
) {
    val id: String get() = attendanceId(sessionId, studentId)
}

data class Proof(
    val sessionId: String,
    val courseId: String,
    val studentId: String,
    val imageBase64: String,
    val createdAtMs: Long = System.currentTimeMillis(),
) {
    val id: String get() = attendanceId(sessionId, studentId)
}

fun attendanceId(sessionId: String, studentId: String): String = "${sessionId}_$studentId"

data class Attempt(
    val sessionId: String,
    val studentId: String,
    val accepted: Boolean,
    val reason: String? = null,
    val knnDistance: Double? = null,
    val validScans: Int? = null,
    val displacementM: Double? = null,
    val createdAtMs: Long = System.currentTimeMillis(),
)

enum class TestPosition(val value: String, val label: String) {
    DALAM("dalam", "Dalam"),
    LUAR("luar", "Luar");

    companion object {
        fun from(value: String?): TestPosition? = values().firstOrNull { it.value == value }
    }
}

data class RawScan(val timeMs: Long, val readings: Map<String, Int>, val fresh: Boolean = true)

data class KnnTest(
    val id: String = "",
    val roomId: String,
    val position: TestPosition,
    val note: String,
    val scans: List<RawScan>,
    val accepted: Boolean,
    val reason: String?,
    val validScans: Int,
    val avgDistance: Double?,
    val rssiMin: Int,
    val distanceMax: Double,
    val staleScans: Int,
    val summaries: List<String> = emptyList(),
    val fingerprintVersion: String = "",
    val deviceModel: String = "",
    val testerId: String = "",
    val createdAtMs: Long = System.currentTimeMillis(),
)
