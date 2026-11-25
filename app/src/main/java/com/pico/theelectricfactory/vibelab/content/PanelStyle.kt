package com.pico.theelectricfactory.vibelab.content

import androidx.compose.ui.graphics.TransformOrigin
import com.pico.spatial.ui.foundation.hover.spatialHoverEffectGroup
import com.pico.spatial.ui.foundation.hover.SpatialHoverEffectGroup
import kotlin.math.cos
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.Path
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.core.math.Color4
import com.pico.spatial.ui.design.Icon
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.TextField
import com.pico.spatial.ui.design.TextFieldDefaults
import com.pico.spatial.ui.foundation.haptic.controllerHapticFeedback
import com.pico.spatial.ui.foundation.hover.spatialHoverEffect
import com.pico.spatial.ui.foundation.layout.offset
import com.pico.spatial.ui.foundation.material.backgroundMaterial
import com.pico.spatial.ui.platform.Material
// SpatialUI's own icon set, aliased so the reference below reads as a library resource rather than
// the app's own R. Non-transitive R classes mean the design module's drawables live under its package.
import com.pico.spatial.ui.design.R as SpatialUIDesignR
import com.pico.theelectricfactory.vibelab.R

/*
 * The single place the panels' look is defined.
 *
 * Nothing below is specific to one panel: every panel is a [GlassBoard] or a [GlassDisc], every
 * tappable thing on one is a [PanelCard], and all of them read the constants here. Change a value or
 * a modifier chain in this file and every panel in the app follows — that is the point. Panel files
 * hold content and nothing else.
 */

// ---------------------------------------------------------------------------------------------
// Tokens
// ---------------------------------------------------------------------------------------------

/**
 * The board size — one size for all four, so Ideas and the three lanes read as one set. A board is
 * declared tall as well as wide: it is a surface to put things *on*, so its height is the point, not
 * a consequence of its content.
 */
internal val BOARD_WIDTH = 455.dp
internal val BOARD_HEIGHT = 806.dp

/** Horizontal gap between two neighbouring boards, measured between their near edges. */
internal val BOARD_GAP = 60.dp

internal val BOARD_CORNER_RADIUS = 36.dp

/**
 * The introduction's sign ([GlassNotice]): wide enough for a short read, and tall enough that the
 * longest language's text fits with room to spare — it is a fixed-size panel, built before it is
 * laid out. After changing the text or these sizes, check that every page still fits in both
 * languages.
 */
internal val NOTICE_WIDTH = 760.dp
internal val NOTICE_HEIGHT = 610.dp

/**
 * The app's toolbar ([AppToolbarFrame]): each control's width, and one height for all of them. The
 * language choice is two cards wide; the guide is one.
 */
internal val TOOLBAR_ITEM_HEIGHT = 52.dp
internal val TOOLBAR_GUIDE_WIDTH = 150.dp
internal val TOOLBAR_LANGUAGE_WIDTH = 260.dp
internal val APP_TOOLBAR_PADDING = 18.dp
internal val APP_TOOLBAR_GAP_INSIDE = 16.dp
internal val APP_TOOLBAR_CORNER_RADIUS = 28.dp

/**
 * The toolbar's size, worked out from what it holds — the 3D side places it (and its grab bar)
 * before it is laid out, as for a board. Two items, the divider between them, the gaps and padding.
 */
internal val APP_TOOLBAR_WIDTH =
    APP_TOOLBAR_PADDING * 2 + TOOLBAR_GUIDE_WIDTH + TOOLBAR_LANGUAGE_WIDTH + APP_TOOLBAR_GAP_INSIDE * 2 + 1.dp
internal val APP_TOOLBAR_HEIGHT = APP_TOOLBAR_PADDING * 2 + TOOLBAR_ITEM_HEIGHT

/** Room between the boards' grab bars and the toolbar under them, in its default place. */
internal val APP_TOOLBAR_GAP = 24.dp

/** Room between the paragraphs and rows on a sign's page. */
internal val NOTICE_PARAGRAPH_GAP = 18.dp

/** A paged sign's footer: its two buttons, and the page dots between them. */
internal val NOTICE_FOOTER_BUTTON_WIDTH = 190.dp
internal val NOTICE_FOOTER_BUTTON_HEIGHT = 56.dp
internal val NOTICE_FOOTER_GAP = 16.dp
internal val NOTICE_DOT_SIZE = 10.dp
internal val NOTICE_DOT_GAP = 10.dp
internal const val NOTICE_DOT_IDLE_ALPHA = 0.25f

/** Room between a [NoticeTerm]'s name and what it means. */
internal val NOTICE_TERM_WIDTH = 150.dp
internal val NOTICE_TERM_GAP = 16.dp

/**
 * A sign's reading size — the note's ink size, a step above the theme's body text, so a paragraph
 * reads from where the user stands rather than only up close.
 */
internal val NOTICE_TEXT_SIZE = 21.sp
internal val NOTICE_TEXT_LINE_HEIGHT = 31.sp

/**
 * What each [BoardTint] looks like: opaque on its swatch, and faded to [BOARD_TINT_ALPHA] over the
 * board's glass. Peach is the boards' original tint — the same hue as the cards.
 */
internal val BoardTint.swatch: Color
    get() =
        when (this) {
            BoardTint.Peach -> Color(0xFFFFC6B3)
            BoardTint.Sky -> Color(0xFF8EC5FF)
            BoardTint.Mint -> Color(0xFF8FE3B5)
            BoardTint.Lilac -> Color(0xFFC3A6FF)
            BoardTint.Rose -> Color(0xFFFF9EC7)
        }

/** The tint laid over a board's glass — derived from [swatch], so the two cannot drift apart. */
internal val BoardTint.glass: Color
    get() = swatch.copy(alpha = BOARD_TINT_ALPHA)

/**
 * How strongly a board's colour shows through its glass. 0.1 is the boards' original look; raise it
 * if the tints read too alike on the device — the blur behind the glass washes them out.
 */
internal const val BOARD_TINT_ALPHA = 0.1f

/**
 * The handles a board is moved and resized by, both hanging outside its lower edge.
 *
 * [BOARD_HANDLE_GAP] is how far below the board the grab bar's row starts, and
 * [BOARD_GRAB_TARGET_HEIGHT] how tall that row is: the bar is centred in it, and `StickyBoards.kt`
 * reads both to place the bar, the trash under it, and to keep them inside the container. What the
 * ray or the gaze has to land on is the hit area, further down ([BOARD_GRAB_HIT_WIDTH]).
 */
internal val BOARD_HANDLE_GAP = 20.dp
internal val BOARD_GRAB_TARGET_HEIGHT = 44.dp
internal val BOARD_GRAB_BAR_WIDTH = 160.dp
/** The bar is as thin as the resize arc's stroke — the two handles read as one family. */
internal val BOARD_GRAB_BAR_HEIGHT = 7.dp
internal val BOARD_RESIZE_TARGET_SIZE = 72.dp


/**
 * How a handle lights up while it is hovered — by the gaze as much as by a ray: from
 * [HANDLE_IDLE_ALPHA] to fully opaque, and [HANDLE_HOVER_SCALE] times its size. The system draws
 * it; the app never learns where the user is looking.
 */
internal const val HANDLE_IDLE_ALPHA = 0.6f
internal const val HANDLE_HOVER_SCALE = 1.2f

/**
 * How far outside the board's rounded corner the resize arc runs, and how thick it is drawn — as
 * thick as the grab bar, which this follows.
 */
internal val BOARD_RESIZE_ARC_GAP = 14.dp
internal val BOARD_RESIZE_ARC_WIDTH = BOARD_GRAB_BAR_HEIGHT

/**
 * How far the resize arc reaches from the centre of the board's rounded corner: its radius plus
 * half its stroke, rounded up to the whole stroke.
 */
internal val BOARD_RESIZE_ARC_EXTENT = BOARD_CORNER_RADIUS + BOARD_RESIZE_ARC_GAP + BOARD_RESIZE_ARC_WIDTH

/**
 * The handles' **hit areas** — the panels the ray or the gaze actually has to land on: the size of
 * what is drawn, with just enough room round it for the drawing to grow by [HANDLE_HOVER_SCALE]
 * when hovered without being cut off at the panel's edge. The whole hit area lights up what is
 * drawn, through a hover group — see [GlassGrabBar].
 */
