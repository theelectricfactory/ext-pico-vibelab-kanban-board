package com.pico.theelectricfactory.vibelab.content

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.HoverEffectComponent
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.foundation.content.attachmentPanelComponent
import com.pico.spatial.ui.foundation.content.panelSize
import com.pico.spatial.ui.platform.LengthUnit
import kotlin.math.abs

/**
 * One sticky note in the scene: the model, with its text riding on a panel in front of it.
 *
 * Emits no layout node — it only owns an entity's lifetime — so it sits beside the `SpatialView` in
 * [HomeVolume] without touching the 2D layout.
 *
 * The text is an [attachmentPanelComponent] rather than an `AttachmentPanel` declared in the
 * `SpatialView`'s `attachments` lambda. That lambda is torn down and rebuilt on every recomposition,
 * so adding a note through it would rebuild the Ideas board too, and the field being typed into
 * would lose focus every time a note was stuck.
 *
 * The panel hangs on a **child** entity rather than on the model itself: a component would centre the
 * text on the model's origin, buried inside the paper, and a child can be pushed clear of the face.
 *
 * @param world the sticky side of the scene. The note hangs from the anchor of
 *   [StickyNote.parentId] — or from the root if it is loose, or if that board no longer exists — and
 *   [StickyNote.position] is local to it. The drag re-homes the note from there.
 */
@Composable
internal fun StickyNoteEntity(note: StickyNote, world: StickyWorld?, interaction: NoteInteraction?) {
    val handle = remember { StickyHandle() }
    // Read by the label when a pinch lands on it — the label's content outlives this composition.
    val currentInteraction by rememberUpdatedState(interaction)
    // Sized in meters, not dp: the panel has to match a physical note, and the meters overload of
    // panelSize is what makes that a single number instead of a density calculation.
    //
    // The *reference* size, not the note's actual one. This argument is a constant, so the panel's
    // Compose layout is fixed once and for all — and the note's real size is then applied to the
    // finished panel as a 3D scale below, which takes the writing with it.
    val label =
        attachmentPanelComponent(
            size =
                panelSize(
                    width = STICKY_LABEL_REFERENCE_SIZE_METERS,
                    height = STICKY_LABEL_REFERENCE_SIZE_METERS,
                    lengthUnit = LengthUnit.Meters,
                )
        ) {
            // The label takes the pinches that land on its text — under gaze-pinch, that is where
            // they go rather than to the spatial gestures. See [noteLabelInput].
            Box(
                modifier =
                    Modifier.fillMaxSize()
                        .noteLabelInput(note = { handle.entity }, interactions = { currentInteraction })
            ) {
                StickyLabel(note.text, note.strokes)
            }
        }

    // `world` starts null — `initial` creates it — so the effect keys on it and re-runs once it
    // lands. The guard stops a second pass from loading the model twice.
    LaunchedEffect(note.id, world) {
        if (world == null || handle.entity != null) return@LaunchedEffect

        // Belonging is the parent, and the parent decides the rotation — see [STICKY_ON_BOARD_ROTATION].
        // A saved note may name a board that has since been removed from [Lane]; it comes back loose
        // rather than not at all.
        val board = note.parentId?.let { world.anchor(it) }?.entity
        val parent = board ?: world.root
        // The note's own slant is a roll about its face normal (+Z), on top of that base rotation.
        val tilt = EulerAngles(roll = note.tiltDegrees).toQuat()
        val base = if (board != null) STICKY_ON_BOARD_ROTATION else STICKY_FREE_ROTATION
        val rotation = base * tilt

        val model = Entity.loadSuspend(note.modelUri)
        model.setName("$STICKY_ENTITY_PREFIX${note.id}")

        // The note's colour. Done before the label is parented under it, so only the model's own
        // meshes are walked.
        model.tint(note.color.tint)

        // The four models are authored at whatever size the artist used, so normalise: measure the
        // longest edge and scale it to STICKY_SIZE_METERS. That turns the token into a real size
        // rather than a multiplier of something unknown.
        val bounds = model.getVisualBounds(relativeTo = model, recursive = true, enabledOnly = true)
        val longestEdge = maxOf(bounds.size.x, bounds.size.y, bounds.size.z)
        val scale = if (longestEdge > 0f) STICKY_SIZE_METERS / longestEdge else 1f

        // On a board, identity — it wears its parent's turn; loose, the free rotation; either way
        // plus its tilt. `note.position` is already in that parent's frame.
        model.components[TransformComponent::class.java]
            ?.setPosition(note.position)
            ?.setQuaternion(rotation)
            ?.setScaleVector(Vector3(scale))

        // What lets the note turn rather than snap when it lands on another board. It starts already
        // at its target, so a new note sits still until something drags it somewhere.
        model.components.set(
            StickyTurnComponent().apply {
                target = rotation
                this.tilt = tilt
            }
        )

        // What makes a note grabbable. The collider goes on the loaded root rather than through
        // `createCollisionShapes`, which would put one on every mesh inside the model — the ray
        // would then report a mesh as the drag target instead of the note. A box built from the
        // local bounds tracks the visual, because the entity's scale applies to both.
        // Two things the raw bounds get wrong, both of them documented rather than guessed.
        //
        // `createBox` requires **every** dimension to be greater than 0, and a sheet of paper
        // measures very nearly zero on one axis. A box with a zero side is a plane, and a ray meets
        // a plane edge-on and misses. `minHalf` floors it into a real volume; it is a world
        // distance, so it divides by `scale` to land in the model's own units.
        //
        // And `createBox` centres its box on the **entity's origin**, while a model's geometry need
        // not sit on its own origin — `bounds.center` says where it really is, and these four
        // `.glb` files were authored separately. Rather than move the collider, each half-extent
        // reaches from the origin past the far edge of the visual, so the box contains the paper
        // whatever the offset. Slightly generous, and it cannot miss.
        val minHalf = STICKY_MIN_COLLIDER_SIDE / scale / 2f
        val grabSize =
            Vector3(
                maxOf(abs(bounds.center.x) + bounds.size.x / 2f, minHalf) * 2f,
                maxOf(abs(bounds.center.y) + bounds.size.y / 2f, minHalf) * 2f,
                maxOf(abs(bounds.center.z) + bounds.size.z / 2f, minHalf) * 2f,
            )
        model.components.set(InteractableComponent())
        model.components.set(
            CollisionComponent(
                collisionShape = listOf(ShapeResource.createBox(grabSize)),
                physicsMaterial = PhysicsMaterialResource(),
            )
        )
        model.components.set(HoverEffectComponent())

        // The label is a child, so it inherits the model's normalising scale — and its own size is
        // already declared in meters. Dividing by `scale` cancels the inherited factor, which would
        // otherwise apply twice, and leaves the panel at exactly the size it was laid out for.
        //
        // STICKY_LABEL_SCALE is then the only thing that resizes it. It is 1.0 until someone turns
        // STICKY_SIZE_METERS, and because it scales the *rendered panel* rather than its layout, the
        // type and the margins shrink with the paper instead of crowding it. The lift is a distance
        // in the parent's scaled space, so it divides by `scale` too — but not by the label's own
        // scale, since it separates the label from the paper rather than living on it.
        val labelEntity =
            Entity().apply {
                setName("$STICKY_LABEL_ENTITY_PREFIX${note.id}")
                components.set(label)
                components[TransformComponent::class.java]
                    ?.setPosition(Vector3(0f, 0f, STICKY_LABEL_LIFT / scale))
                    ?.setScaleVector(Vector3(STICKY_LABEL_SCALE / scale))
            }
        model.addChild(labelEntity)

        parent.addChild(model)
        handle.entity = model
    }

    DisposableEffect(note.id) { onDispose { handle.entity?.destroy() } }
}

