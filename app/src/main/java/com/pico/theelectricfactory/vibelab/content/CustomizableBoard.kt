package com.pico.theelectricfactory.vibelab.content

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput

/**
 * What every board has in common: its glass at the size and tint the user chose, and its heading
 * with the button that opens its options. The options themselves float above the board, in a
 * panel of their own — see `BoardOptions.kt`.
 *
 * Content only, like every panel: the pieces come from `PanelStyle.kt`. [look] is read **here**, not
 * by the caller, so a resize or a new tint recomposes this one panel and never [HomeVolume] — see
 * [BoardLook].
 *
 * **While the board is being resized, everything on it but the glass goes.** The panel is being
 * stretched to the new size until it is rebuilt (see `BoardSurface.kt`), and type and controls
 * stretched with it look broken. They are left out of the composition rather than faded: the
 * controls' glass is composited outside the app process, where `alpha` cannot reach it. The heading
 * keeps its room, so it does not jump when it comes back.
 *
 * **Options stay open only until the user does something else.** [onInteract] is called on any
 * press on the board under its heading — the composer, the open face — and opening one board's
 * options calls it first, so only one is ever open. `HomeVolume` also calls it when any drag
 * starts. It closes every board's options, this one's included.
 *
 * @param content what the board carries under its heading — Ideas' composer; nothing on a lane.
 */
@Composable
internal fun CustomizableBoard(
    title: String,
    look: BoardLook,
    onInteract: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    val open = look.optionsOpen.value
    val resizing = look.resizing.value
    // The size the panel was built at, not the live one: mid-resize the panel is stretched to the
    // live size in 3D, and laying the content out at it too would apply the change twice.
    val size = look.panel.value
    GlassBoard(
        modifier = modifier,
        width = size.width,
        height = size.height,
        tint = look.tint.value.glass,
    ) {
        BoardTitle(
            text = title,
            optionsOpen = open,
            onOptionsToggle = {
                onInteract()
                if (!open) look.optionsOpen.value = true
            },
            hidden = resizing,
        )
        if (!resizing) {
            // The rest of the face: whatever the board carries, then the open surface below it,
            // all of it closing the options when pressed.
            Column(
                modifier = Modifier.fillMaxWidth().weight(1f).onAnyPress(onInteract),
                verticalArrangement = Arrangement.spacedBy(BOARD_CONTENT_GAP),
                content = content,
            )
        }
    }
}

/**
 * Calls [action] on every press inside this node, without taking the press: it watches the
 * `Initial` pass and never consumes, so the text field, the swatches and the button underneath
 * still get their taps exactly as before.
 */
private fun Modifier.onAnyPress(action: () -> Unit): Modifier =
    pointerInput(action) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.type == PointerEventType.Press) action()
            }
        }
    }