internal val BOARD_GRAB_HIT_WIDTH = BOARD_GRAB_BAR_WIDTH * HANDLE_HOVER_SCALE
// The bar is only a sliver tall, so its hit area is set on its own, far taller than the bar —
// still clear of the board above it and the trash below.
internal val BOARD_GRAB_HIT_HEIGHT = 50.dp
internal val BOARD_RESIZE_HIT_SIZE = BOARD_RESIZE_ARC_EXTENT * HANDLE_HOVER_SCALE

/** The handles' colour: a light bar on the glass, like a system window's grabber. */
internal val BOARD_HANDLE_COLOR = Color.White.copy(alpha = 0.9f)

/**
 * The options row that floats above a board, right-aligned with it: the size of its swatches, the
 * glass margin round them, the gap between them, how far the row clears the board's top edge, and
 * the height of the one card it may carry. `BoardOptions.kt` builds the row's size from these, so
 * its size is known before it is laid out — the 3D side needs it to stand the row above the board.
 *
 * The width follows from the swatches, the gaps and the margin — shrink the swatches and the row
 * shrinks with them. The reset card on Ideas spans the whole width under them.
 */
internal val BOARD_OPTIONS_SWATCH_SIZE = 56.dp
internal val BOARD_OPTIONS_PADDING = 22.dp
internal val BOARD_OPTIONS_SWATCH_GAP = 12.dp
internal val BOARD_OPTIONS_GAP = 16.dp
internal val BOARD_OPTIONS_CARD_HEIGHT = 56.dp

/** The round icon button beside a board's heading, and the inset that sizes the glyph inside it. */
internal val PANEL_ICON_BUTTON_SIZE = 44.dp
internal val PANEL_ICON_BUTTON_INSET = 10.dp
internal val PANEL_CARD_CORNER_RADIUS = 18.dp
internal val FLOATING_CARD_Z_OFFSET = 16.dp

/**
 * How far a text field stands off the glass — a quarter of a card's depth.
 *
 * A field is something you type *into*, so it should not stand as proud as a control you press, but
 * flush against the panel it read as painted on. Raise it towards [FLOATING_CARD_Z_OFFSET] and it
 * starts competing with the cards for attention.
 */
internal val FLOATING_FIELD_Z_OFFSET = 4.dp

/** How much a board's content clears the glass edge. Asymmetric: the title needs more room above. */
internal val BOARD_PADDING_SIDE = 36.dp
internal val BOARD_PADDING = PaddingValues(BOARD_PADDING_SIDE, 40.dp, BOARD_PADDING_SIDE, 36.dp)

/**
 * The widest a [BoardControl] grows: the room it has on a board of the default [BOARD_WIDTH]. A
 * board resized wider leaves its controls at this width, against its left edge, rather than
 * stretching them.
 */
internal val BOARD_CONTROL_MAX_WIDTH = BOARD_WIDTH - BOARD_PADDING_SIDE * 2
internal val BOARD_CONTENT_GAP = 26.dp

/**
 * The hairline under a [BoardTitle]: how far below the type it sits, how thick it is, and how far it
 * fades — it only has to separate the heading from the face, not compete with it.
 */
internal val BOARD_TITLE_RULE_GAP = 18.dp
internal val BOARD_TITLE_RULE_THICKNESS = 1.dp
internal const val BOARD_TITLE_RULE_ALPHA = 0.35f

/**
 * The strip along a board's top that its [BoardTitle] occupies: the top padding, the type, the
 * hairline, and the gap under it.
 *
 * Nothing in Compose reads this — the heading lays itself out. It exists so the **3D** side can keep
 * a note that lands on a board clear of its heading, which is something Compose has no way to tell
 * it. An approximation on purpose: it only has to be about right, and a number Compose could compute
 * would cost a measurement pass to find out.
 */
internal val BOARD_HEADER_BAND = 140.dp

/**
 * The extra strip under the Ideas board's heading taken by its composer — Write / Draw, the swatches,
 * the "Stick it!" card and the gaps around them — so a note dragged onto Ideas is kept off them.
 *
 * The same kind of approximation as [BOARD_HEADER_BAND], for everything in the composer **but its
 * square** — which is as wide as the board's content, so `StickyBoards.kt` adds it from the
 * board's width. ~56dp of Write / Draw, half a [BOARD_CONTENT_GAP], ~81dp of swatches, ~56dp of
 * card, their gaps and the board's bottom margin measure about 294dp. The Ideas board is never
 * allowed shorter than its heading, this and its square, so too small a number here would cut off
 * "Stick it!"; if the composer grows, grow this.
 */
internal val IDEAS_COMPOSER_FIXED = 300.dp

/** How many lines the Ideas board's square text field shows before it scrolls. */
internal const val IDEAS_FIELD_LINES = 7

/** The ring on the chosen card of a [PanelChoiceRow], and the gap between its cards. */
internal val PANEL_CHOICE_SELECTED_BORDER = 3.dp
internal val PANEL_CHOICE_GAP = 10.dp

/**
 * Ink: its width as a fraction of the area it is drawn on, and its colour on the pad. On a note it
 * is [STICKY_LABEL_COLOR], like the writing.
 */
internal const val INK_WIDTH_FRACTION = 0.02f

/**
 * The least distance, as a fraction of the pad, between two points kept in a stroke — well under a
 * millimetre on the pad and a fifth of one on a note, a tenth of the ink's width, so nothing visible
 * is lost.
 */
internal const val INK_MIN_STEP = 0.002f

/**
 * How much of the way from the pen to each new sample the pen moves — a moving average that irons
 * out the hand's tremor, which the ray magnifies into a wobble at arm's length. Lower is smoother
 * but trails the hand further behind; 1 is the raw ray.
 */
internal const val INK_SMOOTHING = 0.35f

/**
 * How much of a stroke's start and end may be a hook, in milliseconds: the flick the ray draws as
 * the hand jolts with the press and the release. Only cut if it turns away — see [trimHooks].
 */
internal const val INK_PRESS_TRIM_MILLIS = 50L
internal const val INK_RELEASE_TRIM_MILLIS = 80L

/**
 * How sharply a stroke's end has to turn away from the stroke to count as a hook and be cut, in
 * degrees — and how many points back the stroke's own direction is read over. Raise the angle if
 * real ends are still cut; lower it if hooks survive.
 */
internal const val INK_HOOK_ANGLE_DEGREES = 50.0
internal const val INK_HOOK_DIRECTION_POINTS = 3
/** The pad's ink: the notes' own ink colour, so a drawing looks on the pad as it will on the note. */
internal val PAD_INK_COLOR: Color get() = STICKY_LABEL_COLOR

/**
 * What each [StickyColor] looks like on its swatch. Opaque here; the swatch fades it over the
 * board's glass by [SWATCH_TINT_ALPHA] so it reads as tinted glass rather than a painted square.
 */
internal val StickyColor.swatch: Color
    get() =
        when (this) {
            StickyColor.Yellow -> Color(0xFFFFD84D)
            StickyColor.Green -> Color(0xFF6FD67A)
            StickyColor.Cyan -> Color(0xFF5FD3DB)
            StickyColor.Magenta -> Color(0xFFE86FE0)
        }

/**
 * The same colour as a material tint, for the note's 3D model — derived from [swatch] so a swatch
 * and the note it makes can never drift apart. Opaque: transparency on a note is the model's job,
 * not the colour's.
 */
internal val StickyColor.tint: Color4
    get() = swatch.let { Color4(it.red, it.green, it.blue, 1f) }

internal const val SWATCH_TINT_ALPHA = 0.75f
internal val SWATCH_GAP = 20.dp
internal val SWATCH_CORNER_RADIUS = 16.dp

/**
 * The mark on the selected swatch: a thick warm ring, and a soft glow of the same colour spilling
 * past the edge. The glow has to fit in [SWATCH_GAP] and in the board's padding, so keep
 * [SWATCH_GLOW_WIDTH] well under both.
 */
internal val SWATCH_SELECTED_BORDER = 5.dp
// A deep amber: a pale yellow ring vanished into the light glass once the labels went dark.
internal val SWATCH_SELECTED_COLOR = Color(0xFFD9900F)
internal val SWATCH_GLOW_WIDTH = 12.dp
internal const val SWATCH_GLOW_ALPHA = 0.6f

/**
 * How far the glow's layer stands in front of its swatch — see [ColorSwatchRow] for why it cannot
 * sit on or behind the swatch's glass.
 */
internal val SWATCH_GLOW_Z_LEAD = 0.dp

/**
 * How far inside the swatch's edge the glow starts, tucked in under the ring. At 0 the glow starts
 * exactly where the ring ends. Raise it to pull the glow closer — but with [SWATCH_GLOW_Z_LEAD] at 0
 * the tucked part shares the ring's depth and may flicker through it; keep it under
 * [SWATCH_SELECTED_BORDER] either way, or the glow reaches past the ring onto the colour.
 */
