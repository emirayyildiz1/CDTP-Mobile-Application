package com.cdtp_project.first.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Sistem yazı tipi (Roboto) ile Material 3 varsayılan ölçeği. */
internal val AppTypography = Typography()

/** Eş genişlikli (tabular) rakamlar: değer değişirken sayı sağa sola oynamaz. */
private const val TABULAR_FIGURES = "tnum"

/** Ölçüm cihazı okumaları için stiller; 1–2 m'den okunacak biçimde büyük. */
object ReadingTextStyles {
    val Value = TextStyle(
        fontSize = 56.sp,
        lineHeight = 60.sp,
        fontWeight = FontWeight.Medium,
        fontFeatureSettings = TABULAR_FIGURES,
    )
    val Timer = TextStyle(
        fontSize = 64.sp,
        lineHeight = 68.sp,
        fontWeight = FontWeight.Medium,
        fontFeatureSettings = TABULAR_FIGURES,
    )
    /** Yatay düzende, ekran yüksekliği dar olduğunda (alt sınır 48 sp). */
    val ValueCompact = TextStyle(
        fontSize = 48.sp,
        lineHeight = 52.sp,
        fontWeight = FontWeight.Medium,
        fontFeatureSettings = TABULAR_FIGURES,
    )
    val TimerCompact = TextStyle(
        fontSize = 56.sp,
        lineHeight = 60.sp,
        fontWeight = FontWeight.Medium,
        fontFeatureSettings = TABULAR_FIGURES,
    )
    /** Birim (%, °, s). Değerin yanında, sakin. */
    val Unit = TextStyle(
        fontSize = 24.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.Normal,
    )
    /** Sayı olmayan okumalar (Duruyor, İleri). */
    val Word = TextStyle(
        fontSize = 32.sp,
        lineHeight = 38.sp,
        fontWeight = FontWeight.Medium,
    )
    val Small = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontFeatureSettings = TABULAR_FIGURES,
    )
}
