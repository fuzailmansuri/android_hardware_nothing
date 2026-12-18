/*
 * Copyright (C) 2026 The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

import com.nothing.assistkey.Press
import com.nothing.assistkey.PressDetector
import com.nothing.assistkey.PressTimer

private const val LONG = 500L
private const val DOUBLE = 300L

/** A clock the test moves by hand. */
private class FakeTimer : PressTimer {
    private var now = 0L
    private var due: Pair<Long, () -> Unit>? = null

    override fun schedule(delayMs: Long, task: () -> Unit) {
        due = now + delayMs to task
    }

    override fun cancel() {
        due = null
    }

    fun advance(ms: Long) {
        now += ms
        val (at, task) = due ?: return
        if (at > now) return
        due = null
        task()
    }
}

/** Plays key moves, each after a wait, and returns the presses they came to. */
private fun play(wanted: Set<Press>, vararg moves: Pair<Long, String>): List<Press> {
    val timer = FakeTimer()
    val presses = mutableListOf<Press>()
    val detector = PressDetector(timer, { LONG }, { DOUBLE }, wanted::contains, presses::add)
    for ((wait, move) in moves) {
        timer.advance(wait)
        when (move) {
            "down" -> detector.down()
            "up" -> detector.up()
        }
    }
    return presses
}

private fun expect(name: String, actual: List<Press>, vararg expected: Press) {
    check(actual == expected.toList()) { "$name: expected ${expected.toList()}, got $actual" }
}

fun main() {
    val all = Press.entries.toSet()
    val basic = all - Press.DOUBLE_HOLD
    val tapAndHold = arrayOf(0L to "down", 50L to "up", 100L to "down", 500L to "-", 50L to "up")
    val tap = arrayOf(0L to "down", 50L to "up")

    expect("single waits for a second", play(all, *tap, 299L to "-"))
    expect("single", play(all, *tap, 300L to "-"), Press.SINGLE)
    expect("double", play(all, *tap, 100L to "down", 50L to "up", 1000L to "-"), Press.DOUBLE)
    expect("long", play(all, 0L to "down", 500L to "-", 100L to "up", 1000L to "-"), Press.LONG)
    expect("short of long", play(all, 0L to "down", 499L to "up", 300L to "-"), Press.SINGLE)
    expect(
        "two slow presses",
        play(all, *tap, 300L to "down", 50L to "up", 300L to "-"),
        Press.SINGLE,
        Press.SINGLE,
    )
    expect("single at once without double", play(basic - Press.DOUBLE, *tap), Press.SINGLE)
    expect("single waits for double and hold", play(all - Press.DOUBLE, *tap))
    expect(
        "no long without long",
        play(all - Press.LONG, 0L to "down", 2000L to "up", 300L to "-"),
        Press.SINGLE,
    )
    expect("up alone", play(all, 0L to "up", 1000L to "-"))
    expect(
        "press after a long one",
        play(all, 0L to "down", 600L to "up", 10L to "down", 50L to "up", 300L to "-"),
        Press.LONG,
        Press.SINGLE,
    )
    expect("double and hold", play(all, *tapAndHold, 1000L to "-"), Press.DOUBLE_HOLD)
    expect("tap and hold without it", play(basic, *tapAndHold, 1000L to "-"), Press.LONG)
    expect(
        "double and hold without double",
        play(all - Press.DOUBLE, *tap, 100L to "down", 50L to "up", 1000L to "-"),
        Press.SINGLE,
    )
    println("PASS: single, double, long and double-hold presses, with and without each wanted")
}
