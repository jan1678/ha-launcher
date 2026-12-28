package de.halauncher

import org.snakeyaml.engine.v2.api.LoadSettings
import org.snakeyaml.engine.v2.api.lowlevel.Compose
import org.snakeyaml.engine.v2.exceptions.MarkedYamlEngineException
import org.snakeyaml.engine.v2.exceptions.YamlEngineException
import org.snakeyaml.engine.v2.nodes.MappingNode
import org.snakeyaml.engine.v2.nodes.Node
import org.snakeyaml.engine.v2.nodes.ScalarNode
import org.snakeyaml.engine.v2.nodes.SequenceNode
import org.snakeyaml.engine.v2.nodes.Tag

/** Fehler in der Konfiguration, mit Zeilenangabe. */
class ConfigError(val line: Int?, message: String) : Exception(if (line == null) message else tr("Zeile $line: $message", "Line $line: $message"))

/** Ein YAML-Knoten, der beim Lesen prüft und Fehler mit Zeile meldet. */
class Yaml(private val node: Node, private val ignored: Set<String> = emptySet()) {
    val line: Int? get() = node.startMark.map { it.line + 1 }.orElse(null)

    fun fail(message: String): Nothing = throw ConfigError(line, message)

    private val isEmpty get() = node is ScalarNode && node.tag == Tag.NULL

    val isText get() = node is ScalarNode && !isEmpty

    /** Felder einer Zuordnung; unbekannte Namen sind ein Fehler. */
    fun fields(vararg allowed: String): Fields {
        val entries = entries()
        entries.forEach { (key, value) ->
            if (key !in allowed) value.fail(tr("Unbekanntes Feld „$key“. Erlaubt sind: ${allowed.joinToString()}", "Unknown field “$key”. Allowed: ${allowed.joinToString()}"))
        }
        return Fields(this, entries.toMap())
    }

    /** Zuordnung mit frei wählbaren Namen. */
    fun entries(): List<Pair<String, Yaml>> = when {
        isEmpty -> emptyList()
        node is MappingNode -> {
            val seen = HashSet<String>()
            node.value.filter { (it.keyNode as? ScalarNode)?.value !in ignored }.map { tuple ->
                val key = Yaml(tuple.keyNode)
                val name = key.text()
                if (!seen.add(name)) key.fail(tr("„$name“ kommt doppelt vor", "“$name” appears twice"))
                name to Yaml(tuple.valueNode)
            }
        }
        else -> fail(tr("Hier werden Felder der Form „name: wert“ erwartet", "Fields of the form “name: value” expected here"))
    }

    /** Dieselbe Zuordnung ohne die genannten Felder. */
    fun without(keys: Set<String>) = Yaml(node, keys)

    /** Beliebiger Wert mit seinem YAML-Typ, für die Daten einer Aktion. */
    fun value(): Any = when (node) {
        is MappingNode -> entries().associate { it.first to it.second.value() }
        is SequenceNode -> list().map { it.value() }
        else -> {
            val text = text()
            when ((node as ScalarNode).tag) {
                Tag.BOOL -> text.lowercase() == "true"
                Tag.INT -> text.toLongOrNull() ?: text
                Tag.FLOAT -> text.toDoubleOrNull() ?: text
                else -> text
            }
        }
    }

    fun list(): List<Yaml> = when {
        isEmpty -> emptyList()
        node is SequenceNode -> node.value.map(::Yaml)
        else -> fail(tr("Hier wird eine Liste erwartet (Einträge mit „- “)", "A list is expected here (entries with “- ”)"))
    }

    fun text(): String = if (node is ScalarNode && !isEmpty) node.value else fail(tr("Hier wird ein Text erwartet", "Text expected here"))

    fun number(range: IntRange = 0..Int.MAX_VALUE): Int {
        val value = text().toIntOrNull() ?: fail(tr("Hier wird eine Zahl erwartet", "A number is expected here"))
        if (value !in range) fail(tr("Erlaubt sind Werte von ${range.first} bis ${range.last}", "Allowed values are ${range.first} to ${range.last}"))
        return value
    }

    fun decimal(): Double = text().toDoubleOrNull() ?: fail(tr("Hier wird eine Zahl erwartet", "A number is expected here"))

    fun bool(): Boolean = when (text().lowercase()) {
        "true" -> true
        "false" -> false
        else -> fail(tr("Hier wird true oder false erwartet", "true or false expected here"))
    }

    fun <T> oneOf(choices: Map<String, T>): T = choices[text().lowercase()] ?: fail(tr("Erlaubt sind: ${choices.keys.joinToString()}", "Allowed: ${choices.keys.joinToString()}"))

    class Fields(private val owner: Yaml, private val values: Map<String, Yaml>) {
        operator fun get(name: String): Yaml? = values[name]
        fun need(name: String): Yaml = values[name] ?: owner.fail(tr("Das Feld „$name“ fehlt", "The field “$name” is missing"))
    }

    companion object {
        fun parse(source: String): Yaml {
            try {
                val node = Compose(LoadSettings.builder().build()).composeString(source)
                return Yaml(node.orElseThrow { ConfigError(null, tr("Die Datei ist leer", "The file is empty")) })
            } catch (e: MarkedYamlEngineException) {
                val line = e.problemMark.map { it.line + 1 }.orElse(null)
                throw ConfigError(line, tr("Kein gültiges YAML (${e.problem})", "Not valid YAML (${e.problem})"))
            } catch (e: YamlEngineException) {
                throw ConfigError(null, tr("Kein gültiges YAML (${e.message})", "Not valid YAML (${e.message})"))
            }
        }
    }
}
