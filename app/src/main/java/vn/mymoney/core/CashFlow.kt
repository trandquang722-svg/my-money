package vn.mymoney.core

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

data class Entry(
    val id: Long,
    val bank: String,
    val account: String?,
    val direction: Direction,
    val amount: Long,
    val balanceAfter: Long?,
    val occurredAt: Long,
    val excluded: Boolean = false,
) {
    val signedAmount get() = if (direction == Direction.IN) amount else -amount
}

/** Khoảng ngày, tính cả hai đầu. */
data class Period(val from: LocalDate, val to: LocalDate) {
    val days get() = ChronoUnit.DAYS.between(from, to) + 1
    fun start(zone: ZoneId) = from.atStartOfDay(zone).toInstant().toEpochMilli()
    fun endExclusive(zone: ZoneId) = to.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

    companion object {
        fun today(d: LocalDate) = Period(d, d)
        fun week(d: LocalDate) = d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).let { Period(it, it.plusDays(6)) }
        fun month(d: LocalDate) = Period(d.withDayOfMonth(1), d.with(TemporalAdjusters.lastDayOfMonth()))
    }
}

enum class BucketUnit { HOUR, DAY, MONTH }

data class Bucket(val start: LocalDateTime, val income: Long, val expense: Long)
data class BankTotal(val bank: String, val income: Long, val expense: Long)
data class Summary(
    val income: Long,
    val expense: Long,
    val count: Int,
    val unit: BucketUnit,
    val buckets: List<Bucket>,
    val banks: List<BankTotal>,
) {
    val net get() = income - expense
}

/** Số dư của giao dịch sau không khớp giao dịch trước: có giao dịch bị sót ở giữa. */
data class Gap(val bank: String, val account: String?, val after: Long, val before: Long, val difference: Long)

object CashFlow {
    fun summarize(entries: List<Entry>, period: Period, zone: ZoneId = ZoneId.systemDefault()): Summary {
        val range = period.start(zone) until period.endExclusive(zone)
        val counted = entries.filter { !it.excluded && it.occurredAt in range }
        val unit = when {
            period.days == 1L -> BucketUnit.HOUR
            period.days <= 62 -> BucketUnit.DAY
            else -> BucketUnit.MONTH
        }
        fun floor(t: LocalDateTime) = when (unit) {
            BucketUnit.HOUR -> t.truncatedTo(ChronoUnit.HOURS)
            BucketUnit.DAY -> t.truncatedTo(ChronoUnit.DAYS)
            BucketUnit.MONTH -> t.toLocalDate().withDayOfMonth(1).atStartOfDay()
        }
        val byBucket = counted.groupBy { floor(Instant.ofEpochMilli(it.occurredAt).atZone(zone).toLocalDateTime()) }
        val end = period.to.plusDays(1).atStartOfDay()
        val buckets = generateSequence(floor(period.from.atStartOfDay())) {
            when (unit) {
                BucketUnit.HOUR -> it.plusHours(1)
                BucketUnit.DAY -> it.plusDays(1)
                BucketUnit.MONTH -> it.plusMonths(1)
            }
        }.takeWhile { it < end }.map { Bucket(it, byBucket[it].total(Direction.IN), byBucket[it].total(Direction.OUT)) }.toList()

        return Summary(
            income = counted.total(Direction.IN),
            expense = counted.total(Direction.OUT),
            count = counted.size,
            unit = unit,
            buckets = buckets,
            banks = counted.groupBy { it.bank }
                .map { (bank, list) -> BankTotal(bank, list.total(Direction.IN), list.total(Direction.OUT)) }
                .sortedByDescending { it.income + it.expense },
        )
    }

    /** So số dư giữa các giao dịch liền nhau của từng tài khoản. */
    fun findGaps(entries: List<Entry>): List<Gap> = entries
        .groupBy { it.bank to it.account }
        .flatMap { (key, list) ->
            var known: Entry? = null
            var pending = 0L
            buildList {
                for (e in list.sortedWith(compareBy({ it.occurredAt }, { it.id }))) {
                    pending += e.signedAmount
                    val balance = e.balanceAfter ?: continue
                    known?.let { last ->
                        val difference = balance - (last.balanceAfter!! + pending)
                        if (difference != 0L) add(Gap(key.first, key.second, last.occurredAt, e.occurredAt, difference))
                    }
                    known = e
                    pending = 0
                }
            }
        }
        .sortedByDescending { it.before }

    private fun List<Entry>?.total(d: Direction) = this?.filter { it.direction == d }?.sumOf { it.amount } ?: 0L
}