/**
 * Holds the entity across recompositions without being state — nothing recomposes on it, and making
 * it state would restart the effect that fills it.
 */
private class StickyHandle {
    var entity: Entity? = null
}

/**
 * How big a note is, in meters, along its longest edge.
 *
 * A real size, not a multiplier: the model is measured on load and scaled to hit this number, so the
 * four `.glb` files land the same size no matter what they were authored at.
 *
 * **This is the one number to turn to resize a note, and the text comes with it.** Halve it and the
 * paper, the writing, the margin around the writing and the line breaks all halve together — see
 * [STICKY_LABEL_SCALE] for how, and [STICKY_LABEL_REFERENCE_SIZE_METERS] for why the panel is not
 * simply declared this size.
 */
internal const val STICKY_SIZE_METERS = 0.1f

/**
 * The note size the label's Compose layout is authored against.
 *
 * A fixed reference, deliberately separate from [STICKY_SIZE_METERS]: the label panel is laid out
 * once at this size and then scaled, so its dp measurements — the type, [STICKY_LABEL_PADDING],
 * [STICKY_LABEL_MAX_LINES] — describe a *constant* layout no matter how big the notes are. That is
 * what lets `STICKY_NOTE_MAX_LENGTH` in `IdeasBoardPanel.kt` stay a single honest number instead
 * of one that has to be re-tuned every time the notes change size.
 *
 * Leave it alone. Changing it re-tunes how big the writing looks *relative to the paper*, which is
 * a different decision from how big the paper is.
 */
internal const val STICKY_REFERENCE_SIZE_METERS = 0.2f

/**
 * How much bigger or smaller a note is than the size its text was laid out for — the factor the
 * label panel is scaled by so it lands on the paper at the right size.
 *
 * 1.0 while [STICKY_SIZE_METERS] matches [STICKY_REFERENCE_SIZE_METERS], which is why turning the
 * size knob is the only thing anyone has to do.
 */
internal const val STICKY_LABEL_SCALE = STICKY_SIZE_METERS / STICKY_REFERENCE_SIZE_METERS

