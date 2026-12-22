package vn.mymoney.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow
import vn.mymoney.core.*
import java.time.LocalDate

enum class RawStatus { RECORDED, DUPLICATE, REVIEW, DISMISSED }

@Entity(tableName = "raw_notifications", indices = [Index("fingerprint", unique = true), Index("status")])
data class RawNotification(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val bank: String,
    val title: String,
    val body: String,
    val postedAt: Long,
    val fingerprint: String,
    val status: RawStatus,
    val amountHint: Long? = null,
)

@Entity(
    tableName = "transactions",
    indices = [Index("rawId", unique = true), Index("occurredAt"), Index("bank", "amount")],
)
data class TransactionRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val rawId: Long,
    val packageName: String,
    val bank: String,
    val account: String?,
    val direction: Direction,
    val amount: Long,
    val balanceAfter: Long?,
    val description: String?,
    val occurredAt: Long,
    val excluded: Boolean = false,
    /** Thông báo thứ hai (ví dụ SMS) của cùng giao dịch này. */
    val pairedRawId: Long? = null,
) {
    fun toEntry() = Entry(id, bank, account, direction, amount, balanceAfter, occurredAt, excluded)
}

/** Lựa chọn của người dùng, ghi đè danh sách ngân hàng có sẵn. */
@Entity(tableName = "bank_sources")
data class BankSource(@PrimaryKey val packageName: String, val label: String, val enabled: Boolean)

@Entity(tableName = "accounts")
data class Account(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bank: String,
    /** 3 số cuối, hoặc null nếu người dùng không điền. */
    val tail: String?,
    val openingBalance: Long,
    val openedAt: Long,
) {
    fun toInfo() = AccountInfo(id, bank, tail, openingBalance, openedAt)
}

@Entity(tableName = "jars")
data class Jar(@PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String, val amount: Long = 0, val target: Long? = null)

@Entity(tableName = "bills")
data class Bill(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val direction: Direction,
    val amount: Long,
    val firstDue: LocalDate,
    val repeat: Repeat,
    /** Từ khoá trong ghi chú, ngăn cách bằng dấu phẩy. */
    val keywords: String,
) {
    fun toInfo() = BillInfo(id, direction, firstDue, repeat, Planner.parseKeywords(keywords))
}

/** Một kỳ đã trả. [transactionId] null khi người dùng tự đánh dấu. */
@Entity(
    tableName = "bill_payments", primaryKeys = ["billId", "dueDate"], indices = [Index("transactionId", unique = true)],
    foreignKeys = [ForeignKey(Bill::class, ["id"], ["billId"], onDelete = ForeignKey.CASCADE)],
)
data class BillPayment(val billId: Long, val dueDate: LocalDate, val transactionId: Long?)

/** Giao dịch người dùng đã gỡ khỏi khoản này, để lần sau không tự xếp lại. */
@Entity(
    tableName = "bill_rejections", primaryKeys = ["billId", "transactionId"],
    foreignKeys = [ForeignKey(Bill::class, ["id"], ["billId"], onDelete = ForeignKey.CASCADE)],
)
data class BillRejection(val billId: Long, val transactionId: Long)

data class NoteRow(val id: Long, val direction: Direction, val occurredAt: Long, val text: String)

class Converters {
    @TypeConverter fun date(v: String?): LocalDate? = v?.let(LocalDate::parse)
    @TypeConverter fun text(v: LocalDate?): String? = v?.toString()
}

@Dao
interface PlanDao {
    @Query("SELECT * FROM accounts ORDER BY id") fun accounts(): Flow<List<Account>>
    @Query("SELECT * FROM accounts") suspend fun accountsNow(): List<Account>
    @Upsert suspend fun save(a: Account)
    @Delete suspend fun delete(a: Account)

    @Query("SELECT * FROM jars ORDER BY id") fun jars(): Flow<List<Jar>>
    @Query("SELECT * FROM jars") suspend fun jarsNow(): List<Jar>
    @Upsert suspend fun save(j: Jar)
    @Delete suspend fun delete(j: Jar)
    @Query("UPDATE jars SET amount = amount + :change WHERE id = :id AND amount + :change >= 0") suspend fun move(id: Long, change: Long): Int