internal val SWATCH_GLOW_TUCK = 0.dp

internal val PANEL_MATERIAL = Material.Thin
internal val SUBPANEL_MATERIAL = Material.Regular

internal val PANEL_BACKGROUND_TINT = Color(0xFFFFC6B3).copy(alpha = 0.1f)
internal val SUBPANEL_BACKGROUND_TINT = Color(0xFFFFC6B3).copy(alpha = 0.1f)

/**
 * The text field's resting and focused tints — the cards' hue, a shade more present so an editable
 * field reads as deeper than a tappable card. Both stay translucent so the blur behind shows through;
 * SpatialUI's own defaults are opaque fills that would hide it.
 */
internal val PANEL_FIELD_BACKGROUND_TINT = Color(0xFFFFC6B3).copy(alpha = 0.16f)
internal val PANEL_FIELD_FOCUSED_TINT = Color(0xFFFFC6B3).copy(alpha = 0.28f)

/**
 * How far a disabled [PanelCard] fades. Deliberately gentler than SpatialUI's own `LocalDisableAlpha`
 * (0.3f): a card keeps its glass and its depth when disabled, so it only has to read as *off*, not as
 * absent.
 */
internal const val DISABLED_CARD_ALPHA = 0.45f

/**
 * Placeholder text sits well back from real input — it is a hint, not content, and the field it lives
 * in is already the most present surface on the panel.
 */
internal const val PANEL_PLACEHOLDER_ALPHA = 0.55f

/** The clear button's tap target in a text field, and the inset that sizes the glyph inside it. */
internal val FIELD_CLEAR_TARGET_SIZE = 40.dp
internal val FIELD_CLEAR_ICON_INSET = 9.dp

/**
 * How far the clear button sits in from the field's corner — the same padding SpatialUI puts round
 * its own trailing slot, so the button lands exactly where that slot would have put it.
 */
internal val FIELD_CLEAR_SLOT_INSET = 4.dp

/**
 * A soft light halo round the panels' dark text, so it keeps its edge where the blur behind the glass
 * turns busy or dark. (It was a dark drop shadow while the text was white.)
 */
internal val PANEL_TEXT_SHADOW =
    Shadow(color = Color.White.copy(alpha = 0.45f), offset = Offset(0f, 0f), blurRadius = 3f)

internal fun TextStyle.withPanelTextShadow(): TextStyle = copy(shadow = PANEL_TEXT_SHADOW)

// ---------------------------------------------------------------------------------------------
// Building blocks
// ---------------------------------------------------------------------------------------------

/**
 * The glass recipe, and the only copy of it.
 *
 * The order is load-bearing: `clip` first so the material and the tint follow the rounded corners,
 * then [backgroundMaterial] for the blur, then the tint on top of it, then `padding` so the content
 * clears the edge. Swapping any two of them flattens the glass.
 *
 * [GlassBoard] and [GlassDisc] differ in size, radius, material and margin — never
 * in this chain. Keeping it in one private function is what guarantees that.
 */
private fun Modifier.glassSurface(
    cornerRadius: Dp,
    material: Material,
    tint: Color,
    padding: PaddingValues,
): Modifier =
    clip(RoundedCornerShape(cornerRadius))
        .backgroundMaterial(true, material)
        .background(tint)
        .padding(padding)

/**
 * The panels' glass at board scale: a big, fixed-size surface meant to have things put on it.
 *
 * A board declares its **height** as well as its width: it is a wall, and its face has to exist
 * before anything is stuck to it.
 *
 * The size is a parameter because the user can resize a board — but whatever a caller passes has to
 * come from the board's `BoardLook`, because `StickyBoards.kt` reads the same state to work out
 * where the board's face is. A literal here would put the 3D placement out of step with the 2D face,
 * and nothing would catch it. The same goes for [tint], which comes from `BoardTint.glass`.
 */
@Composable
internal fun GlassBoard(
    modifier: Modifier = Modifier,
    width: Dp = BOARD_WIDTH,
    height: Dp = BOARD_HEIGHT,
    tint: Color = PANEL_BACKGROUND_TINT,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier =
            modifier
                .size(width, height)
                .glassSurface(
                    cornerRadius = BOARD_CORNER_RADIUS,
                    material = PANEL_MATERIAL,
                    tint = tint,
                    padding = BOARD_PADDING,
                ),
        verticalArrangement = Arrangement.spacedBy(BOARD_CONTENT_GAP),
        content = content,
    )
}

/**
 * A small floating panel of glass that fills whatever size it is given and stacks its controls —
 * a board's options row. Same recipe as [GlassBoard], at a board's own corner radius, with
 * [BOARD_OPTIONS_PADDING] round the controls and [BOARD_OPTIONS_SWATCH_GAP] between them.
 */
@Composable
internal fun GlassToolbar(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier =
            Modifier.fillMaxSize()
                .glassSurface(
                    cornerRadius = BOARD_CORNER_RADIUS,
                    material = PANEL_MATERIAL,
                    tint = PANEL_BACKGROUND_TINT,
                    padding = PaddingValues(BOARD_OPTIONS_PADDING),
                ),
        verticalArrangement = Arrangement.spacedBy(BOARD_OPTIONS_SWATCH_GAP),
        content = content,
    )
}

/**
 * The app's toolbar: a bar of the boards' glass, the guide and the language side by side, split by a
 * hairline so they read as two groups. It stands on the boards' arc and moves by a grab bar like a
 * board's (see `StickyBoards.kt`), so its size is fixed by the tokens — [APP_TOOLBAR_WIDTH] ×
 * [APP_TOOLBAR_HEIGHT] — rather than measured. Hold each control in a [ToolbarItem].
 */
@Composable
internal fun AppToolbarFrame(content: @Composable RowScope.() -> Unit) {
    Row(
        modifier =
            Modifier.fillMaxSize()
                .glassSurface(
                    cornerRadius = APP_TOOLBAR_CORNER_RADIUS,
                    material = PANEL_MATERIAL,
                    tint = PANEL_BACKGROUND_TINT,
                    padding = PaddingValues(APP_TOOLBAR_PADDING),
                ),
        horizontalArrangement = Arrangement.spacedBy(APP_TOOLBAR_GAP_INSIDE),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** The hairline between two groups on the [AppToolbarFrame] — the heading's rule, stood upright. */
@Composable
internal fun ToolbarDivider() {
    Box(
        modifier =
            Modifier.width(BOARD_TITLE_RULE_THICKNESS)
                .height(TOOLBAR_ITEM_HEIGHT * 0.7f)
                .background(PicoTheme.colorScheme.labelPrimary.copy(alpha = BOARD_TITLE_RULE_ALPHA))
    )
}

/** One control on the [AppToolbarFrame], at a fixed [width] and the toolbar's one height. */
@Composable
internal fun ToolbarItem(width: Dp, content: @Composable () -> Unit) {
    Box(modifier = Modifier.width(width).height(TOOLBAR_ITEM_HEIGHT)) { content() }
}

/**
 * A sign: a free-standing sheet of board glass, headed like a board, that the user reads and closes
 * — the getting-started guide. Its heading carries a close button where a board's carries "…", and
 * [footer] (a [NoticeFooter]) stays pinned to the bottom edge whatever the page holds. Fills
 * whatever size its panel was given ([NOTICE_WIDTH] × [NOTICE_HEIGHT]).
 */
@Composable
internal fun GlassNotice(
    title: String,
    closeDescription: String,
    onClose: () -> Unit,
    footer: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier =
            Modifier.fillMaxSize()
                .glassSurface(
                    cornerRadius = BOARD_CORNER_RADIUS,
                    material = PANEL_MATERIAL,
                    tint = PANEL_BACKGROUND_TINT,
                    padding = BOARD_PADDING,
                ),
        verticalArrangement = Arrangement.spacedBy(BOARD_CONTENT_GAP),
    ) {
        BoardTitle(
            text = title,
            optionsOpen = true,
            onOptionsToggle = onClose,
            toggleDescription = closeDescription,
        )
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(NOTICE_PARAGRAPH_GAP),
            content = content,
        )
        footer()
    }
}

/**
 * A paged sign's way through: Back on the left (left out on the first page, its room kept), one dot
 * per page in the middle with the current one filled, and Next — or, on the last page, [finishLabel]
 * — on the right.
 */
