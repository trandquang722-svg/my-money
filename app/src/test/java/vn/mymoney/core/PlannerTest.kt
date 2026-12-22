package vn.mymoney.core

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class PlannerTest {
    private fun e(id: Long, signed: Long, at: Long, balance: Long? = null, tail: String? = "234", bank: String = "VCB", excluded: Boolean = false) =
        Entry(id, bank, tail, if (signed > 0) Direction.IN else Direction.OUT, kotlin.math.abs(signed), balance, at, excluded)
    private val d = LocalDate.of(2026, 12, 22)
    private fun bill(id: Long, first: LocalDate, repeat: Repeat, vararg k: String, dir: Direction = Direction.OUT) = BillInfo(id, dir, first, repeat, k.toList())
    private fun note(id: Long, text: String, date: LocalDate = d, dir: Direction = Direction.OUT) = Note(id, dir, text, date)
    private fun match(b: List<BillInfo>, n: List<Note>, rejected: Set<Pair<Long, Long>> = emptySet()) = Planner.matchBills(b, n, emptySet(), emptySet(), rejected)

    @Test fun balanceStartsFromOpeningAndPrefersBankFigure() {
        val a = AccountInfo(1, "VCB", "234", 1_000, 100)
        assertEquals(1_000L, Planner.balances(listOf(a), listOf(e(1, -500, 50))).getValue(1).amount)
        assertEquals(700L, Planner.balances(listOf(a), listOf(e(1, -300, 150))).getValue(1).amount)
        val reported = listOf(e(1, -300, 150), e(2, -100, 160, balance = 550), e(3, 50, 170, excluded = true))
        assertEquals(Balance(600, 170), Planner.balances(listOf(a), reported).getValue(1))
    }

    @Test fun transactionsGoToTheRightAccount() {
        val one = AccountInfo(1, "VCB", "234", 0, 0); val two = AccountInfo(2, "VCB", "999", 0, 0); val any = AccountInfo(3, "MoMo", null, 0, 0)
        val all = listOf(one, two, any)
        assertEquals(2L, Planner.accountFor(e(1, 1, 1, tail = "999"), all)?.id)
        assertNull(Planner.accountFor(e(1, 1, 1, tail = null), all))
        assertEquals(1L, Planner.accountFor(e(1, 1, 1, tail = null), listOf(one))?.id)
        assertNull(Planner.accountFor(e(1, 1, 1, tail = "555"), listOf(one)))
        assertEquals(3L, Planner.accountFor(e(1, 1, 1, tail = "555", bank = "MoMo"), all)?.id)
    }

    @Test fun shortage() {
        assertEquals(0L, Planner.shortage(500, 500)); assertEquals(200L, Planner.shortage(300, 500)); assertEquals(500L, Planner.shortage(-10, 500))
    }

    @Test fun monthEndDoesNotDrift() {
        val b = bill(1, LocalDate.of(2027, 1, 31), Repeat.MONTHLY, "nha")
        assertEquals(listOf(31, 28, 31), Planner.dueDates(b, LocalDate.of(2027, 1, 1), LocalDate.of(2027, 3, 31)).map { it.dayOfMonth })
        assertTrue(Planner.dueDates(b, d, d.plusDays(5)).isEmpty())
    }

    @Test fun keywordMatching() {
        assertTrue(Planner.matches("CK TIEN NHA T12", "tiền nhà"))
        assertTrue(Planner.matches("MBVCB.123.TIENDIENT12.CT", "Tiền điện"))
        assertFalse(Planner.matches("NHANH LEN", "nha"))
        assertFalse(Planner.matches("abc", ","))
    }

    @Test fun nearestPeriodIsPaidOnceEach() {
        val b = bill(1, LocalDate.of(2026, 11, 20), Repeat.MONTHLY, "tiền nhà")
        val links = match(listOf(b), listOf(note(10, "TIEN NHA"), note(11, "TIEN NHA", d.plusDays(1))))
        assertEquals(BillLink(1, LocalDate.of(2026, 12, 20), 10), links.first())
        assertEquals(1, links.size)
    }

    @Test fun directionRejectionAndSpecificity() {
        val home = bill(1, d, Repeat.MONTHLY, "tiền"); val power = bill(2, d, Repeat.MONTHLY, "tiền điện")
        assertEquals(2L, match(listOf(home, power), listOf(note(1, "tien dien t12"))).single().billId)
        assertTrue(match(listOf(power), listOf(note(1, "tien dien", dir = Direction.IN))).isEmpty())
        assertTrue(match(listOf(power), listOf(note(1, "tien dien")), setOf(2L to 1L)).isEmpty())
    }
}
