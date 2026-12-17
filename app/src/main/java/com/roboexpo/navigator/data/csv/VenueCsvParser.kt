package com.roboexpo.navigator.data.csv

import com.roboexpo.navigator.data.model.EdgeDefinition
import com.roboexpo.navigator.data.model.NodeType
import com.roboexpo.navigator.data.model.VenueNode
import java.io.BufferedReader
import java.io.StringReader

/** Parses the documented venue CSV files without relying on third-party CSV libraries. */
object VenueCsvParser {
    private val nodeColumns = listOf("id", "type", "name", "x_m", "y_m", "qr_payload")
    private val edgeColumns = listOf("from", "to")

    /** Parses a nodes.csv document. */
    fun parseNodes(csv: String): List<VenueNode> {
        val records = records(csv, "nodes.csv", nodeColumns)
        return records.mapIndexed { index, fields ->
            val lineNumber = index + 2
            val nodeId = fields[0]
            val nodeType = try {
                NodeType.valueOf(fields[1].uppercase())
            } catch (_: IllegalArgumentException) {
                throw CsvFormatException("nodes.csv line $lineNumber has unknown type '${fields[1]}'.")
            }
            val x = fields[3].toDoubleOrNull()
                ?: throw CsvFormatException("nodes.csv line $lineNumber has invalid x_m '${fields[3]}'.")
            val y = fields[4].toDoubleOrNull()
                ?: throw CsvFormatException("nodes.csv line $lineNumber has invalid y_m '${fields[4]}'.")
            if (!x.isFinite() || !y.isFinite()) {
                throw CsvFormatException("nodes.csv line $lineNumber coordinates must be finite.")
            }

            VenueNode(
                id = nodeId,
                type = nodeType,
                name = fields[2],
                xMetres = x,
                yMetres = y,
                qrPayload = fields[5].ifBlank { null },
            )
        }
    }

    /** Parses an edges.csv document. */
    fun parseEdges(csv: String): List<EdgeDefinition> =
        records(csv, "edges.csv", edgeColumns).map { EdgeDefinition(it[0], it[1]) }

    private fun records(csv: String, fileName: String, expectedHeader: List<String>): List<List<String>> {
        val lines = BufferedReader(StringReader(csv)).readLines()
            .mapIndexedNotNull { index, raw -> raw.takeIf { it.isNotBlank() }?.let { index + 1 to it } }
        if (lines.isEmpty()) {
            throw CsvFormatException("$fileName is empty; expected header ${expectedHeader.joinToString()}.")
        }
        val header = parseRow(lines.first().second, fileName, lines.first().first)
        if (header != expectedHeader) {
            throw CsvFormatException(
                "$fileName header must be ${expectedHeader.joinToString()}, but was ${header.joinToString()}.",
            )
        }
        return lines.drop(1).map { (lineNumber, raw) ->
            parseRow(raw, fileName, lineNumber).also { fields ->
                if (fields.size != expectedHeader.size) {
                    throw CsvFormatException(
                        "$fileName line $lineNumber has ${fields.size} columns; expected ${expectedHeader.size}.",
                    )
                }
            }
        }
    }

    private fun parseRow(line: String, fileName: String, lineNumber: Int): List<String> {
        val fields = mutableListOf<String>()
        val field = StringBuilder()
        var quoted = false
        var index = 0

        while (index < line.length) {
            val character = line[index]
            when {
                character == '"' && quoted && index + 1 < line.length && line[index + 1] == '"' -> {
                    field.append('"')
                    index++
                }
                character == '"' -> quoted = !quoted
                character == ',' && !quoted -> {
                    fields += field.toString().trim()
                    field.clear()
                }
                else -> field.append(character)
            }
            index++
        }
        if (quoted) {
            throw CsvFormatException("$fileName line $lineNumber contains an unclosed quoted field.")
        }
        fields += field.toString().trim()
        return fields
    }
}

/** A malformed CSV row or header with a file and line diagnostic. */
class CsvFormatException(message: String) : IllegalArgumentException(message)