@Composable
internal fun NoticeFooter(
    page: Int,
    pageCount: Int,
    backLabel: String,
    nextLabel: String,
    finishLabel: String,
    onBack: () -> Unit,
    onNext: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(NOTICE_FOOTER_GAP),
    ) {
        Box(modifier = Modifier.width(NOTICE_FOOTER_BUTTON_WIDTH)) {
            if (page > 0) {
                PanelActionCard(
                    label = backLabel,
                    onClick = onBack,
                    modifier = Modifier.height(NOTICE_FOOTER_BUTTON_HEIGHT),
                )
            }
        }
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(NOTICE_DOT_GAP, Alignment.CenterHorizontally),
        ) {
            repeat(pageCount) { index ->
                Box(
                    modifier =
                        Modifier.size(NOTICE_DOT_SIZE)
                            .clip(CircleShape)
                            .background(
                                PicoTheme.colorScheme.labelPrimary.copy(
                                    alpha = if (index == page) 1f else NOTICE_DOT_IDLE_ALPHA
                                )
                            )
                )
            }
        }
        PanelActionCard(
            label = if (page == pageCount - 1) finishLabel else nextLabel,
            onClick = onNext,
            modifier = Modifier.width(NOTICE_FOOTER_BUTTON_WIDTH).height(NOTICE_FOOTER_BUTTON_HEIGHT),
        )
    }
}

/** A paragraph on a [GlassNotice]. */
@Composable
internal fun NoticeText(text: String) {
    Text(
        text = text,
        style = noticeTextStyle(),
        color = PicoTheme.colorScheme.labelPrimary,
    )
}

@Composable
private fun noticeTextStyle(weight: FontWeight? = null): TextStyle =
    PicoTheme.typography.bodyLargeMultiline
        .copy(fontSize = NOTICE_TEXT_SIZE, lineHeight = NOTICE_TEXT_LINE_HEIGHT, fontWeight = weight)
        .withPanelTextShadow()

/**
 * A term and what it means, side by side on a [GlassNotice] — one of the lanes. The terms share
 * one column width ([NOTICE_TERM_WIDTH]), so the meanings line up under each other.
 */
@Composable
internal fun NoticeTerm(term: String, meaning: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(NOTICE_TERM_GAP),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = term,
            modifier = Modifier.width(NOTICE_TERM_WIDTH),
            style = noticeTextStyle(FontWeight.SemiBold),
            color = PicoTheme.colorScheme.labelPrimary,
        )
        Text(
            text = meaning,
            modifier = Modifier.weight(1f),
            style = noticeTextStyle(),
            color = PicoTheme.colorScheme.labelPrimary,
        )
    }
}

/**
 * Holds one control on a board at no more than [BOARD_CONTROL_MAX_WIDTH], left-aligned. Narrower
 * than that, the control fills the board's width and shrinks with it; wider, it stays at its
 * default width against the left edge. Controls that fill their width ([ColorSwatchRow], [PanelActionCard]) fill
 * this instead of the board.
 */
@Composable
internal fun ColumnScope.BoardControl(content: @Composable () -> Unit) {
    Box(
        modifier =
            Modifier.align(Alignment.Start).widthIn(max = BOARD_CONTROL_MAX_WIDTH)
    ) {
        content()
    }
}

/**
 * A board's heading, sized to match the surface it names — centred over the
 * face and ruled off from it by a hairline, so the strip below reads as the board's open surface.
 *
 * With [onOptionsToggle], a [PanelIconButton] at the heading's end opens and closes the board's
 * options; [optionsOpen] swaps its glyph for a close mark. [hidden] takes the heading and the button
 * off while keeping their room — used while a board is being resized.
 *
 * Its height is what [BOARD_HEADER_BAND] approximates; grow the heading and grow that too, or new
 * notes will land on it.
 *
 * [toggleDescription] overrides the button's spoken label, for a heading whose button is not a
 * board's options — [GlassNotice]'s close.
 */
@Composable
internal fun BoardTitle(
    text: String,
    optionsOpen: Boolean = false,
    onOptionsToggle: (() -> Unit)? = null,
    hidden: Boolean = false,
    toggleDescription: String? = null,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(BOARD_TITLE_RULE_GAP),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            // A spacer as wide as the button on the other side, so the heading stays centred on
            // the board rather than on what is left of it.
            if (onOptionsToggle != null) Spacer(modifier = Modifier.size(PANEL_ICON_BUTTON_SIZE))
            Text(
                text = text,
                modifier = Modifier.weight(1f).alpha(if (hidden) 0f else 1f),
                style = PicoTheme.typography.headlineLarge.withPanelTextShadow(),
                color = PicoTheme.colorScheme.labelPrimary,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            // Hidden by leaving it out, not by alpha: its glass is composited outside the app process
            // and `alpha` cannot fade it. A spacer the same size holds its place, so nothing moves.
            if (onOptionsToggle != null && hidden) {
                Spacer(modifier = Modifier.size(PANEL_ICON_BUTTON_SIZE))
            } else if (onOptionsToggle != null) {
                PanelIconButton(
                    painter =
                        painterResource(
                            id =
                                if (optionsOpen) SpatialUIDesignR.drawable.ic_sui_close
                                else SpatialUIDesignR.drawable.ic_sui_badge_ellipsis
                        ),
                    contentDescription =
                        toggleDescription
                            ?: appString(if (optionsOpen) R.string.options_close else R.string.options_open),
                    onClick = onOptionsToggle,
                )
            }
        }
        Box(
            modifier =
                Modifier.fillMaxWidth()
                    .height(BOARD_TITLE_RULE_THICKNESS)
                    .background(PicoTheme.colorScheme.labelPrimary.copy(alpha = BOARD_TITLE_RULE_ALPHA))
        )
    }
}

/**
 * The card recipe every tappable thing on a panel repeats. Prefer this over SpatialUI's `Button`,
 * which reads as a flat control next to the glass.
 *
 * Tap works with no input plumbing anywhere: PICO OS delivers controller/hand ray hits on the
 * WindowContainer as ordinary pointer events, and each `AttachmentPanel` is a real `ComposeView`, so
 * from here on it is plain Compose click handling. The three spatial touches are [spatialHoverEffect]
 * (the hover highlight), `indication = LocalIndication.current` (SpatialUI's press glow) and
 * [controllerHapticFeedback] (controller rumble on press).
 *
 * PICO OS composites the hover highlight outside the app process, so any interactor — ray, hand, eye
 * — triggers it without the app ever learning where the user is looking. Order in the chain matters:
 * `clip` comes first so the material, the tint and the highlight all follow the rounded corners, and
 * [spatialHoverEffect] goes before `clickable` so it covers the same area the click does.
 *
 * A disabled card stays a card: same glass, same depth, same place on the panel. Only the things that
 * say "press me" go — the hover highlight and the click — and the whole card fades back. Switching the
 * blur off instead would make it read as missing rather than inactive. `enabled` defaults to true, so
 * a card that never passes it renders exactly as it did before this parameter existed.
 */
