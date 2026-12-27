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
class ConfigError(val line: Int?, message: String) : Exception(if (line == null) message else "Zeile $line: $message")

/** Ein YAML-Knoten, der beim Lesen prüft und Fehler mit Zeile meldet. */
class Yaml(private val node: Node) {
    val line: Int? get() = node.startMark.map { it.line + 1 }.orElse(null)

    fun fail(message: String): Nothing = throw ConfigError(line, message)

    private val isEmpty get() = node is ScalarNode && node.tag == Tag.NULL

    val isText get() = node is ScalarNode && !isEmpty

    /** Felder einer Zuordnung; unbekannte Namen sind ein Fehler. */
    fun fields(vararg allowed: String): Fields {
        val entries = entries()
        entries.forEach { (key, value) ->
            if (key !in allowed) value.fail("Unbekanntes Feld „$key“. Erlaubt sind: ${allowed.joinToString()}")
        }
        return Fields(this, entries.toMap())
    }

    /** Zuordnung mit frei wählbaren Namen. */
    fun entries(): List<Pair<String, Yaml>> = when {
        isEmpty -> emptyList()
        node is MappingNode -> {
            val seen = HashSet<String>()
            node.value.map { tuple ->
                val key = Yaml(tuple.keyNode)
                val name = key.text()
                if (!seen.add(name)) key.fail("„$name“ kommt doppelt vor")
                name to Yaml(tuple.valueNode)
            }
        }
        else -> fail("Hier werden Felder der Form „name: wert“ erwartet")
    }

    fun list(): List<Yaml> = when {
        isEmpty -> emptyList()
        node is SequenceNode -> node.value.map(::Yaml)
        else -> fail("Hier wird eine Liste erwartet (Einträge mit „- “)")
    }

    fun text(): String = if (node is ScalarNode && !isEmpty) node.value else fail("Hier wird ein Text erwartet")

    fun number(range: IntRange = 0..Int.MAX_VALUE): Int {
        val value = text().toIntOrNull() ?: fail("Hier wird eine Zahl erwartet")
        if (value !in range) fail("Erlaubt sind Werte von ${range.first} bis ${range.last}")
        return value
    }

    fun decimal(): Double = text().toDoubleOrNull() ?: fail("Hier wird eine Zahl erwartet")

    fun bool(): Boolean = when (text().lowercase()) {
        "true" -> true
        "false" -> false
        else -> fail("Hier wird true oder false erwartet")
    }

    fun <T> oneOf(choices: Map<String, T>): T = choices[text().lowercase()] ?: fail("Erlaubt sind: ${choices.keys.joinToString()}")

    class Fields(private val owner: Yaml, private val values: Map<String, Yaml>) {
        operator fun get(name: String): Yaml? = values[name]
        fun need(name: String): Yaml = values[name] ?: owner.fail("Das Feld „$name“ fehlt")
    }

    companion object {
        fun parse(source: String): Yaml {
            try {
                val node = Compose(LoadSettings.builder().build()).composeString(source)
                return Yaml(node.orElseThrow { ConfigError(null, "Die Datei ist leer") })
            } catch (e: MarkedYamlEngineException) {
                val line = e.problemMark.map { it.line + 1 }.orElse(null)
                throw ConfigError(line, "Kein gültiges YAML (${e.problem})")
            } catch (e: YamlEngineException) {
                throw ConfigError(null, "Kein gültiges YAML (${e.message})")
            }
        }
    }
}
