package com.pico.theelectricfactory.vibelab.content

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import com.pico.theelectricfactory.vibelab.R

/**
 * The trash under the boards: drop a note on it to delete it.
 *
 * Content only, like every panel — [GlassDisc] comes from `PanelStyle.kt`. It is not a button:
 * nothing here takes input. Whether it shows, and how big it is, is the 3D side's business — the
 * drag scales its entity, see `StickyTrash.kt`.
 *
 * [highlighted] is passed as the `State` itself, not its value, and read only here: that is what
 * keeps a note crossing the trash from recomposing [HomeVolume], which would drop the text field's
 * focus.
 */
@Composable
internal fun TrashCanPanel(highlighted: State<Boolean>, modifier: Modifier = Modifier) {
    GlassDisc(
        painter = painterResource(R.drawable.ic_trash),
        contentDescription = appString(R.string.trash),
        highlighted = highlighted.value,
        modifier = modifier,
    )
}
