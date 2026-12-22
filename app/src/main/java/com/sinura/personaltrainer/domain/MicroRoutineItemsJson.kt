package com.sinura.personaltrainer.domain

/**
 * Encodes completed item ids as a JSON string array.
 *
 * Domain code cannot import Gson. Item ids are catalog keys with no
 * quotes, so a tiny encoder is enough and stays deterministic.
 */
object MicroRoutineItemsJson {
    fun encode(ids: Collection<String>): String {
        val unique = ids.distinct()
        if (unique.isEmpty()) return "[]"
        return unique.joinToString(prefix = "[", postfix = "]", separator = ",") { id ->
            "\"${id.replace("\"", "")}\""
        }
    }

    fun decode(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        val trimmed = raw.trim()
        if (trimmed == "[]") return emptyList()
        if (!trimmed.startsWith("[") || !trimmed.endsWith("]")) return emptyList()
        val body = trimmed.substring(1, trimmed.length - 1).trim()
        if (body.isEmpty()) return emptyList()
        return body.split(',').mapNotNull { token ->
            val value = token.trim().removeSurrounding("\"")
            value.takeIf { it.isNotEmpty() }
        }
    }
}
