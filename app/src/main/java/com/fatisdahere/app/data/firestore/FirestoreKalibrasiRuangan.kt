package com.fatisdahere.app.data.firestore

import com.fatisdahere.app.data.BatasRuangan
import com.fatisdahere.app.data.DataKalibrasi
import com.fatisdahere.app.data.KalibrasiRuangan
import com.fatisdahere.app.data.KalibrasiRuanganRepository
import com.fatisdahere.app.data.StatusRuangan
import com.fatisdahere.app.data.TitikUkur
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

private const val KALIBRASI_RUANGAN = "kalibrasiRuangan"
private const val KALIBRASI_DRAFT = "kalibrasiDraft"

class FirestoreKalibrasiRuanganRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
) : KalibrasiRuanganRepository {

    override suspend fun semuaAktif(): List<KalibrasiRuangan> =
        db.collection(KALIBRASI_RUANGAN).get().await().documents.mapNotNull { doc ->
            doc.data?.keKalibrasi(doc.id, draft = null)
        }

    override suspend fun semuaLengkap(): List<KalibrasiRuangan> {
        val draft = db.collection(KALIBRASI_DRAFT).get().await().documents
            .associate { it.id to it.data?.keDataKalibrasi() }
        return db.collection(KALIBRASI_RUANGAN).get().await().documents.mapNotNull { doc ->
            doc.data?.keKalibrasi(doc.id, draft = draft[doc.id])
        }
    }

    override suspend fun simpan(data: KalibrasiRuangan) {
        val batch = db.batch()
        batch.set(
            db.collection(KALIBRASI_RUANGAN).document(data.roomId),
            mapOf(
                "name" to data.name,
                "status" to data.status.value,
                "version" to data.version,
                "live" to data.live?.keMap(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        )
        val refDraft = db.collection(KALIBRASI_DRAFT).document(data.roomId)
        if (data.draft != null) batch.set(refDraft, data.draft.keMap()) else batch.delete(refDraft)
        batch.commit().await()
    }

    override suspend fun hapus(roomId: String) {
        val batch = db.batch()
        batch.delete(db.collection(KALIBRASI_RUANGAN).document(roomId))
        batch.delete(db.collection(KALIBRASI_DRAFT).document(roomId))
        batch.commit().await()
    }
}

private fun TitikUkur.keMap(): Map<String, Any?> = mapOf(
    "label" to label,
    "scans" to scans,
    "device" to deviceModel,
    "timeMs" to timeMs,
)

private fun DataKalibrasi.keMap(): Map<String, Any?> = mapOf(
    "dalam" to dalam.map { it.keMap() },
    "luar" to luar.map { it.keMap() },
    "batas" to batas?.let {
        mapOf("mainApPrefix" to it.mainApPrefix, "rssiMin" to it.rssiMin, "distanceMax" to it.distanceMax)
    },
    "updatedAtMs" to updatedAtMs,
)

private fun Any?.keMapAman(): Map<String, Any?>? {
    val m = this as? Map<*, *> ?: return null
    val hasil = LinkedHashMap<String, Any?>()
    for ((k, v) in m) hasil[k.toString()] = v
    return hasil
}

private fun bacaScan(sumber: Any?): Map<String, Int> {
    val m = sumber as? Map<*, *> ?: return emptyMap()
    val hasil = LinkedHashMap<String, Int>()
    for ((k, v) in m) {
        val bssid = k as? String ?: continue
        val rssi = (v as? Number)?.toInt() ?: continue
        hasil[bssid] = rssi
    }
    return hasil
}

private fun Map<String, Any?>.keTitik(): TitikUkur? {
    val label = this["label"] as? String ?: return null
    val scans = (this["scans"] as? List<*>).orEmpty().map { bacaScan(it) }.filter { it.isNotEmpty() }
    return TitikUkur(
        label = label,
        scans = scans,
        deviceModel = this["device"] as? String ?: "",
        timeMs = (this["timeMs"] as? Number)?.toLong() ?: 0L,
    )
}

private fun Any?.bacaTitik(): List<TitikUkur> =
    (this as? List<*>).orEmpty().mapNotNull { it.keMapAman()?.keTitik() }

internal fun Map<String, Any?>.keDataKalibrasi(): DataKalibrasi {
    val batas = this["batas"].keMapAman()?.let { b ->
        val prefix = b["mainApPrefix"] as? String
        val rssi = (b["rssiMin"] as? Number)?.toInt()
        val jarak = (b["distanceMax"] as? Number)?.toDouble()
        if (prefix != null && rssi != null && jarak != null) BatasRuangan(prefix, rssi, jarak) else null
    }
    return DataKalibrasi(
        dalam = this["dalam"].bacaTitik(),
        luar = this["luar"].bacaTitik(),
        batas = batas,
        updatedAtMs = (this["updatedAtMs"] as? Number)?.toLong() ?: 0L,
    )
}

internal fun Map<String, Any?>.keKalibrasi(id: String, draft: DataKalibrasi?): KalibrasiRuangan =
    KalibrasiRuangan(
        roomId = id,
        name = this["name"] as? String ?: id,
        status = StatusRuangan.from(this["status"] as? String),
        live = this["live"].keMapAman()?.keDataKalibrasi(),
        draft = draft,
        version = (this["version"] as? Number)?.toInt() ?: 0,
    )