@Composable
internal fun PanelCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    selected: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                // Real depth: the card sits proud of the panel's glass surface, enabled or not.
                .offset(z = FLOATING_CARD_Z_OFFSET)
                .clip(RoundedCornerShape(PANEL_CARD_CORNER_RADIUS))
                .backgroundMaterial(true, SUBPANEL_MATERIAL)
                .alpha(if (enabled) 1f else DISABLED_CARD_ALPHA)
                .background(SUBPANEL_BACKGROUND_TINT)
                // The selected one of a [PanelChoiceRow] wears the swatches' warm ring, drawn after
                // the tint so it follows the same rounded corners.
                .then(
                    if (selected)
                        Modifier.border(
                            PANEL_CHOICE_SELECTED_BORDER,
                            SWATCH_SELECTED_COLOR,
                            RoundedCornerShape(PANEL_CARD_CORNER_RADIUS),
                        )
                    else Modifier
                )
                .spatialHoverEffect(enabled = enabled)
                .clickable(
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick,
                )
                // No condition needed: a disabled `clickable` emits no press interaction, so this
                // never fires.
                .controllerHapticFeedback(interactionSource = interactionSource)
                .padding(20.dp, 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/**
 * A [PanelCard] carrying one centred label — the panel's equivalent of a button, for actions that
 * need no icon and no second line.
 *
 * Centred with a [Spacer] on either side rather than a text alignment, so the label sits in the
 * middle of the card whatever its length.
 */
@Composable
internal fun PanelActionCard(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    PanelCard(onClick = onClick, modifier = modifier, enabled = enabled) {
        Spacer(modifier = Modifier.weight(1f))
        Text(
            text = label,
            style = PicoTheme.typography.bodyLarge.withPanelTextShadow(),
            color = PicoTheme.colorScheme.labelPrimary,
        )
        Spacer(modifier = Modifier.weight(1f))
    }
}

/**
 * A round [PanelCard]: one glyph on a disc of glass, standing as proud as a card and answering hover,
 * press and haptics the same way. For actions small enough to need no label.
 */
@Composable
internal fun PanelIconButton(
    painter: Painter,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Icon(
        painter = painter,
        contentDescription = contentDescription,
        modifier =
            modifier
                .size(PANEL_ICON_BUTTON_SIZE)
                .offset(z = FLOATING_CARD_Z_OFFSET)
                .clip(CircleShape)
                .backgroundMaterial(true, SUBPANEL_MATERIAL)
                .background(SUBPANEL_BACKGROUND_TINT)
                .spatialHoverEffect()
                .clickable(
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    role = Role.Button,
                    onClick = onClick,
                )
                .controllerHapticFeedback(interactionSource = interactionSource)
                .padding(PANEL_ICON_BUTTON_INSET),
        tint = PicoTheme.colorScheme.labelPrimary,
    )
}

/**
 * The panel's text input: the same glass recipe as [PanelCard], wrapped around SpatialUI's
 * `TextField`.
 *
 * It stands off the glass by [FLOATING_FIELD_Z_OFFSET] rather than a card's
 * [FLOATING_CARD_Z_OFFSET]: enough to separate it from the panel, not so much that it competes with
 * the controls you actually press.
 *
 * `cornerRadius` has to be passed explicitly. The field paints its own background behind the text,
 * and its default radius comes from a SpatialUI design token that does not match
 * [PANEL_CARD_CORNER_RADIUS] — leave it out and the inner background disagrees with the outer clip.
 *
 * The field already brings its own hover, press indication and controller haptics, so nothing is
 * added here beyond the material and the tints.
 *
 * [lines] is how tall it is: 1 is a single scrolling strip, more makes a box that wraps.
 *
 * [fit] cuts every new value down to what the caller accepts — truncating rather than rejecting, so
 * pasting something long keeps the part that fits instead of dropping the lot. The caller sets it,
 * because how much text is too much depends on what the text is for, not on how the field looks.
 */
@Composable
internal fun PanelTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    fit: (String) -> String = { it },
    lines: Int = 1,
    onSubmit: (() -> Unit)? = null,
    square: Boolean = false,
) {
    val focusManager = LocalFocusManager.current
    // The glass goes on a Box round the field rather than on the field itself, so the clear button
    // can be laid over the field's corner and still stand at the same depth, inside the same clip.
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .then(if (square) Modifier.aspectRatio(1f) else Modifier)
                .offset(z = FLOATING_FIELD_Z_OFFSET)
                .clip(RoundedCornerShape(PANEL_CARD_CORNER_RADIUS))
                .backgroundMaterial(true, SUBPANEL_MATERIAL)
    ) {
        TextField(
            value = value,
            onValueChange = { onValueChange(fit(it)) },
            // Square, the field fills the box's height too — its minimum is then the box, whatever
            // `lines` would have made it.
            modifier = if (square) Modifier.fillMaxSize() else Modifier.fillMaxWidth(),
            placeholder = {
                // No shadow here, unlike every other label: the shadow lifts text off the glass, and
                // a hint is meant to sit back into it.
                //
                // `minLines` is what puts a multi-line hint at the top. SpatialUI centres the text
                // area's content vertically with no public way to change it, so a one-line hint
                // would float in the middle of the box; as tall as the field, it starts where the
                // first typed line will.
                Text(
                    text = placeholder,
                    style = PicoTheme.typography.bodyLarge,
                    color = PicoTheme.colorScheme.labelPrimary.copy(alpha = PANEL_PLACEHOLDER_ALPHA),
                    minLines = lines,
                    maxLines = lines,
                )
            },
            // The field's own clear button draws a fixed dark circle — its icon is hardcoded to
            // `tint = Color.Unspecified`, so there is no colour to pass. So it is turned off and
            // replaced below. The trailing slot only reserves the room: SpatialUI centres it
            // vertically, which is wrong for a box of several lines, so the button itself is laid
            // over the field instead. The slot is always there so the text never runs under it.
            clearable = false,
            trailingContent = { Spacer(modifier = Modifier.size(FIELD_CLEAR_TARGET_SIZE)) },
            textStyle = PicoTheme.typography.bodyLarge.withPanelTextShadow(),
            // More than one line makes it a fixed-height box that wraps and then scrolls, rather
            // than a strip that grows with the text and shoves the rest of the panel down.
            singleLine = lines == 1,
            minLines = lines,
            maxLines = lines,
            cornerRadius = PANEL_CARD_CORNER_RADIUS,
            colors =
                TextFieldDefaults.textFieldColors(
                    textColor = PicoTheme.colorScheme.labelPrimary,
                    backgroundColor = PANEL_FIELD_BACKGROUND_TINT,
                    focusedColor = PANEL_FIELD_FOCUSED_TINT,
                    placeholderColor =
                        PicoTheme.colorScheme.labelPrimary.copy(alpha = PANEL_PLACEHOLDER_ALPHA),
                ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onSubmit?.invoke() }),
        )
        if (value.isNotEmpty()) {
            // Top right for a box of lines, level with the first one; middle right for a single
            // strip, where the slot would have put it anyway.
            FieldClearButton(
                alignment = if (lines == 1) Alignment.CenterEnd else Alignment.TopEnd,
                // Clearing the field ends the edit: drop focus so the system keyboard goes away
                // with it.
                onClick = {
                    onValueChange("")
                    focusManager.clearFocus()
                },
            )
        }
    }
}

/**
 * The ✕ laid over a field's corner that empties it — the text field's and the drawing pad's. The
 * theme's own close glyph, tinted to the theme: SpatialUI's built-in clear button is hardcoded to
 * a dark drawable.
 */
@Composable
private fun BoxScope.FieldClearButton(alignment: Alignment, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    Icon(
        painter = painterResource(id = SpatialUIDesignR.drawable.ic_sui_close),
        contentDescription = appString(R.string.clear),
        modifier =
            Modifier.align(alignment)
                .padding(FIELD_CLEAR_SLOT_INSET)
                .size(FIELD_CLEAR_TARGET_SIZE)
                .clip(CircleShape)
                .spatialHoverEffect()
                .clickable(
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    role = Role.Button,
                    onClick = onClick,
                )
                .controllerHapticFeedback(interactionSource = interactionSource)
                .padding(FIELD_CLEAR_ICON_INSET),
        tint = PicoTheme.colorScheme.labelPrimary,
    )
}

// ---------------------------------------------------------------------------------------------
// The Ideas composer: write or draw
// ---------------------------------------------------------------------------------------------

/**
 * A column as wide as the board's content for the composer's square and the choice above it. The
 * square is as wide as the column and as tall as it is wide, so it grows and shrinks with the board
 * — `StickyBoards.kt` keeps the board tall enough for it.
 */
@Composable
internal fun SquarePadColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(BOARD_CONTENT_GAP / 2),
        content = content,
    )
}

/**
 * A row of [PanelCard]s of which exactly one is chosen — the composer's Write / Draw, the language
 * on the toolbar. The chosen card wears the swatches' ring. [cardHeight], when given, fixes the
 * cards' height — for a row whose panel is sized from tokens before it is laid out.
 */
