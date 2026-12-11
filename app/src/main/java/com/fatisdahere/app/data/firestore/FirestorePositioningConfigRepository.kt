package com.fatisdahere.app.data.firestore

import com.fatisdahere.app.data.PositioningConfigRepository
import com.fatisdahere.app.data.terapkanConfig
import com.fatisdahere.app.positioning.PositioningParams
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

class FirestorePositioningConfigRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
) : PositioningConfigRepository {

    private val dokumen get() = db.collection("config").document("positioning")

    override suspend fun load(base: PositioningParams): PositioningParams? {
        val snap = dokumen.get().await()
        val data = snap.data ?: return null
        return terapkanConfig(base, data)
    }
}
