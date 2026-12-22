package vn.mymoney.core

import java.text.Normalizer

/** Bỏ dấu và viết thường. Giữ nguyên độ dài để vị trí khớp với chuỗi gốc (dạng NFC). */
fun fold(nfc: String): String = buildString(nfc.length) {
    for (c in nfc) {
        val plain = when (c) {
            'đ', 'Đ', '₫' -> 'd'
            '–', '—', '−' -> '-'
            '\u00A0', '\u202F' -> ' '
            else -> if (c.code < 128) c else Normalizer.normalize(c.toString(), Normalizer.Form.NFD).first()
        }
        append(plain.lowercaseChar())
    }
}

fun nfc(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFC)
