/*
 * Checks names that must never change, because phones with the app installed remember them.
 */
package io.github.lionblaze55.aquilo

import org.junit.Test

/** If one of these fails, change the name back. */
class NamesTest {
    /**
     * Android stores background jobs and widgets by class name. After a rename the old name is still
     * stored, so jobs would stop and widgets people placed would disappear.
     */
    @Test fun classesAndroidRemembers() = NAMES.forEach { Class.forName("io.github.lionblaze55.aquilo.$it") }

    companion object {
        /** The names. Add every new job and widget. */
        val NAMES = listOf(
            "MainActivity",
            "work.RefreshWorker", "work.WidgetTickWorker", "work.DailyWorker",
            "widget.WidgetConfigActivity", "widget.RefreshCallback", "widget.AppUpdatedReceiver",
            "widget.MiniWidgetReceiver", "widget.CompactWidgetReceiver", "widget.SummaryWidgetReceiver", "widget.StripWidgetReceiver",
            "widget.WideWidgetReceiver", "widget.DailyWidgetReceiver", "widget.ForecastWidgetReceiver",
        )
    }
}
