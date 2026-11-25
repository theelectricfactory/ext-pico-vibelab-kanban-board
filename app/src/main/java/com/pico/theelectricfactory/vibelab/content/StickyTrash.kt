package com.pico.theelectricfactory.vibelab.content

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import com.pico.spatial.core.ecs.Component
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.EntityQueryCondition
import com.pico.spatial.core.ecs.SceneUpdateContext
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.platform.LengthUnit
import com.pico.spatial.ui.platform.LocalPhysicalLengthConverter
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
// Aliased: `System` on its own would be java.lang.System, which Kotlin imports into every file.
import com.pico.spatial.core.ecs.System as EcsSystem

/**
 * The trash: a disc hanging under the Ideas board that only exists while a note is being carried —
 * the panel notes are written on is also where they are thrown away. It grows from nothing when a
 * note starts moving and shrinks back when it is let go; carried over it, a note makes it swell and
 * light up, and let go there, the note shrinks away and is deleted.
 *
 * It follows the Ideas board wherever the user moves or resizes it ([follow]), turned the same way.
 * Its panel entity is not *parented* to the board's anchor: the anchor sits inside the sticky root,
 * where every ray landing on the trash would be offered to the drag gesture. It is placed from the
 * anchor instead, in the volume's frame.
 *
 * All of that is scale on the trash panel's entity, written as a *target* by the drag and eased there
 * by [EaseScaleSystem] — the same split as [StickyTurnSystem]: one write when something changes, the
 * per-frame work in a system. Nothing about it goes through Compose state, on purpose: [HomeVolume]
 * recomposing on every change of hover would rebuild the panels and drop the text field's focus.
 *
 * [highlighted] is the one piece of Compose state here, and only the trash's own panel reads it —
 * see [TrashCanPanel] — so flipping it recomposes that panel alone, never [HomeVolume].
 *
 * @param board the board it hangs under — Ideas.
 * @param radius the disc's radius in meters, at rest.
 */
internal class TrashTarget(
    val board: BoardAnchor,
    val entity: Entity,
    private val radius: Float,
    private val highlighted: MutableState<Boolean>,
    private val enterSound: SpatialSound,
) {
    /**
     * Entities that stand where the trash stands — its sounds' sources. Kept separate from the trash
     * itself, which is scaled, and moved with it by [follow].
     */
    val followers = mutableListOf<Entity>()

    /**
     * Where the disc's centre is, in the board's own frame: centred under the grab bar, clear of it
     * by [TRASH_GAP], on the board's plane.
     */
    private fun centreOnBoard(): Vector3 {
        val placement = board.placement
        val below =
            placement.halfHeight +
                placement.meters(BOARD_HANDLE_GAP + BOARD_GRAB_TARGET_HEIGHT + TRASH_GAP) +
                radius
        return Vector3(0f, -below, 0f)
    }

    /**
     * Stands the trash, and its sounds, under the board as it is now. Call after the board has been
     * posed — the position is read off its anchor.
     */
    fun follow(root: Entity) {
        val position = board.entity.convertPositionTo(centreOnBoard(), root)
        entity.components[TransformComponent::class.java]
            ?.setPosition(position)
            ?.setEulerAngles(EulerAngles(yaw = board.placement.yawDegrees))
        followers.forEach { it.components[TransformComponent::class.java]?.setPosition(position) }
    }

    /** A note has started moving: pop in. */
    fun show() = set(scale = TRASH_SCALE_SHOWN, over = false)

    /**
     * A note has moved onto the trash, or off it: swell, brighten and sound, or settle back quietly.
     * Called only on a change, so the sound plays once per arrival.
     */
    fun hover(over: Boolean) {
        set(scale = if (over) TRASH_SCALE_HOVER else TRASH_SCALE_SHOWN, over = over)
        if (over) enterSound.play()
    }

    /** The drag has ended: shrink away. */
    fun hide() = set(scale = TRASH_SCALE_HIDDEN, over = false)

    private fun set(scale: Float, over: Boolean) {
        entity.components[EaseScaleComponent::class.java]?.target = scale
        if (highlighted.value != over) highlighted.value = over
    }

    /**
     * Is a note at this point over the trash? Near enough that the note overlaps the disc, and near
     * its plane. Read in the board's own frame, so the board's turn needs no special-casing.
     * [pointInRoot] is in the sticky root's frame — the same one the drag computes in.
     */
    fun catches(pointInRoot: Vector3, root: Entity): Boolean {
        val local = root.convertPositionTo(pointInRoot, board.entity)
        val centre = centreOnBoard()
        val reach = radius + STICKY_SIZE_METERS / 2
        return hypot(local.x - centre.x, local.y - centre.y) <= reach &&
            abs(local.z - centre.z) <= TRASH_CATCH_DEPTH_METERS
    }
}

