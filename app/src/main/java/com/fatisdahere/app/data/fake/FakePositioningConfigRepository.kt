package com.fatisdahere.app.data.fake

import com.fatisdahere.app.data.PositioningConfigRepository
import com.fatisdahere.app.positioning.PositioningParams

class FakePositioningConfigRepository : PositioningConfigRepository {
    override suspend fun load(base: PositioningParams): PositioningParams? = null
}
