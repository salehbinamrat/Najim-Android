package com.najim.android.settings

import android.content.Context

/** Non-sensitive appearance only; never store credentials or consent here. Worker thread access. */
internal class AppearancePreferences(context: Context) : SettingsStore {
    private val app = context.applicationContext
    private fun preferences() = app.getSharedPreferences("appearance", Context.MODE_PRIVATE)

    override fun readSpeechEnabled(): Boolean = preferences().getBoolean("speech_enabled", false)

    override fun writeSpeechEnabled(enabled: Boolean): Boolean =
        preferences().edit().putBoolean("speech_enabled", enabled).commit()

    override fun readFeedbackEnabled(): Boolean = preferences().getBoolean("feedback_enabled", false)

    override fun writeFeedbackEnabled(enabled: Boolean): Boolean =
        preferences().edit().putBoolean("feedback_enabled", enabled).commit()

    override fun read(): AppearanceMode = AppearanceMode.fromStored(preferences().getString("mode", null))

    override fun write(mode: AppearanceMode): Boolean =
        preferences().edit().putString("mode", mode.storedValue).commit()
}
