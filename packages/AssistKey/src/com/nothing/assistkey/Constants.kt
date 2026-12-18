/*
 * Copyright (C) 2024-2026 The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nothing.assistkey

import android.view.KeyEvent

object Constants {
    const val TAG = "AssistKey"
    const val PACKAGE = "com.nothing.assistkey"

    // The key, as gpio-keys.kl maps it
    const val SCANCODE_ESSENTIAL_KEY = 250
    const val KEYCODE_ESSENTIAL_KEY = KeyEvent.KEYCODE_ASSIST

    // Actions
    /** For a press on the lock screen: what the press does when unlocked. */
    const val ACTION_SAME = -1
    const val ACTION_NONE = 0
    const val ACTION_VOICE_ASSISTANT = 1
    const val ACTION_TORCH = 2
    const val ACTION_CAMERA = 3
    const val ACTION_SCREENSHOT = 4
    const val ACTION_RINGER_MODE = 5
    const val ACTION_DND = 6
    const val ACTION_VOICE_RECORDER = 7
    const val ACTION_MEDIA_PLAY_PAUSE = 8
    const val ACTION_MEDIA_NEXT = 9
    const val ACTION_MEDIA_PREV = 10
    const val ACTION_LAUNCH_APP = 12
    const val ACTION_AUTO_ROTATE = 13
    const val ACTION_MUTE_MIC = 15
    const val ACTION_LOCKDOWN = 16
    const val ACTION_WALLET = 17
    const val ACTION_CAMERA_SHUTTER = 18
    const val ACTION_QR_SCANNER = 19
    const val ACTION_POWER_MENU = 20
    const val ACTION_NOTIFICATIONS = 21
    const val ACTION_QUICK_SETTINGS = 22

    // Setting keys
    const val PREF_KEY_ENABLED = "assist_key_enabled"
    const val PREF_SINGLE_PRESS_ACTION = "assist_key_single_press_action"
    const val PREF_DOUBLE_PRESS_ACTION = "assist_key_double_press_action"
    const val PREF_LONG_PRESS_ACTION = "assist_key_long_press_action"
    const val PREF_DOUBLE_HOLD_ACTION = "assist_key_double_hold_action"

    /** Ends the key of what a press does on the lock screen. */
    const val LOCKED_SUFFIX = "_locked"

    const val PREF_CUSTOM_APP_SINGLE = "assist_key_custom_app_single"
    const val PREF_CUSTOM_APP_DOUBLE = "assist_key_custom_app_double"
    const val PREF_CUSTOM_APP_LONG = "assist_key_custom_app_long"
    const val PREF_CUSTOM_APP_DOUBLE_HOLD = "assist_key_custom_app_double_hold"

    const val PREF_HAPTIC_FEEDBACK = "assist_key_haptic_feedback"
    const val PREF_MISTOUCH_PREVENTION = "assist_key_mistouch_prevention"
    const val PREF_SCREEN_OFF_ALLOWED = "assist_key_screen_off_allowed"

    const val PREF_SMART_CALL_SILENCE = "assist_key_smart_call_silence"
    const val PREF_SMART_CAMERA_SHUTTER = "assist_key_smart_camera_shutter"

    const val PREF_LONG_PRESS_MS = "assist_key_long_press_ms"
    const val PREF_DOUBLE_PRESS_MS = "assist_key_double_press_ms"

    // Timeouts (milliseconds)
    const val DOUBLE_PRESS_TIMEOUT_MS = 300
    const val LONG_PRESS_TIMEOUT_MS = 500
    const val PROXIMITY_TIMEOUT_MS = 150L
    const val WAKELOCK_DURATION_MS = 3000L
}
