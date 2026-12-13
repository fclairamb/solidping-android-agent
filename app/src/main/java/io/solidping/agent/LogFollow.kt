package io.solidping.agent

/**
 * Whether the log view follows new lines: it does while the user is at the bottom, stops when they
 * scroll up to read, and resumes once they come back down. Pure, so it is unit-tested.
 */
object LogFollow {
    /** Pixels from the bottom that still count as "at the bottom" (a fling rarely ends exactly there). */
    const val SLACK_PX = 48

    /**
     * True when the viewport, scrolled by [scrollY] over content of [contentHeight], shows the end
     * of the content. Content shorter than the viewport is always at the bottom.
     */
    fun atBottom(scrollY: Int, viewportHeight: Int, contentHeight: Int, slackPx: Int = SLACK_PX): Boolean =
        contentHeight <= viewportHeight || scrollY + viewportHeight >= contentHeight - slackPx
}
