/*
 * Copyright (C) 2024-2026 The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nothing.assistkey

import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.preference.ListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceDataStore
import com.android.settingslib.widget.MainSwitchPreference
import com.android.settingslib.widget.SettingsBasePreferenceFragment

class SettingsFragment : SettingsBasePreferenceFragment() {
    /** Each press, with the app it launches when set to launch one. */
    private val appOfPress =
        mapOf(
            Constants.PREF_SINGLE_PRESS_ACTION to Constants.PREF_CUSTOM_APP_SINGLE,
            Constants.PREF_DOUBLE_PRESS_ACTION to Constants.PREF_CUSTOM_APP_DOUBLE,
            Constants.PREF_LONG_PRESS_ACTION to Constants.PREF_CUSTOM_APP_LONG,
            Constants.PREF_DOUBLE_HOLD_ACTION to Constants.PREF_CUSTOM_APP_DOUBLE_HOLD,
        )

    private val settings by lazy { KeySettings(requireContext().contentResolver) }

    /** Keeps what the screen saves where the key handler reads it. */
    private val store =
        object : PreferenceDataStore() {
            override fun getBoolean(key: String, defValue: Boolean) =
                settings.boolean(key, defValue)

            override fun putBoolean(key: String, value: Boolean) = settings.put(key, value)

            override fun getString(key: String, defValue: String?) =
                settings.string(key) ?: defValue

            override fun putString(key: String, value: String?) = settings.put(key, value)
        }

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        preferenceManager.preferenceDataStore = store
        addPreferencesFromResource(R.xml.assist_key_settings)

        findPreference<MainSwitchPreference>(Constants.PREF_KEY_ENABLED)!!.apply {
            setCategoriesEnabled(isChecked)
            addOnSwitchChangeListener { _, isChecked -> setCategoriesEnabled(isChecked) }
        }

        val same = arrayOf(getString(R.string.action_same_as_unlocked))
        val lockedEntries = same + resources.getStringArray(R.array.assist_key_action_entries)
        val lockedValues =
            arrayOf(Constants.ACTION_SAME.toString()) +
                resources.getStringArray(R.array.assist_key_action_values)

        for ((pressKey, appKey) in appOfPress) {
            val app = findPreference<Preference>(appKey)!!
            app.setOnPreferenceClickListener {
                startActivity(
                    Intent(requireContext(), AppPickerActivity::class.java)
                        .putExtra(AppPickerActivity.EXTRA_PREF_KEY, appKey)
                )
                true
            }
            val unlocked = findPreference<ListPreference>(pressKey)!!
            val locked = findPreference<ListPreference>(pressKey + Constants.LOCKED_SUFFIX)!!
            locked.entries = lockedEntries
            locked.entryValues = lockedValues

            app.isVisible = launchesApp(unlocked.value) || launchesApp(locked.value)
            unlocked.setOnPreferenceChangeListener { _, action ->
                app.isVisible = launchesApp(action) || launchesApp(locked.value)
                true
            }
            locked.setOnPreferenceChangeListener { _, action ->
                app.isVisible = launchesApp(action) || launchesApp(unlocked.value)
                true
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // The picker may have changed them.
        for (appKey in appOfPress.values) {
            findPreference<Preference>(appKey)?.summary = appLabel(settings.string(appKey))
        }
    }

    private fun setCategoriesEnabled(enabled: Boolean) {
        for (index in 0 until preferenceScreen.preferenceCount) {
            val preference = preferenceScreen.getPreference(index)
            if (preference is PreferenceCategory) preference.isEnabled = enabled
        }
    }

    private fun launchesApp(action: Any?) = action == Constants.ACTION_LAUNCH_APP.toString()

    private fun appLabel(packageName: String?): CharSequence {
        val packageManager = requireContext().packageManager
        return try {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(packageName!!, 0))
        } catch (_: PackageManager.NameNotFoundException) {
            getString(R.string.no_app_selected)
        } catch (_: NullPointerException) {
            getString(R.string.no_app_selected)
        }
    }
}
