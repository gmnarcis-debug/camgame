package com.example.game.ar

import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import com.google.ar.core.ArCoreApk
import kotlinx.coroutines.delay

enum class BattleRenderMode(val labelFa: String, val shortLabelFa: String) {
    ARCORE_3D("AR سه‌بعدی واقعی (ARCore)", "AR سه‌بعدی"),
    CAMERAX_3DOF("دوربین زاویه‌ای (CameraX)", "دوربین ۳DoF"),
    VIRTUAL_ARENA("میدان مجازی سایبری", "میدان مجازی")
}

data class ArCapabilityReport(
    val hasCameraHardware: Boolean,
    val isArCoreSupported: Boolean,
    val isArCoreInstalled: Boolean,
    val needsArCoreInstall: Boolean,
    val availabilityName: String,
    val recommendedMode: BattleRenderMode
)

/**
 * Safely probes hardware camera and ARCore availability without crashing
 * on non-GMS, emulator, or low-end devices.
 */
object ArAvailabilityHelper {

    suspend fun probeCapability(
        context: Context,
        hasCameraPermission: Boolean
    ): ArCapabilityReport {
        val hasCamera = try {
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)
        } catch (_: Exception) {
            false
        }

        if (!hasCamera) {
            return ArCapabilityReport(
                hasCameraHardware = false,
                isArCoreSupported = false,
                isArCoreInstalled = false,
                needsArCoreInstall = false,
                availabilityName = "NO_CAMERA_HARDWARE",
                recommendedMode = BattleRenderMode.VIRTUAL_ARENA
            )
        }

        var availability = safeCheckAvailability(context)
        var attempts = 0
        while (availability.isTransient && attempts < 6) {
            delay(200L)
            availability = safeCheckAvailability(context)
            attempts++
        }

        val supported = availability.isSupported
        val installed = availability == ArCoreApk.Availability.SUPPORTED_INSTALLED
        val needsInstall = availability == ArCoreApk.Availability.SUPPORTED_NOT_INSTALLED ||
            availability == ArCoreApk.Availability.SUPPORTED_APK_TOO_OLD

        val recommended = when {
            !hasCameraPermission -> BattleRenderMode.VIRTUAL_ARENA
            installed -> BattleRenderMode.ARCORE_3D
            else -> BattleRenderMode.CAMERAX_3DOF
        }

        return ArCapabilityReport(
            hasCameraHardware = true,
            isArCoreSupported = supported,
            isArCoreInstalled = installed,
            needsArCoreInstall = needsInstall,
            availabilityName = availability.name,
            recommendedMode = recommended
        )
    }

    private fun safeCheckAvailability(context: Context): ArCoreApk.Availability {
        return try {
            ArCoreApk.getInstance().checkAvailability(context)
        } catch (_: Exception) {
            ArCoreApk.Availability.UNSUPPORTED_DEVICE_NOT_CAPABLE
        }
    }

    /**
     * Requests ARCore services installation/update if supported.
     * Returns true when ARCore is already installed and ready to use.
     */
    fun tryRequestInstall(activity: Activity, userRequested: Boolean): Boolean {
        return try {
            val status = ArCoreApk.getInstance().requestInstall(activity, userRequested)
            status == ArCoreApk.InstallStatus.INSTALLED
        } catch (_: Exception) {
            false
        }
    }
}
