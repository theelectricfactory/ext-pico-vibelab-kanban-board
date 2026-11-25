package com.pico.theelectricfactory.vibelab.content

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.platform.LengthUnit
import com.pico.spatial.ui.platform.LocalPhysicalLengthConverter
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Where the boards stand, and how big their faces are.
 *
 * The boards are the app's back wall: the Ideas board on the left, where notes are written, then
 * one board per kanban [Lane] — four boards bent into a shallow arc around the user. This file owns
 * *where* they are; `PanelStyle.kt` owns what they look like and their default size in dp.
 *
 * Everything here is in **meters**, in the volume's own coordinate space, because that is what a
 * [TransformComponent] wants.
 */

/**
 * The circle the boards stand on, seen from above, and the box they have to stay inside.
 *
 * A board on the arc at angle θ stands at `(R sin θ, y, centreZ − R cos θ)` and is turned by −θ,
 * which aims its face at the circle's centre — the user. That is what lets a board be *moved* with
 * two numbers (its angle and its height) and still keep facing the user wherever it is put: the
 * depth and the turn are not chosen, they follow.
 *
 * @param metersPerDp the physical size of one dp. `dpToLength` is a linear conversion, so one
 *   factor converts a board's size in dp both ways, every frame of a resize, without a converter.
 * @param bounds the container's walls, as measured — see [ContainerWalls]. No part of a board —
 *   handles included — may cross them, or the container clips it away.
 */
internal class BoardArc(
    val radius: Float,
    val centreZ: Float,
    val metersPerDp: Float,
    val bounds: ContainerWalls,
) {
    /** Every board standing on this arc — so a board being resized can see its neighbours. */
    var boards: List<BoardPlacement> = emptyList()

    fun pointAt(arcDegrees: Float, y: Float): Vector3 {
        val t = Math.toRadians(arcDegrees.toDouble())
        return Vector3((radius * sin(t)).toFloat(), y, (centreZ - radius * cos(t)).toFloat())
    }
}

/**
 * One board's place and size, as it is right now — the user can slide it along the arc, raise it,
 * resize it and tint it.
 *
 * Two halves, kept apart on purpose:
 * - **Where it stands** ([arcDegrees], [y]) is plain fields. Only the 3D side reads them, and a
 *   board being dragged writes them every frame; Compose state would recompose for nothing.
 * - **What the panel draws** ([look]: size and tint) is Compose state, because the panel has to
 *   relayout when it changes. It is read only inside the board's own panel — see [BoardLook].
 *
 * The 3D side reads the size back through [halfWidth] / [halfHeight], so the face a note sticks to
 * is always the face on screen. Read them from callbacks and effects, never from a composable body,
 * or that composable would subscribe to every frame of a resize.
 *
 * @param headerBase how much of the top of the face the heading takes ([BOARD_HEADER_BAND]).
 * @param squareComposer whether the board carries the Ideas composer under its heading, whose
 *   square is as wide as the board — so the band it takes ([headerBand]) and the least height the
 *   board can have ([minHeightFor]) both grow with the board's width.
 * @param footer how far below the board's lower edge its own things reach — the grab bar, and on
 *   Ideas the trash — so that they stay inside the container too.
 * @param default the layout the board starts in, and comes back to on reset.
 * @param holdsNotes whether notes stick to it — every board does; the app's toolbar, which stands
 *   on the same arc so it slides and stops exactly like a board, does not.
 * @param resizable whether it has a resize corner and a size the user can change. A fixed-size one
 *   always keeps its [default] size.
 */
