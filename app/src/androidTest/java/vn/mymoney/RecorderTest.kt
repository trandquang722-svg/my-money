package vn.mymoney

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import vn.mymoney.core.*
import vn.mymoney.data.*
import vn.mymoney.service.Keeper

@RunWith(AndroidJUnit4::class)
class RecorderTest {
    private val db = Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext, MoneyDatabase::class.java).build()
    private val recorder = Recorder(db)
    private val t0 = System.currentTimeMillis()
    private val vcb = "com.VCB"; private val sms = "com.google.android.apps.messaging"
    @After fun close() = db.close()

    private suspend fun post(body: String, at: Long = t0, pkg: String = vcb, title: String = "Vietcombank") = recorder.record(Incoming(pkg, title, body, at))
    private suspend fun rows() = db.dao().allTransactions()

    @Test fun repeatedScansDoNotDoubleCount() = runBlocking {
        assertTrue(post("TK 1234 -50,000VND. SD 950,000VND"))
        assertFalse(post("TK 1234 -50,000VND. SD 950,000VND"))
        assertFalse(post("TK 1234 -50,000VND. SD 950,000VND", t0 + 3_600_000))
        assertEquals(1, rows().size)
    }

    @Test fun sameAmountTwiceIsTwoTransactions() = runBlocking {
        post("Bạn đã nhận 50.000đ từ Lan"); post("Bạn đã nhận 50.000đ từ Lan", t0 + 60_000)
        assertEquals(2, rows().size)
    }

    @Test fun appAndSmsPairOneToOne() = runBlocking {
        assertTrue(post("TK 1234 -50,000VND"))
        assertFalse(post("TK 1234 -50,000VND.", t0 + 20_000, sms, "VIETCOMBANK"))
        assertTrue(post("TK 1234 -50,000VND. Ref 2", t0 + 40_000, sms, "VIETCOMBANK"))
        assertEquals(2, rows().size)
    }

    @Test fun strangersAndDisabledSourcesAreNotStored() = runBlocking {
        assertFalse(post("TK 1234 +50,000VND", pkg = "com.random"))
        assertFalse(post("TK 1234 +50,000VND", pkg = sms, title = "0912345678"))
        db.dao().saveSource(BankSource(vcb, "Vietcombank", false))
        assertFalse(post("TK 1234 +50,000VND"))
        assertTrue(rows().isEmpty()); assertTrue(db.dao().reviewNow().isEmpty())
    }

    @Test fun keeperLinksBillsByNoteAndRespectsRejection() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val keeper = Keeper(context, db); val plan = db.plan(); val today = Planner.dateOf(t0)
        plan.save(Bill(name = "Tiền điện", direction = Direction.OUT, amount = 400_000, firstDue = today, repeat = Repeat.MONTHLY, keywords = "tiền điện"))
        post("TK 1234 -412,000VND. SD 950,000VND. ND: EVN TIENDIEN T12"); keeper.afterChange(); keeper.afterChange()
        val p = plan.paymentsNow().single(); assertEquals(today, p.dueDate); assertEquals(rows().single().id, p.transactionId)
        plan.reject(BillRejection(p.billId, p.transactionId!!)); plan.unpay(p); keeper.afterChange()
        assertTrue(plan.paymentsNow().isEmpty())
    }

    @Test fun jarNeverGoesNegative() = runBlocking {
        val plan = db.plan(); plan.save(Jar(name = "Nhà", amount = 100))
        val id = plan.jarsNow().single().id
        assertEquals(0, plan.move(id, -101)); assertEquals(1, plan.move(id, -100)); assertEquals(0L, plan.jarsNow().single().amount)
    }

    @Test fun reviewIsResolvedOnce() = runBlocking {
        assertFalse(post("Hóa đơn điện 450.000đ đến hạn thanh toán"))
        val r = db.dao().reviewNow().single(); assertEquals(450_000L, r.amountHint)
        recorder.resolve(r.id, Direction.OUT, 450_000); recorder.resolve(r.id, Direction.OUT, 450_000)
        assertEquals(1, rows().size); assertTrue(db.dao().reviewNow().isEmpty())
    }
}
