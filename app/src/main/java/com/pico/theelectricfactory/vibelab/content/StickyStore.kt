package com.pico.theelectricfactory.vibelab.content

import android.content.Context
import android.content.res.Resources
import android.util.AtomicFile
import android.util.Log
import androidx.compose.ui.geometry.Offset
import com.pico.spatial.core.math.Vector3
import com.pico.theelectricfactory.vibelab.R
import java.io.File
import java.util.concurrent.Executors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Where the notes live between sessions: one JSON file in the app's internal storage.
 *
 * **Why a file and not a database.** A kanban holds tens of notes, not thousands, so rewriting the
 * whole file on every change costs well under a millisecond — and it needs no dependency at all:
 * `org.json` and [AtomicFile] ship with Android. [AtomicFile] writes to a side file and swaps it in,
 * so a process killed mid-write leaves the previous version intact rather than half a file. If the
 * app ever needs queries or sync, this class is the only thing that has to become a Room DAO.
 *
 * **What is saved** is what cannot be recovered: text, colour, parent board and position. Not the
 * rotation — it follows from the parent (see [STICKY_ON_BOARD_ROTATION]) — and not the model, which
 * is picked at random again on every load.
 *
 * **Threading.** The in-memory copy is touched only on the main thread, which is where clicks and
 * drag callbacks arrive. Each change snapshots the whole document there, and the disk write goes to
 * one background thread, so writes land in the order they were made and never block a frame.
 *
 * **First run.** When there is no file yet, [load] writes [firstRunStickies] to it. From then on
 * they are ordinary saved notes: they stay until the user deletes them, and never come back after.
 */
internal class StickyStore(context: Context) {
    private val file = AtomicFile(File(context.filesDir, STICKY_STORE_FILE))
    private val writer = Executors.newSingleThreadExecutor()

    /** Keyed by note id, in the order the notes were made. */
    private val notes = LinkedHashMap<Int, StickyNote>()

    /** Only ever grows, and is saved with the notes, so a deleted note's id is never reused. */
    private var nextId = 0

    /** False until [load] returns. Nothing may be saved before then, or it would clobber the file. */
    var isLoaded = false
        private set

    /**
     * Reads every saved note, or writes and returns [firstRun] when nothing has been saved yet.
     * Call once, from the main thread.
     */
    suspend fun load(firstRun: () -> List<StickyNote>): List<StickyNote> {
        val saved = withContext(Dispatchers.IO) { read() }
        if (saved != null) {
            saved.notes.forEach { notes[it.id] = it }
            nextId = maxOf(saved.nextId, (notes.keys.maxOrNull() ?: -1) + 1)
            if (saved.needsRewrite) persist()
        } else {
            firstRun().forEach { notes[it.id] = it }
            nextId = (notes.keys.maxOrNull() ?: -1) + 1
            persist()
        }
        isLoaded = true
        return notes.values.toList()
    }

    /** An id no note has ever had. Saved with the next write, so it holds across restarts. */
    fun newId(): Int = nextId++

    /** Adds a new note, or replaces the saved one with the same id. */
    fun saveSticky(note: StickyNote) {
        if (!isLoaded) return
        notes[note.id] = note
        persist()
    }

    /**
     * Where a note ended up after it was moved: the board it now hangs from (null if loose) and its
     * position **local to that board**. Unknown ids are ignored.
     */
    fun updateSticky(id: Int, parentId: String?, position: Vector3) {
        val note = notes[id] ?: return
        saveSticky(note.copy(parentId = parentId, position = position))
    }

    /** Forgets a note for good. Only the saved copy — destroying its entity is up to the caller. */
    fun deleteSticky(id: Int) {
        if (!isLoaded || notes.remove(id) == null) return
        persist()
    }

    /** Lets any queued writes finish, then stops the writer thread. */
    fun close() {
        writer.shutdown()
    }

    private fun persist() {
        // A drag can end in the same frame the volume is torn down; a closed writer would throw.
        if (writer.isShutdown) return
        // Serialised here, on the main thread, so the write carries this exact moment's state even
        // if another change comes in before it runs.
        val json = encode(nextId, notes.values).toString()
        writer.execute {
            val stream = file.startWrite()
            try {
                stream.write(json.toByteArray(Charsets.UTF_8))
                file.finishWrite(stream)
            } catch (e: Exception) {
                file.failWrite(stream)
                Log.e(TAG, "Could not save the sticky notes", e)
            }
        }
    }

    private class Saved(val nextId: Int, val notes: List<StickyNote>, val needsRewrite: Boolean = false)

