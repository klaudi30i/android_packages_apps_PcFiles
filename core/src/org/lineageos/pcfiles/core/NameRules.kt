package org.lineageos.pcfiles.core

enum class NameProblem { EMPTY, HAS_SLASH, DOT_NAME, TOO_LONG, EXISTS }

/** New names (new folder, rename): what the file system refuses and what is already taken. */
object NameRules {
    private const val MAX_BYTES = 255

    private val RULES: List<Pair<NameProblem, (String) -> Boolean>> = listOf(
        NameProblem.EMPTY to { name -> name.isBlank() },
        NameProblem.HAS_SLASH to { name -> '/' in name || '\u0000' in name },
        NameProblem.DOT_NAME to { name -> name == "." || name == ".." },
        NameProblem.TOO_LONG to { name -> name.toByteArray(Charsets.UTF_8).size > MAX_BYTES },
    )

    /** [current]: the name being renamed, which may stay as it is. */
    fun check(name: String, exists: (String) -> Boolean, current: String? = null): NameProblem? {
        RULES.firstOrNull { (_, isBroken) -> isBroken(name) }?.let { return it.first }
        if (name != current && exists(name)) return NameProblem.EXISTS
        return null
    }

    /** What rename selects first: the name without its extension (folders: all of it). */
    fun editRange(name: String, isDirectory: Boolean): IntRange {
        if (isDirectory) return name.indices
        return 0 until Paths.splitExtension(name).first.length
    }
}
