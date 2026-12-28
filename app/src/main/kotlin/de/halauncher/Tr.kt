package de.halauncher

import java.util.Locale

/**
 * Text in der Sprache des Geräts: Deutsch bei deutscher Einstellung, sonst Englisch. Beide Fassungen
 * stehen dort, wo sie gebraucht werden.
 */
fun tr(de: String, en: String): String = if (Locale.getDefault().language == "de") de else en
