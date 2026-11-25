package org.lineageos.pcfiles.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import org.lineageos.pcfiles.core.KeyChord
import org.lineageos.pcfiles.core.NavKey

/** Names of the keys the shortcut table (core Shortcuts) uses. */
private val KEY_NAMES: Map<Key, String> = mapOf(
    Key.A to "A", Key.C to "C", Key.D to "D", Key.F to "F", Key.H to "H", Key.I to "I", Key.L to "L", Key.N to "N",
    Key.R to "R", Key.T to "T", Key.V to "V", Key.W to "W", Key.X to "X", Key.Z to "Z",
    Key.Zero to "0", Key.One to "1", Key.Two to "2", Key.Three to "3", Key.Four to "4", Key.Five to "5",
    Key.Six to "6", Key.Seven to "7", Key.Eight to "8", Key.Nine to "9",
    Key.Tab to "Tab", Key.PageUp to "PageUp", Key.PageDown to "PageDown",
    Key.DirectionLeft to "Left", Key.DirectionRight to "Right", Key.DirectionUp to "Up", Key.DirectionDown to "Down",
    Key.Backspace to "Backspace", Key.MoveHome to "Home", Key.MoveEnd to "End", Key.Delete to "Delete",
    Key.Enter to "Enter", Key.NumPadEnter to "Enter", Key.Escape to "Escape",
    Key.F2 to "F2", Key.F5 to "F5", Key.F9 to "F9",
    Key.Plus to "Plus", Key.NumPadAdd to "Plus", Key.Equals to "Equals", Key.Minus to "Minus", Key.NumPadSubtract to "Minus",
)

/** Arrow keys and friends move the keyboard focus over the items. */
val NAV_KEYS: Map<Key, NavKey> = mapOf(
    Key.DirectionUp to NavKey.UP, Key.DirectionDown to NavKey.DOWN,
    Key.DirectionLeft to NavKey.LEFT, Key.DirectionRight to NavKey.RIGHT,
    Key.MoveHome to NavKey.HOME, Key.MoveEnd to NavKey.END,
    Key.PageUp to NavKey.PAGE_UP, Key.PageDown to NavKey.PAGE_DOWN,
)

fun KeyEvent.toChord(): KeyChord? {
    val name = KEY_NAMES[key] ?: return null
    return KeyChord(name, ctrl = isCtrlPressed, shift = isShiftPressed, alt = isAltPressed)
}
