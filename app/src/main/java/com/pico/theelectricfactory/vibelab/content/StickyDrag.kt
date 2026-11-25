package com.pico.theelectricfactory.vibelab.content

import android.content.Context
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.HoverEffectComponent
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.foundation.gesture.SpatialDragValue
import com.pico.spatial.ui.foundation.gesture.TargetEntity
import com.pico.spatial.ui.foundation.gesture.detectSpatialDragGesture

/**
 * Pinch-and-drag a sticky note, and let it change what it belongs to on the way.
 *
 * A note is either **loose** in the volume or riding one of the boards, and dragging is what moves
 * it between the two. Drag a loose note over a board and it flattens onto the board's plane and
 * takes its turn; carry it to the other board and it lands there, re-aimed; pull it clear of the
 * plane and it comes loose and stands up again. Belonging is not a flag anywhere — it is literally
 * which entity the note is parented to, which is why the turn comes for free (see
 * [STICKY_ON_BOARD_ROTATION]).
 *
 * A note belongs to a board while its centre is over the board's face, give or take 2cm. Slide it
 * off past that and it comes loose and stands up again — or lands on the next board, if it is over
 * that one's face. See [takes] and [keeps].
 *
 * One detector serves every note: [TargetEntity.hit] narrows events to the sticky root's subtree,
 * and `targetEntity` on each drag says which note was grabbed. Setting a target is not optional —
 * with `null` the detector matches everything and starts swallowing the panels' own taps. The board
 * anchors live *inside* that subtree for exactly this reason; see [BoardAnchor].
 *
 * Keep this in a `pointerInput` of its own. Gestures declared in the same block share one event
 * stream, and whichever consumes an event first stops the others from seeing it.
 *
 * Everything here writes entity transforms directly from the gesture callback — no Compose state in
 * the loop, so a note follows the hand without a recomposition. The one thing this does *not* do is
 * animate: turning a note takes several frames, and per-frame work belongs in an ECS system, so the
 * gesture only writes down where the note should end up and [StickyTurnSystem] walks it there.
 *
 * @param metersPerPixel drag deltas arrive in the view's pixels; a transform is in meters.
 * @param notes carries the notes — the same [NoteDragger] the notes' labels use, see there.
 *
 * **A note let go over no board goes back** to where this drag picked it up, eased there by
 * [EasePositionSystem] — see [sendHome]. Only a board or the trash can take a note now.
 *
 * The trash ([StickyWorld.trash]) is shown once a note starts moving — not for a board's handle —
 * swells while the note is over it, and is hidden when the drag ends. Only
 * a drag that **ends** over it deletes — a cancelled one never does, since the user did not let go,
 * and for the same reason a cancelled drag makes no stick sound.
 *
 * **The same detector moves and resizes the boards.** A board's grab bar and resize corner hang from
 * its anchor, inside the root's subtree, so a drag that lands on one arrives here too; [handleOf]
 * tells them from notes by name, and the board slides or resizes instead (see
 * [BoardPlacement.slideBy] and [BoardPlacement.resizeBy]). Like a note, a board is only saved when
 * the drag ends — through [onBoardChanged].
 *
 * @param onBoardChanged called when a drag of a board's handle ends or is cancelled, to save the
 *   layout.
 * @param onAnyDragStart called when any drag starts, note or handle — it closes the boards' options.
 */
