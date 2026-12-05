package com.phoneuse.i18n

import android.os.LocaleList
import java.util.Locale

object Lang {
    @Volatile
    var korean: Boolean = true

    fun update(locales: LocaleList) {
        korean = true
    }

    fun isKorean(locale: Locale): Boolean = true

    val name: String get() = "Traditional Chinese"

    val tag: String get() = "zh-TW"
}

fun tr(en: String, ko: String): String = ko
