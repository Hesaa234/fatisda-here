package com.fatisdahere.app.di

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.fatisdahere.app.data.AttendanceRepository
import com.fatisdahere.app.data.AuthRepository
import com.fatisdahere.app.data.CourseRepository
import com.fatisdahere.app.data.FingerprintLoader
import com.fatisdahere.app.data.KalibrasiRepository
import com.fatisdahere.app.data.KalibrasiRuanganRepository
import com.fatisdahere.app.data.StatusRuangan
import com.fatisdahere.app.data.gabungkanKalibrasi
import com.fatisdahere.app.data.PositioningConfigRepository
import com.fatisdahere.app.data.RoomRepository
import com.fatisdahere.app.data.SessionRepository
import com.fatisdahere.app.data.UserRepository
import com.fatisdahere.app.data.auth.FirebaseAuthRepository
import com.fatisdahere.app.data.firestore.FirestoreAttendanceRepository
import com.fatisdahere.app.data.firestore.FirestoreCourseRepository
import com.fatisdahere.app.data.firestore.FirestoreKalibrasiRepository
import com.fatisdahere.app.data.firestore.FirestoreKalibrasiRuanganRepository
import com.fatisdahere.app.data.firestore.FirestorePositioningConfigRepository
import com.fatisdahere.app.data.firestore.FirestoreRoomRepository
import com.fatisdahere.app.data.firestore.FirestoreSessionRepository
import com.fatisdahere.app.data.firestore.FirestoreUserRepository
import com.fatisdahere.app.positioning.FingerprintData
import com.fatisdahere.app.positioning.PositioningParams
import com.fatisdahere.app.sensing.AndroidWifiScanner
import com.fatisdahere.app.sensing.MotionTracker
import kotlin.coroutines.cancellation.CancellationException

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val fingerprintBawaan: FingerprintData by lazy { FingerprintLoader.load(appContext) }

    var fingerprint: FingerprintData by mutableStateOf(fingerprintBawaan)
        private set

    val wifiScanner: AndroidWifiScanner by lazy { AndroidWifiScanner(appContext, fingerprintBawaan.ssid) }

    val motionTracker: MotionTracker by lazy { MotionTracker(appContext) }

    var positioningParams: PositioningParams by mutableStateOf(PositioningParams.default())
        private set

    var sumberParameter: String by mutableStateOf("bawaan kode")
        private set

    private var paramsConfig: PositioningParams = PositioningParams.default()

    val positioningConfigRepository: PositioningConfigRepository by lazy {
        FirestorePositioningConfigRepository()
    }

    suspend fun muatParameterKnn(): PositioningParams {
        var sumber = sumberParameter
        try {
            val dariServer = positioningConfigRepository.load(PositioningParams.default())
            if (dariServer != null) {
                paramsConfig = dariServer
                sumber = "Firestore config/positioning"
            } else {
                paramsConfig = PositioningParams.default()
                sumber = "bawaan kode (config/positioning belum ada)"
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
        }
        try {
            val daftar = kalibrasiRuanganRepository.semuaAktif()
            val (fp, params) = gabungkanKalibrasi(fingerprintBawaan, paramsConfig, daftar)
            fingerprint = fp
            positioningParams = params
            if (daftar.any { it.status != StatusRuangan.DRAFT }) sumber += " + kalibrasi ruangan"
            sumberParameter = sumber
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            sumberParameter = sumber
        }
        return positioningParams
    }

    val authRepository: AuthRepository by lazy {
        FirebaseAuthRepository()
    }
    val userRepository: UserRepository by lazy {
        FirestoreUserRepository(appContext)
    }
    val roomRepository: RoomRepository by lazy {
        FirestoreRoomRepository()
    }
    val courseRepository: CourseRepository by lazy {
        FirestoreCourseRepository()
    }
    val sessionRepository: SessionRepository by lazy {
        FirestoreSessionRepository()
    }
    val attendanceRepository: AttendanceRepository by lazy {
        FirestoreAttendanceRepository()
    }
    val kalibrasiRepository: KalibrasiRepository by lazy {
        FirestoreKalibrasiRepository()
    }

    val kalibrasiRuanganRepository: KalibrasiRuanganRepository by lazy {
        FirestoreKalibrasiRuanganRepository()
    }
}
