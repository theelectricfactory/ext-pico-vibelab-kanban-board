package com.pico.theelectricfactory.vibelab.content

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.MutableState
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.ecs.TransformComponent
import kotlin.math.sin
import kotlin.math.cos
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.Modifier
import androidx.compose.runtime.remember
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.key
import com.pico.spatial.core.ecs.AttachmentPanelComponent
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.HoverEffectComponent
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.foundation.content.attachmentPanelComponent
import com.pico.spatial.ui.foundation.content.panelSize
import com.pico.spatial.ui.platform.LengthUnit
import com.pico.spatial.ui.platform.LocalPhysicalLengthConverter

/**
 * Each board's two handles: the grab bar under it, which slides the board, and the arc at its
 * lower-right corner, which resizes it.
 *
 * **Why they are 3D entities and not part of the board's panel.** Moving a panel by a drag that
 * starts *on* that panel is the classic trap — the thing under the pointer moves with it. The notes
 * already solve this the spatial way: one `detectSpatialDragGesture` on the `SpatialView`, filtered
 * to the sticky root's subtree, delivering drag deltas in the view's space. The handles hang from
 * the board's anchor, inside that subtree, so the same single detector drags them — two spatial drag
 * detectors on one node would fight over the same events — and `StickyDrag.kt` tells them from notes by
 * name, the way it already tells a note from its label.
 *
 * The panels are [attachmentPanelComponent]s on entities created here, like a note's label, rather
 * than `AttachmentPanel`s in the `SpatialView`'s `attachments` — those are rebuilt on every
 * recomposition of [HomeVolume].
 *
 * Emits no layout node; it only owns the entities' lifetime. Place it beside the `SpatialView`.
 */
@Composable
internal fun BoardHandles(
    world: StickyWorld?,
    store: StickyStore,
    onBoardChanged: () -> Unit,
    onDragStart: () -> Unit,
) {
    world ?: return
    val drags = remember(world, store, onBoardChanged) { HandleDrags(world, store, onBoardChanged) }
    world.boards.forEach { anchor ->
        key(anchor.placement.id) { BoardHandleEntities(anchor, drags, onDragStart) }
    }
}

@Composable
private fun BoardHandleEntities(anchor: BoardAnchor, drags: HandleDrags, onDragStart: () -> Unit) {
    val converter = LocalPhysicalLengthConverter.current
    // The hit areas, not the drawings: the panels are as big as what the ray or gaze has to land
    // on, and draw their bar or arc inside — see [BOARD_GRAB_HIT_WIDTH].
    val barWidth = converter.dpToLength(BOARD_GRAB_HIT_WIDTH, LengthUnit.Meters)
    val barHeight = converter.dpToLength(BOARD_GRAB_HIT_HEIGHT, LengthUnit.Meters)
    val corner = converter.dpToLength(BOARD_RESIZE_HIT_SIZE, LengthUnit.Meters)

    // Whether each handle is held still by its own drag (see [hold]): its drawing is hidden then,
    // and a stand-in on the board shows it instead.
    val barHeld = remember { mutableStateOf(false) }
    val cornerHeld = remember { mutableStateOf(false) }

    // Sized in meters, like a note's label: it is stuck to a physical object, the board.
    val barPanel =
        attachmentPanelComponent(
            size = panelSize(width = barWidth, height = barHeight, lengthUnit = LengthUnit.Meters)
        ) {
            GlassGrabBar(
                Modifier.handlePanelDrag(anchor, resizes = false, barWidth, drags, onDragStart, barHeld),
                hidden = barHeld.value,
            )
        }
    val cornerPanel =
        attachmentPanelComponent(
            size = panelSize(width = corner, height = corner, lengthUnit = LengthUnit.Meters)
        ) {
            GlassResizeCorner(
                Modifier.handlePanelDrag(anchor, resizes = true, corner, drags, onDragStart, cornerHeld),
                hidden = cornerHeld.value,
            )
        }
    // The stand-ins: the same drawings, on entities that follow the board, shown only while their
    // handle is held still. No collider — nothing grabs them.
    val barStandPanel =
        attachmentPanelComponent(
            size = panelSize(width = barWidth, height = barHeight, lengthUnit = LengthUnit.Meters)
        ) {
            GlassGrabBar(stand = true)
        }
    val cornerStandPanel =
        attachmentPanelComponent(
            size = panelSize(width = corner, height = corner, lengthUnit = LengthUnit.Meters)
        ) {
            GlassResizeCorner(stand = true)
        }

    DisposableEffect(anchor) {
        val id = anchor.placement.id
        // Something that cannot be resized (the app's toolbar) gets the grab bar only.
        val resizable = anchor.placement.resizable
        val bar = handleEntity("$BOARD_GRAB_PREFIX$id", barPanel, barWidth, barHeight)
        val resize = if (resizable) handleEntity("$BOARD_RESIZE_PREFIX$id", cornerPanel, corner, corner) else null
        val barStand = standIn("$BOARD_STAND_PREFIX${id}_grab", barStandPanel)
        val cornerStand = if (resizable) standIn("$BOARD_STAND_PREFIX${id}_resize", cornerStandPanel) else null
        anchor.entity.addChild(bar)
        resize?.let(anchor.entity::addChild)
        anchor.entity.addChild(barStand)
        cornerStand?.let(anchor.entity::addChild)
        anchor.grabBar = bar
        anchor.resizeCorner = resize
        anchor.grabBarStand = barStand
        anchor.resizeCornerStand = cornerStand
        anchor.applyPose()
        onDispose {
            anchor.grabBar = null
            anchor.resizeCorner = null
            anchor.grabBarStand = null
            anchor.resizeCornerStand = null
            bar.destroy()
            resize?.destroy()
            barStand.destroy()
            cornerStand?.destroy()
        }
    }
}