internal class BoardPlacement(
    val id: String,
    private val headerBase: Float,
    private val squareComposer: Boolean,
    private val footer: Float,
    val default: BoardLayout,
    private val arc: BoardArc,
    val holdsNotes: Boolean = true,
    val resizable: Boolean = true,
) {
    val look = BoardLook(default)

    var arcDegrees = default.arcDegrees
        private set

    var y = default.y
        private set

    val position: Vector3
        get() = arc.pointAt(arcDegrees, y)

    /**
     * Yaw is a right-handed turn about +Y, so the face's +Z normal swings towards +X as it grows. A
     * board left of centre (negative angle) takes a positive yaw and faces right, towards the user.
     */
    val yawDegrees: Float
        get() = -arcDegrees

    val halfWidth: Float
        get() = meters(look.width.value) / 2

    val halfHeight: Float
        get() = meters(look.height.value) / 2

    /** What is saved. */
    val layout: BoardLayout
        get() = BoardLayout(arcDegrees, y, look.width.value, look.height.value, look.tint.value)

    fun meters(value: Dp): Float = value.value * arc.metersPerDp

    /**
     * How much of the top of the face is taken, in meters: the heading and, on Ideas, the composer
     * — whose square is as wide as the board's content, so this follows the board's width. Notes
     * placed on the board keep clear of it.
     */
    val headerBand: Float
        get() = meters(headerBandFor(look.width.value))

    private fun headerBandFor(width: Dp): Dp =
        Dp(headerBase / arc.metersPerDp) +
            if (squareComposer) IDEAS_COMPOSER_FIXED + (width - BOARD_PADDING_SIDE * 2) else Dp(0f)

    /**
     * The least height a board of this [width] may have: room under its heading for a couple of
     * notes ([BOARD_MIN_OPEN_FACE]) — or, on Ideas, room for the whole composer, square included,
     * which is as tall as the board is wide.
     */
    private fun minHeightFor(width: Dp): Dp =
        headerBandFor(width) + if (squareComposer) Dp(0f) else BOARD_MIN_OPEN_FACE

    /**
     * Puts the board back to [layout] — a saved one, or [default] on reset. Only the numbers: the
     * entities follow when [StickyWorld.refresh] is called.
     */
    fun apply(layout: BoardLayout) {
        arcDegrees = layout.arcDegrees
        y = layout.y
        if (resizable) {
            look.width.value = layout.width.coerceAtLeast(BOARD_MIN_WIDTH)
            look.height.value = layout.height.coerceAtLeast(minHeightFor(look.width.value))
        } else {
            look.width.value = default.width
            look.height.value = default.height
        }
        look.tint.value = layout.tint
        commitSize()
    }

    /**
     * Has the board's panel rebuilt at its current size — at the end of a resize, not during it.
     * Until then the old panel is stretched to the new size; see [BoardLook].
     *
     * The heading hidden during the resize comes back when the rebuilt panel is on (`BoardSurface`
     * clears [BoardLook.resizing]) — or straight away, when the size ended where it started and
     * there is nothing to rebuild.
     */
    fun commitSize() {
        val size = DpSize(look.width.value, look.height.value)
        if (look.panel.value != size) look.panel.value = size
        else look.resizing.value = false
    }

    /**
     * Slides the board by a hand movement given in the root's frame: along the arc by however much
     * of it runs across the board's face, and up or down by its Y. Movement in depth is ignored on
     * purpose — the depth and the turn follow from the angle, so the board keeps facing the user.
     *
     * A step that would take the board through a wall, or onto another board, is refused, one axis
     * at a time — so a board pushed into a corner, or against a neighbour, still slides along what
     * is stopping it. A board already lying over another (a layout saved before boards stopped each
     * other) moves freely, so the two can be pulled apart.
     *
     * @return whether anything moved, so the caller only rewrites transforms when it has to.
     */
    fun slideBy(delta: Vector3): Boolean {
        var moved = false
        val tangled = overlapsNeighbour(halfWidth, halfHeight)
        val nextArc = arcDegrees + Math.toDegrees((alongFace(delta) / arc.radius).toDouble()).toFloat()
        if (
            fits(nextArc, y, halfWidth, halfHeight) &&
                (tangled || !overlapsNeighbour(halfWidth, halfHeight, atArc = nextArc))
        ) {
            arcDegrees = nextArc
            moved = true
        }
        val nextY = y + delta.y
        if (
            fits(arcDegrees, nextY, halfWidth, halfHeight) &&
                (tangled || !overlapsNeighbour(halfWidth, halfHeight, atY = nextY))
        ) {
            y = nextY
            moved = true
        }
        return moved
    }

    /**
     * Resizes the board by a hand movement given in the root's frame, dragged from its lower-right
     * corner.
     *
     * **Symmetric about the centre**: the corner moves by the hand's movement and the opposite edge
     * by the same amount the other way, so the board's centre — and the anchor every stuck note
     * hangs from — never moves, and no note on it moves either. That also keeps the corner handle
     * exactly under the hand.
     *
     * Floored at [BOARD_MIN_WIDTH] and at [minHeightFor] the width; capped by the container, one
     * axis at a time, like [slideBy]. On Ideas, widening the board makes its square taller, so a
     * wider board is made as much taller as the composer needs — or not widened, if that would not
     * fit.
     */
    fun resizeBy(delta: Vector3): Boolean {
        if (!resizable) return false
        if (!look.resizing.value) look.resizing.value = true
        var resized = false
        val width = look.width.value
        val nextWidth = (width + Dp(2 * alongFace(delta) / arc.metersPerDp)).coerceAtLeast(BOARD_MIN_WIDTH)
        if (nextWidth != width) {
            val neededHeight = maxOf(look.height.value, minHeightFor(nextWidth))
            val w = meters(nextWidth) / 2
            val h = meters(neededHeight) / 2
            // A neighbour stops a board from growing into it, as a wall does; shrinking is always
            // allowed, even out of an overlap the user made by sliding one board onto another.
            if (fits(arcDegrees, y, w, h) && (nextWidth < width || !overlapsNeighbour(w, h))) {
                look.width.value = nextWidth
                look.height.value = neededHeight
                resized = true
            }
        }
        // Dragging the corner *down* is a negative Y, and makes the board taller.
        val height = look.height.value
        val nextHeight =
            (height - Dp(2 * delta.y / arc.metersPerDp)).coerceAtLeast(minHeightFor(look.width.value))
        if (
            nextHeight != height &&
                fits(arcDegrees, y, halfWidth, meters(nextHeight) / 2) &&
                (nextHeight < height || !overlapsNeighbour(halfWidth, meters(nextHeight) / 2))
        ) {
            look.height.value = nextHeight
            resized = true
        }
        return resized
    }

    /**
     * Where a board's options row of this size stands, in the board's own frame: just above the top
     * edge, centred on the board.
     *
     * The default row leaves room for it under the container's ceiling (see [BOARD_ROW_Y]). A board
     * the user has moved higher than that would push it through the ceiling, so it comes down as far
     * as it must and floats further in front, clear of the heading's button.
     */
    fun optionsPosition(height: Float): Vector3 {
        val above = halfHeight + meters(BOARD_OPTIONS_GAP) + height / 2
        val ceiling = arc.bounds.y - y - height / 2
        return if (above <= ceiling) {
            Vector3(0f, above, BOARD_OPTIONS_LIFT)
        } else {
            Vector3(0f, ceiling, BOARD_OPTIONS_OVERLAP_LIFT)
        }
    }


    /**
     * Would this board, at these half-extents — and standing at [atArc], [atY] — overlap another
     * board on the arc?
     *
     * Every board stands on the same circle facing its centre, so the row unrolls flat: a board is
     * a rectangle in (distance along the arc, height). Two boards meet only if their rectangles
     * overlap on **both** — a board above or below another does not stop it widening — with
     * [BOARD_NEIGHBOUR_GAP] kept between them.
     *
     * The rectangle is the board's whole **footprint** ([footprint]), not just its face: the grab
     * bar and resize corner hanging off it, and the trash under Ideas. Those are transparent panels
     * bigger than what they draw, and a transparent panel in front of another panel's glass cuts a
     * hole in it — the system draws the frosted blur behind each panel, and none under a clear one,
     * so a grab bar over another board shows a square of unblurred room through that board's glass.
     * Counting them keeps every handle off every other glass.
     */
    private fun overlapsNeighbour(
        halfWidth: Float,
        halfHeight: Float,
        atArc: Float = arcDegrees,
        atY: Float = y,
    ): Boolean {
        val mine = footprint(atArc, atY, halfWidth, halfHeight)
        val gap = meters(BOARD_NEIGHBOUR_GAP)
        return arc.boards.any { other ->
            if (other === this) return@any false
            val theirs = other.footprint(other.arcDegrees, other.y, other.halfWidth, other.halfHeight)
            mine.left < theirs.right + gap &&
                theirs.left < mine.right + gap &&
                mine.bottom < theirs.top + gap &&
                theirs.bottom < mine.top + gap
        }
    }

    /**
     * Everything this board puts in front of the user, unrolled flat (see [overlapsNeighbour]): the
     * face, the resize corner reaching out past its lower-right corner, and below it the grab bar's
     * whole hit area — or [footer] when that reaches further (the trash under Ideas).
     */
    private fun footprint(atArc: Float, atY: Float, halfWidth: Float, halfHeight: Float): Footprint {
        val along = Math.toRadians(atArc.toDouble()).toFloat() * arc.radius
        val cornerOut = if (resizable) meters(BOARD_RESIZE_HIT_SIZE - BOARD_CORNER_RADIUS) else 0f
        val grabBelow = meters(BOARD_HANDLE_GAP + BOARD_GRAB_TARGET_HEIGHT / 2 + BOARD_GRAB_HIT_HEIGHT / 2)
        val below = maxOf(footer, grabBelow, cornerOut)
        return Footprint(
            left = along - halfWidth,
            right = along + halfWidth + cornerOut,
            bottom = atY - halfHeight - below,
            top = atY + halfHeight,
        )
    }

    private class Footprint(val left: Float, val right: Float, val bottom: Float, val top: Float)

    /**
     * Moves this — the toolbar, which the user did not place there — off any board it overlaps
     * when it opens: down, a step at a time, as far as the floor allows, else up. Its default spot
     * is clear of the default boards, but not of boards the user has since moved down onto it.
     * A board is never moved for it.
     */
    fun clearOfNeighbours() {
        if (!overlapsNeighbour(halfWidth, halfHeight)) return
        val step = meters(CLEAR_STEP)
        for (direction in listOf(-1f, 1f)) {
            var nextY = y
            while (fits(arcDegrees, nextY + direction * step, halfWidth, halfHeight)) {
                nextY += direction * step
                if (!overlapsNeighbour(halfWidth, halfHeight, atY = nextY)) {
                    y = nextY
                    return
                }
            }
        }
    }

    /** How much of [delta] runs along the board's face: its +X is `(cos θ, 0, sin θ)`. */
    private fun alongFace(delta: Vector3): Float {
        val t = Math.toRadians(arcDegrees.toDouble())
        return (delta.x * cos(t) + delta.z * sin(t)).toFloat()
    }

    /**
     * Would a board of this size, standing here, be wholly inside the container? Its turned width
     * reaches across X and Z, the corner handle reaches one handle further right, and [footer]
     * reaches below the lower edge.
     */
    private fun fits(arcDegrees: Float, y: Float, halfWidth: Float, halfHeight: Float): Boolean {
        val centre = arc.pointAt(arcDegrees, y)
        val t = Math.toRadians(arcDegrees.toDouble())
        val reach = halfWidth + if (resizable) meters(BOARD_RESIZE_TARGET_SIZE) else 0f
        return abs(centre.x) + reach * abs(cos(t)).toFloat() <= arc.bounds.x &&
            abs(centre.z) + reach * abs(sin(t)).toFloat() <= arc.bounds.z &&
            y + halfHeight <= arc.bounds.y &&
            y - halfHeight - footer >= -arc.bounds.y
    }
}

