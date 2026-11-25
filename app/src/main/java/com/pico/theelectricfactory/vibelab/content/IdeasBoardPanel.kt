package com.pico.theelectricfactory.vibelab.content

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import com.pico.theelectricfactory.vibelab.R

/**
 * The Ideas board: the first board of the row, and the one notes are written on.
 *
 * It is the same board as the three lanes — the same [CustomizableBoard], resized, moved and tinted
 * the same way — with the composer under its heading: a square to write in or draw on ([mode],
 * switched by Write / Draw above it), a choice of colour, and a button that sticks the note onto
 * To Do. A note carries both what was written and what was drawn. The square is as wide as the
 * board, so the composer fills the face — the board grows taller as it is made wider (see
 * `StickyBoards.kt`).
 *
 * Content only, like every panel — everything here comes from `PanelStyle.kt`, and the state lives
 * in [HomeVolume].
 *
 * [selectedColor] is stamped on each note as it is stuck, and tints that note's model. See
 * [StickyColor].
 *
 * The button is disabled while there is nothing to stick — no text and no drawing. `isNotBlank`
 * rather than `isNotEmpty`, so a field holding only spaces does not count as a note.
 *
 * Sticking a note ends the edit, so focus is dropped on the way out and the system keyboard goes with
 * it. The same path serves the button and the keyboard's own Done key.
 */
@Composable
internal fun IdeasBoardPanel(
    draft: String,
    onDraftChange: (String) -> Unit,
    mode: ComposerMode,
    onModeChange: (ComposerMode) -> Unit,
    strokes: SnapshotStateList<InkStroke>,
    selectedColor: StickyColor,
    onColorSelect: (StickyColor) -> Unit,
    onStickIt: () -> Unit,
    look: BoardLook,
    onInteract: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    val stickIt = {
        focusManager.clearFocus()
        onStickIt()
    }

    CustomizableBoard(
        title = appString(R.string.board_ideas),
        look = look,
        onInteract = onInteract,
        modifier = modifier,
    ) {
        SquarePadColumn {
            PanelChoiceRow(
                labels = ComposerMode.entries.map { appString(it.label) },
                selectedIndex = mode.ordinal,
                onSelect = {
                    // Leaving Write ends the edit: the system keyboard goes with the focus.
                    focusManager.clearFocus()
                    onModeChange(ComposerMode.entries[it])
                },
            )
            when (mode) {
                ComposerMode.Write ->
                    PanelTextField(
                        value = draft,
                        onValueChange = onDraftChange,
                        placeholder = appString(R.string.composer_write_hint),
                        fit = ::fitOnNote,
                        lines = IDEAS_FIELD_LINES,
                        onSubmit = stickIt,
                        square = true,
                    )
                ComposerMode.Draw -> DrawingPad(strokes = strokes, placeholder = appString(R.string.composer_draw_hint))
            }
        }
        // On a board resized wider than the default, these two keep their default width, on the left.
        BoardControl {
            ColorSwatchRow(
                colors = StickyColor.entries.map { it.swatch },
                selectedIndex = selectedColor.ordinal,
                onSelect = { onColorSelect(StickyColor.entries[it]) },
            )
        }
        BoardControl {
            PanelActionCard(
                label = appString(R.string.composer_stick_it),
                onClick = stickIt,
                enabled = draft.isNotBlank() || strokes.isNotEmpty(),
            )
        }
    }
}

/** What the Ideas composer's square is for right now, in the order Write / Draw offers them. */
internal enum class ComposerMode(@StringRes val label: Int) {
    Write(R.string.composer_write),
    Draw(R.string.composer_draw),
}

/**
 * How much text fits on a note before it stops looking like one, in Latin characters.
 *
 * A limit of the content, not of the field: it is set here because it follows from what a sticky note
 * is. Keep it in step with `STICKY_LABEL_MAX_LINES`, or the field will accept text the paper cannot
 * show and the note will render elided.
 */
private const val STICKY_NOTE_MAX_LENGTH = 115

/**
 * How many Latin characters' worth of the note one wide character takes. A Chinese character (or
 * full-width punctuation) is a full em; the note's Latin averages a little over half of one, so
 * 115 Latin characters fill the six lines that about 57 Chinese ones do.
 */
private const val WIDE_CHARACTER_WEIGHT = 2

/**
 * [text] cut to what fits on a note: [STICKY_NOTE_MAX_LENGTH] counted by width, not by characters,
 * so a note in Chinese stops where it fills the paper rather than at twice that. English is
 * unchanged — every Latin character counts one.
 */
private fun fitOnNote(text: String): String {
    var used = 0
    var end = 0
    while (end < text.length) {
        val codePoint = text.codePointAt(end)
        used += if (isWide(codePoint)) WIDE_CHARACTER_WEIGHT else 1
        if (used > STICKY_NOTE_MAX_LENGTH) break
        end += Character.charCount(codePoint)
    }
    return text.substring(0, end)
}

/** CJK ideographs, kana and hangul, CJK punctuation, and full-width forms: one em each. */
private fun isWide(codePoint: Int): Boolean =
    codePoint in 0x1100..0x115F ||
        codePoint in 0x2E80..0xA4CF ||
        codePoint in 0xAC00..0xD7A3 ||
        codePoint in 0xF900..0xFAFF ||
        codePoint in 0xFE30..0xFE4F ||
        codePoint in 0xFF00..0xFF60 ||
        codePoint in 0xFFE0..0xFFE6 ||
        codePoint in 0x20000..0x3FFFD