internal fun Modifier.stickyDragGesture(
    world: StickyWorld?,
    context: Context,
    metersPerPixel: Float,
    notes: NoteDragger?,
    store: StickyStore,
    onBoardChanged: () -> Unit,
    onAnyDragStart: () -> Unit,
): Modifier =
    pointerInput(world, metersPerPixel, notes, store, onBoardChanged, onAnyDragStart) {
        val sticky = world ?: return@pointerInput
        val dragger = notes ?: return@pointerInput
        val root = sticky.root

        // A board's handle was let go: the board already stands where the drag left it. After a
        // resize its panel is rebuilt at the new size — a panel cannot be resized in place, so it
        // was only stretched while the drag ran.
        val handleDrags = HandleDrags(sticky, store, onBoardChanged)
        val endHandle: (SpatialDragValue) -> Boolean = { drag ->
            val handle = drag.targetEntity?.let { sticky.handleOf(it) }
            // Only the owner finishes a board's drag — the handle's panel may have had this one.
            if (handle != null && handle.board.dragOwner == HandleDragOwner.Spatial) {
                handleDrags.end(handle.board, handle.resizes)
                handle.board.dragOwner = null
            }
            handle != null
        }

        detectSpatialDragGesture(
            context = context,
            targetedToEntity = TargetEntity.hit(root),
            onDragStart = { _, _ ->
                // A drag of ours that never heard its end must not hold the next one up.
                dragger.end(NoteDragOwner.Spatial, cancelled = true)
                onAnyDragStart()
            },
            onDragEnd = { drag ->
                if (!endHandle(drag)) dragger.end(NoteDragOwner.Spatial, cancelled = false)
            },
            onDragCancel = { drag ->
                if (!endHandle(drag)) dragger.end(NoteDragOwner.Spatial, cancelled = true)
            },
        ) { drag ->
            // The view's +Y points down and the world's points up, so that one axis flips; X and Z
            // agree and pass straight through. The root's transform is identity, which is what makes
            // its frame line up with the view's axes.
            val delta =
                Vector3(
                    drag.dragAmount.x * metersPerPixel,
                    -drag.dragAmount.y * metersPerPixel,
                    drag.dragAmount.z * metersPerPixel,
                )

            // A board's handle rather than a note: slide or resize the board instead.
            drag.targetEntity?.let { sticky.handleOf(it) }?.let { handle ->
                // The handle's own panel got this pinch first (gaze-pinch does that): it owns it.
                if (handle.board.dragOwner == HandleDragOwner.Panel) return@detectSpatialDragGesture
                handle.board.dragOwner = HandleDragOwner.Spatial
                handleDrags.move(handle.board, handle.resizes, delta)
                return@detectSpatialDragGesture
            }

            val note = drag.targetEntity?.stickyNote() ?: return@detectSpatialDragGesture
            // The note's own label may have this pinch (gaze-pinch on its text): then it is theirs.
            if (!dragger.claim(note, NoteDragOwner.Spatial)) return@detectSpatialDragGesture
            dragger.move(delta)
        }
    }

/** Who is carrying a note: the spatial drag (a ray on its collider) or its own label's panel. */
internal enum class NoteDragOwner {
    Spatial,
    Panel,
}

/**
 * Carrying a sticky note, written once for the two ways a drag can arrive.
 *
 * **Why two ways.** A controller's ray lands on the note's collider and reaches the spatial drag
 * ([stickyDragGesture]). Under **gaze-pinch**, a pinch on the note's text lands on its label — a 2D
 * panel covering most of its face — and the system hands it to that panel as ordinary 2D input,
 * with no entity at all, so the spatial drag never hears of it.
 * So the label drags the note too ([noteLabelInput]). Whichever claims a note first owns that drag
 * until it ends; the other is ignored, so a pinch delivered to both moves it once.
 *
 * What a drag does, step by step, is unchanged from when it lived in the spatial gesture alone:
 * [move] for every movement, [end] when it is let go.
 *
 * Everything here writes entity transforms directly — no Compose state in the loop, so a note
 * follows the hand without a recomposition. Turning is eased by [StickyTurnSystem]; position is not.
 *
 * @param walls the container's walls, as measured — the one bound every note has, on a board or
 *   not, so that none is ever dragged out through a wall and clipped away.
 * @param store where a note's new home is written **once, when it is let go** — never per frame.
 * @param onTrashed called with a note's id when it is let go over the trash. The note is already
 *   shrinking and no longer grabbable by then; forgetting it is the caller's job.
 * @param stickSound played from the note when it is let go on a board.
 * @param returnSound played from where a note let go over no board flies back to.
 */
