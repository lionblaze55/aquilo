/*
 * Short ways to add rows to a settings screen.
 */
@file:Suppress("DEPRECATION")

package io.github.lionblaze55.aquilo.settings

import android.preference.ListPreference
import android.preference.Preference
import android.preference.PreferenceCategory
import android.preference.PreferenceScreen
import android.preference.SwitchPreference

/** Adds a group with a heading. */
internal inline fun PreferenceScreen.category(title: String, block: PreferenceCategory.() -> Unit) {
    val c = PreferenceCategory(context).apply { this.title = title }
    addPreference(c); c.block()
}

/**
 * Adds a list setting with [options] as (stored value, label) pairs, showing the choice as its
 * summary.
 */
internal fun PreferenceCategory.list(key: String, title: String, options: List<Pair<String, String>>): ListPreference {
    val p = ListPreference(context).apply {
        this.key = key; this.title = title; dialogTitle = title
        entryValues = options.map { it.first }.toTypedArray()
        entries = options.map { it.second }.toTypedArray()
        summary = "%s"
        isPersistent = true
    }
    addPreference(p)
    return p
}

/** Adds an on/off setting. */
internal fun PreferenceCategory.switch(key: String, title: String, summary: String?): SwitchPreference {
    val p = SwitchPreference(context).apply {
        this.key = key; this.title = title; summary?.let { this.summary = it }
        isPersistent = true
    }
    addPreference(p)
    return p
}

/** Adds a row that runs [onClick] (export, import, links). */
internal fun PreferenceCategory.action(title: String, summary: String?, onClick: () -> Unit) {
    addPreference(Preference(context).apply {
        this.title = title; summary?.let { this.summary = it }
        setOnPreferenceClickListener { onClick(); true }
    })
}
