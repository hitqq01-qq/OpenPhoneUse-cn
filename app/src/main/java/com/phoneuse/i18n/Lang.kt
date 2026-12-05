package com.phoneuse.i18n

import android.os.LocaleList
import java.util.Locale

object Lang {
    @Volatile
    var korean: Boolean = isKorean(Locale.getDefault())

    fun update(locales: LocaleList) {
        val locale = locales.takeIf { !it.isEmpty }?.get(0) ?: Locale.getDefault()
        korean = isKorean(locale)
    }

    fun isKorean(locale: Locale): Boolean = locale.language == "zh"

    val name: String get() = if (korean) "Traditional Chinese" else "English"

    val tag: String get() = if (korean) "zh-TW" else "en"
}

fun tr(en: String, ko: String): String = if (Lang.korean) ko else en