/**
 * One handle: its panel, and what makes it grabbable — the same three components a note carries.
 *
 * The collider is the whole target, not the thin bar drawn inside it, and is given real depth for
 * the reason a note's is: `ShapeResource.createBox` needs every side above zero, and a flat box is a
 * plane a ray can miss edge-on.
 */
private fun handleEntity(
    name: String,
    panel: AttachmentPanelComponent,
    width: Float,
    height: Float,
): Entity =
    Entity().apply {
        setName(name)
        components.set(panel)
        components.set(InteractableComponent())
        components.set(
            CollisionComponent(
                collisionShape =
                    listOf(ShapeResource.createBox(Vector3(width, height, HANDLE_COLLIDER_DEPTH))),
                physicsMaterial = PhysicsMaterialResource(),
            )
        )
        components.set(HoverEffectComponent())
    }

/** Who is moving a board: the spatial drag (a ray on the collider) or a handle's own panel. */
internal enum class HandleDragOwner {
    Spatial,
    Panel,
}

/**
 * What dragging a board's handle does, written once for the two ways a drag can arrive.
 *
 * **Why two ways.** A controller's ray lands on the handle's collider, and the spatial drag on the
 * `SpatialView` moves the board ([stickyDragGesture]). But under **gaze-pinch** the system hands a
 * pinch on a 2D panel to *that panel*, as ordinary 2D input, and reports no entity at all: a gaze
 * pinch on a handle reaches the handle's panel (press, moves, release) and never the spatial drag. So the handle's panel drags the board too
 * ([handlePanelDrag]); whichever starts first owns the drag ([BoardAnchor.dragOwner]).
 */
internal class HandleDrags(
    val world: StickyWorld,
    private val store: StickyStore,
    private val onBoardChanged: () -> Unit,
) {
    /**
     * Slides or resizes [board] by a hand movement given in the root's frame, and brings its
     * entities — and, while resizing, its notes — along.
     */
    fun move(board: BoardAnchor, resizes: Boolean, delta: Vector3) {
        val placement = board.placement
        val changed = if (resizes) placement.resizeBy(delta) else placement.slideBy(delta)
        if (changed) {
            world.refresh(board)
            // A shrinking edge pushes the notes it would leave behind back onto the board.
            if (resizes) world.keepNotesOn(board)
        }
    }

    /**
     * The handle was let go: after a resize the panel is rebuilt at the new size (it was only
     * stretched while the drag ran) and the notes it moved are saved; either way the layout is.
     */
    fun end(board: BoardAnchor, resizes: Boolean) {
        if (resizes) {
            board.placement.commitSize()
            world.notesOn(board).forEach { note ->
                val id = note.stickyId() ?: return@forEach
                val position = with(world) { note.settledPosition() } ?: return@forEach
                store.updateSticky(id, board.placement.id, position)
            }
        }
        onBoardChanged()
    }
}

/**
 * A handle's panel dragging its board — the path gaze-pinch takes (see [HandleDrags]).
 *
 * Plain 2D input, inking-pad style: from the press, every move is turned into meters on the board's
 * face (the panel is [panelWidth] meters across) and handed to [HandleDrags.move] as a movement in
 * the root's frame — across the face along the board's own +X, `(cos θ, 0, sin θ)`, and up.
 *
 * **The handle is held still while it drags** ([hold] / [release]). The system re-projects the 2D
 * pointer onto the panel as the panel moves, so a panel that moved with its board fed its own
 * movement back into the next reading, and the board wiggled. (Correcting each reading for the
 * panel's movement does not settle it either: the re-projection does not land cleanly frame by
 * frame.) Held where it was
 * grabbed, the panel only ever reports the hand. So that the user still sees the bar or the arc
 * move with the board, the held handle's drawing is hidden and a **stand-in** — the same drawing on
 * an entity with no input, following the board — is shown until the handle goes back on release.
 * Each step is the pointer's movement as it comes.
 *
 * Does nothing while the spatial drag owns the board, and owns it otherwise until the release.
 */
