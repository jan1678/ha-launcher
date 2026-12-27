package de.halauncher

import java.security.MessageDigest

enum class SyncAction { NONE, PULL, PUSH, CONFLICT }

fun hashOf(text: String): String =
    MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

/**
 * Entscheidet, in welche Richtung abgeglichen wird. [base] ist der Stand des letzten Abgleichs,
 * [previous] der davor: liefert Drive ihn noch einmal, ist das ein veralteter Zwischenspeicher.
 */
fun decideSync(base: String?, previous: String?, local: String, remote: String): SyncAction = when {
    local == remote -> SyncAction.NONE
    remote.isBlank() -> SyncAction.PUSH
    base == null -> SyncAction.CONFLICT
    hashOf(remote) == base -> SyncAction.PUSH
    hashOf(local) == base -> if (hashOf(remote) == previous) SyncAction.NONE else SyncAction.PULL
    else -> SyncAction.CONFLICT
}
