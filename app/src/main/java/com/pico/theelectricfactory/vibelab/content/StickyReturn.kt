package com.pico.theelectricfactory.vibelab.content

import com.pico.spatial.core.ecs.Component
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.EntityQueryCondition
import com.pico.spatial.core.ecs.SceneUpdateContext
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.Vector3
import kotlin.math.abs
import kotlin.math.exp
// Aliased: `System` on its own would be java.lang.System, which Kotlin imports into every file.
import com.pico.spatial.core.ecs.System as EcsSystem

/**
 * A note let go where there is no board goes back to where it was when the drag began — eased
 * there, not snapped.
 *
 * Same split as [StickyTurnSystem] and [EaseScaleSystem]: the drag writes one *target* when the
 * note is let go ([sendHome]) and [EasePositionSystem] walks it there over the following frames. The
 * turn comes back the same way, through the note's [StickyTurnComponent].
 */

/**
 * Where a note was when a drag picked it up: what it hung from, and its position **local to that**.
 * Recorded on the drag's first move, so it is the place the user took the note from.
 */
internal class StickyHome(val parent: Entity, val position: Vector3)

/**
 * The position an entity is heading for, **local to its current parent**, eased there by
 * [EasePositionSystem]. Set by [sendHome]; removed by the drag when the note is picked up again, so
 * a hand grabbing a note on its way back is never fought by the easing.
 */
internal class EasePositionComponent : Component() {
    var target: Vector3 = Vector3(0f)

    override fun clone(): Component = EasePositionComponent().also { it.target = target }
}

/**
 * Sends a note back to [home]: re-parented to what it hung from, with its current orientation and
 * place carried across so nothing jumps at the hand-over (the same move the drag makes between
 * boards), and then a target position and turn to ease into.
 */
internal fun StickyWorld.sendHome(note: Entity, home: StickyHome) {
    val transform = note.components[TransformComponent::class.java] ?: return
    val parent = note.getParent() ?: return
    if (parent.id != home.parent.id) {
        val here = parent.convertPositionTo(transform.position, home.parent)
        val carried = parent.convertRotationTo(transform.quaternion, home.parent)
        note.setParent(home.parent)
        transform.setQuaternion(carried)
        transform.setPosition(here)
    }
    note.components[StickyTurnComponent::class.java]?.let { turn ->
        val base = if (home.parent.id == root.id) STICKY_FREE_ROTATION else STICKY_ON_BOARD_ROTATION
        turn.target = base * turn.tilt
    }
    note.components.set(EasePositionComponent().apply { target = home.position })
}

/**
 * Lays the notes on this board out in a tidy grid over its open face, and eases each one to its
 * cell. Returns each note with its new position, local to the board, for the caller to save.
 *
 * The grid fills the same strip a new note may land in ([spotOnFace]: inset by half a note, below
 * the header band). As many columns as fit across at [STICKY_GRID_GAP] between notes, centred
 * across the face; rows from the top down. Too many rows to fit and they close up — the notes
 * overlap rather than leave the board. The notes keep their reading order (top to bottom, then
 * left to right), so aligning tidies a board without shuffling it.
 */
internal fun StickyWorld.alignNotes(anchor: BoardAnchor): List<Pair<Entity, Vector3>> {
    val placement = anchor.placement
    val notes =
        notesOn(anchor)
            .mapNotNull { note ->
                note.components[TransformComponent::class.java]?.position?.let { note to it }
            }
            .sortedWith(compareByDescending<Pair<Entity, Vector3>> { it.second.y }.thenBy { it.second.x })
    if (notes.isEmpty()) return emptyList()

    val insetX = (placement.halfWidth - STICKY_SIZE_METERS / 2).coerceAtLeast(0f)
    val insetY = (placement.halfHeight - STICKY_SIZE_METERS / 2).coerceAtLeast(0f)
    val top = (insetY - placement.headerBand).coerceAtLeast(-insetY)
    val pitch = STICKY_SIZE_METERS + STICKY_GRID_GAP
    val columns = minOf(notes.size, (2 * insetX / pitch).toInt() + 1).coerceAtLeast(1)
    val rows = (notes.size + columns - 1) / columns
    val rowPitch = if (rows > 1) minOf(pitch, (top + insetY) / (rows - 1)) else 0f
    val left = -(columns - 1) * pitch / 2

    return notes.mapIndexed { i, (note, current) ->
        val cell = Vector3(left + (i % columns) * pitch, top - (i / columns) * rowPitch, current.z)
        note.components.set(EasePositionComponent().apply { target = cell })
        note to cell
    }
}

/** The board id [home] is on — what the store saves — or null if the note was loose. */
internal fun StickyWorld.boardIdOf(home: StickyHome): String? =
    boards.firstOrNull { it.entity.id == home.parent.id }?.placement?.id

/**
 * Eases every [EasePositionComponent] towards its target — a note flying back to where it was
 * picked up, or to its cell when a board's notes are aligned. Frame-rate-independent smoothing, as in
 * [StickyTurnSystem]; snaps the last sliver and takes the component off once it has arrived.
 *
 * Registered and unregistered by [HomeVolume], like the other systems.
 */
internal class EasePositionSystem : EcsSystem() {
    override fun update(context: SceneUpdateContext) {
        val step = 1f - exp(-EASE_POSITION_RATE * context.deltaTime)
        val arrived = mutableListOf<Entity>()

        context.scene
            .queryEntity(EntityQueryCondition.hasComponent(EasePositionComponent::class.java))
            .forEach { entity ->
                val ease = entity.components[EasePositionComponent::class.java] ?: return@forEach
                val transform = entity.components[TransformComponent::class.java] ?: return@forEach
                val here = transform.position
                val to = ease.target
                val dx = to.x - here.x
                val dy = to.y - here.y
                val dz = to.z - here.z
                if (abs(dx) + abs(dy) + abs(dz) <= EASE_POSITION_SETTLED) {
                    transform.setPosition(to)
                    arrived += entity
                } else {
                    transform.setPosition(
                        Vector3(here.x + dx * step, here.y + dy * step, here.z + dz * step)
                    )
                }
            }

        // Off once there — after the walk, not during it. A target left behind would keep pulling
        // the note back to it whenever anything else moved it (a resize pulling it onto its board,
        // say), and would be mistaken by the next drag for where the note is headed.
        arrived.forEach { it.components.remove(EasePositionComponent::class.java) }

        super.update(context)
    }
}

/** Fraction of the remaining distance closed per second; ~0.45s to arrive. Raise for a snappier return. */
private const val EASE_POSITION_RATE = 10f

/** The space between two notes in an aligned grid, in meters. */
private const val STICKY_GRID_GAP = 0.02f

/** Close enough to snap onto the target, in meters (summed over the three axes). */
private const val EASE_POSITION_SETTLED = 0.0005f
