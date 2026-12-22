package vn.mymoney.core

import java.text.NumberFormat
import java.util.Locale

val vi: Locale = Locale.forLanguageTag("vi-VN")
fun money(v: Long): String = (if (v < 0) "−" else "") + NumberFormat.getIntegerInstance(vi).format(kotlin.math.abs(v)) + "\u00A0đ"
fun signedMoney(v: Long) = if (v > 0) "+" + money(v) else money(v)
