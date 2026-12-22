package vn.mymoney.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/** Tài khoản do người dùng thêm. [openingBalance] là số dư đúng tại thời điểm [openedAt]. */
data class AccountInfo(val id: Long, val bank: String, val tail: String?, val openingBalance: Long, val openedAt: Long)

data class Balance(val amount: Long, val updatedAt: Long)

enum class Repeat(val label: String, val windowDays: Long) {
    ONCE("Một lần", 31), WEEKLY("Tuần", 3), MONTHLY("Tháng", 15), YEARLY("Năm", 60)
}

data class BillInfo(
    val id: Long, val direction: Direction, val firstDue: LocalDate, val repeat: Repeat, val keywords: List<String>,
)

data class Note(val transactionId: Long, val direction: Direction, val text: String, val date: LocalDate)
data class BillLink(val billId: Long, val dueDate: LocalDate, val transactionId: Long)

object Planner {
    /** Chọn tài khoản cho giao dịch: ưu tiên khớp số tài khoản, sau đó là tài khoản không khai báo số. */
    fun accountFor(e: Entry, accounts: List<AccountInfo>): AccountInfo? {
        val same = accounts.filter { it.bank == e.bank }
        same.firstOrNull { it.tail != null && it.tail == e.account }?.let { return it }
        same.firstOrNull { it.tail == null }?.let { return it }
        return same.singleOrNull()?.takeIf { e.account == null }
    }

    /**
     * Số dư hiện tại: lấy số dư gần nhất do ngân hàng báo rồi cộng trừ các giao dịch sau đó;
     * nếu ngân hàng không báo số dư thì tính từ số dư người dùng đã nhập.
     */
    fun balances(accounts: List<AccountInfo>, entries: List<Entry>): Map<Long, Balance> {
        val byAccount = entries.groupBy { accountFor(it, accounts)?.id }
        return accounts.associate { a ->
            var amount = a.openingBalance
            var at = a.openedAt
            byAccount[a.id].orEmpty().filter { it.occurredAt > a.openedAt }
                .sortedWith(compareBy({ it.occurredAt }, { it.id }))
                .forEach { amount = it.balanceAfter ?: (amount + it.signedAmount); at = it.occurredAt }
            a.id to Balance(amount, at)
        }
    }

    /** Số tiền đã chi lẹm vào hũ. */
    fun shortage(total: Long, inJars: Long) = (inJars - maxOf(total, 0)).coerceAtLeast(0)

    fun dueDates(bill: BillInfo, from: LocalDate, to: LocalDate): List<LocalDate> {
        if (to < bill.firstDue) return emptyList()
        if (bill.repeat == Repeat.ONCE) return listOf(bill.firstDue).filter { it in from..to }
        // Luôn cộng từ ngày đầu để hạn ngày 31 không bị trôi về 28 sau tháng Hai.
        return generateSequence(0L) { it + 1 }.map {
            when (bill.repeat) {
                Repeat.WEEKLY -> bill.firstDue.plusWeeks(it)
                Repeat.YEARLY -> bill.firstDue.plusYears(it)
                else -> bill.firstDue.plusMonths(it)
            }
        }.takeWhile { it <= to }.filter { it >= from }.toList()
    }

    fun parseKeywords(text: String) = text.split(',', ';', '\n').map { it.trim() }.filter { words(it).length >= 2 }

    /** Ghi chú ngân hàng thường mất dấu và dính chữ, nên so theo từ trước, rồi so dạng dính liền với từ khoá đủ dài. */
    fun matches(note: String, keyword: String): Boolean {
        val n = words(note)
        val k = words(keyword)
        if (k.length < 2) return false
        if (" $n ".contains(" $k ")) return true
        val joined = k.replace(" ", "")
        return joined.length >= 6 && n.replace(" ", "").contains(joined)
    }

    /** Mỗi giao dịch trả cho một kỳ, mỗi kỳ nhận một giao dịch. */
    fun matchBills(
        bills: List<BillInfo>, notes: List<Note>, paid: Set<Pair<Long, LocalDate>>, usedTransactions: Set<Long>, rejected: Set<Pair<Long, Long>>,
    ): List<BillLink> {
        val taken = paid.toMutableSet()
        return notes.filter { it.transactionId !in usedTransactions }.sortedWith(compareBy({ it.date }, { it.transactionId })).mapNotNull { note ->
            bills.asSequence()
                .filter { it.direction == note.direction && (it.id to note.transactionId) !in rejected }
                .mapNotNull { b -> b.keywords.filter { matches(note.text, it) }.maxOfOrNull { it.length }?.let { b to it } }
                .sortedByDescending { it.second }
                .firstNotNullOfOrNull { (b, _) ->
                    dueDates(b, note.date.minusDays(b.repeat.windowDays), note.date.plusDays(b.repeat.windowDays))
                        .filter { (b.id to it) !in taken }
                        .minByOrNull { abs(ChronoUnit.DAYS.between(it, note.date)) }
                        ?.let { BillLink(b.id, it, note.transactionId) }
                }?.also { taken += it.billId to it.dueDate }
        }
    }

    fun dateOf(millis: Long, zone: ZoneId = ZoneId.systemDefault()): LocalDate = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

    private fun words(s: String) = fold(nfc(s)).map { if (it.isLetterOrDigit()) it else ' ' }.joinToString("").trim().replace(Regex(" +"), " ")
}