    /** Null when there is no file yet — the first run. */
    private fun read(): Saved? {
        if (!file.baseFile.exists()) return null
        return try {
            decode(JSONObject(String(file.readFully(), Charsets.UTF_8)))
        } catch (e: Exception) {
            // Keep the unreadable file beside the new one rather than overwriting the only copy.
            Log.e(TAG, "Sticky notes file is unreadable; starting empty", e)
            file.baseFile.copyTo(File(file.baseFile.path + ".corrupt"), overwrite = true)
            Saved(nextId = 0, notes = emptyList())
        }
    }

    private fun encode(nextId: Int, notes: Collection<StickyNote>): JSONObject =
        JSONObject()
            .put("version", STICKY_STORE_VERSION)
            .put("nextId", nextId)
            .put(
                "notes",
                JSONArray().apply {
                    notes.forEach { note ->
                        put(
                            JSONObject()
                                .put("id", note.id)
                                .put("text", note.text)
                                // By name, so reordering the swatches never repaints saved notes.
                                .put("color", note.color.name)
                                .put("parent", note.parentId ?: JSONObject.NULL)
                                .put("x", note.position.x.toDouble())
                                .put("y", note.position.y.toDouble())
                                .put("z", note.position.z.toDouble())
                                .put("tilt", note.tiltDegrees.toDouble())
                                // Each stroke as a flat [x0, y0, x1, y1, …] of fractions — see
                                // [InkStroke]. Absent on notes with no drawing.
                                .apply {
                                    if (note.strokes.isNotEmpty()) put("strokes", encodeStrokes(note.strokes))
                                }
                        )
                    }
                },
            )

    private fun decode(json: JSONObject): Saved {
        val array = json.getJSONArray("notes")
        // Files written before notes had a tilt: roll one now, and have [load] save it straight
        // back, or it would be re-rolled on every launch until the note happened to be moved.
        var rolledTilts = false
        val notes =
            (0 until array.length()).map { i ->
                val item = array.getJSONObject(i)
                StickyNote(
                    id = item.getInt("id"),
                    text = item.getString("text"),
                    color =
                        StickyColor.entries.firstOrNull { it.name == item.optString("color") }
                            ?: StickyColor.Yellow,
                    modelUri = randomStickyModelUri(),
                    parentId = if (item.isNull("parent")) null else item.getString("parent"),
                    position =
                        Vector3(
                            item.getDouble("x").toFloat(),
                            item.getDouble("y").toFloat(),
                            item.getDouble("z").toFloat(),
                        ),
                    tiltDegrees =
                        if (item.has("tilt")) item.getDouble("tilt").toFloat()
                        else randomStickyTilt().also { rolledTilts = true },
                    strokes = item.optJSONArray("strokes")?.let(::decodeStrokes) ?: emptyList(),
                )
            }
        return Saved(nextId = json.optInt("nextId", 0), notes = notes, needsRewrite = rolledTilts)
    }
}

private fun encodeStrokes(strokes: List<InkStroke>): JSONArray =
    JSONArray().apply {
        strokes.forEach { stroke ->
            put(
                JSONArray().apply {
                    stroke.forEach { point ->
                        // Three decimals: a thousandth of the pad is well under a pixel.
                        put(Math.round(point.x * 1000) / 1000.0)
                        put(Math.round(point.y * 1000) / 1000.0)
                    }
                }
            )
        }
    }

private fun decodeStrokes(array: JSONArray): List<InkStroke> =
    (0 until array.length()).map { i ->
        val flat = array.getJSONArray(i)
        (0 until flat.length() / 2).map { p ->
            Offset(flat.getDouble(2 * p).toFloat(), flat.getDouble(2 * p + 1).toFloat())
        }
    }

/**
 * What the board holds the very first time the app is opened: two notes in To Do and two in
 * In Progress, in the Ideas board's own swatch colours. They teach the app by being used — drag one,
 * tap one, and the doodled star shows what Ideas' Draw can do.
 *
 * Placed where they were arranged by hand on the default layout, and with the slant each had then,
 * so the first impression is that arrangement exactly. Positions are fractions of the board's open
 * face ([spotOnFace]), not meters, so they stay put on the board if its default size ever changes —
 * and clear of the heading exactly as a new note would be.
 *
 * Their text is written in [strings]' language — the interface's on that first run — and, being
 * ordinary notes from then on, does not change when the language is switched later.
 */
