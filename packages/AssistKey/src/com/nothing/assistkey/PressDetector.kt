/*
 * Copyright (C) 2024-2026 The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nothing.assistkey

/** The ways the key can be pressed. */
enum class Press { SINGLE, DOUBLE, LONG, DOUBLE_HOLD }

/** Runs one task after a delay. Scheduling another, or cancelling, drops the one waiting. */
interface PressTimer {
    fun schedule(delayMs: Long, task: () -> Unit)

    fun cancel()
}

/**
 * Tells the presses of the key apart, from when it goes down and up.
 *
 * A single press is only held back for a second one while a press that starts with two is
 * [isWanted].
 */
class PressDetector(
    private val timer: PressTimer,
    private val longPressMs: () -> Long,
    private val doublePressMs: () -> Long,
    private val isWanted: (Press) -> Boolean,
    private val onPress: (Press) -> Unit,
) {
    private var isDown = false

    /** Whether a first press is over and a second may still follow. */
    private var isAwaitingSecond = false

    /** Whether the press that is down is the second of two. */
    private var isSecond = false

    /** Whether the press that is down has already been acted on. */
    private var isHandled = false

    @Synchronized
    fun down() {
        timer.cancel()
        isDown = true
        isSecond = isAwaitingSecond
        isAwaitingSecond = false
        isHandled = false
        if (isWanted(heldPress())) timer.schedule(longPressMs(), ::onHeld)
    }

    @Synchronized
    fun up() {
        if (!isDown) return
        timer.cancel()
        isDown = false
        when {
            isHandled -> Unit
            isSecond -> onPress(if (isWanted(Press.DOUBLE)) Press.DOUBLE else Press.SINGLE)
            isWanted(Press.DOUBLE) || isWanted(Press.DOUBLE_HOLD) -> {
                isAwaitingSecond = true
                timer.schedule(doublePressMs(), ::onSecondMissed)
            }
            else -> onPress(Press.SINGLE)
        }
    }

    @Synchronized
    private fun onHeld() {
        if (!isDown) return
        isHandled = true
        onPress(heldPress())
    }

    /** What holding the press that is down comes to. */
    private fun heldPress() =
        if (isSecond && isWanted(Press.DOUBLE_HOLD)) Press.DOUBLE_HOLD else Press.LONG

    @Synchronized
    private fun onSecondMissed() {
        if (!isAwaitingSecond) return
        isAwaitingSecond = false
        onPress(Press.SINGLE)
    }
}
