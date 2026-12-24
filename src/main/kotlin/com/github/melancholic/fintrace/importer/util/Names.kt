package com.github.melancholic.fintrace.importer.util

private const val MAX_NAME_LENGTH = 60

// The complement of Core's name pattern: refused anywhere, and refused as the first character.
private val REFUSED = Regex("[\\p{C}\\p{Z}]")
private val SPACES = Regex(" +")
private val LEADING = Regex("^[ \\p{M}]+")

fun sanitizeName(name: String): String? {
    val visible = name.replace(REFUSED, " ").replace(SPACES, " ").replace(LEADING, "")
    val length = minOf(MAX_NAME_LENGTH, visible.codePointCount(0, visible.length))
    return visible.substring(0, visible.offsetByCodePoints(0, length)).trimEnd().ifEmpty { null }
}
