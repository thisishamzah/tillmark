package com.tillmark.app

import android.app.KeyguardManager
import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Asks for the phone's own fingerprint, face or PIN before showing any book. It keeps other people who
 * pick up the unlocked phone out of the app. It does not encrypt the books.
 */
class AppLock(
    private val context: Context,
    private val isOn: () -> Boolean,
    private val clock: () -> Long = SystemClock::elapsedRealtime,
) {
    private val locked = MutableStateFlow(isOn() && isPossible())
    val isLocked: StateFlow<Boolean> = locked

    private var leftAt: Long? = null
    private var grace = SHORT

    /** Without a screen lock on the phone there is nothing to ask for. */
    fun isPossible(): Boolean = context.getSystemService(KeyguardManager::class.java).isDeviceSecure

    fun unlock() {
        locked.value = false
        leftAt = null
    }

    /** The app opened another one for a photo or file, and must still be there when it comes back. */
    fun leavingForResult() {
        grace = LONG
    }

    /** Whatever was opened did not take the app off the screen, or it is back already. */
    fun resumed() {
        grace = SHORT
    }

    fun left() {
        leftAt = clock()
    }

    fun returned() {
        val away = leftAt?.let { clock() - it } ?: 0
        if (away > grace && isOn() && isPossible()) locked.value = true
        leftAt = null
        grace = SHORT
    }

    private companion object {
        const val SHORT = 30_000L
        const val LONG = 10 * 60_000L
    }
}
