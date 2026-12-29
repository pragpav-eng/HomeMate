package com.homemate.app.core.designsystem

import android.content.Context
import androidx.annotation.StringRes
import androidx.core.content.edit
import com.homemate.app.R
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

enum class ThemeMode(@param:StringRes val label: Int) {
    PHONE(R.string.theme_phone),
    LIGHT(R.string.theme_light),
    DARK(R.string.theme_dark),
}

/** Light or dark, as chosen on this phone. */
@Singleton
class ThemeStore @Inject constructor(@ApplicationContext context: Context) {
    private val preferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val _mode = MutableStateFlow(
        ThemeMode.entries.find { it.name == preferences.getString(KEY, null) } ?: ThemeMode.PHONE,
    )
    val mode: StateFlow<ThemeMode> = _mode.asStateFlow()

    fun choose(mode: ThemeMode) {
        preferences.edit { putString(KEY, mode.name) }
        _mode.value = mode
    }

    private companion object {
        const val KEY = "theme"
    }
}
