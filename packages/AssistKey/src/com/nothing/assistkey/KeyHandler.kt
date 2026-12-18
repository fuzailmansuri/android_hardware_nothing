/*
 * Copyright (C) 2024-2026 The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nothing.assistkey

import android.app.ActivityManager
import android.app.KeyguardManager
import android.content.Context
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.telecom.TelecomManager
import android.view.KeyEvent
import com.android.internal.os.DeviceKeyHandler

/**
 * Handles the key. The system loads this class into its own process, by name, before most of its
 * services are up, so they are only asked for once the key is pressed.
 */
class KeyHandler(context: Context) : DeviceKeyHandler {
    /** What a press does in place of its action, decided when the key goes down. */
    private enum class Override { SILENCE_CALL, CAMERA_SHUTTER, IGNORE }

    private val powerManager by lazy { context.getSystemService(PowerManager::class.java)!! }
    private val audioManager by lazy { context.getSystemService(AudioManager::class.java) }
    private val telecomManager by lazy { context.getSystemService(TelecomManager::class.java) }
    private val keyguardManager by lazy { context.getSystemService(KeyguardManager::class.java)!! }
    private val activityManager by lazy { context.getSystemService(ActivityManager::class.java) }

    private val handler = Handler(Looper.getMainLooper())
    private val settings = KeySettings(context.contentResolver)
    private val camera = CameraState(context, handler)
    private val executor = ActionExecutor(context, settings, camera)
    private val pocket = PocketGuard(context, handler)

    /** Keeps the phone awake until a press with the screen off is told apart and acted on. */
    private val wakeLock by lazy {
        powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "${Constants.TAG}:Press").apply {
            setReferenceCounted(false)
        }
    }

    private val timer =
        object : PressTimer {
            override fun schedule(delayMs: Long, task: () -> Unit) {
                cancel()
                handler.postDelayed(task, this, delayMs)
            }

            override fun cancel() = handler.removeCallbacksAndMessages(this)
        }

    private val detector =
        PressDetector(
            timer,
            ::longPressMs,
            ::doublePressMs,
            isWanted = { actionOf(it) != Constants.ACTION_NONE },
            onPress = { press -> pocket.whenClear { perform(press) } },
        )

    private var override: Override? = null

    override fun handleKeyEvent(event: KeyEvent): KeyEvent? {
        if (!isEssentialKey(event) || !settings.boolean(Constants.PREF_KEY_ENABLED)) return event

        when (event.action) {
            KeyEvent.ACTION_DOWN ->
                if (event.repeatCount == 0) {
                    onDown()
                } else if (override == Override.CAMERA_SHUTTER) {
                    executor.sendCameraKey(KeyEvent.ACTION_DOWN, event.repeatCount)
                }
            KeyEvent.ACTION_UP -> onUp()
        }

        // Consumed, so that the system does not start the assistant as well.
        return null
    }

    private fun isEssentialKey(event: KeyEvent) =
        event.keyCode == Constants.KEYCODE_ESSENTIAL_KEY ||
            event.scanCode == Constants.SCANCODE_ESSENTIAL_KEY

    private fun onDown() {
        camera.watch()
        val isInteractive = powerManager.isInteractive
        override =
            when {
                settings.boolean(Constants.PREF_SMART_CALL_SILENCE) && isRinging() ->
                    Override.SILENCE_CALL
                isInteractive &&
                    settings.boolean(Constants.PREF_SMART_CAMERA_SHUTTER) &&
                    isCameraInForeground() -> Override.CAMERA_SHUTTER
                !isInteractive && !settings.boolean(Constants.PREF_SCREEN_OFF_ALLOWED) ->
                    Override.IGNORE
                else -> null
            }

        when (override) {
            Override.CAMERA_SHUTTER -> {
                executor.vibrate(VibrationEffect.EFFECT_CLICK)
                executor.sendCameraKey(KeyEvent.ACTION_DOWN)
            }
            null -> {
                stayAwake()
                if (!isInteractive && settings.boolean(Constants.PREF_MISTOUCH_PREVENTION)) {
                    pocket.check()
                } else {
                    pocket.clear()
                }
                detector.down()
            }
            else -> Unit
        }
    }

    private fun onUp() {
        when (override) {
            Override.SILENCE_CALL -> {
                executor.vibrate(VibrationEffect.EFFECT_TICK)
                telecomManager?.silenceRinger()
            }
            Override.CAMERA_SHUTTER -> executor.sendCameraKey(KeyEvent.ACTION_UP)
            Override.IGNORE -> Unit
            null -> {
                stayAwake()
                detector.up()
            }
        }
        override = null
    }

    private fun longPressMs() =
        settings.int(Constants.PREF_LONG_PRESS_MS, Constants.LONG_PRESS_TIMEOUT_MS).toLong()

    private fun doublePressMs() =
        settings.int(Constants.PREF_DOUBLE_PRESS_MS, Constants.DOUBLE_PRESS_TIMEOUT_MS).toLong()

    private fun stayAwake() =
        wakeLock.acquire(longPressMs() + doublePressMs() + Constants.PROXIMITY_TIMEOUT_MS)

    private fun isRinging() =
        audioManager?.mode == AudioManager.MODE_RINGTONE || telecomManager?.isRinging == true

    /** Whether the app on screen has a camera open. */
    private fun isCameraInForeground(): Boolean {
        val top = activityManager?.getRunningTasks(1)?.firstOrNull()?.topActivity ?: return false
        return camera.isUsedBy(top.packageName)
    }

    /** What the press does now, which the lock screen may have its own action for. */
    private fun actionOf(press: Press): Int {
        val (key, default) =
            when (press) {
                Press.SINGLE ->
                    Constants.PREF_SINGLE_PRESS_ACTION to Constants.ACTION_VOICE_ASSISTANT
                Press.DOUBLE -> Constants.PREF_DOUBLE_PRESS_ACTION to Constants.ACTION_CAMERA
                Press.LONG -> Constants.PREF_LONG_PRESS_ACTION to Constants.ACTION_TORCH
                Press.DOUBLE_HOLD -> Constants.PREF_DOUBLE_HOLD_ACTION to Constants.ACTION_NONE
            }
        if (keyguardManager.isKeyguardLocked) {
            val locked = settings.int(key + Constants.LOCKED_SUFFIX, Constants.ACTION_SAME)
            if (locked != Constants.ACTION_SAME) return locked
        }
        return settings.int(key, default)
    }

    private fun perform(press: Press) {
        val (app, haptic) =
            when (press) {
                Press.SINGLE -> Constants.PREF_CUSTOM_APP_SINGLE to VibrationEffect.EFFECT_CLICK
                Press.DOUBLE ->
                    Constants.PREF_CUSTOM_APP_DOUBLE to VibrationEffect.EFFECT_DOUBLE_CLICK
                Press.LONG -> Constants.PREF_CUSTOM_APP_LONG to VibrationEffect.EFFECT_HEAVY_CLICK
                Press.DOUBLE_HOLD ->
                    Constants.PREF_CUSTOM_APP_DOUBLE_HOLD to VibrationEffect.EFFECT_HEAVY_CLICK
            }
        executor.execute(actionOf(press), settings.string(app), haptic)
    }
}