/**
 * The boards, left to right: Ideas, then the lanes — in their default layout. A saved layout is
 * applied over it once it has been read (see [BoardStore]).
 *
 * The default arc is built so that neighbouring boards' centres are exactly [BOARD_WIDTH] +
 * [BOARD_GAP] apart along the circle, with the turns fanned evenly from −[BOARD_ARC_DEGREES] on the
 * left to +[BOARD_ARC_DEGREES] on the right — so the turns are 15°, 5°, −5°, −15°, and adding a
 * lane re-spreads them. That fixes the circle's radius; its centre is then placed so the row's depth
 * span is centred on [BOARD_ROW_Z].
 *
 * Remembered **once**, not keyed on the converter: these hold the boards' live state, and the
 * `SpatialView`'s `initial` lambda — which runs once — builds the anchors from them. Keyed on the
 * converter, a new converter instance made a second list, and the panels then drew one board's
 * `look` while the handles resized another's, and state changes never reached the lane panels.
 */
@Composable
internal fun rememberBoardPlacements(walls: ContainerWalls): List<BoardPlacement> {
    val converter = LocalPhysicalLengthConverter.current
    return remember {
        fun meters(value: Dp) = converter.dpToLength(value, LengthUnit.Meters)

        // What stands in the row, in order. What sets Ideas apart is the composer under its heading
        // — a new note has to land below it — and the trash hanging under it.
        class Spec(val id: String, val headerBase: Dp, val footer: Dp, val squareComposer: Boolean)
        val handles = BOARD_HANDLE_GAP + BOARD_GRAB_TARGET_HEIGHT
        val specs =
            listOf(
                Spec(IDEAS_BOARD_ID, BOARD_HEADER_BAND, handles + TRASH_FOOTPRINT, squareComposer = true)
            ) + Lane.entries.map { Spec(it.boardId, BOARD_HEADER_BAND, handles, squareComposer = false) }

        // There is always more than one board (Ideas plus at least one lane), so the step is never
        // zero and the radius below is finite.
        val step = 2f * BOARD_ARC_DEGREES / (specs.size - 1)
        val angles = specs.indices.map { -BOARD_ARC_DEGREES + it * step }
        val radius =
            (meters(BOARD_WIDTH + BOARD_GAP) / (2 * sin(Math.toRadians(step / 2.0)))).toFloat()
        val depths = angles.map { -radius * cos(Math.toRadians(it.toDouble())).toFloat() }
        val arc =
            BoardArc(
                radius = radius,
                centreZ = meters(BOARD_ROW_Z) - (depths.min() + depths.max()) / 2,
                metersPerDp = meters(1.dp),
                bounds = walls,
            )

        val placements = specs.mapIndexed { i, spec ->
            BoardPlacement(
                id = spec.id,
                headerBase = meters(spec.headerBase),
                squareComposer = spec.squareComposer,
                footer = meters(spec.footer),
                default =
                    BoardLayout(
                        arcDegrees = angles[i],
                        y = meters(BOARD_ROW_Y),
                        width = BOARD_WIDTH,
                        height = BOARD_HEIGHT,
                        tint = BoardTint.Peach,
                    ),
                arc = arc,
            )
        }
        // The app's toolbar stands on the same arc, centred and just under the boards' grab bars,
        // so it slides along the arc and stops at walls and boards exactly as a board does. It
        // takes no notes and cannot be resized.
        val toolbar =
            BoardPlacement(
                id = APP_TOOLBAR_ID,
                headerBase = 0f,
                squareComposer = false,
                footer = meters(handles),
                default =
                    BoardLayout(
                        arcDegrees = 0f,
                        y = meters(BOARD_ROW_Y - BOARD_HEIGHT / 2 - handles - APP_TOOLBAR_GAP - APP_TOOLBAR_HEIGHT / 2),
                        width = APP_TOOLBAR_WIDTH,
                        height = APP_TOOLBAR_HEIGHT,
                        tint = BoardTint.Peach,
                    ),
                arc = arc,
                holdsNotes = false,
                resizable = false,
            )
        (placements + toolbar).also { arc.boards = it }
    }
}