/** The trash's radius in meters, from the same token its panel is drawn at. */
@Composable
internal fun rememberTrashRadius(): Float {
    val converter = LocalPhysicalLengthConverter.current
    return remember(converter) { converter.dpToLength(TRASH_SIZE / 2, LengthUnit.Meters) }
}

/**
 * The uniform scale an entity is heading for, eased there by [EaseScaleSystem].
 *
 * [target] is a factor of [unit], the entity's own "full size". The trash's unit is 1; a note's is
 * the normalising scale it was loaded with, which depends on how its `.glb` was authored — so every
 * threshold is relative to it rather than an absolute number that might be the whole note.
 */
internal class EaseScaleComponent : Component() {
    var unit: Float = 1f
    var target: Float = 1f

    override fun clone(): Component =
        EaseScaleComponent().also {
            it.unit = unit
            it.target = target
        }
}

/**
 * Eases every [EaseScaleComponent] towards its target: the trash popping in and out, and a deleted
 * note shrinking away. The same frame-rate-independent smoothing as [StickyTurnSystem] — see there
 * for why smoothing rather than a tween.
 *
 * Registered and unregistered by [HomeVolume], like [StickyTurnSystem].
 */
internal class EaseScaleSystem : EcsSystem() {
    override fun update(context: SceneUpdateContext) {
        val step = 1f - exp(-EASE_SCALE_RATE * context.deltaTime)

        context.scene
            .queryEntity(EntityQueryCondition.hasComponent(EaseScaleComponent::class.java))
            .forEach { entity ->
                val ease = entity.components[EaseScaleComponent::class.java] ?: return@forEach
                val transform = entity.components[TransformComponent::class.java] ?: return@forEach
                if (ease.unit == 0f) return@forEach
                val here = transform.scaleVector.x / ease.unit
                if (here == ease.target) return@forEach
                // Snap the last sliver, or smoothing would write a new scale every frame forever.
                val next =
                    if (abs(ease.target - here) <= EASE_SCALE_SETTLED) ease.target
                    else here + (ease.target - here) * step
                transform.setScaleVector(Vector3(next * ease.unit))
            }

        super.update(context)
    }
}

internal const val TRASH_ID = "trash"

private const val TRASH_SCALE_HIDDEN = 0f
private const val TRASH_SCALE_SHOWN = 1f

/** How much the trash swells while a note is over it — "let go now and it's gone". */
private const val TRASH_SCALE_HOVER = 1.25f

/**
 * How long [EaseScaleSystem] takes to settle — the time smoothing takes to close 99% of the
 * distance. Derived from the rate so nothing can drift from it: a deleted note is removed after it,
 * and the trash icon's alpha (`GlassDisc`) fades over it.
 */
internal val EASE_SCALE_SETTLE_MILLIS: Long = (ln(100f) / EASE_SCALE_RATE * 1000f).toLong()

/** Below the Ideas board's grab bar, clear of it. */
private val TRASH_GAP = 30.dp

/**
 * How far below the Ideas board's grab bar the trash reaches at its biggest — the gap, then the
 * disc swollen by [TRASH_SCALE_HOVER] about its centre. `StickyBoards.kt` keeps this inside the
 * container when the board is moved or resized.
 */
internal val TRASH_FOOTPRINT = TRASH_GAP + TRASH_SIZE / 2 * (1f + TRASH_SCALE_HOVER)

/**
 * How near the trash's plane a note must be to be caught. Generous, because the trash stands on the
 * Ideas board's plane while a loose note can be anywhere in front of it.
 */
private const val TRASH_CATCH_DEPTH_METERS = 0.25f

/** Fraction of the remaining scale closed per second; ~0.33s to arrive. Raise for a snappier pop. */
private const val EASE_SCALE_RATE = 14f

/** Close enough to snap onto the target. */
private const val EASE_SCALE_SETTLED = 0.002f