internal fun firstRunStickies(boards: List<BoardPlacement>, strings: Resources): List<StickyNote> {
    val toDo = boards.board(Lane.ToDo.boardId)
    val inProgress = boards.board(Lane.InProgress.boardId)
    fun seed(
        id: Int,
        text: String,
        color: StickyColor,
        board: BoardPlacement,
        across: Float,
        down: Float,
        tilt: Float,
        strokes: List<InkStroke> = emptyList(),
    ) =
        StickyNote(
            id = id,
            text = text,
            color = color,
            modelUri = randomStickyModelUri(),
            parentId = board.id,
            position = board.spotOnFace(across, down),
            tiltDegrees = tilt,
            strokes = strokes,
        )
    return listOf(
        seed(0, strings.getString(R.string.first_run_drag), StickyColor.Yellow, toDo, 0.171f, 0.058f, tilt = 1.27f),
        seed(1, strings.getString(R.string.first_run_tap), StickyColor.Green, toDo, 0.606f, 0f, tilt = 0.07f),
        seed(2, "", StickyColor.Cyan, inProgress, 0.691f, 0.161f, tilt = 1.05f, strokes = drawnStar()),
        seed(3, strings.getString(R.string.first_run_draw), StickyColor.Magenta, inProgress, 0.236f, 0.033f, tilt = 1.43f),
    )
}

/**
 * A five-pointed star as it would be doodled on a note: its outline only — five points, five
 * inner corners — in one closed stroke, in the pad's fractions ([InkStroke]). Not a pentagram: the
 * crossing lines inside read as a symbol, not a doodle.
 *
 * Deliberately imperfect, so it reads as drawn rather than generated: tilted a little, its points
 * not quite equal, each edge bowing slightly and trembling along its length, and the pen running
 * a touch past where it started as it closes the shape. The irregularities come from a fixed seed,
 * so every install draws the same star.
 *
 * Ink is drawn as a smooth spline through a stroke's points ([drawInk]), which would round the
 * points off. Each corner is put in **twice**: a Catmull-Rom spline arrives at a doubled point along
 * the edge coming in and leaves along the edge going out, so the corner stays sharp while the edges
 * between still curve.
 */
private fun drawnStar(): List<InkStroke> {
    val random = Random(STAR_SEED)
    fun jitter(amount: Double) = (random.nextDouble() * 2 - 1) * amount
    val tilt = jitter(8.0)
    val corners =
        (0 until 10).map { k ->
            // From the top, every 36°, alternating point and inner corner; y grows downwards.
            val angle = Math.toRadians(-90.0 + 36.0 * k + tilt + jitter(3.0))
            val radius =
                (if (k % 2 == 0) STAR_OUTER_RADIUS else STAR_OUTER_RADIUS * STAR_INNER_RATIO) *
                    (1 + jitter(0.07))
            Offset(
                (STAR_CENTRE + radius * cos(angle)).toFloat(),
                (STAR_CENTRE + radius * sin(angle)).toFloat(),
            )
        }

    val stroke = mutableListOf<Offset>()
    corners.indices.forEach { i ->
        val a = corners[i]
        val b = corners[(i + 1) % corners.size]
        val along = b - a
        // Perpendicular to the edge, for its bow and tremor.
        val across = Offset(-along.y, along.x) / along.getDistance()
        val bow = jitter(0.012).toFloat()
        stroke += a
        stroke += a
        for (j in 1 until STAR_EDGE_SEGMENTS) {
            val t = j.toFloat() / STAR_EDGE_SEGMENTS
            val sway = bow * sin(Math.PI * t).toFloat() + jitter(0.003).toFloat()
            stroke += a + along * t + across * sway
        }
    }
    // Closing the shape: back at the first point, and a little past it, as a quick hand does.
    stroke += corners[0]
    stroke += corners[0]
    stroke += corners[0] + (corners[1] - corners[0]) * STAR_CLOSING_OVERSHOOT
    return listOf(stroke)
}

/** The drawn star's centre, the reach of its points and how far in its inner corners are. */
private const val STAR_CENTRE = 0.5
private const val STAR_OUTER_RADIUS = 0.3
private const val STAR_INNER_RATIO = 0.48

/**
 * How many pieces each edge is drawn in (so it has points to bow and tremble through), how far past
 * its start the closing stroke runs (a fraction of the first edge), and the seed of its
 * irregularities.
 */
private const val STAR_EDGE_SEGMENTS = 4
private const val STAR_CLOSING_OVERSHOOT = 0.15f
private const val STAR_SEED = 7

private const val STICKY_STORE_FILE = "stickies.json"

/** Bump when the shape of the file changes, and teach [StickyStore] to read the old one. */
private const val STICKY_STORE_VERSION = 1

private const val TAG = "StickyStore"
