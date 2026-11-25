package com.pico.theelectricfactory.vibelab.content

import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.DpSize
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.ui.foundation.content.attachmentPanelComponent
import com.pico.spatial.ui.foundation.content.panelSize
import com.pico.spatial.ui.platform.LengthUnit
import com.pico.spatial.ui.platform.LocalPhysicalLengthConverter
import com.pico.theelectricfactory.vibelab.R

/**
 * A board's options — its colour, plus a card that aligns its notes on the lanes, or the reset of
 * the whole layout on Ideas — as a row floating
 * just above the board, centred on it, while they are open.
 *
 * **A panel of its own, not part of the board's.** Anything outside a panel's bounds is cut off, so
 * controls *above* a board cannot live on its panel. This one is an [attachmentPanelComponent] on an
 * entity hung from the board's **panel entity** — so it moves and turns with the board — and not
 * from its anchor: the anchor is inside the sticky root, where the drag gesture would be offered
 * every tap on the swatches.
 *
 * It only exists while [BoardLook.optionsOpen] is true: opening builds it, closing destroys it.
 * [BoardAnchor.applyPose] keeps it centred above the board — or, if the board has been
 * moved so high that it would cross the container's ceiling, as high as fits, in front of the board.
 *
 * Emits no layout node. Place it beside the `SpatialView`, one per board.
 *
 * @param onAlignNotes when given, an "Align sticky notes" card — the lanes only; it lays the board's
 *   notes out in a grid, see [StickyWorld.alignNotes].
 * @param onResetLayout when given, a "Reset general layout" card the width of the row, under the
 *   swatches — Ideas only.
 */
@Composable
internal fun BoardOptions(
    anchor: BoardAnchor,
    onTintSelect: (BoardTint) -> Unit,
    onAlignNotes: (() -> Unit)? = null,
    onResetLayout: (() -> Unit)? = null,
) {
    val look = anchor.placement.look
    val parent = anchor.panel ?: return
    if (!look.optionsOpen.value) return

    val size = boardOptionsSize(cards = listOfNotNull(onAlignNotes, onResetLayout).size)
    val converter = LocalPhysicalLengthConverter.current
    val heightMeters = converter.dpToLength(size.height, LengthUnit.Meters)
    val panel =
        attachmentPanelComponent(size = panelSize(size.width, size.height)) {
            GlassToolbar {
                ColorSwatchRow(
                    colors = BoardTint.entries.map { it.swatch },
                    selectedIndex = look.tint.value.ordinal,
                    onSelect = { onTintSelect(BoardTint.entries[it]) },
                    gap = BOARD_OPTIONS_SWATCH_GAP,
                )
                if (onAlignNotes != null) {
                    PanelActionCard(
                        label = appString(R.string.options_align_notes),
                        onClick = onAlignNotes,
                        modifier = Modifier.height(BOARD_OPTIONS_CARD_HEIGHT),
                    )
                }
                if (onResetLayout != null) {
                    PanelActionCard(
                        label = appString(R.string.options_reset_layout),
                        onClick = onResetLayout,
                        modifier = Modifier.height(BOARD_OPTIONS_CARD_HEIGHT),
                    )
                }
            }
        }

    DisposableEffect(panel) {
        val entity =
            Entity().apply {
                setName("$BOARD_OPTIONS_PREFIX${anchor.placement.id}")
                components.set(panel)
            }
        parent.addChild(entity)
        anchor.options = entity
        anchor.optionsHeight = heightMeters
        anchor.applyPose()
        onDispose {
            anchor.options = null
            entity.destroy()
        }
    }
}

/**
 * The options row's size, worked out from the tokens rather than measured, so the 3D side knows it
 * before the row is laid out: a row of square swatches with the glass margin round it, and under it
 * one row per card — align, or reset — at a card's height.
 */
private fun boardOptionsSize(cards: Int): DpSize {
    val count = BoardTint.entries.size
    val swatches = BOARD_OPTIONS_SWATCH_SIZE * count + BOARD_OPTIONS_SWATCH_GAP * (count - 1)
    // Each card sits under the one above at the row's own gap — see [GlassToolbar].
    val stacked = (BOARD_OPTIONS_SWATCH_GAP + BOARD_OPTIONS_CARD_HEIGHT) * cards
    return DpSize(
        width = BOARD_OPTIONS_PADDING * 2 + swatches,
        height = BOARD_OPTIONS_PADDING * 2 + BOARD_OPTIONS_SWATCH_SIZE + stacked,
    )
}

/** Not `sticky_` or `board_grab_`: nothing in the drag ever mistakes it for something to move. */
private const val BOARD_OPTIONS_PREFIX = "board_options_"