@Composable
internal fun PanelChoiceRow(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    cardHeight: Dp? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(PANEL_CHOICE_GAP),
    ) {
        labels.forEachIndexed { index, label ->
            PanelCard(
                onClick = { onSelect(index) },
                modifier = Modifier.weight(1f).then(cardHeight?.let { Modifier.height(it) } ?: Modifier),
                selected = index == selectedIndex,
            ) {
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = label,
                    style = PicoTheme.typography.bodyLarge.withPanelTextShadow(),
                    color = PicoTheme.colorScheme.labelPrimary,
                )
                Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

/**
 * The square pad a note is drawn on: the text field's glass, the same size as the square field it
 * stands in for, with ink that follows the finger or ray.
 *
 * Every stroke is stored as fractions of the pad ([InkStroke]), so the drawing lands the same on the
 * note — see [drawInk]. A stroke is added to [strokes] when it ends; while it is being drawn it is
 * held here, so the list (and whatever reads it) only changes once per stroke. The ✕ in the corner
 * clears the drawing, as the text field's clears the text.
 *
 * Plain Compose drag: the pad is part of the Ideas board's panel, outside the sticky root, so the
 * spatial drag that moves notes never sees it.
 */
@Composable
internal fun DrawingPad(strokes: SnapshotStateList<InkStroke>, placeholder: String) {
    val current = remember { mutableStateListOf<Offset>() }
    Box(
        modifier =
            Modifier.fillMaxWidth()
                .aspectRatio(1f)
                .offset(z = FLOATING_FIELD_Z_OFFSET)
                .clip(RoundedCornerShape(PANEL_CARD_CORNER_RADIUS))
                .backgroundMaterial(true, SUBPANEL_MATERIAL)
                .background(PANEL_FIELD_BACKGROUND_TINT)
    ) {
        if (strokes.isEmpty() && current.isEmpty()) {
            Text(
                text = placeholder,
                modifier = Modifier.align(Alignment.Center),
                style = PicoTheme.typography.bodyLarge,
                color = PicoTheme.colorScheme.labelPrimary.copy(alpha = PANEL_PLACEHOLDER_ALPHA),
            )
        }
        Canvas(
            modifier =
                Modifier.fillMaxSize().pointerInput(strokes) {
                    fun fraction(at: Offset) =
                        Offset(
                            (at.x / size.width).coerceIn(0f, 1f),
                            (at.y / size.height).coerceIn(0f, 1f),
                        )
                    // Its own gesture rather than `detectDragGestures`: that one waits for the
                    // pointer to travel a touch slop before it starts, which ate the start of every
                    // stroke and left a tap with no dot. This inks from the moment the pen is down.
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        // When each kept point was sampled, alongside [current], for the trim.
                        val times = mutableListOf<Long>()
                        // The pen: where the ink is, which trails the raw ray — see [INK_SMOOTHING].
                        var pen = fraction(down.position)
                        current.clear()
                        current.add(pen)
                        times.add(down.uptimeMillis)
                        var upTime = down.uptimeMillis

                        // Smooths a sample into the pen, and keeps the pen's place once it has
                        // moved a little from the last point kept — so a hand held still does not
                        // pile up points (and file size) for nothing.
                        fun extend(at: Offset, time: Long) {
                            pen += (fraction(at) - pen) * INK_SMOOTHING
                            if ((pen - current.last()).getDistance() >= INK_MIN_STEP) {
                                current.add(pen)
                                times.add(time)
                            }
                        }
                        try {
                            while (true) {
                                val change =
                                    awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                                        ?: break
                                // Every move the system batched into this event, not only the
                                // last: at the ray's rate these are most of the stroke's points.
                                change.historical.forEach { extend(it.position, it.uptimeMillis) }
                                extend(change.position, change.uptimeMillis)
                                upTime = change.uptimeMillis
                                change.consume()
                                if (!change.pressed) break
                            }
                        } finally {
                            val stroke =
                                trimHooks(current.toList(), times, down.uptimeMillis, upTime)
                            if (stroke.isNotEmpty()) strokes.add(stroke)
                            current.clear()
                        }
                    }
                }
        ) {
            drawInk(strokes, PAD_INK_COLOR)
            drawInk(listOf(current), PAD_INK_COLOR)
        }
        if (strokes.isNotEmpty()) {
            FieldClearButton(alignment = Alignment.TopEnd, onClick = { strokes.clear() })
        }
    }
}


/**
 * A stroke with the hooks cut off its ends — and only the hooks.
 *
 * Pressing and letting go jolt the hand, and the ray with it, so a stroke can start or end with a
 * short flick off in another direction. The first [INK_PRESS_TRIM_MILLIS] and last
 * [INK_RELEASE_TRIM_MILLIS] are where that happens, but cutting them blindly also cut the real ends
 * of every stroke — the ink seemed to shrink back as it was let go. So an end is cut only if it
 * **turns** away from the stroke by more than [INK_HOOK_ANGLE_DEGREES]; an end that carries on the
 * way the stroke was going is drawing, and stays. A stroke too short to tell is kept whole.
 */
private fun trimHooks(
    points: List<Offset>,
    times: List<Long>,
    downTime: Long,
    upTime: Long,
): List<Offset> {
    val first = times.indexOfFirst { it >= downTime + INK_PRESS_TRIM_MILLIS }
    val last = times.indexOfLast { it <= upTime - INK_RELEASE_TRIM_MILLIS }
    if (first < 0 || last < 0 || last - first < 2) return points

    // Whether [end] turns away from the stroke's own direction [along] by more than the hook angle.
    fun isHook(along: Offset, end: Offset): Boolean {
        val a = along.getDistance()
        val e = end.getDistance()
        if (a < INK_MIN_STEP || e < INK_MIN_STEP) return false
        val cosine = (along.x * end.x + along.y * end.y) / (a * e)
        return cosine < cos(Math.toRadians(INK_HOOK_ANGLE_DEGREES)).toFloat()
    }
    val reach = INK_HOOK_DIRECTION_POINTS
    // The start: the flick into the stroke, against the way the stroke then goes.
    val headHooks = isHook(points[minOf(first + reach, last)] - points[first], points[first] - points[0])
    // The end: the flick out of the stroke, against the way it was going.
    val tailHooks = isHook(points[last] - points[maxOf(last - reach, first)], points.last() - points[last])
    return points.subList(if (headHooks) first else 0, (if (tailHooks) last else points.lastIndex) + 1)
}

/**
 * Draws [strokes] — fractions of the area ([InkStroke]) — across this whole draw area, with round
 * ends and joins.
 *
 * **Each stroke is a Catmull-Rom spline through its points**, not lines from point to point. A ray
 * delivers its samples far apart when the hand moves fast, and straight segments showed every
 * sample as a corner. The spline passes through every point and leaves each in the direction its
 * neighbours point, so a stroke reads as one curve however sparse its samples. Each span from
 * point i to i + 1 is the cubic Bézier with controls `p[i] + (p[i+1] − p[i−1]) / 6` and
 * `p[i+1] − (p[i+2] − p[i]) / 6`; the ends reuse the end point as their missing neighbour. The line's width is a fraction of the area ([INK_WIDTH_FRACTION]), so a drawing
 * keeps its weight on the pad, on the note, and on a note brought up close.
 */
internal fun DrawScope.drawInk(strokes: List<InkStroke>, color: Color) {
    val width = size.minDimension * INK_WIDTH_FRACTION
    strokes.forEach { stroke ->
        if (stroke.isEmpty()) return@forEach
        val points = stroke.map { Offset(it.x * size.width, it.y * size.height) }
        if (points.size == 1) {
            drawCircle(color = color, radius = width / 2, center = points.first())
            return@forEach
        }
        val path =
            Path().apply {
                moveTo(points.first().x, points.first().y)
                for (i in 0 until points.size - 1) {
                    val before = points[maxOf(i - 1, 0)]
                    val from = points[i]
                    val to = points[i + 1]
                    val after = points[minOf(i + 2, points.lastIndex)]
                    // A point given twice marks a sharp corner: the span into it ends along the
                    // edge coming in, the span out of it starts along the edge going out. The
                    // empty span between the two copies would draw a tiny loop; it is skipped.
                    if (from == to) continue
                    val c1 = from + (to - before) / 6f
                    val c2 = to - (after - from) / 6f
                    cubicTo(c1.x, c1.y, c2.x, c2.y, to.x, to.y)
                }
            }
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

/**
 * A row of colour swatches, exactly one of them selected — a radio group drawn as tinted glass.
 *
 * Each swatch takes an equal share of the width and stays square, so the row fills whatever it is
 * placed in. It is built the way [PanelCard] is — depth, then `clip`, material, tint, hover, then the
 * click and the haptics — with `selectable` in place of `clickable` so accessibility reads it as a
 * choice among options rather than as four buttons.
 *
 * The selected one carries a ring ([SWATCH_SELECTED_BORDER]), drawn after the tint so it follows the
 * same rounded corners, and a glow ([selectionGlow]) that lives outside the swatch's edge.
 *
 * **The glow is a separate layer, [SWATCH_GLOW_Z_LEAD] in front of the swatch — never drawn on
 * it.** The OS builds a `backgroundMaterial` blur from whatever sits *behind* the surface. Drawn on the
 * swatch itself (before its clip), the glow ends up behind the glass, and the blur picks it up and
 * smears it inwards: yellow streaks fanning in from the corners. In front, there is nothing yellow
 * behind the glass left to blur. The glow layer has no pointer handling, so taps fall through it to
 * the swatch.
 *
 * **That layer is also grown by the glow's width on every side.** A z offset gives its content a
 * layer of its own, and the layer is cut to the node's bounds — so at the swatch's size, everything
 * drawn outside the edge was lost except in the rounded corners, where the square bounds still had
 * room, and the glow showed as four fans in the corners.
 */
@Composable
internal fun ColorSwatchRow(
    colors: List<Color>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    gap: Dp = SWATCH_GAP,
) {
    Row(
        modifier = modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(gap),
    ) {
        colors.forEachIndexed { index, color ->
            Swatch(
                color = color,
                selected = index == selectedIndex,
                onClick = { onSelect(index) },
                modifier = Modifier.weight(1f).aspectRatio(1f),
            )
        }
    }
}

/** One swatch: its face and, when selected, its glow — see [ColorSwatchRow]. */
@Composable
private fun Swatch(color: Color, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val interactionSource = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(SWATCH_CORNER_RADIUS)
    Box(modifier = modifier) {
        SwatchFace(
            color = color,
            selected = selected,
            shape = shape,
            interactionSource = interactionSource,
            onClick = onClick,
        )
        if (selected) {
            Box(
                modifier =
                    Modifier.matchParentSize()
                        // Grown first, so the layer the z offset creates is big enough to hold the
                        // glow — see [outgrow].
                        .outgrow(SWATCH_GLOW_WIDTH)
                        .offset(z = FLOATING_CARD_Z_OFFSET + SWATCH_GLOW_Z_LEAD)
                        .selectionGlow(SWATCH_CORNER_RADIUS, inset = SWATCH_GLOW_WIDTH)
            )
        }
    }
}

/** One swatch's glass, colour, ring and click — everything but the glow, see [ColorSwatchRow]. */
@Composable
private fun BoxScope.SwatchFace(
    color: Color,
    selected: Boolean,
    shape: RoundedCornerShape,
    interactionSource: MutableInteractionSource,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            Modifier.matchParentSize()
                .offset(z = FLOATING_CARD_Z_OFFSET)
                .clip(shape)
                .backgroundMaterial(true, SUBPANEL_MATERIAL)
                .background(color.copy(alpha = SWATCH_TINT_ALPHA))
                .then(
                    if (selected)
                        Modifier.border(SWATCH_SELECTED_BORDER, SWATCH_SELECTED_COLOR, shape)
                    else Modifier
                )
                .spatialHoverEffect()
                .selectable(
                    selected = selected,
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    role = Role.RadioButton,
                    onClick = onClick,
                )
                .controllerHapticFeedback(interactionSource = interactionSource)
    )
}

/**
 * Lays this node out [by] larger on every side than the space it was given, centred on it, without
 * taking up any more room in the layout. Anything after it in the chain — a z offset's layer, a
 * draw — sees the grown bounds; the siblings see the original ones.
 */
private fun Modifier.outgrow(by: Dp): Modifier = layout { measurable, constraints ->
    val grow = by.roundToPx()
    val placeable =
        measurable.measure(
            Constraints.fixed(constraints.maxWidth + 2 * grow, constraints.maxHeight + 2 * grow)
        )
    layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(-grow, -grow) }
}

/**
 * A soft halo of [SWATCH_SELECTED_COLOR] round the outside of a rounded rectangle.
 *
 * Drawn as a stack of thin rounded-rect strokes, each one a step further out and fainter than the
 * last, rather than with a blur: it is plain canvas drawing, so it renders the same on every device.
 * The strokes start [SWATCH_GLOW_TUCK] *inside* the shape's edge, so the halo tucks in under the
 * swatch's ring rather than starting where the ring ends — seen at an angle, the two sit at slightly
 * different depths, and meeting edge to edge they let the board show through as a dark seam. Past
 * the tuck, nothing is painted inside the shape: the swatch's own colour shows through.
 *
 * The rectangle is this node's bounds shrunk by [inset] — pass the amount it was grown by with
 * [outgrow], so the glow hugs the swatch rather than the grown layer.
 */
private fun Modifier.selectionGlow(cornerRadius: Dp, inset: Dp = 0.dp): Modifier = drawBehind {
    val edge = inset.toPx()
    val radius = cornerRadius.toPx()
    val tuck = SWATCH_GLOW_TUCK.toPx()
    val band = SWATCH_GLOW_WIDTH.toPx() / SWATCH_GLOW_STEPS
    for (step in 0 until SWATCH_GLOW_STEPS) {
        val out = (step + 0.5f) * band - tuck
        val fade = 1f - step.toFloat() / SWATCH_GLOW_STEPS
        drawRoundRect(
            color = SWATCH_SELECTED_COLOR.copy(alpha = SWATCH_GLOW_ALPHA * fade * fade),
            topLeft = Offset(edge - out, edge - out),
            size = Size(size.width - 2 * edge + 2 * out, size.height - 2 * edge + 2 * out),
            cornerRadius = CornerRadius(radius + out),
            style = Stroke(width = band),
        )
    }
}

/** How many strokes [selectionGlow] is built from — enough that the steps do not show. */
private const val SWATCH_GLOW_STEPS = 8

// ---------------------------------------------------------------------------------------------
// Board handles
// ---------------------------------------------------------------------------------------------

/**
 * The bar a board is moved by: a short painted pill, like a system window's grabber, centred in
 * its hit area ([BOARD_GRAB_HIT_WIDTH] × [BOARD_GRAB_HIT_HEIGHT]) — the pill's own size, with room
 * to grow when hovered.
 *
 * **It lights up under the gaze.** The hit area is a hover *trigger* and the pill a hover
 * *responder* in one [SpatialHoverEffectGroup], so looking at the area brightens and grows the
 * pill ([handleHover]). The area's own effect changes nothing
 * visible; it only has to exist for the area to count as hovered.
 *
 * Nothing here takes input of its own: the input comes in through [modifier] — see
 * `BoardHandles.kt`.
 *
 * [hidden] draws nothing while keeping the area — the handle being dragged by its panel, whose stand-in
 * shows the bar meanwhile. [stand] is that stand-in: the drawing alone, with no hover and no
 * hit-area paint.
 */
@Composable
internal fun GlassGrabBar(
    modifier: Modifier = Modifier,
    hidden: Boolean = false,
    stand: Boolean = false,
) {
    val group = remember { SpatialHoverEffectGroup.obtain() }
    Box(
        modifier =
            modifier.fillMaxSize().then(if (stand) Modifier else Modifier.hoverTrigger(group)),
        contentAlignment = Alignment.Center,
    ) {
        if (!hidden) Box(
            modifier =
                Modifier.size(BOARD_GRAB_BAR_WIDTH, BOARD_GRAB_BAR_HEIGHT)
                    .handleHover(group, TransformOrigin.Center)
                    // Painted, not glass: a `backgroundMaterial` is composited outside the app, and
                    // the hover's scale and alpha never reached it — the glass bar stayed put while
                    // the painted arc grew. Painted, the two handles match in every way.
                    .background(BOARD_HANDLE_COLOR, RoundedCornerShape(BOARD_GRAB_BAR_HEIGHT / 2))
        )
    }
}

/**
 * The mark a board is resized by: a quarter arc running round the outside of the board's rounded
 * lower-right corner, in the top-left of its hit area ([BOARD_RESIZE_HIT_SIZE]).
 *
 * Drawn about the panel's top-left point, which `StickyBoards.kt` stands on the centre of the
 * board's corner — so the arc is concentric with the corner, [BOARD_RESIZE_ARC_GAP] outside it.
 * Plain canvas, no glass: a stroke this thin reads better as a line than as a surface. Lights up
 * under the gaze like the bar, growing out from the corner's centre.
 */
@Composable
internal fun GlassResizeCorner(
    modifier: Modifier = Modifier,
    hidden: Boolean = false,
    stand: Boolean = false,
) {
    val group = remember { SpatialHoverEffectGroup.obtain() }
    Box(
        modifier =
            modifier.fillMaxSize().then(if (stand) Modifier else Modifier.hoverTrigger(group))
    ) {
        if (!hidden) Box(
            modifier =
                Modifier.size(BOARD_RESIZE_ARC_EXTENT)
                    .handleHover(group, TransformOrigin(0f, 0f))
                    .drawBehind {
                        val radius = (BOARD_CORNER_RADIUS + BOARD_RESIZE_ARC_GAP).toPx()
                        drawArc(
                            color = BOARD_HANDLE_COLOR,
                            startAngle = 0f,
                            sweepAngle = 90f,
                            useCenter = false,
                            topLeft = Offset(-radius, -radius),
                            size = Size(2 * radius, 2 * radius),
                            style =
                                Stroke(width = BOARD_RESIZE_ARC_WIDTH.toPx(), cap = StrokeCap.Round),
                        )
                    }
        )
    }
}


/**
 * Makes this node a hover *trigger* of [group]: hovering it lights the group's responders. Its own
 * effect leaves it as it is — it is invisible anyway; it only has to be there for the system to
 * count the node as hoverable.
 */
private fun Modifier.hoverTrigger(group: SpatialHoverEffectGroup): Modifier =
    spatialHoverEffectGroup(group.behavior(SpatialHoverEffectGroup.Behavior.Trigger))
        .spatialHoverEffect { alpha(1f) }

/**
 * A handle's drawing as a hover *responder* of [group]: dim at rest ([HANDLE_IDLE_ALPHA]), fully
 * opaque and [HANDLE_HOVER_SCALE] bigger — grown about [origin] — while the group is hovered.
 */
private fun Modifier.handleHover(group: SpatialHoverEffectGroup, origin: TransformOrigin): Modifier =
    spatialHoverEffectGroup(group.behavior(SpatialHoverEffectGroup.Behavior.Responder))
        .spatialHoverEffect { hover ->
            animation { scale(if (hover.isActive) HANDLE_HOVER_SCALE else 1f, origin) }
            alpha(if (hover.isActive) 1f else HANDLE_IDLE_ALPHA)
        }

// ---------------------------------------------------------------------------------------------
// Trash
// ---------------------------------------------------------------------------------------------

/**
 * The trash's diameter, and the glyph's inside it. `StickyTrash.kt` reads [TRASH_SIZE] to know how
 * big the face a note is dropped on is — the same token-sharing rule as the boards'.
 */
internal val TRASH_SIZE = 120.dp
internal val TRASH_ICON_SIZE = 56.dp

/**
 * The glyph's colour at rest — a mid grey, so the trash reads as waiting — and while a note is over
 * the disc, when it darkens to the text's ink. Both opaque: the change is in strength, not in
 * transparency. Dark on the light glass, like every label on it.
 */
internal val TRASH_ICON_COLOR = Color(0xFF8A8280)
internal val TRASH_ICON_HIGHLIGHT_COLOR = Color(0xFF2A2321)

/**
 * A round piece of the panels' glass with one glyph centred on it — the trash. Not a [PanelCard]:
 * nothing taps it, a note is dropped on it, so it carries no hover, no click and no z offset.
 *
 * The same [glassSurface] chain as every panel, with the corner radius at half the size to make the
 * circle. The glyph is tinted, so the artwork only has to supply its shape.
 *
 * [highlighted] lights the glyph from [TRASH_ICON_COLOR] to [TRASH_ICON_HIGHLIGHT_COLOR], over the
 * same time the trash's scale takes to settle ([EASE_SCALE_SETTLE_MILLIS]) so the two read as one
 * motion. An ease-out, because the scale is an exponential ease: fast start, long tail. A fraction
 * is animated and the colour mixed from it, rather than animating the colour itself, so this needs
 * nothing beyond `animation-core`.
 */
@Composable
internal fun GlassDisc(
    painter: Painter,
    contentDescription: String?,
    highlighted: Boolean,
    modifier: Modifier = Modifier,
) {
    val light by
        animateFloatAsState(
            targetValue = if (highlighted) 1f else 0f,
            animationSpec =
                tween(durationMillis = EASE_SCALE_SETTLE_MILLIS.toInt(), easing = LinearOutSlowInEasing),
            label = "trashIconLight",
        )
    Box(
        modifier =
            modifier
                .size(TRASH_SIZE)
                .glassSurface(
                    cornerRadius = TRASH_SIZE / 2,
                    material = PANEL_MATERIAL,
                    tint = PANEL_BACKGROUND_TINT,
                    padding = PaddingValues(0.dp),
                ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painter,
            contentDescription = contentDescription,
            modifier = Modifier.size(TRASH_ICON_SIZE),
            tint = lerp(TRASH_ICON_COLOR, TRASH_ICON_HIGHLIGHT_COLOR, light),
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Sticky notes
// ---------------------------------------------------------------------------------------------

/**
 * How much of the note's face the writing area covers.
 *
 * The text rides on a real panel surface that PICO OS composites, not on paint applied to the model,
 * so any part of it past the note's edge shows as a rim around the paper. Keeping this under 1 leaves
 * a margin and hides the panel behind the note it is stuck to.
 */
internal const val STICKY_LABEL_FACE_FRACTION = 0.9f

/**
 * The size the note's writing area is **laid out** at, in meters — not the size it ends up.
 *
 * Derived from [STICKY_REFERENCE_SIZE_METERS], a constant, so this never changes. That is the whole
 * trick behind a note whose text shrinks with it: declare the panel once, at a fixed size, and let
 * [STICKY_LABEL_SCALE] shrink the finished panel in 3D. Everything on it — the type, the padding,
 * where the lines wrap — then scales as one, the way shrinking a photograph scales what is in it.
 *
 * Deriving it from [STICKY_SIZE_METERS] instead is the trap: the panel would get physically smaller
 * while the type inside stayed authored in sp, so the text would grow relative to the paper and run
 * out of room.
 */
internal const val STICKY_LABEL_REFERENCE_SIZE_METERS =
    STICKY_REFERENCE_SIZE_METERS * STICKY_LABEL_FACE_FRACTION

/** Keeps the text off the note's edge, where the paper curls in the models. */
internal val STICKY_LABEL_PADDING = 12.dp

/**
 * Ink, not UI: a note is opaque paper, so its text does not follow the panels' light label colour.
 * A soft near-black rather than pure black, which reads harsh on the tinted paper.
 */
internal val STICKY_LABEL_COLOR = Color(0xFF4B4343)

/**
 * Lines a note shows before the rest is elided.
 *
 * Text past this is cut, not shrunk, so this has to keep up with the field's own character limit —
 * see `STICKY_NOTE_MAX_LENGTH` in `IdeasBoardPanel.kt`. A note the field accepted but the paper
 * cannot show is the failure mode to watch for.
 */
internal const val STICKY_LABEL_MAX_LINES = 6

/**
 * The ink's size and line spacing — the theme's `bodyLargeMultiline` (16sp on 24sp) a step up, the
 * same 1.5 ratio kept. Six lines at this height (162sp) fit where seven of the theme's (168sp) did.
 *
 * Laid out against the fixed reference panel, so this is the writing's size *relative to the
 * paper*: raise it and fewer characters fit, so [STICKY_LABEL_MAX_LINES] and
 * `STICKY_NOTE_MAX_LENGTH` have to come down with it. To resize note and text together, turn
 * `STICKY_SIZE_METERS` instead.
 */
internal val STICKY_LABEL_FONT_SIZE = 20.sp
internal val STICKY_LABEL_LINE_HEIGHT = 27.sp

/**
 * The ink's weight — one step heavier than the theme's 500, so the writing holds up at a distance.
 * Onest is wired with every weight from 100 to 900 (`VibeLabTheme.kt`), so any is drawn true rather
 * than synthesised. Heavier glyphs are wider: going past SemiBold may fit fewer characters a line.
 */
internal val STICKY_LABEL_FONT_WEIGHT = FontWeight.SemiBold

/**
 * A note's text, riding on the model as an attachment panel.
 *
 * No [withPanelTextShadow] here, unlike every panel label: the shadow exists to lift light text off
 * glass, and ink on paper does not want one.
 */
@Composable
internal fun StickyLabel(text: String, strokes: List<InkStroke>) {
    Box(
        // Fills whatever the panel was declared as, so the size lives in one place —
        // [STICKY_LABEL_REFERENCE_SIZE_METERS] — rather than being repeated here in dp.
        modifier = Modifier.fillMaxSize().padding(STICKY_LABEL_PADDING),
        contentAlignment = Alignment.Center,
    ) {
        // The drawing first, so the writing reads over it. It fills the label's square as it filled
        // the pad's — see [drawInk].
        if (strokes.isNotEmpty()) {
            Canvas(modifier = Modifier.matchParentSize()) { drawInk(strokes, STICKY_LABEL_COLOR) }
        }
        Text(
            text = text,
            style =
                PicoTheme.typography.bodyLargeMultiline.copy(
                    fontSize = STICKY_LABEL_FONT_SIZE,
                    lineHeight = STICKY_LABEL_LINE_HEIGHT,
                    fontWeight = STICKY_LABEL_FONT_WEIGHT,
                ),
            color = STICKY_LABEL_COLOR,
            textAlign = TextAlign.Center,
            maxLines = STICKY_LABEL_MAX_LINES,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