private fun Modifier.handlePanelDrag(
    anchor: BoardAnchor,
    resizes: Boolean,
    panelWidth: Float,
    drags: HandleDrags,
    onDragStart: () -> Unit,
    held: MutableState<Boolean>,
): Modifier =
    pointerInput(anchor, resizes, drags) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (anchor.dragOwner == HandleDragOwner.Spatial) return@awaitEachGesture
            anchor.dragOwner = HandleDragOwner.Panel
            down.consume()
            onDragStart()
            hold(anchor, resizes, world = drags.world, held = held)
            val metersPerPixel = panelWidth / size.width
            var last = down.position
            try {
                while (true) {
                    val change =
                        awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    val step = change.position - last
                    if (step != Offset.Zero) {
                        val along = step.x * metersPerPixel
                        val up = -step.y * metersPerPixel
                        val t = Math.toRadians(anchor.placement.arcDegrees.toDouble())
                        drags.move(
                            anchor,
                            resizes,
                            Vector3(along * cos(t).toFloat(), up, along * sin(t).toFloat()),
                        )
                    }
                    last = change.position
                    change.consume()
                    if (!change.pressed) break
                }
            } finally {
                if (anchor.dragOwner == HandleDragOwner.Panel) {
                    release(anchor, resizes, drags.world, held)
                    drags.end(anchor, resizes)
                    anchor.dragOwner = null
                }
            }
        }
    }

/**
 * Holds the handle being dragged where it is: moved from the board's anchor to the root — which is
 * still inside the gestures' subtree — with its place and turn carried across, so the board can move
 * or grow without it. [BoardAnchor.applyPose] leaves it alone meanwhile.
 */
private fun hold(
    anchor: BoardAnchor,
    resizes: Boolean,
    world: StickyWorld,
    held: MutableState<Boolean>,
) {
    val handle = (if (resizes) anchor.resizeCorner else anchor.grabBar) ?: return
    val transform = handle.components[TransformComponent::class.java] ?: return
    val root = world.root
    val position = anchor.entity.convertPositionTo(transform.position, root)
    val rotation = anchor.entity.convertRotationTo(transform.quaternion, root)
    handle.setParent(root)
    transform.setPosition(position)
    transform.setQuaternion(rotation)
    anchor.heldHandle = handle
    // Its drawing moves to the stand-in, which keeps following the board.
    held.value = true
    (if (resizes) anchor.resizeCornerStand else anchor.grabBarStand)?.enabled = true
}

/** Puts the held handle back on its board, where the board's new place and size now say. */
private fun release(
    anchor: BoardAnchor,
    resizes: Boolean,
    world: StickyWorld,
    held: MutableState<Boolean>,
) {
    held.value = false
    (if (resizes) anchor.resizeCornerStand else anchor.grabBarStand)?.enabled = false
    val handle = anchor.heldHandle ?: return
    anchor.heldHandle = null
    handle.setParent(anchor.entity)
    handle.components[TransformComponent::class.java]?.setQuaternion(Quat.identity())
    world.refresh(anchor)
}

/** Which board a drag landed on the handle of, and which handle. */
internal class BoardHandleHit(val board: BoardAnchor, val resizes: Boolean)

/**
 * The handle this entity is, if it is one. Matched by name, like a note — the ray reports whatever
 * it hit, and walking up a few parents costs nothing if that was something inside the panel.
 */
internal fun StickyWorld.handleOf(hit: Entity): BoardHandleHit? {
    var node: Entity? = hit
    while (node != null && node.id != root.id) {
        val name = node.getName()
        val resizes =
            when {
                name.startsWith(BOARD_GRAB_PREFIX) -> false
                name.startsWith(BOARD_RESIZE_PREFIX) -> true
                else -> {
                    node = node.getParent()
                    continue
                }
            }
        val id = name.removePrefix(if (resizes) BOARD_RESIZE_PREFIX else BOARD_GRAB_PREFIX)
        return anchor(id)?.let { BoardHandleHit(it, resizes) }
    }
    return null
}

/**
 * A handle's stand-in: its drawing alone, hidden until its handle is held still — see [hold]. Not
 * named as a handle and without a collider, so nothing takes it for one.
 */
private fun standIn(name: String, panel: AttachmentPanelComponent): Entity =
    Entity().apply {
        setName(name)
        components.set(panel)
        enabled = false
    }

/** Stand-in names: neither a note's nor a handle's prefix. */
private const val BOARD_STAND_PREFIX = "board_stand_"

/** Handle names. Neither starts with `sticky_`, so `stickyNote()` never mistakes one for a note. */
private const val BOARD_GRAB_PREFIX = "board_grab_"
private const val BOARD_RESIZE_PREFIX = "board_resize_"

/** A handle collider's depth, in meters — a correctness floor, as for a note's. */
private const val HANDLE_COLLIDER_DEPTH = 0.02f

