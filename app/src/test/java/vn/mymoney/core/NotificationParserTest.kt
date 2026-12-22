package vn.mymoney.core

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class NotificationParserTest {
    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")
    private fun at(s: String) = LocalDateTime.parse(s).atZone(zone).toInstant().toEpochMilli()
    private val posted = at("2026-12-22T09:31:00")
    private fun parse(body: String, title: String = "") = NotificationParser.parse(title, body, posted, zone)
    private fun tx(body: String, title: String = ""): ParsedTransaction {
        val r = parse(body, title)
        assertTrue("$body -> $r", r is ParseResult.Transaction)
        return (r as ParseResult.Transaction).value
    }

    @Test fun signedAmountWithBalanceTimeAndContent() {
        val t = tx("SD TK 0011xxxx234 -250,000VND luc 22-12-2026 09:30:10. SD 5,300,000VND. ND: GRAB chuyen 900,000VND")
        assertEquals(Direction.OUT, t.direction); assertEquals(250_000L, t.amount)
        assertEquals(5_300_000L, t.balanceAfter); assertEquals("234", t.account)
        assertEquals("GRAB chuyen 900,000VND", t.description)
        assertEquals(at("2026-12-22T09:30:10"), t.occurredAt); assertTrue(t.hasOwnTime)
    }

    @Test fun commonLayouts() {
        listOf(
            Triple("TK 1234|GD: +2,000,000VND 22/12/26 09:30|SD: 7,000,000VND|ND: LUONG T12", 2_000_000L, 7_000_000L),
            Triple("Số tiền GD: +1.500.000 VND\nSố dư cuối: 3.000.000 VND\nNội dung giao dịch: an trua", 1_500_000L, 3_000_000L),
            Triple("ACB: TK 1234567(VND) + 1,000,000 luc 09:30 22/12/2026. So du 5,000,000. GD: ABC", 1_000_000L, 5_000_000L),
            Triple("+ VND 450,000\nSố dư: VND 12,450,000", 450_000L, 12_450_000L),
            Triple("PS:+100.000VND. SD:+900.000VND", 100_000L, 900_000L),
            Triple("TK 1234 +250,000.00 VND. So du: 1,250,000.00 VND", 250_000L, 1_250_000L),
        ).forEach { (text, amount, balance) ->
            val t = tx(text, "Biến động số dư")
            assertEquals(text, Direction.IN, t.direction); assertEquals(text, amount, t.amount); assertEquals(text, balance, t.balanceAfter)
        }
    }

    @Test fun titleBienDongSoDuIsNotABalance() {
        val t = tx("Bạn vừa nhận 500.000đ từ NGUYEN VAN A", "Biến động số dư")
        assertEquals(500_000L, t.amount); assertNull(t.balanceAfter)
        assertEquals(300_000L, tx("Biến động số dư: +300.000đ").amount)
    }

    @Test fun walletWordsWithoutSign() {
        assertEquals(Direction.IN, tx("Bạn đã nhận 50.000đ từ Lan").direction)
        assertEquals(Direction.OUT, tx("Thanh toán thành công 35000đ cho Circle K").direction)
        assertEquals(posted, tx("Bạn đã nhận 50.000đ từ Lan").occurredAt)
    }

    @Test fun decomposedVietnameseWorks() {
        val t = tx(java.text.Normalizer.normalize("Bạn đã nhận 50.000đ từ Lan", java.text.Normalizer.Form.NFD))
        assertEquals(50_000L, t.amount)
    }

    @Test fun otpAndPromotionsAreIgnored() {
        listOf(
            "Ma OTP 123456 de chuyen 500,000VND tu TK 1234. Khong chia se.",
            "Mã xác thực giao dịch 5.000.000đ là 998877",
            "Nhận ngay 50.000đ khi mời bạn bè. Ưu đãi đến 31/12",
            "Giao dịch chuyển 500.000đ thất bại",
            "Ứng dụng có phiên bản mới",
            "Vay ngay 100.000.000đ lãi suất 0%",
        ).forEach { assertEquals(it, ParseResult.Ignored, parse(it)) }
    }

    @Test fun otpWarningInsideRealTransactionStillCounts() {
        assertEquals(200_000L, tx("TK 1234 -200,000VND. SD 1,000,000VND. Khong cung cap OTP cho bat ky ai").amount)
    }

    @Test fun unclearGoesToReview() {
        listOf(
            "Hóa đơn điện 450.000đ đến hạn thanh toán",
            "Giao dịch 100.000đ, phí 5.000đ, bạn đã chuyển tiền",
        ).forEach { assertTrue("$it -> ${parse(it)}", parse(it) is ParseResult.Review) }
    }

    @Test fun datesAndPhonesAreNotMoney() {
        assertEquals(ParseResult.Ignored, parse("Bảo trì hệ thống 23-12-2026 từ 01:00, liên hệ +84912345678"))
    }

    @Test fun farAwayDateFallsBackToPostedTime() {
        assertEquals(posted, tx("TK 1234 -200,000VND. Ky sao ke 01/11/2026 00:00").occurredAt)
    }

    @Test fun smsSenderMustMatchExactly() {
        assertEquals("Vietcombank", Banks.fromSmsSender("VIETCOMBANK"))
        assertEquals("MB Bank", Banks.fromSmsSender("MBBANK"))
        assertNull(Banks.fromSmsSender("Vietcombank-Hotro"))
        assertNull(Banks.fromSmsSender("0912345678"))
    }
}
