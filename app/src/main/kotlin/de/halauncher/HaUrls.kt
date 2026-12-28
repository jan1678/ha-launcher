package de.halauncher

/**
 * Reihenfolge der Verbindungsversuche: verschlüsselte Adressen zuerst. Eine `http://`-Adresse ist
 * nur der Ausweichweg, etwa zu Hause ohne Internet.
 */
fun connectOrder(urls: List<String>): List<String> = urls.sortedBy { !isSecureUrl(it) }

/**
 * Adressen für die Anmeldeseite. Gibt es eine `https://`-Adresse, gehen Passwort und Token nur
 * darüber, ohne Ausweichen auf `http://`.
 */
fun loginUrls(urls: List<String>): List<String> = urls.filter(::isSecureUrl).ifEmpty { urls }

/**
 * Wohin das langlebige Refresh-Token geschickt wird: nie über `http://`, solange es eine
 * bestätigte `https://`-Adresse gibt. In einem fremden WLAN kann sonst jedes Gerät, das unter der
 * Adresse im Heimnetz antwortet, das Token abgreifen.
 */
fun refreshBase(base: String, trusted: Collection<String>): String =
    if (isSecureUrl(base)) base else trusted.firstOrNull(::isSecureUrl) ?: base

private fun isSecureUrl(url: String) = url.startsWith("https://", ignoreCase = true)
