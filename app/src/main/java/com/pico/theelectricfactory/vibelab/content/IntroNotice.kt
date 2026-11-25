package com.pico.theelectricfactory.vibelab.content

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.ui.foundation.content.attachmentPanelComponent
import com.pico.spatial.ui.foundation.content.panelSize
import com.pico.theelectricfactory.vibelab.R

/**
 * Whether the getting-started guide is showing: three pages — what a kanban board is, how it helps,
 * and how this one is used — for someone who has never met one.
 *
 * It opens by itself on every launch until the user closes it, with its ✕ or by finishing it ("Get
 * started" on the last page); from then on only Guide on the app's toolbar brings it back, and
 * closing it again changes nothing. So a user who launches and leaves without closing it sees it
 * again next time.
 *
 * App-wide snapshot state, like [LanguageSettings], and for the same reason: it is read only inside
 * [IntroPanel], a composition of its own, so opening and closing it never recomposes [HomeVolume] —
 * which would drop the text field's focus.
 */
internal object IntroNotice {
    private val open = mutableStateOf(false)

    /**
     * The page showing. Kept here rather than in the panel so that every opening starts from the
     * first page by rule ([show]), not by relying on the panel being rebuilt in between.
     */
    val page = mutableIntStateOf(0)
    private lateinit var appContext: Context

    val isOpen: State<Boolean> get() = open

    /** Opens it on launch unless it has been closed before. Call once, before any UI is composed. */
    fun init(context: Context) {
        appContext = context.applicationContext
        open.value = !prefs().getBoolean(KEY_DISMISSED, false)
        page.intValue = 0
    }

    /** Shows it again, from its first page — from the toolbar's Guide. Does not undo having closed it. */
    fun show() {
        page.intValue = 0
        open.value = true
    }

    /** The ✕, or finishing the last page: closes it, and it no longer opens on launch. */
    fun dismiss() {
        open.value = false
        prefs().edit().putBoolean(KEY_DISMISSED, true).apply()
    }

    private fun prefs() = appContext.getSharedPreferences(SETTINGS_PREFS, Context.MODE_PRIVATE)

    private const val KEY_DISMISSED = "intro_dismissed"
}

/**
 * The guide as a sign floating in front of the boards, while [IntroNotice] is open — one page at a
 * time, with Back / Next and the page dots in its footer.
 *
 * Like a board's options ([BoardOptions]): an [attachmentPanelComponent] on an entity of its own,
 * built when it opens and destroyed when it closes, hung from [holder] — an entity outside the
 * sticky root, so the drag gesture is never offered its taps. Emits no layout node; place it beside
 * the `SpatialView`.
 */
@Composable
internal fun IntroPanel(holder: Entity?) {
    if (holder == null || !IntroNotice.isOpen.value) return

    val panel =
        attachmentPanelComponent(size = panelSize(NOTICE_WIDTH, NOTICE_HEIGHT)) {
            var page by IntroNotice.page
            val pages = GuidePage.entries
            val current = pages[page]
            GlassNotice(
                title = appString(current.title),
                closeDescription = appString(R.string.intro_close),
                onClose = IntroNotice::dismiss,
                footer = {
                    NoticeFooter(
                        page = page,
                        pageCount = pages.size,
                        backLabel = appString(R.string.guide_back),
                        nextLabel = appString(R.string.guide_next),
                        finishLabel = appString(R.string.guide_start),
                        onBack = { page = (page - 1).coerceAtLeast(0) },
                        // Finishing the guide counts as closing it, like the ✕.
                        onNext = { if (page < pages.lastIndex) page++ else IntroNotice.dismiss() },
                    )
                },
            ) {
                current.body?.let { NoticeText(appString(it)) }
                current.terms.forEach { (term, meaning) -> NoticeTerm(appString(term), appString(meaning)) }
                current.closing?.let { NoticeText(appString(it)) }
            }
        }

    DisposableEffect(panel, holder) {
        val entity =
            Entity().apply {
                setName(INTRO_ENTITY_NAME)
                components.set(panel)
            }
        holder.addChild(entity)
        onDispose { entity.destroy() }
    }
}

/**
 * The guide's pages, in order: what a kanban board is, how it helps, and how this one is used. Each
 * is a title, an optional paragraph, rows of a term and its meaning, and an optional closing line.
 * The first page's terms are the lanes' own names, so they always match the boards.
 */
private enum class GuidePage(
    @StringRes val title: Int,
    @StringRes val body: Int?,
    val terms: List<Pair<Int, Int>>,
    @StringRes val closing: Int?,
) {
    WhatItIs(
        title = R.string.intro_title,
        body = R.string.intro_body,
        terms =
            listOf(
                Lane.ToDo.title to R.string.intro_todo,
                Lane.InProgress.title to R.string.intro_in_progress,
                Lane.Done.title to R.string.intro_done,
            ),
        closing = R.string.intro_how,
    ),
    HowItHelps(
        title = R.string.guide_help_title,
        body = R.string.guide_help_body,
        terms =
            listOf(
                R.string.guide_help_glance to R.string.guide_help_glance_text,
                R.string.guide_help_focus to R.string.guide_help_focus_text,
                R.string.guide_help_progress to R.string.guide_help_progress_text,
            ),
        closing = null,
    ),
    HowToUse(
        title = R.string.guide_use_title,
        body = null,
        terms =
            listOf(
                R.string.guide_use_write to R.string.guide_use_write_text,
                R.string.guide_use_move to R.string.guide_use_move_text,
                R.string.guide_use_read to R.string.guide_use_read_text,
                R.string.guide_use_delete to R.string.guide_use_delete_text,
                R.string.guide_use_arrange to R.string.guide_use_arrange_text,
            ),
        closing = null,
    ),
}

/**
 * Where the sign stands, in the volume's frame: centred across, at the height of the boards' centres,
 * and in front of the row — the nearest board stands about 130dp back — so it reads first.
 */
internal val INTRO_Y = 100.dp
internal val INTRO_Z = 120.dp

/** Not `sticky_` or `board_`: nothing in the drag ever mistakes it for something to move. */
private const val INTRO_ENTITY_NAME = "intro_notice"
