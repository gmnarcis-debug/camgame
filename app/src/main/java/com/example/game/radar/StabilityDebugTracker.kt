package com.example.game.radar

import com.example.game.ar.Vec3

enum class PositionChangeSource(val label: String) {
    STATIC("STATIC"),
    AI("AI"),
    ARCORE("ARCore"),
    NETWORK("Network")
}

data class StabilityDebugReport(
    val trackedLabel: String = "—",
    val enemyWorldPos: Vec3 = Vec3.ZERO,
    val enemyLocalPos: Vec3 = Vec3.ZERO,
    val cameraPos: Vec3 = Vec3.ZERO,
    val anchorPos: Vec3 = Vec3.ZERO,
    val anchorTrackingState: String = "N/A",
    val yawDeg: Float = 0f,
    val pitchDeg: Float = 0f,
    val worldPosChangeCount: Int = 0,
    val lastDeltaMeters: Float = 0f,
    val lastChangeSource: PositionChangeSource = PositionChangeSource.STATIC,
    val transformDiffMeters: Float = 0f
)

/**
 * Pure-Kotlin diagnostic tracker recording real enemy/entity world-position changes,
 * per-frame transform delta, and exact change source (AI / ARCore / Network / STATIC).
 * Only updated when a user opens the toggleable Debug panel; never alters gameplay state.
 */
class StabilityDebugTracker(
    private val epsilonMeters: Float = 0.001f
) {
    private var lastEntityKey: String = ""
    private var lastWorldPos: Vec3? = null
    private var lastAnchorPos: Vec3? = null
    private var lastLocalPos: Vec3? = null
    private var changeCount: Int = 0
    private var lastDelta: Float = 0f
    private var lastSource: PositionChangeSource = PositionChangeSource.STATIC

    fun record(
        trackedLabel: String,
        enemyWorldPos: Vec3,
        enemyLocalPos: Vec3,
        cameraPos: Vec3,
        anchorPos: Vec3,
        anchorTrackingState: String,
        yawDeg: Float,
        pitchDeg: Float,
        isNetworkEntity: Boolean,
        transformDiffMeters: Float = 0f
    ): StabilityDebugReport {
        val prevWorld = lastWorldPos
        if (lastEntityKey != trackedLabel || prevWorld == null) {
            lastEntityKey = trackedLabel
            lastWorldPos = enemyWorldPos
            lastAnchorPos = anchorPos
            lastLocalPos = enemyLocalPos
            changeCount = 0
            lastDelta = 0f
            lastSource = PositionChangeSource.STATIC
        } else {
            val worldDelta = prevWorld.distanceTo(enemyWorldPos)
            if (worldDelta > epsilonMeters) {
                val anchorDelta = lastAnchorPos?.distanceTo(anchorPos) ?: 0f
                val localDelta = lastLocalPos?.distanceTo(enemyLocalPos) ?: 0f
                lastSource = when {
                    isNetworkEntity -> PositionChangeSource.NETWORK
                    anchorDelta > epsilonMeters && anchorDelta >= localDelta -> PositionChangeSource.ARCORE
                    localDelta > epsilonMeters -> PositionChangeSource.AI
                    else -> PositionChangeSource.STATIC
                }
                changeCount += 1
                lastDelta = worldDelta
                lastWorldPos = enemyWorldPos
                lastAnchorPos = anchorPos
                lastLocalPos = enemyLocalPos
            } else {
                lastDelta = 0f
            }
        }

        return StabilityDebugReport(
            trackedLabel = trackedLabel,
            enemyWorldPos = enemyWorldPos,
            enemyLocalPos = enemyLocalPos,
            cameraPos = cameraPos,
            anchorPos = anchorPos,
            anchorTrackingState = anchorTrackingState,
            yawDeg = yawDeg,
            pitchDeg = pitchDeg,
            worldPosChangeCount = changeCount,
            lastDeltaMeters = lastDelta,
            lastChangeSource = lastSource,
            transformDiffMeters = transformDiffMeters
        )
    }

    fun reset() {
        lastEntityKey = ""
        lastWorldPos = null
        lastAnchorPos = null
        lastLocalPos = null
        changeCount = 0
        lastDelta = 0f
        lastSource = PositionChangeSource.STATIC
    }
}
