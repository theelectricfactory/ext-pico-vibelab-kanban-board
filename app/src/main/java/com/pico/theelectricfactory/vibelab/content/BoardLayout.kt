package com.pico.theelectricfactory.vibelab.content

import android.content.Context
import android.util.AtomicFile
import android.util.Log
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import java.io.File
import java.util.concurrent.Executors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * The colours a board's glass can be tinted, in the order a board's options offer them.
 *
 * An enum rather than an index, and saved by name, so reordering the swatches never repaints a saved
 * board. What each one looks like lives in `PanelStyle.kt` (`BoardTint.swatch`, `BoardTint.glass`).
 * [Peach] is the boards' original look.
 */
internal enum class BoardTint {
    Peach,
    Sky,
    Mint,
    Lilac,
    Rose,
}

/**
 * Everything the user can change about one board: where it stands, how big it is, and its colour.
 *
 * Where it stands is two numbers, not a pose. A board slides along the arc the row is bent into
 * ([arcDegrees]) and up and down ([y], meters, in the volume's frame); its depth and its turn follow
 * from the angle, so a moved board keeps facing the user — see `BoardArc` in `StickyBoards.kt`.
 *
 * The size is in dp because that is what the panel is laid out in; `BoardPlacement` converts it.
 */
internal data class BoardLayout(
    val arcDegrees: Float,
    val y: Float,
    val width: Dp,
    val height: Dp,
    val tint: BoardTint,
)

/**
 * The part of a board's layout that Compose draws: its size and tint, plus whether its options are
 * open.
 *
 * Compose state, and **read only inside that board's own panel** — the same rule as the trash's
 * highlight. Reading it in `HomeVolume` would recompose it on every frame of a resize.
 *
 * **Two sizes, on purpose.** [width] / [height] are the board's size *right now* — they follow the
 * hand through a resize, and the 3D side (the face notes stick to, the handles) reads them. [panel]
 * is the size the board's panel was *built* at. A panel's size is fixed when it is created — the
 * SDK has no public way to change it — so a resize stretches the old panel (an entity scale) while
 * it runs, and only on release is a new panel built at the new size. See `BoardSurface.kt`.
 */
internal class BoardLook(default: BoardLayout) {
    val width = mutableStateOf(default.width)
    val height = mutableStateOf(default.height)
    val panel = mutableStateOf(DpSize(default.width, default.height))

    /**
     * True from the first frame of a resize until the panel rebuilt at the new size is on: the old
     * panel is being stretched meanwhile, and its heading and options button would stretch with it,
     * so they are hidden for that span.
     */
    val resizing = mutableStateOf(false)
    val tint = mutableStateOf(default.tint)
    val optionsOpen = mutableStateOf(false)
}

/**
 * Where the boards' layout lives between sessions: `boards.json` beside `stickies.json`.
 *
 * The same recipe as [StickyStore] — one small JSON document rewritten whole through [AtomicFile] on
 * a single background thread, so writes land in order and never block a frame. Unlike the notes,
 * nothing is written on first run: **no file means the default layout**, which is also what
 * [clear] — the reset — comes back to.
 */
internal class BoardStore(context: Context) {
    private val file = AtomicFile(File(context.filesDir, BOARD_STORE_FILE))
    private val writer = Executors.newSingleThreadExecutor()

    /** The saved layout of each board by id; empty when nothing has been customised. */
    suspend fun load(): Map<String, BoardLayout> = withContext(Dispatchers.IO) { read() }

    /** Saves every board's layout. Call from the main thread, when a change is finished. */
    fun save(layouts: Map<String, BoardLayout>) {
        if (writer.isShutdown) return
        // Serialised here, on the main thread, so the write carries this moment's state.
        val json = encode(layouts).toString()
        writer.execute {
            val stream = file.startWrite()
            try {
                stream.write(json.toByteArray(Charsets.UTF_8))
                file.finishWrite(stream)
            } catch (e: Exception) {
                file.failWrite(stream)
                Log.e(TAG, "Could not save the board layout", e)
            }
        }
    }

    /** Forgets the customised layout, so the next launch starts from the default one. */
    fun clear() {
        if (writer.isShutdown) return
        // On the writer too, so it cannot overtake a save queued before it.
        writer.execute { file.delete() }
    }

    /** Lets any queued writes finish, then stops the writer thread. */
    fun close() {
        writer.shutdown()
    }

    private fun read(): Map<String, BoardLayout> {
        if (!file.baseFile.exists()) return emptyMap()
        return try {
            decode(JSONObject(String(file.readFully(), Charsets.UTF_8)))
        } catch (e: Exception) {
            // A layout is cheap to lose: fall back to the default one rather than fail.
            Log.e(TAG, "Board layout file is unreadable; using the default layout", e)
            emptyMap()
        }
    }

    private fun encode(layouts: Map<String, BoardLayout>): JSONObject =
        JSONObject()
            .put("version", BOARD_STORE_VERSION)
            .put(
                "boards",
                JSONArray().apply {
                    layouts.forEach { (id, layout) ->
                        put(
                            JSONObject()
                                .put("id", id)
                                .put("arc", layout.arcDegrees.toDouble())
                                .put("y", layout.y.toDouble())
                                .put("width", layout.width.value.toDouble())
                                .put("height", layout.height.value.toDouble())
                                .put("tint", layout.tint.name)
                        )
                    }
                },
            )

    private fun decode(json: JSONObject): Map<String, BoardLayout> {
        val array = json.getJSONArray("boards")
        return (0 until array.length()).associate { i ->
            val item = array.getJSONObject(i)
            item.getString("id") to
                BoardLayout(
                    arcDegrees = item.getDouble("arc").toFloat(),
                    y = item.getDouble("y").toFloat(),
                    width = item.getDouble("width").toFloat().dp,
                    height = item.getDouble("height").toFloat().dp,
                    tint =
                        BoardTint.entries.firstOrNull { it.name == item.optString("tint") }
                            ?: BoardTint.Peach,
                )
        }
    }
}

private const val BOARD_STORE_FILE = "boards.json"

/** Bump when the shape of the file changes, and teach [BoardStore] to read the old one. */
private const val BOARD_STORE_VERSION = 1

private const val TAG = "BoardStore"