internal class NoteDragger(
    private val world: StickyWorld,
    private val store: StickyStore,
    private val walls: ContainerWalls,
    private val wallClearance: Float,
    private val onTrashed: (Int) -> Unit,
    private val stickSound: SpatialSound,
    private val returnSound: SpatialSound,
) {
    private val root = world.root
    private val trash = world.trash

    /** The note being carried, and who is carrying it. */
    private var note: Entity? = null
    private var owner: NoteDragOwner? = null

    /** Whether the note is over the trash right now — only a change is passed on to the trash. */
    private var overTrash = false

    /** Where the note was picked up from — where it goes back to if let go over no board. */
    private var home: StickyHome? = null

    /**
     * Claims [target]'s drag for [by]. True if [by] now carries it — newly, or already did; false
     * if the other source carries it, or another note is being carried.
     *
     * A new claim is the pick-up: the trash is shown, the note's home is remembered, and any return
     * still easing it there is stopped — the hand has it now. A note caught on its way home counts
     * as already there: its home is where it was headed, not the mid-flight point.
     */
    fun claim(target: Entity, by: NoteDragOwner): Boolean {
        note?.let { current -> return current.id == target.id && owner == by }
        val transform = target.components[TransformComponent::class.java] ?: return false
        val parent = target.getParent() ?: return false
        note = target
        owner = by
        overTrash = false
        trash?.show()
        val headed = target.components[EasePositionComponent::class.java]?.target
        home = StickyHome(parent, headed ?: transform.position)
        target.components.remove(EasePositionComponent::class.java)
        return true
    }

    /** Moves the carried note by [delta], a hand movement in the root's frame. */
    fun move(delta: Vector3) {
        val note = note ?: return
        val transform = note.components[TransformComponent::class.java] ?: return
        val parent = note.getParent() ?: return

        // Step 1 — where the note is now, in the root's space. Its own transform is local to
        // whatever it currently hangs from, and that may be a turned board, so everything has to be
        // brought into one shared frame before the delta can be added.
        val here =
            if (parent.id == root.id) transform.position
            else parent.convertPositionTo(transform.position, root)

        // Step 2 — apply the movement. The clamp is the container's walls, read every frame (they
        // are measured, and can change under a running app), and applies to every note, on a board
        // or not: it is the volume that decides how far a note can go before it is clipped away.
        val limits =
            Vector3(walls.x - wallClearance, walls.y - wallClearance, walls.z - wallClearance)
        val moved =
            Vector3(
                (here.x + delta.x).coerceIn(-limits.x, limits.x),
                (here.y + delta.y).coerceIn(-limits.y, limits.y),
                (here.z + delta.z).coerceIn(-limits.z, limits.z),
            )

        // Over the trash? Only a change is written, so the trash's scale target is set once per
        // crossing rather than every frame.
        val over = trash?.catches(moved, root) == true
        if (over != overTrash) {
            overTrash = over
            trash?.hover(over)
        }

        // Step 3 — who owns it there? A board the note has arrived over wins, which is what
        // "carried to the other board" means; only when none has does the board already holding it
        // get to keep it. In this order on purpose: a note slid off board A and over board B
        // satisfies both `A.keeps` and `B.takes`, and B has to win.
        val holder = world.boardOf(note)
        val arrivedOver =
            world.boards.firstOrNull { it.entity.id != holder?.entity?.id && it.takes(moved, root) }
        val target = arrivedOver ?: holder?.takeIf { it.keeps(moved, root) }

        // Step 4 — hand it over. The note's rotation is local to its parent, so re-parenting it
        // alone would swing it into the board's turn between one frame and the next. So its current
        // orientation is carried across, expressed in the new parent's frame, and only the target
        // moves; [StickyTurnSystem] eases it the rest of the way.
        val newParent = target?.entity ?: root
        if (parent.id != newParent.id) {
            val carried = parent.convertRotationTo(transform.quaternion, newParent)
            note.setParent(newParent)
            transform.setQuaternion(carried)
        }
        // The note's own slant rides on top of the base rotation, so it survives every hand-over.
        note.components[StickyTurnComponent::class.java]?.let { turn ->
            val base = if (target == null) STICKY_FREE_ROTATION else STICKY_ON_BOARD_ROTATION
            turn.target = base * turn.tilt
        }

        // Step 5 — place it. Never eased: it follows the hand. Rewritten from scratch either way,
        // so whether `setParent` preserves world position never matters.
        if (target == null) {
            transform.setPosition(moved)
        } else {
            // Flattened onto the board's plane: Z is pinned to the lift, X and Y pass through
            // untouched. Not clamped to the face — a note carried past the edge is simply let go on
            // the next frame, when [keeps] no longer holds. Carried, it rides [STICKY_CARRY_LIFT]
            // higher, in front of every note resting there; it settles back when let go ([end]).
            val local = root.convertPositionTo(moved, target.entity)
            transform.setPosition(Vector3(local.x, local.y, STICKY_BOARD_LIFT + STICKY_CARRY_LIFT))
        }
    }

    /**
     * [by]'s drag is over — let go, or [cancelled] (the user did not let go: no deletion, no stick
     * sound). Does nothing unless [by] carries a note.
     *
     * Let go over the trash, the note is made ungrabbable and shrinks away, and [onTrashed] forgets
     * it. Let go over no board, it goes back to where it was picked up ([sendHome]), and that is
     * what is saved. Otherwise it stays where it was left, saved there, with the stick sound.
     */
    fun end(by: NoteDragOwner, cancelled: Boolean) {
        val note = note ?: return
        if (owner != by) return
        val start = home
        val wasOverTrash = overTrash
        this.note = null
        owner = null
        home = null
        overTrash = false
        trash?.hide()
        val id = note.stickyId() ?: return

        if (wasOverTrash && !cancelled) {
            // Out of reach before it starts to shrink, so it cannot be grabbed on its way out.
            note.components.remove(InteractableComponent::class.java)
            note.components.remove(CollisionComponent::class.java)
            note.components.remove(HoverEffectComponent::class.java)
            val scale = note.components[TransformComponent::class.java]?.scaleVector?.x ?: 1f
            note.components.set(
                EaseScaleComponent().apply {
                    unit = scale
                    target = 0f
                }
            )
            onTrashed(id)
            return
        }
        if (start != null && world.boardOf(note) == null) {
            world.sendHome(note, start)
            store.updateSticky(id, world.boardIdOf(start), start.position)
            // Heard from where it lands; the source hangs from the root, so bring the spot there.
            if (!cancelled) {
                returnSound.playAt(
                    if (start.parent.id == root.id) start.position
                    else start.parent.convertPositionTo(start.position, root)
                )
            }
            return
        }
        // The drag has already written the note's final parent and place; on a board it is still
        // riding the carry lift, so it settles back down — onto the face, or onto the notes it was
        // dropped over ([StickyWorld.restingSpot]) — eased there. Where it settles is what is saved.
        val transform = note.components[TransformComponent::class.java] ?: return
        val board = world.boardOf(note)
        val rest = board?.let { world.restingSpot(it, note, transform.position) } ?: transform.position
        if (board != null) note.components.set(EasePositionComponent().apply { target = rest })
        store.updateSticky(id, board?.placement?.id, rest)
        if (!cancelled) {
            val parent = note.getParent() ?: return
            val local = transform.position
            stickSound.playAt(if (parent.id == root.id) local else parent.convertPositionTo(local, root))
        }
    }
}

/**
 * The note this entity belongs to.
 *
 * A ray lands on whatever it actually hit — a mesh buried in the model, or the panel carrying the
 * text — but the thing that moves is the note. Walking up to "whose parent is the root" stopped
 * working once notes could hang from a board instead, so this matches on the name the note was
 * given when it was created.
 *
 * The label check is not optional: a label is named `sticky_label_3`, which also starts with the
 * note prefix, and it sits *below* the note in the tree — so without the second test a ray landing
 * on the text would move the label out from under its own note.
 */
internal fun Entity.stickyNote(): Entity? {
    var node: Entity? = this
    while (node != null) {
        if (node.isStickyNote()) return node
        node = node.getParent()
    }
    return null
}

/** The [StickyNote.id] a note entity was created with — it is in the name, see [stickyNote]. */
internal fun Entity.stickyId(): Int? = getName().removePrefix(STICKY_ENTITY_PREFIX).toIntOrNull()
