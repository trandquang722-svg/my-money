package vn.mymoney.core

import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

enum class Direction { IN, OUT }

data class ParsedTransaction(
    val direction: Direction,
    val amount: Long,
    val balanceAfter: Long?,
    val account: String?,
    val description: String?,
    val occurredAt: Long,
    val hasOwnTime: Boolean,
)

sealed interface ParseResult {
    data class Transaction(val value: ParsedTransaction) : ParseResult
    /** Có số tiền và giống giao dịch, nhưng không đủ chắc chắn để tự ghi. */
    data class Review(val amountHint: Long?) : ParseResult
    /** OTP, quảng cáo, thông báo thường: không lưu lại. */
    data object Ignored : ParseResult
}

/**
 * Đọc biến động số dư từ nội dung thông báo. Nguyên tắc: chỉ tự ghi khi chiều tiền rõ ràng
 * (có dấu +/- hoặc cụm từ khẳng định), còn lại đưa vào mục cần xem lại.
 */
object NotificationParser {
    private const val GROUPED = """\d{1,3}(?:[.,]\d{3})+"""
    private const val CUR = """(?:vnd|dong\b|d\b)"""
    private const val DEC = """(?:[.,]\d{2}(?!\d))?"""
    /** Số tiền: có dấu phân cách hàng nghìn, hoặc có đơn vị tiền đi kèm. */
    private const val MONEY = """(?:$CUR\s*(\d+(?:[.,]\d{3})*)$DEC|($GROUPED)$DEC|(\d+)\s*(?=$CUR))(?![\d%])(?!\s*(?:diem|xu|coin|%))"""

    private val money = Regex("""(?<![\w.,])$MONEY""")
    private val signed = Regex("""(?<![\w])([+-])\s*$MONEY""")
    private val balance = Regex(
        """(?<!dong )\b(?:so du(?: cuoi| kha dung| hien tai| moi)?|sdc|sdkd|sd)\b(?:\s*:?\s*[+]?|[^0-9+\-.\n]{0,30})$MONEY"""
    )
    private val otp = Regex("""\botp\b|ma xac (?:thuc|nhan|minh)|smart ?otp""")
    private val failed = Regex("""that bai|khong thanh cong|bi tu choi|da huy|bi huy""")
    private val promo = Regex(
        """uu dai|khuyen mai|voucher|giam gia|giam ngay|giam den|hoan den|nhan ngay|tang ngay|tang ban|qua tang|co hoi|trung thuong|lai suat|vay ngay|len den|len toi|mien phi"""
    )
    private val moneyIn = Regex(
        """da nhan|nhan duoc|vua nhan|nhan tien thanh cong|duoc cong|ghi co|tien vao|da hoan tien|hoan tien thanh cong"""
    )
    private val moneyOut = Regex(
        """da chuyen|da thanh toan|(?:thanh toan|chuyen tien|chuyen khoan|rut tien|mua hang) thanh cong|ghi no|bi tru|da tru|da rut|tien ra|vua chi|da chi tieu"""
    )
    private val transactional = Regex("""giao dich|\bgd\b|\btk\b|tai khoan|chuyen|nhan|thanh toan|\btru\b|\bcong\b|\brut\b""")
    private val account = Regex("""\b(?:stk|tk|tai khoan|so tk)\b[^0-9x*\n]{0,15}([0-9x*.]{3,20})""")
    private val description = Regex("""\b(?:noi dung(?: gd| giao dich)?|nd(?: gd)?|mo ta|dien giai)\s*[:.]\s*""")

    private const val DATE = """(\d{1,2})[/-](\d{1,2})(?:[/-](\d{4}|\d{2}))?"""
    private const val TIME = """(\d{1,2})(?::|h)(\d{2})(?::(\d{2}))?"""
    private val dateTime = Regex("""(?<![\d/-])$DATE[\s,;]{1,3}(?:luc\s*)?$TIME(?!\d)""")
    private val timeDate = Regex("""(?<![\d:])$TIME[\s,;]{1,3}(?:ngay\s*)?$DATE(?![\d/])""")

