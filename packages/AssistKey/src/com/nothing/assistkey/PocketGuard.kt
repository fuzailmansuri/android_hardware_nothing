/*
 * Copyright (C) 2024-2026 The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nothing.assistkey

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler

/** Holds a press back until the proximity sensor says whether the phone is in a pocket. */
class PocketGuard(context: Context, private val handler: Handler) {
    private enum class State { CLEAR, CHECKING, COVERED }

    private val sensorManager by lazy { context.getSystemService(SensorManager::class.java) }
    private val sensor by lazy { sensorManager?.getDefaultSensor(Sensor.TYPE_PROXIMITY) }

    private var state = State.CLEAR

    /** What waits for the sensor to answer. */
    private var pending: (() -> Unit)? = null

    private val timeout = Runnable { finish(covered = false) }

    private val listener =
        object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                finish(covered = event.values[0] < event.sensor.maximumRange)
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

    /** Asks the sensor. A sensor that does not answer in time counts as not covered. */
    @Synchronized
    fun check() {
        clear()
        val sensor = sensor ?: return
        state = State.CHECKING
        val rate = SensorManager.SENSOR_DELAY_FASTEST
        sensorManager?.registerListener(listener, sensor, rate, handler)
        handler.postDelayed(timeout, Constants.PROXIMITY_TIMEOUT_MS)
    }

    /** Forgets the last answer, for a press that needs no check. */
    @Synchronized
    fun clear() {
        if (state == State.CHECKING) {
            handler.removeCallbacks(timeout)
            sensorManager?.unregisterListener(listener)
        }
        state = State.CLEAR
        pending = null
    }

    /** Runs the task unless the phone is covered, once that is known. */
    @Synchronized
    fun whenClear(task: () -> Unit) {
        when (state) {
            State.CLEAR -> task()
            State.CHECKING -> pending = task
            State.COVERED -> Unit
        }
    }

    @Synchronized
    private fun finish(covered: Boolean) {
        if (state != State.CHECKING) return
        val task = pending
        clear()
        if (covered) state = State.COVERED else task?.invoke()
    }
}