    @Query("SELECT * FROM bills ORDER BY id") fun bills(): Flow<List<Bill>>
    @Query("SELECT * FROM bills") suspend fun billsNow(): List<Bill>
    @Upsert suspend fun save(b: Bill)
    @Delete suspend fun delete(b: Bill)
    @Query("SELECT * FROM bill_payments") fun payments(): Flow<List<BillPayment>>
    @Query("SELECT * FROM bill_payments") suspend fun paymentsNow(): List<BillPayment>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun pay(p: BillPayment)
    @Delete suspend fun unpay(p: BillPayment)
    @Query("DELETE FROM bill_payments WHERE billId = :billId") suspend fun clearPayments(billId: Long)
    @Query("SELECT * FROM bill_rejections") suspend fun rejections(): List<BillRejection>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun reject(r: BillRejection)

    @Query("SELECT t.id, t.direction, t.occurredAt, COALESCE(t.description, r.body) AS text FROM transactions t JOIN raw_notifications r ON r.id = t.rawId")
    suspend fun notes(): List<NoteRow>
}

@Dao
interface MoneyDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertRaw(raw: RawNotification): Long
    @Insert suspend fun insertTransaction(t: TransactionRow): Long
    @Upsert suspend fun saveSource(source: BankSource)

    @Query("SELECT * FROM bank_sources") fun sources(): Flow<List<BankSource>>
    @Query("SELECT * FROM bank_sources WHERE packageName = :pkg") suspend fun source(pkg: String): BankSource?

    @Query("SELECT * FROM transactions ORDER BY occurredAt DESC, id DESC") fun transactions(): Flow<List<TransactionRow>>
    @Query("SELECT * FROM transactions ORDER BY occurredAt DESC, id DESC") suspend fun allTransactions(): List<TransactionRow>
    @Query("UPDATE transactions SET excluded = :excluded WHERE id = :id") suspend fun setExcluded(id: Long, excluded: Boolean)
    @Query("UPDATE transactions SET pairedRawId = :rawId WHERE id = :id") suspend fun pair(id: Long, rawId: Long)

    @Query("SELECT * FROM raw_notifications WHERE status = 'REVIEW' ORDER BY postedAt DESC") fun review(): Flow<List<RawNotification>>
    @Query("SELECT * FROM raw_notifications WHERE status = 'REVIEW' ORDER BY postedAt") suspend fun reviewNow(): List<RawNotification>
    @Query("SELECT * FROM raw_notifications WHERE id = :id") suspend fun raw(id: Long): RawNotification?
    @Query("UPDATE raw_notifications SET status = :status WHERE id = :id") suspend fun setStatus(id: Long, status: RawStatus)

    @Query("SELECT EXISTS(SELECT 1 FROM raw_notifications WHERE packageName = :pkg AND bank = :bank AND title = :title AND body = :body AND postedAt BETWEEN :from AND :to)")
    suspend fun sameTextExists(pkg: String, bank: String, title: String, body: String, from: Long, to: Long): Boolean

    @Query("SELECT * FROM transactions WHERE bank = :bank AND amount = :amount AND direction = :direction AND packageName != :pkg AND pairedRawId IS NULL AND occurredAt BETWEEN :from AND :to ORDER BY ABS(occurredAt - :at)")
    suspend fun fromOtherApp(bank: String, amount: Long, direction: Direction, pkg: String, at: Long, from: Long, to: Long): List<TransactionRow>
}

@Database(
    entities = [RawNotification::class, TransactionRow::class, BankSource::class, Account::class, Jar::class, Bill::class, BillPayment::class, BillRejection::class],
    version = 2, autoMigrations = [AutoMigration(1, 2)],
)
@TypeConverters(Converters::class)
abstract class MoneyDatabase : RoomDatabase() {
    abstract fun dao(): MoneyDao
    abstract fun plan(): PlanDao

    companion object {
        fun open(context: Context) = Room.databaseBuilder(context, MoneyDatabase::class.java, "mymoney.db").build()
    }
}
