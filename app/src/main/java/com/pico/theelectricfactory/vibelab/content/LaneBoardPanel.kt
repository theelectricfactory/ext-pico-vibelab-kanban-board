package com.pico.theelectricfactory.vibelab.content

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.pico.theelectricfactory.vibelab.R

/**
 * The kanban's lanes, left to right. Each one is a board of its own — its own glass face, its own
 * anchor, its own turn — rather than a column painted on one shared board, so a note carried from
 * one lane to the next is re-homed exactly as it is between any two boards.
 *
 * The order here is the order they stand in, and [boardId] is the link between the `AttachmentPanel`
 * in `HomeVolume` and the placement in `StickyBoards.kt`. Adding a lane is one more entry; the row
 * re-centres itself — but mind the container's width in the manifest.
 */
internal enum class Lane(val boardId: String, @StringRes val title: Int) {
    ToDo("todo_board", R.string.board_todo),
    InProgress("in_progress_board", R.string.board_in_progress),
    Done("done_board", R.string.board_done),
}

/**
 * One lane board: a glass face with its heading, and nothing else — the notes stuck to it are the
 * content.
 *
 * Like the Ideas board, it captures nothing: a note dropped here lands where it was dropped, and
 * nothing yet reads which lane it hangs from.
 *
 * Content only: [CustomizableBoard] draws it at the size and tint in [look], which `StickyBoards.kt`
 * reads too, to know where the face is.
 */
@Composable
internal fun LaneBoardPanel(
    @StringRes title: Int,
    look: BoardLook,
    onInteract: () -> Unit,
    modifier: Modifier = Modifier,
) {
    CustomizableBoard(
        title = appString(title),
        look = look,
        onInteract = onInteract,
        modifier = modifier,
    )
}
