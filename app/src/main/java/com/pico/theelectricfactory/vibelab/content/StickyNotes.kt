package com.pico.theelectricfactory.vibelab.content

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key

/**
 * Every note currently stuck in the space.
 *
 * This exists as its own composable on purpose. The list has to be *read* somewhere, and reading it
 * inside [HomeVolume] would make every new note recompose the whole volume — which rebuilds the
 * `SpatialView`'s `attachments` lambda, calls `setContent` on the Ideas board, and drops the focus
 * out of the field mid-typing. Reading it here keeps the recomposition to this node.
 *
 * `key(note.id)` ties each note's remembered panel and entity to that note, so removing one does not
 * shuffle the rest onto each other's state.
 */
@Composable
internal fun StickyNotes(notes: List<StickyNote>, world: StickyWorld?, interaction: NoteInteraction?) {
    notes.forEach { note ->
        key(note.id) { StickyNoteEntity(note = note, world = world, interaction = interaction) }
    }
}
