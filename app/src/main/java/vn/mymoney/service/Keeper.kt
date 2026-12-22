package vn.mymoney.service

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.room.withTransaction
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import vn.mymoney.MainActivity
import vn.mymoney.R
import vn.mymoney.core.*
import vn.mymoney.data.BillPayment
import vn.mymoney.data.MoneyDatabase

/** Việc cần làm sau mỗi thay đổi: xếp giao dịch vào lịch, rồi kiểm tra tiền trong hũ. */
class Keeper(private val context: Context, private val db: MoneyDatabase) {
    private val prefs = context.getSharedPreferences("keeper", Context.MODE_PRIVATE)
    private val lock = Mutex()

    suspend fun afterChange() = lock.withLock {
        linkBills()
        checkJars()
    }

    private suspend fun linkBills() = db.withTransaction {
        val dao = db.plan()
        val bills = dao.billsNow().map { it.toInfo() }
        if (bills.isEmpty()) return@withTransaction
        val paid = dao.paymentsNow()
        Planner.matchBills(
            bills = bills,
            notes = dao.notes().map { Note(it.id, it.direction, it.text, Planner.dateOf(it.occurredAt)) },
            paid = paid.map { it.billId to it.dueDate }.toSet(),
            usedTransactions = paid.mapNotNull { it.transactionId }.toSet(),
            rejected = dao.rejections().map { it.billId to it.transactionId }.toSet(),
        ).forEach { dao.pay(BillPayment(it.billId, it.dueDate, it.transactionId)) }
    }

    private suspend fun checkJars() {
        val accounts = db.plan().accountsNow().map { it.toInfo() }
        val inJars = db.plan().jarsNow().sumOf { it.amount }
        val total = Planner.balances(accounts, db.dao().allTransactions().map { it.toEntry() }).values.sumOf { it.amount }
        val shortage = if (accounts.isEmpty()) 0 else Planner.shortage(total, inJars)
        val warned = prefs.getLong(WARNED, 0)
        // Chỉ báo khi lẹm sâu hơn lần báo trước, để không làm phiền lặp lại.
        if (shortage > warned) warn(shortage, total, inJars)
        if (shortage == 0L) NotificationManagerCompat.from(context).cancel(WARNING_ID)
        if (shortage != warned) prefs.edit { putLong(WARNED, shortage) }
    }

    private fun warn(shortage: Long, total: Long, inJars: Long) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val manager = NotificationManagerCompat.from(context)
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_HIGH).setName("Cảnh báo hũ tiền").build()
        )
        val text = "Bạn còn ${money(total)}, trong khi các hũ đang giữ ${money(inJars)}."
        manager.notify(
            WARNING_ID,
            NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_jar)
                .setContentTitle("Đã chi lẹm ${money(shortage)} vào hũ")
                .setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setPriority(NotificationCompat.PRIORITY_HIGH).setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setAutoCancel(true)
                .setContentIntent(PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
                .build(),
        )
    }

    private companion object {
        const val WARNED = "warned_shortage"
        const val CHANNEL = "jars"
        const val WARNING_ID = 1
    }
}