/**
 * The placement declared under [id].
 *
 * Looked up rather than indexed, because the `id` is already the link between an `AttachmentPanel`
 * and its entity — reusing it here means reordering this list can never swap two boards.
 */
internal fun List<BoardPlacement>.board(id: String): BoardPlacement = first { it.id == id }

/**
 * A spot on this board's face, in the board's **own** frame — ready to be used directly as a note's
 * local position once it hangs from this board's anchor.
 *
 * Three things shape where a note may land, and all three are the same ones a *dragged* note obeys,
 * so a note that has just appeared and one that was just dropped are indistinguishable:
 *
 * - inset by half a note, so it lands whole on the board rather than half over an edge;
 * - clear of the heading's band at the top, so a note never covers the board's own title;
 * - lifted off the face by [STICKY_BOARD_LIFT], the same distance a dropped note sits at.
 *
 * The inset is clamped at zero so a board smaller than a note still yields its centre rather than an
 * inverted range. Uses the board's *current* size, so a resized board places notes on the face it
 * actually has.
 *
 * @param across 0 is the usable strip's left edge, 1 its right.
 * @param down 0 is just under the header band, 1 the bottom edge.
 */
internal fun BoardPlacement.spotOnFace(across: Float, down: Float): Vector3 {
    val insetX = (halfWidth - STICKY_SIZE_METERS / 2).coerceAtLeast(0f)
    val insetY = (halfHeight - STICKY_SIZE_METERS / 2).coerceAtLeast(0f)
    // The band comes off the top only, so the usable strip is off-centre: its ceiling drops by the
    // heading while its floor stays put.
    val top = (insetY - headerBand).coerceAtLeast(-insetY)
    return Vector3(
        x = across * 2f * insetX - insetX,
        y = top - down * (top + insetY),
        z = STICKY_BOARD_LIFT,
    )
}

