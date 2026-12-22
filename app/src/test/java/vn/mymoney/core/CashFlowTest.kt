package vn.mymoney.core

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class CashFlowTest {
    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")
    private var id = 0L
    private fun e(time: String, signed: Long, balance: Long? = null, bank: String = "VCB", excluded: Boolean = false) = Entry(
        ++id, bank, "234", if (signed > 0) Direction.IN else Direction.OUT, kotlin.math.abs(signed), balance,
        LocalDateTime.parse(time).atZone(zone).toInstant().toEpochMilli(), excluded,
    )
    private val day = LocalDate.of(2026, 12, 22)

    @Test fun periodEdgesAndExclusion() {
        val list = listOf(
            e("2026-12-21T23:59:59", 1), e("2026-12-22T00:00:00", 100), e("2026-12-22T23:59:59", -30),
            e("2026-12-23T00:00:00", 5), e("2026-12-22T10:00:00", 999, excluded = true),
        )
        val s = CashFlow.summarize(list, Period.today(day), zone)
        assertEquals(100L, s.income); assertEquals(30L, s.expense); assertEquals(70L, s.net)
        assertEquals(24, s.buckets.size); assertEquals(2, s.count)
        assertEquals(s.income, s.buckets.sumOf { it.income }); assertEquals(s.expense, s.banks.sumOf { it.expense })
    }

    @Test fun periodsAndUnits() {
        assertEquals(LocalDate.of(2026, 12, 21), Period.week(day).from)
        assertEquals(31, CashFlow.summarize(emptyList(), Period.month(day), zone).buckets.size)
        val year = CashFlow.summarize(emptyList(), Period(LocalDate.of(2026, 1, 15), day), zone)
        assertEquals(BucketUnit.MONTH, year.unit); assertEquals(12, year.buckets.size)
    }

    @Test fun gapFoundOnlyWhenBalancesDisagree() {
        val ok = listOf(e("2026-12-22T08:00:00", 100, 1000), e("2026-12-22T09:00:00", -50), e("2026-12-22T10:00:00", -50, 900))
        assertTrue(CashFlow.findGaps(ok).isEmpty())
        val missing = ok + e("2026-12-22T11:00:00", 10, 710)
        assertEquals(-200L, CashFlow.findGaps(missing).single().difference)
    }

    @Test fun excludedTransactionsStillExplainBalance() {
        val list = listOf(e("2026-12-22T08:00:00", 100, 1000), e("2026-12-22T09:00:00", -400, 600, excluded = true))
        assertTrue(CashFlow.findGaps(list).isEmpty())
    }
}
