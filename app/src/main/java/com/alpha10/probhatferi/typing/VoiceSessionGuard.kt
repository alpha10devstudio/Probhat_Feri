package com.alpha10.probhatferi.typing

/**
 * Pure session/generation state guard for continuous voice typing.
 * Ensures manual typing, language switching, or panel changes cleanly terminate active
 * voice recognition without auto-restart and reject stale async recognizer callbacks.
 */
class VoiceSessionGuard {

    @Volatile
    var isSessionActive: Boolean = false
        private set

    @Volatile
    var sessionGeneration: Long = 0L
        private set

    @Volatile
    var activeUtteranceGeneration: Long = 0L
        private set

    fun startSession(): Long {
        sessionGeneration += 1L
        activeUtteranceGeneration = 0L
        isSessionActive = true
        return sessionGeneration
    }

    fun beginUtterance(): Long? {
        if (!isSessionActive) return null
        sessionGeneration += 1L
        activeUtteranceGeneration = sessionGeneration
        return activeUtteranceGeneration
    }

    fun stopSession(): Long {
        isSessionActive = false
        sessionGeneration += 1L
        return sessionGeneration
    }

    fun shouldAcceptCallback(capturedGeneration: Long? = null): Boolean {
        if (!isSessionActive) return false
        if (activeUtteranceGeneration == 0L || activeUtteranceGeneration != sessionGeneration) return false
        if (capturedGeneration != null && capturedGeneration != sessionGeneration) return false
        return true
    }

    fun shouldRestart(scheduledGeneration: Long): Boolean {
        return isSessionActive && scheduledGeneration == sessionGeneration
    }
}
