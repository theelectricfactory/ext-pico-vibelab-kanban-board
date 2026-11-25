package com.pico.theelectricfactory.vibelab.content

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.Vector3
import kotlin.math.sqrt

/**
 * What a note's label needs to act on a pinch it receives itself: carry the note, bring it up
 * close, and close whatever any other press closes.
 *
 * @param onPress what a press anywhere does — closes the boards' options and sends a note up close
 *   back (`HomeVolume`'s `closeAllOptions`).
 */
internal class NoteInteraction(
    val world: StickyWorld,
    val notes: NoteDragger,
    val focus: StickyFocus,
    val walls: ContainerWalls,
    val onPress: () -> Unit,
)

/**
 * A note's label taking the pinches that land on it.
 *
 * **Why the label listens at all.** Under gaze-pinch, a pinch on the note's text — which covers most
 * of its face — is handed to the label as ordinary 2D input, and the spatial gestures on the
 * `SpatialView` never hear of it (see [NoteDragger]). So the label does here what they do there:
 *
 * - **A tap** brings the note up close ([StickyFocus]) — unless a note was up close when it was
 *   pressed, in which case that press only sends it back, as a press anywhere does.
 * - **A drag** carries the note through the same [NoteDragger] as the spatial drag, claimed for
 *   [NoteDragOwner.Panel], so a pinch that reaches both moves it once.
 *
 * Tap or drag is told apart by the system's touch slop: under it, a tap; past it, a drag from there.
 *
 * Movements arrive in the label's own pixels. They become meters on the note's face — the label is
 * [STICKY_LABEL_REFERENCE_SIZE_METERS] × [STICKY_LABEL_SCALE] across, times however far the note is
 * scaled up — and a movement in the root's frame along the note's own right and up, whatever board
 * turn and slant it wears. Each step is the pointer's own movement as it comes — under gaze-pinch
 * the 2D pointer follows the hand and is not re-projected onto the label as the note moves, so
 * correcting for the note's movement counted it twice (see [handlePanelDrag]'s notes).
 *
 * Both arguments are read when a pinch begins, not when the label is built: a label's content is
 * kept for its panel's life, and it may well be built before the scene exists.
 *
 * @param note the note entity, once it has loaded.
 * @param interactions what the note can do, once the scene exists.
 */
internal fun Modifier.noteLabelInput(
    note: () -> Entity?,
    interactions: () -> NoteInteraction?,
): Modifier =
    pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val target = note() ?: return@awaitEachGesture
            val interaction = interactions() ?: return@awaitEachGesture
            down.consume()
            // A press anywhere sends a note up close back; this one does too, and then is only that.
            val dismissing = interaction.focus.isFocused
            interaction.onPress()

            val slop = viewConfiguration.touchSlop
            var dragging = false
            var released = false
            var last = down.position
            try {
                while (true) {
                    val change =
                        awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (!dragging && (change.position - down.position).getDistance() > slop) {
                        // Past the slop: a drag — unless the spatial drag already carries the note.
                        if (!interaction.notes.claim(target, NoteDragOwner.Panel)) {
                            return@awaitEachGesture
                        }
                        dragging = true
                    }
                    if (dragging) carry(target, change.position - last, size.width, interaction)
                    last = change.position
                    change.consume()
                    if (!change.pressed) {
                        released = true
                        break
                    }
                }
            } finally {
                if (dragging) {
                    interaction.notes.end(NoteDragOwner.Panel, cancelled = !released)
                } else if (released && !dismissing) {
                    interaction.focus.focus(interaction.world, target, interaction.walls)
                }
            }
        }
    }

/** Carries [note] by [step], a movement in the label's own pixels. */
private fun carry(note: Entity, step: Offset, labelWidthPx: Int, interaction: NoteInteraction) {
    if (step == Offset.Zero || labelWidthPx <= 0) return
    val root = interaction.world.root
    val transform = note.components[TransformComponent::class.java] ?: return
    // How big the note is now relative to its own size — 1, or more while it is up close.
    val unit = note.components[EaseScaleComponent::class.java]?.unit ?: transform.scaleVector.x
    val grown = if (unit > 0f) transform.scaleVector.x / unit else 1f
    val metersPerPixel =
        STICKY_LABEL_REFERENCE_SIZE_METERS * STICKY_LABEL_SCALE * grown / labelWidthPx

    // The note's own right and up, in the root's frame.
    val origin = note.convertPositionTo(Vector3(0f, 0f, 0f), root)
    val right = direction(note.convertPositionTo(Vector3(1f, 0f, 0f), root), origin)
    val up = direction(note.convertPositionTo(Vector3(0f, 1f, 0f), root), origin)

    // The label's +Y points down; the note's up points up.
    val across = step.x * metersPerPixel
    val rise = -step.y * metersPerPixel
    interaction.notes.move(
        Vector3(
            right.x * across + up.x * rise,
            right.y * across + up.y * rise,
            right.z * across + up.z * rise,
        )
    )
}

/** The unit vector from [from] to [to]. */
private fun direction(to: Vector3, from: Vector3): Vector3 {
    val x = to.x - from.x
    val y = to.y - from.y
    val z = to.z - from.z
    val length = sqrt(x * x + y * y + z * z)
    return if (length > 0f) Vector3(x / length, y / length, z / length) else Vector3(0f, 0f, 0f)
}
