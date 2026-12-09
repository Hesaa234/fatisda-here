package com.fatisdahere.app.positioning

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class OlahKalibrasiTest {
    private val apRuang = "aa:aa:aa:aa:aa:01"
    private val apLain = "bb:bb:bb:bb:bb:01"
    private val apLuar = "cc:cc:cc:cc:cc:01"
    private val acak = Random(7)

    private fun noise() = (acak.nextGaussian() * 2).toInt()

    private fun titikDalam(n: Int) = ReferencePoint(
        "baru", "D$n",
        List(3) { mapOf(apRuang to -50 + noise(), apLain to -80 + noise(), apLuar to -85 + noise()) },
    )

    private fun titikLuar(n: Int) = ReferencePoint(
        "baru", "L$n",
        List(3) { mapOf(apRuang to -78 + noise(), apLain to -55 + noise(), apLuar to -60 + noise()) },
    )

    private val lain = listOf(
        ReferencePoint("lain", "0,0", List(3) { mapOf(apRuang to -80, apLain to -50, apLuar to -70) }),
        ReferencePoint("lain", "0,1", List(3) { mapOf(apRuang to -82, apLain to -52, apLuar to -68) }),
    )

    @Test
    fun `terlalu sedikit titik dalam tidak dihitung`() {
        assertNull(OlahKalibrasi.hitung("baru", lain, listOf(titikDalam(1)), emptyList()))
    }

    @Test
    fun `AP utama dan batas dihitung dari titik dalam`() {
        val dalam = (1..12).map { titikDalam(it) }
        val luar = (1..4).map { titikLuar(it) }
        val hasil = OlahKalibrasi.hitung("baru", lain, dalam, luar)!!
        assertEquals("aa:aa:aa:aa:aa", hasil.prefixAp)
        assertEquals(1.0, hasil.dominasiAp, 0.0001)
        assertTrue(hasil.rssiMinSaran < -50 && hasil.rssiMinSaran > -70)
        val ringkas = hasil.ringkas(hasil.rssiMinSaran, hasil.jarakMaxSaran)
        assertEquals(12, ringkas.dalamTotal)
        assertEquals(4, ringkas.luarTotal)
        assertTrue(ringkas.persenDalam >= 85)
        assertEquals(100, ringkas.persenLuar)
    }

    @Test
    fun `batas yang terlalu ketat menolak titik dalam`() {
        val dalam = (1..12).map { titikDalam(it) }
        val hasil = OlahKalibrasi.hitung("baru", lain, dalam, emptyList())!!
        val ketat = hasil.ringkas(hasil.rssiMinSaran, 0.1)
        assertEquals(0, ketat.dalamDiterima)
    }

    @Test
    fun `penilaian siap hanya kalau data cukup dan luar teruji`() {
        val dalam = (1..12).map { titikDalam(it) }
        val luar = (1..4).map { titikLuar(it) }
        val hasil = OlahKalibrasi.hitung("baru", lain, dalam, luar)!!
        val nilai = OlahKalibrasi.nilai(hasil, hasil.rssiMinSaran, hasil.jarakMaxSaran, 12)
        assertTrue(nilai.siap)
        val kurang = OlahKalibrasi.nilai(hasil, hasil.rssiMinSaran, hasil.jarakMaxSaran, 5)
        assertTrue(!kurang.siap && !kurang.cukupData)
    }

    @Test
    fun `persentil interpolasi`() {
        assertEquals(2.5, OlahKalibrasi.persentil(listOf(1.0, 2.0, 3.0, 4.0), 50.0), 0.0001)
        assertEquals(4.0, OlahKalibrasi.persentil(listOf(1.0, 2.0, 3.0, 4.0), 100.0), 0.0001)
    }
}
