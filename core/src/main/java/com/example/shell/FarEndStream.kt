package com.example.shell

import java.io.InputStream

/**
 * A far-end (downlink) call-audio stream owned by a privileged helper process.
 *
 * [label] is shown in the in-call screen and Settings so the user always knows which route is
 * actually delivering audio: ROOT_*, ADB_*, or the speakerphone fallback.
 */
class FarEndStream(
    val input: InputStream,
    val label: String,
    private val onClose: (() -> Unit)? = null
) {
    fun close() {
        try { input.close() } catch (_: Throwable) {}
        try { onClose?.invoke() } catch (_: Throwable) {}
    }
}
