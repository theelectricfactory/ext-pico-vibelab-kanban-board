package com.pico.theelectricfactory.vibelab.content

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.platform.LengthUnit
import com.pico.spatial.ui.platform.LocalPhysicalLengthConverter
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
// Aliased: `System` on its own would be java.lang.System, which Kotlin imports into every file.
import com.pico.spatial.core.ecs.System as EcsSystem

/**
 * The app's root 3D content: the authored scene, and four boards of one size bent into an arc
 * around the user — Ideas, where notes are written, then one board per kanban lane.
 *
 * The panel pattern: `attachments` declares each panel with an `id`, `initial` looks the same `id`
 * back up as an entity, places it, and adds it to the scene. The `id` is the only link between the
 * two lambdas. Positions are in **meters**, and an [AttachmentPanel] declared without a `size` wraps
 * its content, so a panel's real size comes from Compose. The boards are the exception: they are
 * fixed-size surfaces, so [GlassBoard] sets their height as well as their width.
 *
 * The composer — the text field and "Stick it!" — lives on the Ideas board itself, under its
 * heading, so a new note appears on the open part of the same face it was written on.
 *
 * The scene comes from the packed Spatial Editor bundle — see [loadEditorScene].
 *
 * State lives here and the panels stay stateless — add more `AttachmentPanel`s (or 3D entities via
 * `content.addEntity`) alongside the existing ones as the app grows.
 */
