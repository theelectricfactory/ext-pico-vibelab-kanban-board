package com.pico.theelectricfactory.vibelab.content

import com.pico.spatial.core.ecs.Component
import com.pico.spatial.core.ecs.EntityQueryCondition
import com.pico.spatial.core.ecs.SceneUpdateContext
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.Quat
import kotlin.math.abs
import kotlin.math.exp
// Aliased: `System` on its own would be java.lang.System, which Kotlin imports into every file.
import com.pico.spatial.core.ecs.System as EcsSystem

/**
 * The rotation a note is heading for, and the system that walks it there.
 *
 * Landing on a board changes a note's orientation, and doing that in one frame reads as a glitch
 * rather than as the note lying down. This is the turn made continuous: the drag sets a *target*
 * and the note eases into it over the next few frames.
 *
 * This is a per-frame job, so it belongs in an ECS system and not in the gesture callback or in
 * recomposition. The drag stays what it was — one write when something changes — and the animation
 * runs on the scene's own update loop.
 */
internal class StickyTurnComponent : Component() {
    /** Where the note should end up, as a rotation **local to its current parent**. */
    var target: Quat = Quat.identity()

    /**
     * The note's own slant ([StickyNote.tiltDegrees]), applied on top of whichever base rotation its
     * parent calls for. Kept here so the drag can rebuild the target without knowing the note's data.
     */
    var tilt: Quat = Quat.identity()

    override fun clone(): Component =
        StickyTurnComponent().also {
            it.target = target
            it.tilt = tilt
        }
}

/**
 * Eases every note towards its [StickyTurnComponent.target], a little each frame.
 *
 * **Exponential smoothing rather than a fixed-duration tween**, because the target moves: a note
 * can be carried from one board to the other mid-turn, and a tween would need its start pose and
 * its clock reset every time that happened. Easing towards whatever the target currently is has no
 * such state to get wrong — the note simply bends towards the new answer from wherever it is.
 *
 * `1 - exp(-rate * dt)` is what keeps that frame-rate independent: the note covers the same
 * fraction of the remaining angle per *second*, not per frame, so it looks the same whether the
 * scene is running at 72Hz or stuttering.
 *
 * Must be registered with `System.register(...)` — and unregistered again, since registration is
 * global to the process rather than owned by a scene. [HomeVolume] does both.
 */
internal class StickyTurnSystem : EcsSystem() {
    override fun update(context: SceneUpdateContext) {
        val step = 1f - exp(-STICKY_TURN_RATE * context.deltaTime)

        context.scene
            .queryEntity(EntityQueryCondition.hasComponent(StickyTurnComponent::class.java))
            .forEach { entity ->
                val turn =
                    entity.components[StickyTurnComponent::class.java] ?: return@forEach
                val transform =
                    entity.components[TransformComponent::class.java] ?: return@forEach

                val here = transform.quaternion
                // Smoothing approaches its target without ever quite arriving, so close enough is
                // snapped and left alone. `dot` is ±1 for identical rotations; the sign only says
                // which of the two quaternions naming that rotation we happen to hold, so compare
                // its magnitude.
                if (abs(Quat.dot(here, turn.target)) >= STICKY_TURN_SETTLED_DOT) {
                    // Settled. Write once to land exactly on the target, then leave it alone — this
                    // runs every frame for every note, and most notes are sitting still.
                    if (here != turn.target) transform.setQuaternion(turn.target)
                } else {
                    transform.setQuaternion(Quat.slerp(here, turn.target, step))
                }
            }

        super.update(context)
    }
}

/**
 * How briskly a note turns, as the fraction of the remaining angle it closes per second.
 *
 * Roughly: at 12 it is about 99.5% of the way there after half a second. Raise it towards a snap,
 * lower it for a lazier settle.
 */
private const val STICKY_TURN_RATE = 12f

/** Near enough to the target to stop easing and sit exactly on it. ~1.5° of remaining angle. */
private const val STICKY_TURN_SETTLED_DOT = 0.99992f
