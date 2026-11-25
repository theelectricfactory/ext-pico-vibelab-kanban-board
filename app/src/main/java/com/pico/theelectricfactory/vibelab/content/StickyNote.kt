package com.pico.theelectricfactory.vibelab.content

import androidx.compose.ui.geometry.Offset
import com.pico.spatial.core.math.Vector3
import kotlin.random.Random

/**
 * One note the user has stuck into the space: what it says, the colour it was written in, which of
 * the four models it wears, and where it landed.
 *
 * Plain data, created in [HomeVolume] and handed to [StickyNoteEntity], which owns the 3D side. The
 * `id` is what keys the note's composable, so it has to be unique and must never be reused — a
 * recycled id would hand a new note the previous one's remembered panel.
 *
 * [position] is local to [parentId] — the board the note hangs from, or the sticky root when it is
 * loose — because that is the frame a note's transform is read in. It is only ever the *starting*
 * place: once the note exists, the drag owns its transform and can re-home it onto another board or
 * loose into the room. What it was dropped at is written back to [StickyStore], not to this object.
 */
internal data class StickyNote(
    val id: Int,
    val text: String,
    /** Picked on the Ideas board as the note was stuck; tints its model — see [StickyColor]. */
    val color: StickyColor,
    val modelUri: String,
    /** The board id the note hangs from — [IDEAS_BOARD_ID] or a [Lane.boardId] — or null if loose. */
    val parentId: String?,
    val position: Vector3,
    /**
     * A slight twist about the note's own face normal, in degrees — so a board of notes looks stuck
     * up by hand rather than laid out by a grid. Picked once at creation ([randomStickyTilt]) and
     * saved, so a note keeps its own slant through every drag and restart.
     */
    val tiltDegrees: Float,
    /**
     * What was drawn on the note, if anything — see [InkStroke]. Drawn under the text, in the
     * note's ink colour.
     */
    val strokes: List<InkStroke> = emptyList(),
)

/**
 * One line drawn on a note: the points the finger or ray passed through, each as a fraction (0..1)
 * of the square it was drawn in — across, then down.
 *
 * Fractions rather than dp or pixels, so a drawing made on the Ideas board's pad lands the same on
 * the note's label, on a note brought up close at three times the size, and after a restart on a
 * device of another density.
 */
internal typealias InkStroke = List<Offset>

/**
 * The colours a note can be written in, in the order the Ideas board offers them.
 *
 * An enum rather than an index into the swatch list, so a note keeps its colour if the swatches are
 * ever reordered. What each one looks like lives in `PanelStyle.kt` (`StickyColor.swatch`), with
 * the rest of the app's look.
 *
 * **Drawn as a tint.** `StickyNoteEntity` sets each model material's base colour to
 * `StickyColor.tint`, which multiplies the paper texture — see `tint()` there for what that means for
 * how close the result gets to the swatch.
 */
internal enum class StickyColor {
    Yellow,
    Green,
    Cyan,
    Magenta,
}

/** The four authored notes, in `app/src/main/assets/models/`. */
private const val STICKY_MODEL_COUNT = 4

/** How far a new note may be twisted either way, in degrees. See [StickyNote.tiltDegrees]. */
private const val STICKY_TILT_MAX_DEGREES = 5f

internal fun randomStickyTilt(): Float =
    (Random.nextFloat() * 2f - 1f) * STICKY_TILT_MAX_DEGREES

internal fun randomStickyModelUri(): String =
    "asset://models/Sticky${Random.nextInt(1, STICKY_MODEL_COUNT + 1)}.glb"