/**
 * Stands an entity where its board belongs: the position, and the turn that aims it at the user.
 *
 * An `AttachmentPanel`'s entity is an ordinary entity, so rotating it rotates the 2D panel and
 * anything ever parented to it — which is what makes this the right place for the turn rather than
 * a `Modifier.rotate3D` on the Compose content.
 */
internal fun Entity.standAt(placement: BoardPlacement) {
    components[TransformComponent::class.java]
        ?.setPosition(placement.position)
        ?.setEulerAngles(EulerAngles(yaw = placement.yawDegrees))
}

/** Where the grab bar hangs, in the board's own frame: centred, just under the lower edge. */
internal fun BoardPlacement.grabBarPosition(): Vector3 =
    Vector3(
        0f,
        -(halfHeight + meters(BOARD_HANDLE_GAP) + meters(BOARD_GRAB_TARGET_HEIGHT) / 2),
        BOARD_HANDLE_LIFT,
    )

/**
 * Where the resize handle hangs, in the board's own frame: its top-left corner on the centre of the
 * board's rounded lower-right corner, so the arc [GlassResizeCorner] draws round that point runs
 * parallel to the board's own corner, just outside it.
 */
internal fun BoardPlacement.resizeCornerPosition(): Vector3 {
    val toArcCentre = meters(BOARD_CORNER_RADIUS)
    val half = meters(BOARD_RESIZE_HIT_SIZE) / 2
    return Vector3(halfWidth - toArcCentre + half, -(halfHeight - toArcCentre + half), BOARD_HANDLE_LIFT)
}

// ---------------------------------------------------------------------------------------------
// Anchors — the board a note actually hangs from
// ---------------------------------------------------------------------------------------------

/**
 * A board's invisible twin inside the sticky root: same place, same turn, no face.
 *
 * **Why notes do not simply hang from the board's own panel entity.** The drag gesture is filtered
 * to one subtree — `TargetEntity.hit(root)` — so an entity outside it is invisible to the gesture.
 * Parenting a note to the `AttachmentPanel`'s entity would take it out of that subtree, and the
 * drag would die at the exact moment the note stuck to the board.
 *
 * An anchor keeps everything under `root`: a note moves between `root` (loose in the volume) and an
 * anchor (stuck to a board), and stays grabbable either way. It carries no mesh, no panel and no
 * scale — only the board's position and turn — so a note parented to it inherits the board's
 * orientation and nothing else. The board's two handles hang from it too, for the same reason: they
 * are dragged by that same gesture (see `BoardHandles.kt`).
 *
 * The board's own panel entity, [panel], stays *outside* the root — inside, the gesture would match
 * every ray landing on the board and swallow its taps. So moving a board means moving both, which
 * is what [applyPose] does.
 */
internal class BoardAnchor(val placement: BoardPlacement, val entity: Entity, val panel: Entity?) {
    var grabBar: Entity? = null
    var resizeCorner: Entity? = null

    /**
     * Who is moving this board right now, if anyone: the spatial drag or a handle's own panel. The
     * first to start a drag owns it until it ends, and the other ignores it — so a pinch delivered
     * to both never moves the board twice. See [HandleDrags].
     */
    var dragOwner: HandleDragOwner? = null

    /**
     * A handle held still while its own panel drags the board — see `handlePanelDrag`. [applyPose]
     * leaves it where it is until it is put back.
     */
    var heldHandle: Entity? = null

    /** The handles' stand-ins, shown in their place while they are held — see `BoardHandles.kt`. */
    var grabBarStand: Entity? = null
    var resizeCornerStand: Entity? = null

    /** The options panel while it is open, a child of [panel] — see `BoardOptions.kt`. */
    var options: Entity? = null

    /** The options row's height, in meters, set with [options]. */
    var optionsHeight = 0f

    /**
     * Writes the board's current place and size onto the anchor, its panel and its handles.
     *
     * The panel is scaled by how far the live size has run from the size it was built at: 1 at
     * rest, a stretch while a resize is under way. `BoardSurface` calls this again once the
     * rebuilt panel is on, which brings the stretch back to 1.
     */
    fun applyPose() {
        entity.standAt(placement)
        panel?.standAt(placement)
        val built = placement.look.panel.value
        panel
            ?.components
            ?.get(TransformComponent::class.java)
            ?.setScaleVector(
                Vector3(
                    placement.look.width.value / built.width,
                    placement.look.height.value / built.height,
                    1f,
                )
            )
        grabBar
            ?.takeIf { it !== heldHandle }
            ?.components
            ?.get(TransformComponent::class.java)
            ?.setPosition(placement.grabBarPosition())
        resizeCorner
            ?.takeIf { it !== heldHandle }
            ?.components
            ?.get(TransformComponent::class.java)
            ?.setPosition(placement.resizeCornerPosition())
        grabBarStand?.components?.get(TransformComponent::class.java)?.setPosition(placement.grabBarPosition())
        resizeCornerStand
            ?.components
            ?.get(TransformComponent::class.java)
            ?.setPosition(placement.resizeCornerPosition())
        options
            ?.components
            ?.get(TransformComponent::class.java)
            ?.setPosition(placement.optionsPosition(optionsHeight))
    }
}