/**
 * How the note is turned when it lands, in degrees around X (pitch).
 *
 * The models are authored lying flat, so a note needs standing up to face the user. Change this one
 * number to re-aim them; the text is a child of the note, so it follows.
 */
private const val STICKY_PITCH_DEGREES = 0f

/**
 * How a note is turned while it floats loose in the volume — see [STICKY_PITCH_DEGREES].
 *
 * A note gets one of exactly two orientations, and which one it has is decided entirely by who its
 * parent is. This is the loose one.
 *
 * Quaternions rather than [EulerAngles] because these are what a note is eased *towards*, and
 * interpolating Euler angles takes the wrong path between two rotations. See [StickyTurnSystem].
 */
internal val STICKY_FREE_ROTATION: Quat = EulerAngles(pitch = STICKY_PITCH_DEGREES).toQuat()

/**
 * How a note is turned while it is stuck to a board: **identity**, and that is the point.
 *
 * A local rotation of nothing means the note wears exactly its parent's turn. So a note on the left
 * board is turned +15° and one on the right −15° without either number appearing here, and moving a
 * note from one board to the other re-aims it with no arithmetic at all — the reparent *is* the
 * rotation.
 */
internal val STICKY_ON_BOARD_ROTATION: Quat = Quat.identity()

/**
 * How far a stuck note floats off the board's face, in meters.
 *
 * In the board's own local +Z, which after [STICKY_ON_BOARD_ROTATION] is also the note's — so this is
 * "off the glass", not "towards the user", and it stays correct at either board's turn. Enough to
 * clear the surface and let the note read as laid on top of it, not enough to look unstuck.
 */
internal const val STICKY_BOARD_LIFT = 0.01f

/**
 * How much further off the face a note rides while it is carried over a board, in meters — clear of
 * every note resting there, so it passes in front of them instead of z-fighting through them. It
 * settles back down when let go ([StickyWorld.restingSpot]).
 */
internal const val STICKY_CARRY_LIFT = 0.03f

/**
 * How far above the highest note it overlaps a dropped note rests, in meters — more than the label's
 * own lift off its paper ([STICKY_LABEL_LIFT]) plus the paper, so a lower note's text never pokes
 * through the note above it. At most [STICKY_STACK_LEVELS] steps, so a pile never floats away.
 */
internal const val STICKY_STACK_STEP = 0.008f
internal const val STICKY_STACK_LEVELS = 4

/**
 * Two notes overlap when their centres are closer than this many note sizes on both axes — a little
 * over one, for the slant of each note's own tilt.
 */
internal const val STICKY_OVERLAP_REACH = 1.05f

/** How far the text floats off the note's face, in meters. Enough to clear it, not enough to peel. */
private const val STICKY_LABEL_LIFT = 0.006f

/**
 * The thinnest a note's collider may be along any axis, in meters.
 *
 * Not a tuning knob — a correctness floor. The paper's measured thickness is very nearly zero, and a
 * box with a zero side is a plane that rays miss edge-on. A couple of centimetres is invisible on a
 * 15cm note and makes the collider a solid from every direction.
 */
private const val STICKY_MIN_COLLIDER_SIDE = 0.02f

/** Entity names, so the drag gesture can tell a note from the rest of the scene. */
internal const val STICKY_ENTITY_PREFIX = "sticky_"
internal const val STICKY_LABEL_ENTITY_PREFIX = "sticky_label_"

/** Is this entity a note itself — not its label, and not anything else in the scene? */
internal fun Entity.isStickyNote(): Boolean {
    val name = getName()
    return name.startsWith(STICKY_ENTITY_PREFIX) && !name.startsWith(STICKY_LABEL_ENTITY_PREFIX)
}

/**
 * Tints every PBR material in this entity's subtree to [color].
 *
 * `BaseColor` is *multiplied* by the base-colour texture, so this tints the paper rather than
 * painting over it — creases and shading in the texture survive. The corollary is that the texture's
 * own hue is multiplied in too: the authored paper is a warm cream, so a tint comes out a little
 * warmer and darker than its swatch. A neutral grey or white texture would make them match.
 *
 * The meshes of a `.glb` need not sit on the loaded root, hence the walk down the children. Each
 * material is written back into its slot after it is changed, so the component picks the change up
 * whether or not the SDK hands out a live reference.
 *
 * Whether two notes loaded from the same `.glb` share one material instance is not documented. If
 * they do, the last note loaded would repaint the others of its model — the first thing to check if
 * colours ever bleed between notes.
 */
private fun Entity.tint(color: Color4) {
    components[ModelComponent::class.java]?.materials?.let { materials ->
        for (index in 0 until materials.size) {
            val material = materials[index] as? PhysicallyBasedMaterial ?: continue
            material.setBaseColor(color)
            materials[index] = material
        }
    }
    getChildren().forEach { it.tint(color) }
}
