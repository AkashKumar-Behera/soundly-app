package com.zemx.soundly.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

/** Radii from the tailwind config: sm 4, DEFAULT 8, md 12, lg 16, xl 24, morph 20, expressive 28, full 9999. */
object SS {
    val Sm = RoundedCornerShape(4.dp)
    val Default = RoundedCornerShape(8.dp)
    val Md = RoundedCornerShape(12.dp)
    val Lg = RoundedCornerShape(16.dp)
    val Xl = RoundedCornerShape(24.dp)
    val Morph = RoundedCornerShape(20.dp)
    val Expressive = RoundedCornerShape(28.dp)
    val SheetTop = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val Full = CircleShape

    /** Left half pill, right half small: the first button of a connected group. */
    val GroupStart = RoundedCornerShape(CornerSize(50), CornerSize(12.dp), CornerSize(12.dp), CornerSize(50))
    val GroupEnd = RoundedCornerShape(CornerSize(12.dp), CornerSize(50), CornerSize(50), CornerSize(12.dp))
    val GroupStartSm = RoundedCornerShape(CornerSize(50), CornerSize(4.dp), CornerSize(4.dp), CornerSize(50))
    val GroupEndSm = RoundedCornerShape(CornerSize(4.dp), CornerSize(50), CornerSize(50), CornerSize(4.dp))
}
