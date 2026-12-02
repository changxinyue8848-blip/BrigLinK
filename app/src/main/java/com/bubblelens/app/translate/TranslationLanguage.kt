package com.bubblelens.app.translate

import android.content.Context
import androidx.annotation.StringRes
import com.bubblelens.app.R
import com.google.mlkit.nl.translate.TranslateLanguage

data class LanguageOption(
    @StringRes val labelRes: Int,
    val mlKitCode: String,
) {
    fun label(context: Context): String = context.getString(labelRes)
}

object TranslationLanguages {
    val sourceOptions = listOf(
        LanguageOption(R.string.lang_english, TranslateLanguage.ENGLISH),
        LanguageOption(R.string.lang_chinese, TranslateLanguage.CHINESE),
        LanguageOption(R.string.lang_japanese, TranslateLanguage.JAPANESE),
        LanguageOption(R.string.lang_korean, TranslateLanguage.KOREAN),
        LanguageOption(R.string.lang_french, TranslateLanguage.FRENCH),
        LanguageOption(R.string.lang_german, TranslateLanguage.GERMAN),
        LanguageOption(R.string.lang_spanish, TranslateLanguage.SPANISH),
        LanguageOption(R.string.lang_russian, TranslateLanguage.RUSSIAN),
        LanguageOption(R.string.lang_portuguese, TranslateLanguage.PORTUGUESE),
        LanguageOption(R.string.lang_italian, TranslateLanguage.ITALIAN),
        LanguageOption(R.string.lang_arabic, TranslateLanguage.ARABIC),
        LanguageOption(R.string.lang_hindi, TranslateLanguage.HINDI),
        LanguageOption(R.string.lang_thai, TranslateLanguage.THAI),
        LanguageOption(R.string.lang_vietnamese, TranslateLanguage.VIETNAMESE),
        LanguageOption(R.string.lang_indonesian, TranslateLanguage.INDONESIAN),
        LanguageOption(R.string.lang_turkish, TranslateLanguage.TURKISH),
        LanguageOption(R.string.lang_dutch, TranslateLanguage.DUTCH),
        LanguageOption(R.string.lang_polish, TranslateLanguage.POLISH),
        LanguageOption(R.string.lang_ukrainian, TranslateLanguage.UKRAINIAN),
    )

    val targetOptions = sourceOptions

    fun ocrScriptFor(mlKitCode: String): String = when (mlKitCode) {
        TranslateLanguage.CHINESE -> "chinese"
        TranslateLanguage.JAPANESE -> "japanese"
        TranslateLanguage.KOREAN -> "korean"
        TranslateLanguage.HINDI -> "devanagari"
        else -> "latin"
    }

    fun byCode(code: String): LanguageOption? =
        sourceOptions.firstOrNull { it.mlKitCode == code }

    fun sourceName(context: Context, code: String): String =
        byCode(code)?.label(context) ?: code
}