/**
 * Builds this board's anchor under [root], beside its [panel] entity. Call once, from the
 * `SpatialView`'s `initial` lambda.
 */
internal fun BoardPlacement.createAnchor(root: Entity, panel: Entity?): BoardAnchor {
    val entity = Entity().apply { setName("$BOARD_ANCHOR_PREFIX$id") }
    root.addChild(entity)
    return BoardAnchor(placement = this, entity = entity, panel = panel).apply { applyPose() }
}

/**
 * Everything the drag needs to know about the sticky side of the scene, in one object.
 *
 * One piece of state rather than three, so filling it in from `initial` costs [HomeVolume] a single
 * recomposition — which matters, because each one rebuilds the `SpatialView`'s `attachments` lambda
 * and calls `setContent` on every panel.
 */
internal class StickyWorld(val root: Entity, val boards: List<BoardAnchor>, val trash: TrashTarget?) {
    /**
     * Brings a board's entities up to date with its placement — after a slide, a resize, a reset or
     * a loaded layout — and the trash with it when it is the board the trash hangs under.
     */
    fun refresh(anchor: BoardAnchor) {
        anchor.applyPose()
        if (trash?.board === anchor) trash.follow(root)
    }

    /**
     * Pulls back onto a resized board every note its new edges have left outside, or its heading
     * has come down onto — see
     * [BoardPlacement.pullInside]. Notes are positioned in the anchor's own frame, which a resize
     * does not move, so this only ever touches a note the face has shrunk away from.
     *
     * A note brought back does not land on another one: it goes to the free spot nearest where it
     * would have landed ([BoardPlacement.freeSpotNear]), with every other note on the board — those
     * just moved included — counted as taken.
     *
     * The note is not set down there but **eased** there — an [EasePositionComponent], the same move
     * aligning makes — and from then on its *destination* is what counts as where it is
     * ([settledPosition]): for the next frame's check, for the other notes' free spots, and for what
     * is saved.
     *
     * Called on every frame of a resize, so a shrinking edge pushes the notes in ahead of it. Saving
     * them is the caller's job, once the resize ends — see [notesOn].
     */
    fun keepNotesOn(anchor: BoardAnchor) {
        val notes = notesOn(anchor)
        val positions =
            notes
                .mapNotNull { note -> note.settledPosition()?.let { note to it } }
                .toMap()
                .toMutableMap()
        positions.keys.toList().forEach { note ->
            val here = positions.getValue(note)
            val landing = anchor.placement.pullInside(here) ?: return@forEach
            val others = positions.filterKeys { it != note }.values
            val spot = anchor.placement.freeSpotNear(landing, others)
            note.components.set(EasePositionComponent().apply { target = spot })
            positions[note] = spot
        }
    }

    /**
     * Where a note is, or — while it is being eased somewhere — where it is going: the place to read
     * and to save, since the easing will put it there.
     */
    fun Entity.settledPosition(): Vector3? =
        components[EasePositionComponent::class.java]?.target
            ?: components[TransformComponent::class.java]?.position

    /**
     * The first free spot on this board for a new note: nearest its top-left, in the strip a note
     * may land in ([spotOnFace]), clear of every note on it ([freeSpotNear]). [alsoTaken] adds
     * notes that belong here but whose entity has not loaded yet — a note stuck a moment ago.
     */
    fun firstFreeSpot(anchor: BoardAnchor, alsoTaken: Collection<Vector3> = emptyList()): Vector3 {
        val taken = notesOn(anchor).mapNotNull { it.settledPosition() } + alsoTaken
        val placement = anchor.placement
        return placement.freeSpotNear(placement.spotOnFace(across = 0f, down = 0f), taken)
    }

    /**
     * Where [note], let go at [at] on [anchor]'s board (in the anchor's frame), comes to rest: the
     * same spot, settled back down from [STICKY_CARRY_LIFT] — onto the face at [STICKY_BOARD_LIFT],
     * or, if it overlaps notes already there, one [STICKY_STACK_STEP] above the highest of them, so
     * the note dropped last lies on top and no two overlapping notes share a plane (they would
     * z-fight). Capped at [STICKY_STACK_LEVELS] steps.
     */
    fun restingSpot(anchor: BoardAnchor, note: Entity, at: Vector3): Vector3 {
        val reach = STICKY_SIZE_METERS * STICKY_OVERLAP_REACH
        val highest =
            notesOn(anchor)
                .filter { it.id != note.id }
                .mapNotNull { it.settledPosition() }
                .filter { abs(it.x - at.x) < reach && abs(it.y - at.y) < reach }
                .maxOfOrNull { it.z }
        val top = STICKY_BOARD_LIFT + STICKY_STACK_STEP * STICKY_STACK_LEVELS
        val z = if (highest == null) STICKY_BOARD_LIFT else (highest + STICKY_STACK_STEP).coerceAtMost(top)
        return Vector3(at.x, at.y, z)
    }

