package vn.mymoney.core

/** Gán nhãn ngân hàng từ mã ứng dụng, tên ứng dụng hoặc tên người gửi SMS. */
object Banks {
    /** Mã ứng dụng đã đối chiếu với Google Play (12/2026). */
    val packages = mapOf(
        "com.VCB" to "Vietcombank",
        "com.mbmobile" to "MB Bank",
        "vn.com.techcombank.bb.app" to "Techcombank",
        "com.vnpay.bidv" to "BIDV",
        "com.vietinbank.ipay" to "VietinBank",
        "com.vnpay.Agribank3g" to "Agribank",
        "mobile.acb.com.vn" to "ACB",
        "com.tpb.mb.gprsandroid" to "TPBank",
        "com.vnpay.vpbankonline" to "VPBank",
        "com.sacombank.ewallet" to "Sacombank",
        "com.vib.myvib2" to "VIB",
        "com.vnpay.hdbank" to "HDBank",
        "vn.shb.saha.mbanking" to "SHB",
        "vn.com.msb.smartBanking" to "MSB",
        "vn.com.ocb.awe" to "OCB",
        "io.lifestyle.plus" to "Timo",
        "xyz.be.cake" to "Cake",
        "com.mservice.momotransfer" to "MoMo",
        "vn.com.vng.zalopay" to "ZaloPay",
        "com.bplus.vtpay" to "Viettel Money",
        "com.beeasy.toppay" to "ShopeePay",
    )

    val smsPackages = setOf(
        "com.google.android.apps.messaging",
        "com.android.mms",
        "com.samsung.android.messaging",
    )

    private val senders: Map<String, String> = packages.values.associateBy { compact(it) } + mapOf(
        "vcb" to "Vietcombank",
        "mbbank" to "MB Bank",
        "mb" to "MB Bank",
        "tcb" to "Techcombank",
        "vtb" to "VietinBank",
        "vietinbankipay" to "VietinBank",
        "stb" to "Sacombank",
        "tpb" to "TPBank",
        "vpb" to "VPBank",
    )

    /** Khớp chính xác tên người gửi, để tin nhắn thường không bị nhận nhầm là ngân hàng. */
    fun fromSmsSender(sender: String): String? = senders[compact(sender)]

    private fun compact(s: String) = fold(nfc(s)).filter { it.isLetterOrDigit() }
}
