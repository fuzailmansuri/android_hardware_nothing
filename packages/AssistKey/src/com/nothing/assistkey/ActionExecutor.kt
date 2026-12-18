/*
 * Copyright (C) 2024-2026 The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nothing.assistkey

import android.app.KeyguardManager
import android.app.NotificationManager
import android.app.StatusBarManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.hardware.input.InputManager
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.os.UserHandle
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.MediaStore
import android.provider.Settings
import android.util.Log
import android.view.KeyEvent
import android.view.WindowManager
import android.view.WindowManagerGlobal
import android.widget.Toast
import com.android.internal.util.ScreenshotHelper
import com.android.internal.widget.LockPatternUtils
import java.util.concurrent.Executors

/** Carries out what a press is set to do. Runs in the system process, like the key handler. */
class ActionExecutor(
    private val context: Context,
    private val settings: KeySettings,
    private val camera: CameraState,
) {
    companion object {
        private val RECORDERS =
            listOf(
                "org.lineageos.recorder",
                "com.nothing.soundrecorder",
                "com.android.soundrecorder",
                "com.google.android.apps.recorder",
            )

        private val WALLETS =
            listOf("com.google.android.apps.walletnfcrel", "com.google.android.apps.nbu.paisa.user")
    }

    private val audioManager by lazy { context.getSystemService(AudioManager::class.java)!! }
    private val inputManager by lazy { context.getSystemService(InputManager::class.java)!! }
    private val keyguardManager by lazy { context.getSystemService(KeyguardManager::class.java)!! }
    private val notificationManager by lazy {
        context.getSystemService(NotificationManager::class.java)!!
    }
    private val powerManager by lazy { context.getSystemService(PowerManager::class.java)!! }
    private val statusBarManager by lazy {
        context.getSystemService(StatusBarManager::class.java)!!
    }
    private val vibrator by lazy { context.getSystemService(Vibrator::class.java) }

    private val worker = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    /** The key wakes the phone like a gesture, and holds it awake until the screen is on. */
    private val wakeLock by lazy {
        powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "${Constants.TAG}:Wake")
    }

    fun vibrate(effectId: Int) {
        if (!settings.boolean(Constants.PREF_HAPTIC_FEEDBACK)) return
        vibrator?.vibrate(
            VibrationEffect.createPredefined(effectId),
            VibrationAttributes.createForUsage(VibrationAttributes.USAGE_HARDWARE_FEEDBACK),
        )
    }

    fun execute(action: Int, customApp: String?, hapticEffect: Int) {
        if (action == Constants.ACTION_NONE) return
        vibrate(hapticEffect)

        worker.execute {
            try {
                run(action, customApp)
            } catch (e: Exception) {
                Log.e(Constants.TAG, "Action $action failed", e)
            }
        }
    }

    private fun run(action: Int, customApp: String?) {
        when (action) {
            Constants.ACTION_VOICE_ASSISTANT -> launchVoiceAssistant()
            Constants.ACTION_TORCH -> camera.toggleTorch()
            Constants.ACTION_CAMERA -> launchCamera()
            Constants.ACTION_SCREENSHOT -> takeScreenshot()
            Constants.ACTION_RINGER_MODE -> cycleRingerMode()
            Constants.ACTION_DND -> toggleDoNotDisturb()
            Constants.ACTION_VOICE_RECORDER -> launchVoiceRecorder()
            Constants.ACTION_MEDIA_PLAY_PAUSE -> sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            Constants.ACTION_MEDIA_NEXT -> sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
            Constants.ACTION_MEDIA_PREV -> sendMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            Constants.ACTION_LAUNCH_APP -> customApp?.let(::launchApp)
            Constants.ACTION_AUTO_ROTATE -> toggleAutoRotate()
            Constants.ACTION_MUTE_MIC -> toggleMicMute()
            Constants.ACTION_LOCKDOWN -> lockDown()
            Constants.ACTION_WALLET -> launchWallet()
            Constants.ACTION_CAMERA_SHUTTER -> {
                sendCameraKey(KeyEvent.ACTION_DOWN)
                sendCameraKey(KeyEvent.ACTION_UP)
            }
            Constants.ACTION_QR_SCANNER -> launchQrScanner()
            Constants.ACTION_POWER_MENU -> {
                wakeUp()
                WindowManagerGlobal.getWindowManagerService()?.showGlobalActions()
            }
            Constants.ACTION_NOTIFICATIONS -> {
                wakeUp()
                statusBarManager.expandNotificationsPanel()
            }
            Constants.ACTION_QUICK_SETTINGS -> {
                wakeUp()
                statusBarManager.expandSettingsPanel()
            }
            else -> Log.w(Constants.TAG, "Unknown action $action")
        }
    }

    fun sendCameraKey(action: Int, repeatCount: Int = 0) {
        val now = SystemClock.uptimeMillis()
        inputManager.injectInputEvent(
            KeyEvent(now, now, action, KeyEvent.KEYCODE_CAMERA, repeatCount),
            InputManager.INJECT_INPUT_EVENT_MODE_ASYNC,
        )
    }

    private fun wakeUp() {
        if (powerManager.isInteractive) return
        wakeLock.acquire(Constants.WAKELOCK_DURATION_MS)
        powerManager.wakeUp(
            SystemClock.uptimeMillis(),
            PowerManager.WAKE_REASON_GESTURE,
            "${Constants.TAG}:Wake",
        )
    }

    /** Starts an activity, which shows over the lock screen only if it is made to. */
    private fun start(intent: Intent): Boolean {
        wakeUp()
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return try {
            context.startActivityAsUser(intent, UserHandle.CURRENT)
            true
        } catch (e: ActivityNotFoundException) {
            Log.w(Constants.TAG, "Nothing handles $intent")
            false
        }
    }

    /** Starts an activity that needs the phone unlocked, asking for that first. */
    private fun startUnlocked(intent: Intent): Boolean {
        if (keyguardManager.isKeyguardLocked) {
            wakeUp()
            WindowManagerGlobal.getWindowManagerService()?.dismissKeyguard(null, null)
        }
        return start(intent)
    }

    private fun launchIntent(packageName: String): Intent? =
        context.packageManager.getLaunchIntentForPackage(packageName)

    private fun launchVoiceAssistant() {
        start(Intent(Intent.ACTION_VOICE_ASSIST)) || start(Intent(Intent.ACTION_VOICE_COMMAND))
    }

    private fun launchCamera() {
        val isLocked = keyguardManager.isKeyguardLocked
        val secure = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA_SECURE)
        if (isLocked && start(secure)) return
        start(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
    }

    private fun takeScreenshot() {
        wakeUp()
        ScreenshotHelper(context)
            .takeScreenshot(WindowManager.ScreenshotSource.SCREENSHOT_KEY_OTHER, mainHandler, null)
    }

    private fun cycleRingerMode() {
        audioManager.ringerModeInternal =
            when (audioManager.ringerModeInternal) {
                AudioManager.RINGER_MODE_NORMAL -> AudioManager.RINGER_MODE_VIBRATE
                AudioManager.RINGER_MODE_VIBRATE -> AudioManager.RINGER_MODE_SILENT
                else -> AudioManager.RINGER_MODE_NORMAL
            }
    }

    private fun toggleDoNotDisturb() {
        val isOff = notificationManager.zenMode == Settings.Global.ZEN_MODE_OFF
        notificationManager.setZenMode(
            if (isOff) Settings.Global.ZEN_MODE_IMPORTANT_INTERRUPTIONS
            else Settings.Global.ZEN_MODE_OFF,
            null,
            Constants.TAG,
        )
    }

    private fun launchVoiceRecorder() {
        val intent =
            RECORDERS.firstNotNullOfOrNull(::launchIntent)
                ?: Intent(MediaStore.Audio.Media.RECORD_SOUND_ACTION)
        startUnlocked(intent)
    }

    private fun sendMediaKey(keyCode: Int) {
        val now = SystemClock.uptimeMillis()
        audioManager.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
        audioManager.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
    }

    private fun launchApp(packageName: String) {
        val intent = launchIntent(packageName)
        if (intent == null) {
            Log.w(Constants.TAG, "$packageName cannot be launched")
            return
        }
        startUnlocked(intent)
    }

    /** Starts the scanner the quick settings tile does. */
    private fun launchQrScanner() {
        val name = context.getString(com.android.internal.R.string.config_defaultQrCodeComponent)
        val component = ComponentName.unflattenFromString(name)
        if (component == null) {
            Log.w(Constants.TAG, "There is no QR code scanner")
            return
        }
        startUnlocked(Intent().setComponent(component))
    }

    private fun toggleAutoRotate() {
        val resolver = context.contentResolver
        val isOn = Settings.System.getInt(resolver, Settings.System.ACCELEROMETER_ROTATION, 0) != 0
        Settings.System.putInt(resolver, Settings.System.ACCELEROMETER_ROTATION, if (isOn) 0 else 1)
    }

    private fun toggleMicMute() {
        val mute = !audioManager.isMicrophoneMute
        audioManager.isMicrophoneMute = mute
        mainHandler.post {
            // The text is the app's, which this process is not.
            val text =
                context.createPackageContext(Constants.PACKAGE, 0)
                    .getString(if (mute) R.string.mic_muted else R.string.mic_unmuted)
            Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
        }
    }

    private fun lockDown() {
        LockPatternUtils(context).requireCredentialEntry(UserHandle.USER_ALL)
        if (powerManager.isInteractive) powerManager.goToSleep(SystemClock.uptimeMillis())
    }

    private fun launchWallet() {
        val intent =
            WALLETS.firstNotNullOfOrNull(::launchIntent)
                ?: Intent("android.intent.action.VIEW_WALLET")
        startUnlocked(intent)
    }
}