    /** The notes stuck to this board — its anchor's children that are notes, not its handles. */
    fun notesOn(anchor: BoardAnchor): List<Entity> =
        anchor.entity.getChildren().filter { it.isStickyNote() }
}

/** The anchor built for the board declared under [id] — the same `id` [board] looks up. */
internal fun StickyWorld.anchor(id: String): BoardAnchor? =
    boards.firstOrNull { it.placement.id == id }

/** The board this note currently hangs from, or null while it is loose in the volume. */
internal fun StickyWorld.boardOf(note: Entity): BoardAnchor? {
    val parent = note.getParent() ?: return null
    return boards.firstOrNull { it.entity.id == parent.id }
}

/*
 * Taking a note and keeping one test the same face, at different depths.
 *
 * A note is on a board while its centre is over the face, give or take [BOARD_TAKE_MARGIN_METERS]
 * ([isOverFace]) — slide it off past that and the board lets it go, whether or not another board
 * takes it. Depth is where the two differ: a note has to come close to the plane to be taken
 * ([BOARD_TAKE_DEPTH_METERS]) but may drift further before it is let go
 * ([BOARD_KEEP_DEPTH_METERS]), so a hand that wobbles in depth does not make it spring loose.
 */

/**
 * Has a note arrived over this board's face? This is what makes a board take a note off another
 * board, or off nothing.
 *
 * The point is converted into the anchor's own frame first, so "over the face" and "near the plane"
 * are read in the board's own axes — no special-casing of each board's own turn.
 */
internal fun BoardAnchor.takes(pointInRoot: Vector3, root: Entity): Boolean {
    val local = root.convertPositionTo(pointInRoot, entity)
    return placement.holdsNotes && placement.isOverFace(local) && abs(local.z) <= BOARD_TAKE_DEPTH_METERS
}

/**
 * Is a note centred here, in the board's own frame, over its face? The face plus
 * [BOARD_TAKE_MARGIN_METERS] all round — what "on the board" means, both for [takes] and for
 * keeping notes on a resized board ([pullInside]).
 */
internal fun BoardPlacement.isOverFace(local: Vector3): Boolean =
    abs(local.x) <= halfWidth + BOARD_TAKE_MARGIN_METERS &&
        abs(local.y) <= halfHeight + BOARD_TAKE_MARGIN_METERS

/**
 * The spot nearest [wanted] where a note lands whole on this board's open face — the strip
 * [spotOnFace] uses — without overlapping any note centred at one of [taken]. All in the board's
 * own frame.
 *
 * Searched over a fine grid of the strip ([STICKY_FREE_SPOT_STEP]), nearest first. If the board is so
 * full that no spot is free, [wanted] is returned as it is: overlapping is better than leaving the
 * board.
 */
internal fun BoardPlacement.freeSpotNear(wanted: Vector3, taken: Collection<Vector3>): Vector3 {
    val clearance = STICKY_SIZE_METERS + STICKY_FREE_SPOT_GAP
    fun isFree(x: Float, y: Float) =
        taken.none { abs(it.x - x) < clearance && abs(it.y - y) < clearance }
    if (isFree(wanted.x, wanted.y)) return wanted

    val insetX = (halfWidth - STICKY_SIZE_METERS / 2).coerceAtLeast(0f)
    val insetY = (halfHeight - STICKY_SIZE_METERS / 2).coerceAtLeast(0f)
    val top = (insetY - headerBand).coerceAtLeast(-insetY)
    var best: Vector3? = null
    var bestDistance = Float.MAX_VALUE
    var x = -insetX
    while (x <= insetX + 1e-4f) {
        var y = -insetY
        while (y <= top + 1e-4f) {
            val distance = (x - wanted.x) * (x - wanted.x) + (y - wanted.y) * (y - wanted.y)
            if (distance < bestDistance && isFree(x, y)) {
                best = Vector3(x, y, wanted.z)
                bestDistance = distance
            }
            y += STICKY_FREE_SPOT_STEP
        }
        x += STICKY_FREE_SPOT_STEP
    }
    return best ?: wanted
}

/**
 * Where a note centred at [local] has to go to be back on this board's open face, or null if it
 * is already there: over the face ([isOverFace]) and not over the heading.
 *
 * Two ways to be off, both caused by a resize — which shrinks a board about its centre, so its top
 * edge, and the heading with it, comes down onto notes that were clear of it:
 * - **off the face**: brought all the way on, whole, inset by half a note;
 * - **over the heading** (the band [headerBand] takes, on Ideas the composer too): brought down
 *   just clear of it.
 *
 * The same rules a new note lands by ([spotOnFace]). Only the axis that is off moves; depth is left
 * alone.
 */
