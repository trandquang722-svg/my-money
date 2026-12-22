package vn.mymoney.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import vn.mymoney.App
import vn.mymoney.core.*
import vn.mymoney.data.*
import vn.mymoney.service.BankNotificationListener
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

enum class Range(val label: String) { TODAY("Hôm nay"), WEEK("Tuần"), MONTH("Tháng"), CUSTOM("Chọn ngày") }

data class CheckResult(val at: Long, val added: Int, val review: Int, val gaps: Int, val listening: Boolean)

data class Overview(
    val range: Range = Range.MONTH,
    val period: Period = Period.month(LocalDate.now()),
    val summary: Summary = CashFlow.summarize(emptyList(), Period.month(LocalDate.now())),
    val rows: List<TransactionRow> = emptyList(),
    val gaps: List<Gap> = emptyList(),
    val loaded: Boolean = false,
)

/** Một kỳ thu/chi trong lịch. */
data class Due(val bill: Bill, val date: LocalDate, val payment: BillPayment?, val transaction: TransactionRow?)

data class Plan(
    val accounts: List<Pair<Account, Balance>> = emptyList(),
    val jars: List<Jar> = emptyList(),
    val bills: List<Bill> = emptyList(),
    val payments: List<BillPayment> = emptyList(),
    val transactions: Map<Long, TransactionRow> = emptyMap(),
    /** Ngân hàng đã có giao dịch nhưng chưa được thêm tài khoản. */
    val unlinkedBanks: List<String> = emptyList(),
    val today: LocalDate = LocalDate.now(),
    val loaded: Boolean = false,
) {
    val total = accounts.sumOf { it.second.amount }
    val inJars = jars.sumOf { it.amount }
    val free = total - inJars
    val shortage = if (accounts.isEmpty()) 0 else Planner.shortage(total, inJars)
    private val paidBy = payments.associateBy { it.billId to it.dueDate }
    val billNames: Map<Long, String> = bills.associate { it.id to it.name }.let { names ->
        payments.mapNotNull { p -> p.transactionId?.let { it to (names[p.billId] ?: return@mapNotNull null) } }.toMap()
    }

    fun dues(from: LocalDate, to: LocalDate): List<Due> = bills.flatMap { b ->
        Planner.dueDates(b.toInfo(), from, to).map { d -> paidBy[b.id to d].let { p -> Due(b, d, p, p?.transactionId?.let(transactions::get)) } }
    }.sortedWith(compareBy({ it.date }, { it.bill.name }))
}

data class InstalledApp(val packageName: String, val name: String)

class MoneyViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as App
    private val dao = app.db.dao()
    private val zone get() = ZoneId.systemDefault()

    private val range = MutableStateFlow(Range.MONTH)
    private val custom = MutableStateFlow(Period.month(LocalDate.now()))
    private val today = MutableStateFlow(LocalDate.now())

    val overview: StateFlow<Overview> = combine(dao.transactions(), range, custom, today) { rows, r, c, day ->
        val period = when (r) {
            Range.TODAY -> Period.today(day)
            Range.WEEK -> Period.week(day)
            Range.MONTH -> Period.month(day)
            Range.CUSTOM -> c
        }
        val entries = rows.map { it.toEntry() }
        val span = period.start(zone) until period.endExclusive(zone)
        Overview(r, period, CashFlow.summarize(entries, period, zone), rows.filter { it.occurredAt in span },
            CashFlow.findGaps(entries).filter { it.before in span }, loaded = true)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), Overview())

    private val planDao = app.db.plan()
    val plan: StateFlow<Plan> = combine(
        dao.transactions(), planDao.accounts(), planDao.jars(), combine(planDao.bills(), planDao.payments(), ::Pair), today,
    ) { rows, accounts, jars, (bills, payments), day ->
        val infos = accounts.map { it.toInfo() }
        val entries = rows.map { it.toEntry() }
        val balances = Planner.balances(infos, entries)
        Plan(accounts.map { it to balances.getValue(it.id) }, jars, bills, payments, rows.associateBy { it.id },
            entries.map { it.bank }.distinct() - accounts.map { it.bank }.toSet(), day, loaded = true)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), Plan())

    val review = dao.review().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val sources = dao.sources().map { l -> l.associateBy { it.packageName } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val hasAccess = MutableStateFlow(BankNotificationListener.hasAccess(app))
    val apps = MutableStateFlow<List<InstalledApp>>(emptyList())
    val checking = MutableStateFlow(false)
    val lastCheck = MutableStateFlow<CheckResult?>(null)
    val message = MutableStateFlow<String?>(null)

    private val prefs = app.getSharedPreferences("app", android.content.Context.MODE_PRIVATE)
    val needsTour get() = !prefs.getBoolean("tour_done", false)
    fun tourDone() = prefs.edit().putBoolean("tour_done", true).apply()

    fun onResume() {
        hasAccess.value = BankNotificationListener.hasAccess(app)
        today.value = LocalDate.now()
        BankNotificationListener.reconnect(app)
        viewModelScope.launch { apps.value = withContext(Dispatchers.IO) { installedApps() } }
    }

    fun select(r: Range) { range.value = r }
    fun selectCustom(p: Period) { custom.value = p; range.value = Range.CUSTOM }

    fun calculate() {
        if (checking.value) return
        checking.value = true
        viewModelScope.launch {
            try {
                today.value = LocalDate.now()
                BankNotificationListener.reconnect(app)
                val result = withContext(Dispatchers.IO) {
                    var found = BankNotificationListener.scan()
                    if (found == null && BankNotificationListener.hasAccess(app)) {
                        delay(1200)
                        found = BankNotificationListener.scan()
                    }
                    val added = (found ?: 0) + app.recorder.retryReview()
                    app.keeper.afterChange()
                    val gaps = CashFlow.findGaps(dao.allTransactions().map { it.toEntry() }).size
                    CheckResult(System.currentTimeMillis(), added, dao.reviewNow().size, gaps, found != null)
                }
                lastCheck.value = result
            } finally {
                checking.value = false
            }
        }
    }

    fun setExcluded(id: Long, value: Boolean) = viewModelScope.launch { dao.setExcluded(id, value) }
    fun resolve(id: Long, d: Direction, amount: Long) = change { app.recorder.resolve(id, d, amount) }
    fun dismiss(id: Long) = viewModelScope.launch { dao.setStatus(id, RawStatus.DISMISSED) }
    fun saveSource(pkg: String, label: String, enabled: Boolean) = viewModelScope.launch { dao.saveSource(BankSource(pkg, label, enabled)) }

    /** Ghi xong thì xếp lịch và kiểm tra hũ ngay. */
    private fun change(block: suspend () -> Unit) = viewModelScope.launch(Dispatchers.IO) { block(); app.keeper.afterChange() }

    fun saveAccount(old: Account?, bank: String, tail: String, balance: Long, balanceChanged: Boolean) = change {
        val label = Banks.fromSmsSender(bank) ?: bank.trim()
        val number = tail.takeLast(3).takeIf { it.length == 3 }
        planDao.save(
            if (old != null && !balanceChanged) old.copy(bank = label, tail = number)
            else Account(old?.id ?: 0, label, number, balance, System.currentTimeMillis())
        )
    }
    fun delete(a: Account) = change { planDao.delete(a) }

    fun saveJar(old: Jar?, name: String, target: Long?) = change { planDao.save((old ?: Jar(name = name)).copy(name = name.trim(), target = target)) }
    fun moveJar(id: Long, amount: Long) = change { planDao.move(id, amount) }
    fun delete(j: Jar) = change { planDao.delete(j) }

    fun saveBill(old: Bill?, new: Bill) = change {
        if (old != null && (old.firstDue != new.firstDue || old.repeat != new.repeat || old.direction != new.direction)) planDao.clearPayments(old.id)
        planDao.save(new)
    }
    fun delete(b: Bill) = change { planDao.delete(b) }
    fun markPaid(d: Due) = change { planDao.pay(BillPayment(d.bill.id, d.date, null)) }
    fun unmark(d: Due) = change {
        val p = d.payment ?: return@change
        p.transactionId?.let { planDao.reject(BillRejection(p.billId, it)) }
        planDao.unpay(p)
    }

    fun export(uri: Uri) = viewModelScope.launch {
        message.value = runCatching {
            withContext(Dispatchers.IO) {
                val rows = dao.allTransactions()
                val time = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(zone)
                app.contentResolver.openOutputStream(uri, "wt")!!.bufferedWriter().use { w ->
                    w.write("\uFEFFThời gian,Ngân hàng,Tài khoản,Loại,Số tiền,Số dư,Nội dung,Tính vào tổng\n")
                    rows.forEach {
                        w.write(listOf(time.format(Instant.ofEpochMilli(it.occurredAt)), it.bank, it.account.orEmpty(),
                            if (it.direction == Direction.IN) "Thu" else "Chi", it.amount.toString(), it.balanceAfter?.toString().orEmpty(),
                            it.description.orEmpty(), if (it.excluded) "Không" else "Có").joinToString(",", postfix = "\n", transform = ::csv))
                    }
                }
                "Đã lưu ${rows.size} giao dịch vào file CSV"
            }
        }.getOrElse { "Chưa lưu được file. Hãy chọn thư mục khác." }
    }

    /** Chặn nội dung chuyển khoản bị Excel hiểu thành công thức. */
    private fun csv(s: String): String {
        val safe = if (s.isNotEmpty() && s[0] in "=+-@\t\r") "'$s" else s
        return "\"" + safe.replace("\"", "\"\"") + "\""
    }

    private fun installedApps(): List<InstalledApp> {
        val pm = app.packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(launcher, 0)
            .map { InstalledApp(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
            .filter { it.packageName != app.packageName }.distinctBy { it.packageName }.sortedBy { fold(nfc(it.name)) }
    }
}