@Composable
fun HomeVolume() {
    var draft by remember { mutableStateOf("") }
    // The colour picked on the Ideas board. Each new note is stamped with it — see [StickyColor].
    var stickyColor by remember { mutableStateOf(StickyColor.Yellow) }
    // Whether the composer's square is for writing or drawing, and what has been drawn on it. Read
    // only inside the Ideas panel — through these holders — like the draft.
    var composerMode by remember { mutableStateOf(ComposerMode.Write) }
    val drawing = remember { mutableStateListOf<InkStroke>() }

    // The notes, and the scene they hang in. The store is what outlives the session: it mints ids
    // (never reused, even across restarts — see [StickyNote]) and saves every note as it is stuck
    // and every time one is let go.
    val stickies = remember { mutableStateListOf<StickyNote>() }
    var stickyWorld by remember { mutableStateOf<StickyWorld?>(null) }
    // What the introduction hangs from, in front of the boards — see [IntroPanel].
    var introHolder by remember { mutableStateOf<Entity?>(null) }
    val context = LocalContext.current
    val store = remember { StickyStore(context.applicationContext) }
    DisposableEffect(store) { onDispose { store.close() } }

    // Placements are authored in dp but a transform is in meters, so everything is converted once.
    val converter = LocalPhysicalLengthConverter.current
    val sceneY = converter.dpToLength(SCENE_Y, LengthUnit.Meters)
    val sceneZ = converter.dpToLength(SCENE_Z, LengthUnit.Meters)
    val introPosition =
        Vector3(
            0f,
            converter.dpToLength(INTRO_Y, LengthUnit.Meters),
            converter.dpToLength(INTRO_Z, LengthUnit.Meters),
        )

    // Where the boards stand and how big their faces are, in meters. One list feeds the panels
    // here and, later, anything that needs to know where a board's surface is. The user can move,
    // resize and tint each board, so these are live: see [BoardPlacement].
    // The container's walls: declared in the manifest, then measured from the SpatialView's own
    // size once it is laid out — the system does not always give a volume the size it asked for.
    val walls = rememberContainerWalls()
    val boards = rememberBoardPlacements(walls)

    // The boards' layout outlives the session too. Applied over the defaults once it is read; if the
    // scene already exists by then, its entities are brought up to date in the same pass.
    val boardStore = remember { BoardStore(context.applicationContext) }
    DisposableEffect(boardStore) { onDispose { boardStore.close() } }
    LaunchedEffect(boardStore) {
        val saved = boardStore.load()
        boards.forEach { board -> saved[board.id]?.let(board::apply) }
        // The toolbar steps off any board the user has moved onto its spot; see clearOfNeighbours.
        boards.filterNot { it.holdsNotes }.forEach { it.clearOfNeighbours() }
        stickyWorld?.let { world -> world.boards.forEach(world::refresh) }
    }
    val saveLayout: () -> Unit = remember(boardStore) {
        { boardStore.save(boards.associate { it.id to it.layout }) }
    }
    val onTintSelect: (BoardPlacement, BoardTint) -> Unit = remember(saveLayout) {
        { board, tint ->
            board.look.tint.value = tint
            saveLayout()
        }
    }
    // Closes every board's options: on any press elsewhere on a board, on opening another board's
    // options, and on any drag in the scene — see [CustomizableBoard].
    // The note brought up close by a tap, if any — see [StickyFocus]. Sent back by any interaction
    // elsewhere, which is why releasing it rides on the same hook as closing the options.
    // Up close and back, and a note flying home — sounds created here with the others' (below) so
    // the focus can hold them; loaded in `initial`, hanging from the root.
    val zoomInSound = remember { SpatialSound(STICKY_ZOOM_IN_SOUND) }
    val zoomOutSound = remember { SpatialSound(STICKY_ZOOM_OUT_SOUND) }
    val returnSound = remember { SpatialSound(STICKY_RETURN_SOUND) }
    // Aligning a lane's notes, and resetting the layout — also hanging from the root.
    val alignSound = remember { SpatialSound(STICKY_ALIGN_SOUND) }
    val resetSound = remember { SpatialSound(LAYOUT_RESET_SOUND) }
    val focus = remember { StickyFocus(zoomInSound, zoomOutSound) }
    val closeAllOptions: () -> Unit = remember(boards, focus) {
        {
            boards.forEach { if (it.look.optionsOpen.value) it.look.optionsOpen.value = false }
            stickyWorld?.let { focus.release(it) }
        }
    }
    // Every board back to the default arc, size and tint — notes ride along on their anchors.
    val resetLayout: () -> Unit = remember(boardStore) {
        {
            // From the Ideas board, where the reset was asked for — before it moves. A board's
            // position is in the volume's frame, which is the root's, where the source hangs.
            resetSound.playAt(boards.board(IDEAS_BOARD_ID).position)
            boards.forEach { it.apply(it.default) }
            stickyWorld?.let { world ->
                world.boards.forEach { anchor ->
                    world.refresh(anchor)
                    // The default size may be smaller than the user's: notes it would leave off
                    // the board are pulled back on, and saved there.
                    world.keepNotesOn(anchor)
                    world.notesOn(anchor).forEach { note ->
                        val id = note.stickyId() ?: return@forEach
                        val position = with(world) { note.settledPosition() } ?: return@forEach
                        store.updateSticky(id, anchor.placement.id, position)
                    }
                }
            }
            boardStore.clear()
        }
    }

    // Whatever was saved last time — or, on the very first run, the starter notes. Written into the
    // list rather than read from it, so this never recomposes HomeVolume itself.
    LaunchedEffect(store) { stickies.addAll(store.load { firstRunStickies(boards, LanguageSettings.resources()) }) }

    // The trash under the Ideas board, and what dropping a note on it does. Deleted from the file at
    // once; dropped from the list — which destroys its entity — only once it has shrunk away.
    val trashRadius = rememberTrashRadius()
    // Whether a note is over the trash. Never read here — only inside [TrashCanPanel] — so the drag
    // flipping it recomposes the trash's panel alone.
    val trashHighlighted = remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    // The sound effects, each played from where it happens — see [SpatialSound]. Created here so
    // they outlive recomposition; loaded in `initial`, once there is a scene to hang them in.
    val createSound = remember { SpatialSound(STICKY_CREATE_SOUND) }
    val trashEnterSound = remember { SpatialSound(TRASH_ENTER_SOUND) }
    val deleteSound = remember { SpatialSound(TRASH_DELETE_SOUND) }
    val stickSound = remember { SpatialSound(STICK_SOUND) }
    DisposableEffect(Unit) {
        onDispose {
            stickSound.close()
            createSound.close()
            zoomInSound.close()
            zoomOutSound.close()
            returnSound.close()
            alignSound.close()
            resetSound.close()
            trashEnterSound.close()
            deleteSound.close()
        }
    }

    val onTrashed: (Int) -> Unit = remember(store) {
        { id ->
            deleteSound.play()
            store.deleteSticky(id)
            scope.launch {
                delay(EASE_SCALE_SETTLE_MILLIS)
                stickies.removeAll { it.id == id }
            }
        }
    }

    // Drag deltas arrive in the view's pixels and a transform is in meters, so the gesture needs one
    // scalar to bridge them. The clamp keeps a note inside the container, which would otherwise clip
    // it away at the walls with no hint as to where it went.
    val density = LocalDensity.current
    val metersPerPixel = converter.dpToLength(1.dp, LengthUnit.Meters) / density.density
    val wallClearance = converter.dpToLength(DRAG_WALL_CLEARANCE, LengthUnit.Meters)

    // Carrying a note, shared by the spatial drag and the notes' own labels — see [NoteDragger].
    val noteDragger =
        remember(stickyWorld) {
            stickyWorld?.let {
                NoteDragger(it, store, walls, wallClearance, onTrashed, stickSound, returnSound)
            }
        }
    val noteInteraction =
        remember(noteDragger) {
            noteDragger?.let { dragger ->
                stickyWorld?.let { NoteInteraction(it, dragger, focus, walls, closeAllOptions) }
            }
        }

    // The systems that ease a note into its new turn when it lands on a board, and scale the trash
    // (and a note being thrown away). Registration is global to the process rather than owned by a
    // scene, so it has to be undone — hence the DisposableEffect rather than a call inside `initial`.
    DisposableEffect(Unit) {
        EcsSystem.register(StickyTurnSystem::class.java)
        EcsSystem.register(EaseScaleSystem::class.java)
        EcsSystem.register(EasePositionSystem::class.java)
        onDispose {
            EcsSystem.unregister(StickyTurnSystem::class.java)
            EcsSystem.unregister(EaseScaleSystem::class.java)
            EcsSystem.unregister(EasePositionSystem::class.java)
        }
    }

    SpatialView(
        // `fillMaxSize` is load-bearing, not decoration — leaving it off makes 3D content
        // intermittently ungrabbable depending on where the user's head is.
        //
        // A spatial gesture is not a separate input channel: the SDK reads the ray's hit — the
        // entity id, the device pose, all of it — out of the **Android MotionEvent** carried by an
        // ordinary Compose pointer event (see `GestureHelper.getRuntimeDragData`). So the event has
        // to be dispatched to this node first, and Compose dispatches by 2D layout bounds. A
        // `SpatialView` "does not support adaptive sizing" in the SDK's own words, so an unsized one
        // ends up with an interactive region far smaller than the volume its entities live in.
        // Where a ray aimed at a note lands inside that region depends on the viewing angle, which
        // is exactly how the bug showed up: some angles worked, some did nothing at all.
        modifier =
            Modifier.fillMaxSize()
                // It fills the container, so its size *is* the container's front face — the walls
                // boards and notes stop at. See [ContainerWalls].
                .onSizeChanged { walls.measure(it.width, it.height, metersPerPixel) }
                // Tap a note to bring it up close; a press anywhere sends it back. Its own
                // `pointerInput`s, apart from the drag's — see [stickyFocusGestures].
                .stickyFocusGestures(stickyWorld, focus, context, walls)
                .stickyDragGesture(
                    stickyWorld,
                    context,
                    metersPerPixel,
                    noteDragger,
                    store,
                    saveLayout,
                    closeAllOptions,
                ),
        initial = { content, attachments ->
            loadEditorScene().apply {
                components[TransformComponent::class.java]?.apply {
                    setPosition(Vector3(0f, sceneY, sceneZ))
                }
                content.addEntity(this)
            }

            // The sticky side of the scene. The root's transform is deliberately left at identity:
            // every position the drag works with is brought into this entity's frame, and the drag
            // deltas arrive in the view's space, so the two only agree while the root adds nothing.
            //
            // Under it, one anchor per board — a note hangs from the root when it is loose and from
            // an anchor when it is stuck to a board, and both are inside the gesture's target
            // subtree so a note stays grabbable either way. See [BoardAnchor].
            val root = Entity().apply { setName("StickyBoard") }
            content.addEntity(root)

            // The introduction's place, outside the root so the drag never sees its taps. The sign
            // itself is put on it by [IntroPanel] while it is open.
            introHolder =
                Entity().apply {
                    setName("intro_holder")
                    components[TransformComponent::class.java]?.setPosition(introPosition)
                    content.addEntity(this)
                }

            // The back row: Ideas, then the lanes. Each board's panel entity stays outside the root
            // (inside, the drag would swallow its taps) and its anchor goes inside; the anchor stands
            // both where the board's placement says, so the row's geometry lives in one file rather
            // than being spelled out board by board here. The panels themselves are put on these
            // entities by [BoardSurface], below — not declared in `attachments`, because a resized
            // board needs a new panel and `attachments` can only make one.
            val anchors =
                boards.map { placement ->
                    val panel = Entity().apply { setName("$BOARD_PANEL_PREFIX${placement.id}") }
                    content.addEntity(panel)
                    placement.createAnchor(root, panel)
                }

            // The trash hangs under the Ideas board and starts at scale 0: it only exists while a
            // note is being carried. Placed by [TrashTarget.follow] once the world exists.
            val trash =
                anchors.firstOrNull { it.placement.id == IDEAS_BOARD_ID }?.let { ideas ->
                    attachments.entity(id = TRASH_ID)?.let { entity ->
                        entity.components[TransformComponent::class.java]
                            ?.setScaleVector(Vector3(0f))
                        entity.components.set(EaseScaleComponent().apply { target = 0f })
                        content.addEntity(entity)
                        TrashTarget(ideas, entity, trashRadius, trashHighlighted, trashEnterSound)
                    }
                }
            val world = StickyWorld(root = root, boards = anchors, trash = trash)
            trash?.follow(root)
            stickyWorld = world

            // Last, so a slow or failed audio load never holds up the notes becoming grabbable.
            // The trash's two sounds stand where the trash stands, and follow it when Ideas moves.
            // The create sound hangs from the Ideas anchor, so `playAt` takes a new note's position
            // as is — both are in that frame.
            for (sound in listOf(trashEnterSound, deleteSound)) {
                sound.load()?.let { entity ->
                    content.addEntity(entity)
                    trash?.followers?.add(entity)
                    sound.prepare(entity)
                }
            }
            trash?.follow(root)
            // The stick sound hangs from the root: a note can be let go on any board or loose, so
            // the drag hands it a position in the root's frame.
            // So do the sounds of a note going up close, coming back and flying home, and of
            // aligning a lane and resetting the layout.
            for (sound in listOf(stickSound, zoomInSound, zoomOutSound, returnSound, alignSound, resetSound)) {
                sound.load()?.let { entity ->
                    root.addChild(entity)
                    sound.prepare(entity)
                }
            }
            world.anchor(IDEAS_BOARD_ID)?.entity?.let { ideas ->
                createSound.load()?.let { entity ->
                    ideas.addChild(entity)
                    createSound.prepare(entity)
                }
            }
        },
        attachments = {
            AttachmentPanel(id = TRASH_ID) { TrashCanPanel(highlighted = trashHighlighted) }
        },
    )

    // Deliberately outside the SpatialView: this reads `stickies`, and reading it in HomeVolume's own
    // body would recompose the panels — and the field's focus — on every note.
    // Each note hangs from the board it was saved on — a new one from Ideas — and dragging re-homes
    // it from there.
    StickyNotes(notes = stickies, world = stickyWorld, interaction = noteInteraction)
    // Each board's grab bar and resize corner — 3D entities, for the same reason as the notes.
    BoardHandles(
        world = stickyWorld,
        store = store,
        onBoardChanged = saveLayout,
        onDragStart = closeAllOptions,
    )

    // The guide, in front of the boards: open on launch until it is closed once.
    IntroPanel(introHolder)


    // Each board's options, floating above it while open — a panel of their own, since anything
    // above a board is outside its panel. The reset of the whole layout is offered on Ideas only.
    stickyWorld?.let { world ->
        world.boards.filter { it.placement.holdsNotes }.forEach { anchor ->
            key(anchor.placement.id) {
                BoardOptions(
                    anchor = anchor,
                    onTintSelect = { onTintSelect(anchor.placement, it) },
                    // Aligning is for the lanes; Ideas offers the reset instead.
                    onAlignNotes =
                        if (anchor.placement.id == IDEAS_BOARD_ID) null
                        else {
                            {
                                closeAllOptions()
                                // From the middle of the board being tidied, in the root's frame.
                                alignSound.playAt(anchor.placement.position)
                                world.alignNotes(anchor).forEach { (note, cell) ->
                                    note.stickyId()
                                        ?.let { store.updateSticky(it, anchor.placement.id, cell) }
                                }
                            }
                        },
                    onResetLayout =
                        if (anchor.placement.id == IDEAS_BOARD_ID) {
                            {
                                closeAllOptions()
                                resetLayout()
                            }
                        } else null,
                )
            }
        }
    }

    // The boards' own panels, built at each board's size and rebuilt when a resize is let go — see
    // [BoardSurface]. The content lambdas are kept for the life of a panel, so they read `draft` and
    // `stickyColor` through their delegates: the panel's own composition then follows them.
    stickyWorld?.let { world ->
        world.anchor(IDEAS_BOARD_ID)?.let { anchor ->
            val ideasBoard = anchor.placement
            BoardSurface(anchor) {
                IdeasBoardPanel(
                    look = ideasBoard.look,
                    onInteract = closeAllOptions,
                    draft = draft,
                    onDraftChange = { draft = it },
                    mode = composerMode,
                    onModeChange = { composerMode = it },
                    strokes = drawing,
                    selectedColor = stickyColor,
                    onColorSelect = { stickyColor = it },
                    onStickIt = {
                        // Only for the few milliseconds before the file is read: an id minted then
                        // could collide with a saved note's.
                        // A new note goes straight onto To Do, in its first free spot.
                        val todo = world.anchor(Lane.ToDo.boardId)
                        if (store.isLoaded && todo != null) {
                            // Notes stuck a moment ago may not have loaded yet, so they are not
                            // children of the anchor; their saved spot still counts as taken.
                            val loaded =
                                world.notesOn(todo).mapNotNull { it.stickyId() }.toSet()
                            val pending =
                                stickies
                                    .filter { it.parentId == todo.placement.id && it.id !in loaded }
                                    .map { it.position }
                            val note =
                                StickyNote(
                                    id = store.newId(),
                                    text = draft.trim(),
                                    color = stickyColor,
                                    modelUri = randomStickyModelUri(),
                                    parentId = todo.placement.id,
                                    position = world.firstFreeSpot(todo, pending),
                                    tiltDegrees = randomStickyTilt(),
                                    strokes = drawing.toList(),
                                )
                            stickies.add(note)
                            store.saveSticky(note)
                            // The create sound hangs from the Ideas anchor; the note is on To Do.
                            createSound.playAt(
                                todo.entity.convertPositionTo(note.position, anchor.entity)
                            )
                            draft = ""
                            drawing.clear()
                        }
                    },
                )
            }
        }
        // What belongs to the whole app rather than to one board — the guide and the language — on
        // a toolbar under the boards that moves like one. A board's own "…" keeps that board's.
        world.anchor(APP_TOOLBAR_ID)?.let { anchor ->
            BoardSurface(anchor) {
                AppToolbar(
                    onShowGuide = {
                        closeAllOptions()
                        IntroNotice.show()
                    }
                )
            }
        }
        Lane.entries.forEach { lane ->
            world.anchor(lane.boardId)?.let { anchor ->
                // The anchor's own placement, so the panel draws the very `look` its handles move.
                val board = anchor.placement
                key(lane) {
                    BoardSurface(anchor) {
                        LaneBoardPanel(
                            title = lane.title,
                            look = board.look,
                            onInteract = closeAllOptions,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Where the authored scene sits: below the boards, and pushed back out of the strip new notes land
 * in, so the decoration never sits inside a note.
 */
private val SCENE_Y = (-140).dp
private val SCENE_Z = (-60).dp

/**
 * How far inside the container's walls a note's centre has to stay — about half a note, to keep a
 * whole one inside. Past the walls the container clips, and a note simply vanishes. The walls
 * themselves are measured — see [ContainerWalls].
 */
private val DRAG_WALL_CLEARANCE = 100.dp

/** Board panel entities' names — not `sticky_` or `board_grab_`, so the drag never matches them. */
private const val BOARD_PANEL_PREFIX = "board_panel_"