internal fun BoardPlacement.pullInside(local: Vector3): Vector3? {
    val insetX = (halfWidth - STICKY_SIZE_METERS / 2).coerceAtLeast(0f)
    val insetY = (halfHeight - STICKY_SIZE_METERS / 2).coerceAtLeast(0f)
    // The highest a note's centre may sit with the note whole below the heading.
    val top = (insetY - headerBand).coerceAtLeast(-insetY)
    val offAcross = abs(local.x) > halfWidth + BOARD_TAKE_MARGIN_METERS
    val offDown = abs(local.y) > halfHeight + BOARD_TAKE_MARGIN_METERS
    val overHeading = local.y > top + HEADING_TOLERANCE_METERS
    if (!offAcross && !offDown && !overHeading) return null
    val x = if (offAcross) local.x.coerceIn(-insetX, insetX) else local.x
    val y = if (offDown || overHeading) local.y.coerceIn(-insetY, top) else local.y
    return Vector3(x, y, local.z)
}

/**
 * Does the board that already holds this note still keep it? While the note is over its face (the
 * same 2cm margin [takes] uses) and has not been pulled too far off its plane.
 */
internal fun BoardAnchor.keeps(pointInRoot: Vector3, root: Entity): Boolean {
    val local = root.convertPositionTo(pointInRoot, entity)
    return placement.isOverFace(local) && abs(local.z) <= BOARD_KEEP_DEPTH_METERS
}

internal const val IDEAS_BOARD_ID = "ideas_board"

/** The app's toolbar: on the arc like a board (see [rememberBoardPlacements]), but holding no notes. */
internal const val APP_TOOLBAR_ID = "app_toolbar"


/** Anchors are named so nothing mistakes one for a note — see `stickyNote()` in `StickyDrag.kt`. */
private const val BOARD_ANCHOR_PREFIX = "board_anchor_"

/** The finest step [freeSpotNear] searches a board's face at, in meters — a quarter of a note. */
private const val STICKY_FREE_SPOT_STEP = STICKY_SIZE_METERS / 4

/** The space [freeSpotNear] keeps between a note it places and its neighbours, in meters. */
private const val STICKY_FREE_SPOT_GAP = 0.01f

/**
 * How far into the heading's band a note may reach before a resize moves it — a sliver, so a note
 * sitting right at the band's edge is not nudged for nothing.
 */
private const val HEADING_TOLERANCE_METERS = 0.002f

/** How far past a board's edge a note may arrive and still be taken by it. */
private const val BOARD_TAKE_MARGIN_METERS = 0.02f

/**
 * How near a board's plane a note has to arrive to be taken, and how far it may drift before the
 * board lets it go. These two are the tuning knobs.
 *
 * [BOARD_TAKE_DEPTH_METERS] decides how hard a note is to stick at all. New notes land about 0.30m
 * in front of a board, so 0.20m means pushing one roughly 0.10m back before it snaps flat —
 * deliberate, but not a fight. If notes grab boards they were only being carried past, lower it; if
 * pushing one at a board never sticks it, raise it.
 *
 * [BOARD_KEEP_DEPTH_METERS] is how far a note may be pulled off the plane before the board lets it
 * go — see [keeps]. It has to stay comfortably above the take depth, or a note will let go the
 * instant the hand wobbles.
 */
private const val BOARD_TAKE_DEPTH_METERS = 0.20f
private const val BOARD_KEEP_DEPTH_METERS = 0.35f

/**
 * How far the outermost boards are turned in the default layout, in degrees. The boards between them
 * take evenly spread angles — with four boards that is 15°, 5°, −5°, −15° — and this, with
 * [BOARD_WIDTH] and [BOARD_GAP], also sets the radius of the arc every board slides along.
 */
private const val BOARD_ARC_DEGREES = 15f

/**
 * The default row's height and depth.
 *
 * At 806dp a board reaches 403dp either side of this axis, so 100dp puts its lower edge at −303dp and
 * its upper edge at 503dp. That leaves room under a container half-height of 700dp or more for a board's
 * options row above it (~100dp, ~168dp on Ideas with its reset card — see `BoardOptions.kt`), and
 * room below for the handles and, under Ideas, the trash.
 *
 * The depth is the middle of the row's depth span, not any one board's centre: on the arc, the
 * boards' centres run from about −265dp (the two middle lanes) to about −175dp (its two ends), well
 * inside a container half-depth of 450dp or more.
 */
private val BOARD_ROW_Y = 100.dp
private val BOARD_ROW_Z = (-220).dp

/**
 * The smallest a board may be resized to. The height floor is per board — its header band plus
 * [BOARD_MIN_OPEN_FACE] on a lane, so every board keeps
 * room for a couple of notes.
 */
private val BOARD_MIN_WIDTH = 320.dp
private val BOARD_MIN_OPEN_FACE = 160.dp

/**
 * How far a board's options row stands in front of the board's plane: barely, above the board; and
 * well clear of the heading's button (a card's depth) when the ceiling brings it down over it.
 */
private const val BOARD_OPTIONS_LIFT = 0.004f
private const val BOARD_OPTIONS_OVERLAP_LIFT = 0.025f

/**
 * The least space a resize or a slide leaves between a board and its neighbour — enough for the
 * resize arc, which hangs just outside a board's corner, not to land on the next board's face.
 */
private val BOARD_NEIGHBOUR_GAP = 12.dp

/** How far [BoardPlacement.clearOfNeighbours] moves the toolbar per try. */
private val CLEAR_STEP = 10.dp

/** How far the handles stand in front of the board's plane, so they never z-fight with its glass. */
private const val BOARD_HANDLE_LIFT = 0.004f
