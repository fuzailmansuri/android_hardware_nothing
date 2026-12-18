/*
 * Copyright (C) 2024-2026 The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nothing.assistkey

import android.content.ContentResolver
import android.provider.Settings

/** The settings of the key. They live in the system settings, where the key handler reads them. */
class KeySettings(private val resolver: ContentResolver) {
    fun boolean(key: String, default: Boolean = true): Boolean =
        Settings.System.getInt(resolver, key, if (default) 1 else 0) == 1

    fun int(key: String, default: Int): Int = Settings.System.getInt(resolver, key, default)

    fun string(key: String): String? = Settings.System.getString(resolver, key)

    fun put(key: String, value: Boolean) {
        Settings.System.putInt(resolver, key, if (value) 1 else 0)
    }

    fun put(key: String, value: String?) {
        Settings.System.putString(resolver, key, value)
    }
}
