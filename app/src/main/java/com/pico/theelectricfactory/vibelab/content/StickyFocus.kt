package com.pico.theelectricfactory.vibelab.content

import android.content.Context
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.foundation.gesture.TargetEntity
import com.pico.spatial.ui.foundation.gesture.detectSpatialTapGesture

/**
 * Tap a note to bring it up close: it leaves its board for the front and centre of the volume,
 * three times its size and squared up, so it can be read. Tap anywhere again and it goes back to
 * where it was, at its own size.
 *
 * **Why the front and centre of the volume, not "in front of the user".** In shared space the SDK
 * does not tell an app where the user's head is: a tap reports where it landed and what it hit, and
 * only a *drag* carries a pose — the hand's or the controller's, not the head's. The volume's front
 * face is the one place known to face the user.
 *
 * All of it is targets for the systems that already exist — [EasePositionSystem] for the place,
 * [StickyTurnSystem] for the turn, [EaseScaleSystem] for the size — so nothing here runs per frame.
 * Nothing is saved either: a note up close is only being looked at, and its saved place stays the
 * board it came from.
 *
 * Going up close plays [STICKY_ZOOM_IN_SOUND] from where the note goes, and coming back plays
 * [STICKY_ZOOM_OUT_SOUND] from where it was. Both sounds' sources hang from the sticky root.
 */
internal class StickyFocus(
    private val zoomInSound: SpatialSound,
    private val zoomOutSound: SpatialSound,
) {
    /** The note up close, and where it goes back to. */
    private var current: Pair<Entity, StickyHome>? = null

    /**
     * Brings [note] up close: re-parented to the root with its pose carried across, then eased to
     * the volume's front centre, squared up (no tilt) and scaled up by [STICKY_FOCUS_SCALE].
     */
    fun focus(world: StickyWorld, note: Entity, walls: ContainerWalls) {
        // Already up close — a tap that reaches both the label and the spatial tap lands here twice.
        if (current?.first?.id == note.id) return
        release(world)
        val transform = note.components[TransformComponent::class.java] ?: return
        val parent = note.getParent() ?: return
        current = note to StickyHome(parent, transform.position)

        if (parent.id != world.root.id) {
            val here = parent.convertPositionTo(transform.position, world.root)
            val carried = parent.convertRotationTo(transform.quaternion, world.root)
            note.setParent(world.root)
            transform.setQuaternion(carried)
            transform.setPosition(here)
        }
        note.components[StickyTurnComponent::class.java]?.target = STICKY_FREE_ROTATION
        // Just inside the front wall, so the enlarged note is as near the user as the volume allows.
        val front = (walls.z - STICKY_FOCUS_WALL_MARGIN).coerceAtLeast(0f)
        val upClose = Vector3(0f, 0f, front)
        note.components.set(EasePositionComponent().apply { target = upClose })
        note.ease(scale = STICKY_FOCUS_SCALE)
        // The sound sources hang from the root, so the root-frame spot is used as it is.
        zoomInSound.playAt(upClose)
    }

    /** Sends the note up close, if there is one, back to where it was and to its own size. */
    fun release(world: StickyWorld) {
        val (note, home) = current ?: return
        current = null
        // Heard from where the note is as it leaves — up close, hanging from the root.
        note.components[TransformComponent::class.java]?.position?.let { zoomOutSound.playAt(it) }
        world.sendHome(note, home)
        note.ease(scale = 1f)
    }

    val isFocused: Boolean
        get() = current != null

    /**
     * Eases the note's scale to [scale] times its own size. Its "own size" is the normalising scale
     * it was loaded with — read once, the first time, and kept on the component after that.
     */
    private fun Entity.ease(scale: Float) {
        val ease =
            components[EaseScaleComponent::class.java]
                ?: EaseScaleComponent().apply {
                    unit = components[TransformComponent::class.java]?.scaleVector?.x ?: 1f
                    components.set(this)
                }
        ease.target = scale
    }
}

/**
 * The two gestures that drive [StickyFocus], each in a `pointerInput` of its own — the SDK's own
 * advice for tap and drag on one view, since gestures sharing one block share one event stream and
 * the first to consume an event starves the rest.
 *
 * - **A press anywhere** in the volume while a note is up close sends it back. Watched on the
 *   `Initial` pass and never consumed, so the drag and the tap below still see every event.
 * - **A spatial tap on a note** brings it up close — unless that same press just sent one back, so
 *   the tap that dismisses never also re-opens.
 *
 * Presses on the boards' panels never reach this view; [HomeVolume] releases the note from there
 * through the same hook that closes the boards' options.
 */
internal fun Modifier.stickyFocusGestures(
    world: StickyWorld?,
    focus: StickyFocus,
    context: Context,
    walls: ContainerWalls,
): Modifier {
    // Whether the press now under way sent a note back. Read by the tap that may follow it.
    var dismissedThisPress = false
    return pointerInput(world, focus) {
            val sticky = world ?: return@pointerInput
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (event.type == PointerEventType.Press) {
                        dismissedThisPress = focus.isFocused
                        focus.release(sticky)
                    }
                }
            }
        }
        .pointerInput(world, focus, walls) {
            val sticky = world ?: return@pointerInput
            detectSpatialTapGesture(context, TargetEntity.hit(sticky.root)) { tap ->
                if (dismissedThisPress) return@detectSpatialTapGesture
                val note = tap.targetEntity?.stickyNote() ?: return@detectSpatialTapGesture
                focus.focus(sticky, note, walls)
            }
        }
}

/** How much bigger a note is up close. */
private const val STICKY_FOCUS_SCALE = 3f

/** How far inside the volume's front wall a note up close stands, in meters. */
private const val STICKY_FOCUS_WALL_MARGIN = 0.2f
