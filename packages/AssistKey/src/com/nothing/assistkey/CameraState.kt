/*
 * Copyright (C) 2024-2026 The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nothing.assistkey

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.util.Log
import java.util.concurrent.ConcurrentHashMap

/** Which apps have a camera open, and which torches are on. */
class CameraState(context: Context, private val handler: Handler) {
    private val manager by lazy { context.getSystemService(CameraManager::class.java) }

    /** The package that has each open camera. */
    private val users = ConcurrentHashMap<String, String>()

    /** Whether the torch of each camera is on. */
    private val torches = ConcurrentHashMap<String, Boolean>()

    private var isWatching = false

    private val flashCameraId: String? by lazy { findFlashCamera() }

    private val availabilityCallback =
        object : CameraManager.AvailabilityCallback() {
            override fun onCameraOpened(cameraId: String, packageId: String) {
                users[cameraId] = packageId
            }

            override fun onCameraClosed(cameraId: String) {
                users.remove(cameraId)
            }
        }

    private val torchCallback =
        object : CameraManager.TorchCallback() {
            override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                torches[cameraId] = enabled
            }

            override fun onTorchModeUnavailable(cameraId: String) {
                torches.remove(cameraId)
            }
        }

    /** Starts watching the cameras. The camera service is not up yet when the key handler is. */
    @Synchronized
    fun watch() {
        val manager = manager
        if (isWatching || manager == null) return
        try {
            manager.registerAvailabilityCallback(availabilityCallback, handler)
            manager.registerTorchCallback(torchCallback, handler)
            isWatching = true
        } catch (e: RuntimeException) {
            Log.w(Constants.TAG, "Could not watch the cameras yet", e)
        }
    }

    fun isUsedBy(packageName: String): Boolean = users.containsValue(packageName)

    fun toggleTorch() {
        watch()
        val id = flashCameraId ?: return
        manager?.setTorchMode(id, torches[id] != true)
    }

    /** Finds the camera whose flash is the torch, the one on the back if there is a choice. */
    private fun findFlashCamera(): String? {
        val manager = manager ?: return null
        val withFlash =
            manager.cameraIdList.filter {
                manager.getCameraCharacteristics(it)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        return withFlash.firstOrNull {
            manager.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) ==
                CameraCharacteristics.LENS_FACING_BACK
        } ?: withFlash.firstOrNull()
    }
}
