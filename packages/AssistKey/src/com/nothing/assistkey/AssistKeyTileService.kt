/*
 * Copyright (C) 2024-2026 The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nothing.assistkey

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/** Turns the key on and off. */
class AssistKeyTileService : TileService() {
    private val settings by lazy { KeySettings(contentResolver) }

    override fun onStartListening() = update()

    override fun onClick() {
        settings.put(Constants.PREF_KEY_ENABLED, !settings.boolean(Constants.PREF_KEY_ENABLED))
        update()
    }

    private fun update() {
        val tile = qsTile ?: return
        val enabled = settings.boolean(Constants.PREF_KEY_ENABLED)
        tile.state = if (enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.subtitle =
            getString(if (enabled) R.string.status_enabled else R.string.status_disabled)
        tile.updateTile()
    }
}
