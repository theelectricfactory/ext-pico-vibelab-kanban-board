package com.pico.theelectricfactory.vibelab.content

import androidx.compose.runtime.Composable
import com.pico.theelectricfactory.vibelab.R

/**
 * The app's toolbar, under the boards: what belongs to the whole app rather than to one board —
 * the getting-started guide, and the interface language (English / 中文). It slides along the
 * boards' arc by its own grab bar, like a board, and its place is saved with theirs.
 *
 * The hierarchy it keeps: a board's "…" holds that board's own options (its colour; aligning its
 * notes on the lanes; on Ideas, the layout of all the boards, which starts from there), and
 * everything about the app itself is here.
 *
 * Content only, like every panel — the toolbar and its items come from `PanelStyle.kt`. The
 * language is read here, so switching it recomposes this toolbar and nothing else.
 */
@Composable
internal fun AppToolbar(onShowGuide: () -> Unit) {
    AppToolbarFrame {
        ToolbarItem(width = TOOLBAR_GUIDE_WIDTH) {
            PanelActionCard(label = appString(R.string.toolbar_guide), onClick = onShowGuide)
        }
        // Two groups, not one row of three: the guide must not read as a third language.
        ToolbarDivider()
        ToolbarItem(width = TOOLBAR_LANGUAGE_WIDTH) {
            // Each language under its own name, so it can be found whichever one is showing.
            PanelChoiceRow(
                labels = AppLanguage.entries.map { it.label },
                selectedIndex = LanguageSettings.current.value.ordinal,
                onSelect = { LanguageSettings.select(AppLanguage.entries[it]) },
                cardHeight = TOOLBAR_ITEM_HEIGHT,
            )
        }
    }
}