    fun parse(title: String, body: String, postedAt: Long, zone: ZoneId = ZoneId.systemDefault()): ParseResult {
        val original = nfc(if (title.isBlank()) body else "$title\n$body")
        val text = fold(original)

        val balanceMatch = balance.find(text)
        val descStart = description.find(text)
        // Nội dung chuyển khoản do người gửi tự gõ, nên không được dùng để suy ra số tiền.
        val trusted = text.mask(balanceMatch?.range).mask(descStart?.let { it.range.first..descriptionEnd(text, it.range.last + 1) })

        val signedMatch = signed.find(trusted)
        if (signedMatch == null && otp.containsMatchIn(text)) return ParseResult.Ignored

        val time = findTime(text, postedAt, zone)
        val balanceAfter = balanceMatch?.amount(0)
        val accountTail = findAccount(text)
        val isPromo = promo.containsMatchIn(trusted)

        fun transaction(direction: Direction, amount: Long) = ParseResult.Transaction(
            ParsedTransaction(
                direction = direction,
                amount = amount,
                balanceAfter = balanceAfter,
                account = accountTail,
                description = descStart?.let {
                    original.substring(it.range.last + 1, descriptionEnd(text, it.range.last + 1) + 1).trim().trimEnd('.', '|', ';').ifBlank { null }
                },
                occurredAt = time ?: postedAt,
                hasOwnTime = time != null,
            )
        )

        if (signedMatch != null) {
            val amount = signedMatch.amount(1)
            if (amount == null || amount == 0L) return ParseResult.Review(null)
            if (isPromo && balanceAfter == null && accountTail == null) return ParseResult.Review(amount)
            return transaction(if (signedMatch.groupValues[1] == "+") Direction.IN else Direction.OUT, amount)
        }

        val amounts = money.findAll(trusted).mapNotNull { it.amount(0) }.filter { it > 0 }.distinct().toList()
        if (amounts.isEmpty() || failed.containsMatchIn(trusted)) return ParseResult.Ignored
        val isIn = moneyIn.containsMatchIn(trusted)
        val isOut = moneyOut.containsMatchIn(trusted)
        if (isPromo && balanceAfter == null) return ParseResult.Ignored
        if (amounts.size == 1 && isIn != isOut && !isPromo) {
            return transaction(if (isIn) Direction.IN else Direction.OUT, amounts.first())
        }
        return if (transactional.containsMatchIn(trusted)) ParseResult.Review(amounts.singleOrNull()) else ParseResult.Ignored
    }

    private fun String.mask(range: IntRange?): String =
        if (range == null || range.isEmpty()) this else replaceRange(range, " ".repeat(range.last - range.first + 1))

    /** Nội dung kết thúc ở "|", xuống dòng, hoặc trước phần số dư. Trả về chỉ số ký tự cuối. */
    private fun descriptionEnd(text: String, from: Int): Int {
        val stops = listOfNotNull(
            text.indexOf('|', from).takeIf { it >= 0 },
            text.indexOf('\n', from).takeIf { it >= 0 },
            balance.find(text, from)?.range?.first,
        )
        return (stops.minOrNull() ?: text.length) - 1
    }

    private fun MatchResult.amount(groupsBefore: Int): Long? =
        groupValues.drop(1 + groupsBefore).firstOrNull { it.isNotEmpty() }?.filter(Char::isDigit)?.toLongOrNull()

    /** Chỉ giữ 3 số cuối: đủ để phân biệt tài khoản, và khớp giữa app với SMS che số khác nhau. */
    private fun findAccount(text: String): String? = account.findAll(text)
        .map { it.groupValues[1].takeLastWhile(Char::isDigit) }
        .firstOrNull { it.length >= 3 }?.takeLast(3)

    private fun findTime(text: String, postedAt: Long, zone: ZoneId): Long? {
        val posted = Instant.ofEpochMilli(postedAt).atZone(zone)
        val g = dateTime.find(text)?.groupValues?.drop(1)
            ?: timeDate.find(text)?.groupValues?.drop(1)?.let { it.drop(3) + it.take(3) }
            ?: return null
        val year = when (g[2].length) { 4 -> g[2].toInt(); 2 -> 2000 + g[2].toInt(); else -> posted.year }
        val value = try {
            LocalDate.of(year, g[1].toInt(), g[0].toInt())
                .atTime(LocalTime.of(g[3].toInt(), g[4].toInt(), g[5].toIntOrNull() ?: 0))
                .atZone(zone).toInstant().toEpochMilli()
        } catch (_: DateTimeException) {
            return null
        }
        // Lệch quá xa giờ nhận thì đó là ngày khác (hạn thanh toán, kỳ sao kê...).
        return value.takeIf { it in postedAt - 3 * DAY..postedAt + 10 * MINUTE }
    }

    private const val MINUTE = 60_000L
    private const val DAY = 24 * 60 * MINUTE
}
