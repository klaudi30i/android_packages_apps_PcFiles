package org.lineageos.pcfiles.core

enum class FilesCommand(val tabPosition: Int? = null) {
    NEW_TAB, CLOSE_TAB, REOPEN_TAB, NEXT_TAB, PREVIOUS_TAB, NEW_WINDOW, MOVE_TAB_TO_WINDOW,
    TAB_1(0), TAB_2(1), TAB_3(2), TAB_4(3), TAB_5(4), TAB_6(5), TAB_7(6), TAB_8(7), TAB_9(8),
    BACK, FORWARD, UP, HOME, LOCATION, SEARCH, RELOAD,
    COPY, COPY_PATH, CUT, PASTE, SELECT_ALL, RENAME, NEW_FOLDER, TRASH, DELETE_FOREVER, PROPERTIES, OPEN, OPEN_IN_NEW_TAB,
    UNDO, BOOKMARK,
    SHOW_HIDDEN, ZOOM_IN, ZOOM_OUT, ZOOM_RESET, LIST_VIEW, GRID_VIEW, TOGGLE_SIDEBAR, ESCAPE,
}

/** A key with its modifiers; [key] is the key's name ("T", "Tab", "F2", "Left", "Plus"). */
data class KeyChord(val key: String, val ctrl: Boolean = false, val shift: Boolean = false, val alt: Boolean = false)

object Shortcuts {
    private val TAB_KEYS = listOf(
        FilesCommand.TAB_1, FilesCommand.TAB_2, FilesCommand.TAB_3, FilesCommand.TAB_4, FilesCommand.TAB_5,
        FilesCommand.TAB_6, FilesCommand.TAB_7, FilesCommand.TAB_8, FilesCommand.TAB_9,
    ).associateBy { KeyChord("${it.tabPosition!! + 1}", alt = true) }

    private val COMMANDS: Map<KeyChord, FilesCommand> = mapOf(
        KeyChord("T", ctrl = true) to FilesCommand.NEW_TAB,
        KeyChord("W", ctrl = true) to FilesCommand.CLOSE_TAB,
        KeyChord("T", ctrl = true, shift = true) to FilesCommand.REOPEN_TAB,
        KeyChord("Tab", ctrl = true) to FilesCommand.NEXT_TAB,
        KeyChord("Tab", ctrl = true, shift = true) to FilesCommand.PREVIOUS_TAB,
        KeyChord("PageDown", ctrl = true) to FilesCommand.NEXT_TAB,
        KeyChord("PageUp", ctrl = true) to FilesCommand.PREVIOUS_TAB,
        KeyChord("N", ctrl = true) to FilesCommand.NEW_WINDOW,
        KeyChord("Left", alt = true) to FilesCommand.BACK,
        KeyChord("Right", alt = true) to FilesCommand.FORWARD,
        KeyChord("Up", alt = true) to FilesCommand.UP,
        KeyChord("Backspace") to FilesCommand.BACK,
        KeyChord("Home", alt = true) to FilesCommand.HOME,
        KeyChord("L", ctrl = true) to FilesCommand.LOCATION,
        KeyChord("F", ctrl = true) to FilesCommand.SEARCH,
        KeyChord("F5") to FilesCommand.RELOAD,
        KeyChord("R", ctrl = true) to FilesCommand.RELOAD,
        KeyChord("C", ctrl = true) to FilesCommand.COPY,
        KeyChord("C", ctrl = true, shift = true) to FilesCommand.COPY_PATH,
        KeyChord("X", ctrl = true) to FilesCommand.CUT,
        KeyChord("V", ctrl = true) to FilesCommand.PASTE,
        KeyChord("A", ctrl = true) to FilesCommand.SELECT_ALL,
        KeyChord("F2") to FilesCommand.RENAME,
        KeyChord("N", ctrl = true, shift = true) to FilesCommand.NEW_FOLDER,
        KeyChord("Delete") to FilesCommand.TRASH,
        KeyChord("Delete", shift = true) to FilesCommand.DELETE_FOREVER,
        KeyChord("Enter", alt = true) to FilesCommand.PROPERTIES,
        KeyChord("I", ctrl = true) to FilesCommand.PROPERTIES,
        KeyChord("Enter") to FilesCommand.OPEN,
        KeyChord("Enter", ctrl = true) to FilesCommand.OPEN_IN_NEW_TAB,
        KeyChord("Z", ctrl = true) to FilesCommand.UNDO,
        KeyChord("D", ctrl = true) to FilesCommand.BOOKMARK,
        KeyChord("H", ctrl = true) to FilesCommand.SHOW_HIDDEN,
        KeyChord("Plus", ctrl = true) to FilesCommand.ZOOM_IN,
        KeyChord("Plus", ctrl = true, shift = true) to FilesCommand.ZOOM_IN,
        KeyChord("Equals", ctrl = true) to FilesCommand.ZOOM_IN,
        KeyChord("Equals", ctrl = true, shift = true) to FilesCommand.ZOOM_IN,
        KeyChord("Minus", ctrl = true) to FilesCommand.ZOOM_OUT,
        KeyChord("0", ctrl = true) to FilesCommand.ZOOM_RESET,
        KeyChord("1", ctrl = true) to FilesCommand.LIST_VIEW,
        KeyChord("2", ctrl = true) to FilesCommand.GRID_VIEW,
        KeyChord("F9") to FilesCommand.TOGGLE_SIDEBAR,
        KeyChord("Escape") to FilesCommand.ESCAPE,
    ) + TAB_KEYS

    /** Keys without Ctrl or Alt that still act while a text field has the focus. */
    private val KEYS_WHILE_TYPING = setOf("Escape", "F5", "F9")

    /** Commands whose keys belong to the text field while typing (copy, paste, undo and Enter there). */
    private val EDITING = setOf(
        FilesCommand.COPY, FilesCommand.COPY_PATH, FilesCommand.CUT, FilesCommand.PASTE, FilesCommand.SELECT_ALL, FilesCommand.UNDO,
        FilesCommand.OPEN, FilesCommand.OPEN_IN_NEW_TAB,
    )

    /** [typing]: a text field (location, search) has the keyboard. */
    fun commandFor(chord: KeyChord, typing: Boolean = false): FilesCommand? {
        val command = COMMANDS[chord] ?: return null
        if (typing && !isWhileTyping(chord, command)) return null
        return command
    }

    private fun isWhileTyping(chord: KeyChord, command: FilesCommand): Boolean =
        (chord.ctrl || chord.alt || chord.key in KEYS_WHILE_TYPING) && command !in EDITING
}

/** In a folder, typing a letter starts a search with it (keys with Ctrl or Alt are shortcuts). */
object TypeToSearch {
    fun startsSearch(codePoint: Int, ctrl: Boolean, alt: Boolean): Boolean =
        !ctrl && !alt && codePoint > 0 && Character.isDefined(codePoint) &&
            !Character.isISOControl(codePoint) && !Character.isWhitespace(codePoint)
}
