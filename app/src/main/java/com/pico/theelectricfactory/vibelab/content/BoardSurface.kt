package com.pico.theelectricfactory.vibelab.content

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.key
import com.pico.spatial.core.ecs.AttachmentPanelComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.ui.foundation.content.attachmentPanelComponent
import com.pico.spatial.ui.foundation.content.panelSize

/**
 * Puts a board's panel on its panel entity, built at the board's size — and builds a new one when
 * a resize is let go.
 *
 * **Why the boards are not `AttachmentPanel`s in the `SpatialView`'s `attachments`.** A panel's size
 * is settled when it is created: one that wraps its content measures it once, and from then on lays
 * every later content out at that size, so a board whose `Modifier.size` changes is simply held at
 * the old one. `AttachmentPanelComponent`'s size has no public setter, and [attachmentPanelComponent]
 * `remember`s its component with no key, so asking it again with another size changes nothing. The
 * one public way to a new size is a new panel, so this keys the component on the size it is built
 * at ([BoardLook.panel]) and, whenever that changes, puts the new panel on a fresh child of the
 * board's panel entity and destroys the old child.
 *
 * A rebuild costs a new `ComposeView`, so it happens once per resize, on release (see
 * [BoardPlacement.commitSize]); while the resize runs, [BoardAnchor.applyPose] stretches the old
 * panel to the live size instead.
 *
 * [content] is kept for the life of each panel, so it must read anything that changes through
 * state, not through values captured when it was made — `HomeVolume` reads `draft` through its
 * delegate for exactly that reason.
 */
@Composable
internal fun BoardSurface(anchor: BoardAnchor, content: @Composable () -> Unit) {
    val entity = anchor.panel ?: return
    // Read here, in this small scope, so a rebuild recomposes this and nothing around it.
    val size = anchor.placement.look.panel.value
    key(size) {
        val panel: AttachmentPanelComponent =
            attachmentPanelComponent(size = panelSize(size.width, size.height)) { content() }
        // Each panel on an entity of its own, destroyed when the next one replaces it. Setting a
        // new component over the old one on the same entity leaves the old panel on screen as well,
        // both drawn one over the other — destroying the entity is what releases it.
        DisposableEffect(panel) {
            val surface = Entity().apply { components.set(panel) }
            entity.addChild(surface)
            // The new panel is the new size, so the stretch that stood in for it comes off, and the
            // heading hidden while it was stretched comes back.
            anchor.applyPose()
            anchor.placement.look.resizing.value = false
            onDispose { surface.destroy() }
        }
    }
}
