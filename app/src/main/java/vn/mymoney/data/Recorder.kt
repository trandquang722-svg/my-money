package vn.mymoney.data

import androidx.room.withTransaction
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import vn.mymoney.core.*
import java.security.MessageDigest

data class Incoming(val packageName: String, val title: String, val body: String, val postedAt: Long)

/** Đường ghi duy nhất, dùng chung cho lúc có thông báo mới và lúc bấm "Tính toán". */
class Recorder(private val db: MoneyDatabase) {
    private val dao = db.dao()
    private val lock = Mutex()

    /** Nhãn ngân hàng, hoặc null nếu không được phép đọc ứng dụng này. */
    suspend fun labelFor(packageName: String, title: String): String? {
        val chosen = dao.source(packageName)
        if (chosen?.enabled == false) return null
        if (packageName in Banks.smsPackages) return Banks.fromSmsSender(title)
        return chosen?.label ?: Banks.packages[packageName]
    }

    /** Trả về true khi có thêm một giao dịch mới. */
    suspend fun record(n: Incoming): Boolean = lock.withLock {
        val bank = labelFor(n.packageName, n.title) ?: return false
        if (n.body.isBlank()) return false
        val parsed = NotificationParser.parse(n.title, n.body, n.postedAt)
        if (parsed is ParseResult.Ignored) return false
        db.withTransaction {
            // Nội dung có giờ hoặc số dư riêng là duy nhất; nếu không, chỉ coi là lặp khi đến gần như cùng lúc.
            val unique = parsed is ParseResult.Transaction && (parsed.value.hasOwnTime || parsed.value.balanceAfter != null)
            val window = if (unique) 2 * DAY else 10 * SECOND
            if (dao.sameTextExists(n.packageName, bank, n.title, n.body, n.postedAt - window, n.postedAt + window)) return@withTransaction false

            val rawId = dao.insertRaw(
                RawNotification(
                    packageName = n.packageName, bank = bank, title = n.title, body = n.body, postedAt = n.postedAt,
                    fingerprint = sha256("${n.packageName}\u0000$bank\u0000${n.title}\u0000${n.body}\u0000${n.postedAt}"),
                    status = if (parsed is ParseResult.Review) RawStatus.REVIEW else RawStatus.RECORDED,
                    amountHint = (parsed as? ParseResult.Review)?.amountHint,
                )
            )
            if (rawId == -1L || parsed !is ParseResult.Transaction) false
            else save(rawId, n.packageName, bank, parsed.value)
        }
    }

    /** Đọc lại các mục chưa hiểu, hữu ích sau khi cập nhật bộ đọc. */
    suspend fun retryReview(): Int = lock.withLock {
        dao.reviewNow().count { raw ->
            val parsed = NotificationParser.parse(raw.title, raw.body, raw.postedAt) as? ParseResult.Transaction ?: return@count false
            db.withTransaction {
                dao.setStatus(raw.id, RawStatus.RECORDED)
                save(raw.id, raw.packageName, raw.bank, parsed.value)
            }
        }
    }

    suspend fun resolve(rawId: Long, direction: Direction, amount: Long) = lock.withLock {
        db.withTransaction {
            val raw = dao.raw(rawId)?.takeIf { it.status == RawStatus.REVIEW } ?: return@withTransaction
            dao.setStatus(rawId, RawStatus.RECORDED)
            dao.insertTransaction(
                TransactionRow(
                    rawId = rawId, packageName = raw.packageName, bank = raw.bank, account = null, direction = direction,
                    amount = amount, balanceAfter = null, description = raw.body, occurredAt = raw.postedAt,
                )
            )
        }
    }

    private suspend fun save(rawId: Long, pkg: String, bank: String, t: ParsedTransaction): Boolean {
        // App ngân hàng và SMS cùng báo một giao dịch: chỉ ghi một lần.
        val twin = dao.fromOtherApp(bank, t.amount, t.direction, pkg, t.occurredAt, t.occurredAt - 5 * MINUTE, t.occurredAt + 5 * MINUTE)
            .firstOrNull { it.balanceAfter == null || t.balanceAfter == null || it.balanceAfter == t.balanceAfter }
        if (twin != null) {
            dao.pair(twin.id, rawId)
            dao.setStatus(rawId, RawStatus.DUPLICATE)
            return false
        }
        dao.insertTransaction(
            TransactionRow(
                rawId = rawId, packageName = pkg, bank = bank, account = t.account, direction = t.direction, amount = t.amount,
                balanceAfter = t.balanceAfter, description = t.description, occurredAt = t.occurredAt,
            )
        )
        return true
    }

    private fun sha256(s: String) = MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    private companion object {
        const val SECOND = 1000L
        const val MINUTE = 60 * SECOND
        const val DAY = 24 * 60 * MINUTE
    }
}
