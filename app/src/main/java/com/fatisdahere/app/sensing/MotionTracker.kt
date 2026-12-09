package com.fatisdahere.app.sensing

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.fatisdahere.app.positioning.MotionSummary
import kotlin.math.sqrt

class MotionTracker(context: Context) {
    private val sensorManager = context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val akselerometer: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    val tersedia: Boolean get() = akselerometer != null

    private var langkah = 0
    private var halus = SensorManager.GRAVITY_EARTH.toDouble()
    private var diPuncak = false
    private var waktuLangkahTerakhir = 0L
    private var aktif = false

    private val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            val x = event.values[0].toDouble()
            val y = event.values[1].toDouble()
            val z = event.values[2].toDouble()
            val besar = sqrt(x * x + y * y + z * z)
            halus = ALPHA * halus + (1 - ALPHA) * besar

            val sekarang = event.timestamp / 1_000_000
            if (!diPuncak && halus > AMBANG_ATAS && sekarang - waktuLangkahTerakhir >= JEDA_MIN_MS) {
                diPuncak = true
                langkah++
                waktuLangkahTerakhir = sekarang
            } else if (diPuncak && halus < AMBANG_BAWAH) {
                diPuncak = false
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    fun mulai() {
        berhentiMendengar()
        langkah = 0
        halus = SensorManager.GRAVITY_EARTH.toDouble()
        diPuncak = false
        waktuLangkahTerakhir = 0L
        val sensor = akselerometer ?: return
        aktif = sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
    }

    fun selesai(): MotionSummary {
        berhentiMendengar()
        return MotionSummary(
            steps = langkah,
            displacementM = langkah * PANJANG_LANGKAH_M,
            sensorAvailable = akselerometer != null
        )
    }

    private fun berhentiMendengar() {
        if (aktif) {
            sensorManager.unregisterListener(listener)
            aktif = false
        }
    }

    private companion object {
        const val PANJANG_LANGKAH_M = 0.7

        const val ALPHA = 0.8

        const val AMBANG_ATAS = 11.0

        const val AMBANG_BAWAH = 9.9

        const val JEDA_MIN_MS = 300L
    }
}

suspend fun <T> MotionTracker.rekam(blok: suspend () -> T): Pair<T, MotionSummary> {
    mulai()
    var hasil: MotionSummary? = null
    try {
        val nilai = blok()
        hasil = selesai()
        return nilai to hasil
    } finally {
        if (hasil == null) selesai()
    }
}
