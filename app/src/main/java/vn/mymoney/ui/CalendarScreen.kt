@file:OptIn(ExperimentalMaterial3Api::class)

package vn.mymoney.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import vn.mymoney.R
import vn.mymoney.core.*
import vn.mymoney.data.Bill
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

@Composable
internal fun CalendarScreen(vm: MoneyViewModel, plan: Plan, padding: PaddingValues) {
    var month by remember { mutableStateOf(YearMonth.from(plan.today)) }
    var day by remember { mutableStateOf<LocalDate?>(null) }
    var opened by remember { mutableStateOf<Due?>(null) }
    var editing by remember { mutableStateOf<Bill?>(null) }
    var creating by remember { mutableStateOf(false) }
    val dues = remember(plan, month) { plan.dues(month.atDay(1), month.atEndOfMonth()) }
    val shown = dues.filter { day == null || it.date == day }
    val colors = LocalFlowColors.current
    if (!plan.loaded) return
    ScreenList(padding) {
        item {
            ScreenTitle("Lịch thu chi")
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                IconButton({ month = month.minusMonths(1); day = null }) { Icon(painterResource(R.drawable.ic_back), "Tháng trước") }
                Text("Tháng ${month.monthValue}/${month.year}", style = MaterialTheme.typography.titleMedium)
                IconButton({ month = month.plusMonths(1); day = null }) { Icon(painterResource(R.drawable.ic_next), "Tháng sau") }
            }
            Column(Modifier.fillMaxWidth().tourSpot(Spot.MONTH)) {
                MonthGrid(month, plan.today, day, dues.groupBy { it.date }) { day = if (day == it) null else it }
            }
            val left = dues.filter { it.payment == null }
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                Column { Muted("Còn phải trả"); Text(money(left.filter { it.bill.direction == Direction.OUT }.sumOf { it.bill.amount }), color = colors.expense, style = MaterialTheme.typography.titleMedium) }
                Column { Muted("Còn chờ nhận"); Text(money(left.filter { it.bill.direction == Direction.IN }.sumOf { it.bill.amount }), color = colors.income, style = MaterialTheme.typography.titleMedium) }
            }
            Heading(day?.let { "Ngày ${it.show("dd/MM")}" } ?: "Trong tháng", Modifier.padding(top = 24.dp, bottom = 4.dp))
            if (shown.isEmpty()) Muted(
                if (plan.bills.isEmpty()) "Thêm tiền nhà, tiền điện, lương… kèm từ khoá. Khi ghi chú giao dịch có từ khoá đó, khoản tương ứng tự được đánh dấu."
                else "Không có khoản nào.", Modifier.padding(top = 4.dp))
        }
        items(shown, key = { "${it.bill.id}-${it.date}" }) { DueRow(it, plan.today) { opened = it } }
        item { WideButton("Thêm khoản thu chi", Modifier.padding(top = 16.dp).tourSpot(Spot.ADD_BILL)) { creating = true } }
    }
    opened?.let { d -> DueDialog(d, vm, { opened = null }) { opened = null; editing = d.bill } }
    if (creating || editing != null) BillDialog(editing, day ?: plan.today, { creating = false; editing = null }, { editing?.let(vm::delete); editing = null }) {
        vm.saveBill(editing, it); creating = false; editing = null
    }
}

@Composable
private fun MonthGrid(month: YearMonth, today: LocalDate, selected: LocalDate?, dues: Map<LocalDate, List<Due>>, select: (LocalDate) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val colors = LocalFlowColors.current
    val blanks = month.atDay(1).dayOfWeek.value - 1
    Row { listOf("T2", "T3", "T4", "T5", "T6", "T7", "CN").forEach { Text(it, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant, textAlign = TextAlign.Center) } }
    (0 until (blanks + month.lengthOfMonth() + 6) / 7).forEach { week ->
        Row {
            (0..6).forEach { column ->
                val n = week * 7 + column - blanks + 1
                if (n !in 1..month.lengthOfMonth()) Spacer(Modifier.weight(1f)) else {
                    val date = month.atDay(n)
                    val list = dues[date].orEmpty()
                    val on = date == selected
                    Column(
                        Modifier.weight(1f).height(48.dp).padding(2.dp).clip(RoundedCornerShape(12.dp))
                            .background(if (on) scheme.primary else if (date == today) scheme.primaryContainer else scheme.background)
                            .clickable { select(date) }
                            .clearAndSetSemantics { contentDescription = "Ngày $n" + if (list.isEmpty()) "" else ", ${list.size} khoản" },
                        Arrangement.Center, Alignment.CenterHorizontally,
                    ) {
                        Text("$n", style = MaterialTheme.typography.bodyMedium, fontWeight = if (list.isNotEmpty()) FontWeight.SemiBold else null,
                            color = if (on) scheme.onPrimary else scheme.onBackground)
                        Row(Modifier.height(6.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            list.take(3).forEach {
                                val c = if (on) scheme.onPrimary else if (it.payment != null) scheme.outline else if (it.bill.direction == Direction.IN) colors.income else colors.expense
                                Box(Modifier.size(6.dp).clip(CircleShape).background(c))
                            }
                        }
                    }
                }
            }
        }
    }
    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        listOf(colors.expense to "Phải trả", colors.income to "Chờ nhận", scheme.outline to "Đã xong").forEach { (c, t) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(c))
                Text(t, Modifier.padding(start = 6.dp), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
internal fun DueRow(d: Due, today: LocalDate, onClick: () -> Unit) {
    val colors = LocalFlowColors.current
    val out = d.bill.direction == Direction.OUT
    val days = ChronoUnit.DAYS.between(today, d.date)
    val status = when {
        d.payment != null -> if (out) "Đã trả" else "Đã nhận"
        days < 0 -> "Quá hạn ${-days} ngày"
        days == 0L -> "Hôm nay"
        else -> "Còn $days ngày"
    }
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(d.bill.name, style = MaterialTheme.typography.bodyLarge)
            Text("${d.date.show("dd/MM")}, ${status.lowercase()}", style = MaterialTheme.typography.bodyMedium,
                color = if (d.payment == null && days < 0) colors.expense else MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val value = d.transaction?.amount ?: d.bill.amount
        Text(signedMoney(if (out) -value else value), style = MaterialTheme.typography.titleMedium,
            color = if (d.payment != null) MaterialTheme.colorScheme.onSurfaceVariant else if (out) colors.expense else colors.income)
    }
}

@Composable
private fun DueDialog(d: Due, vm: MoneyViewModel, close: () -> Unit, edit: () -> Unit) {
    val out = d.bill.direction == Direction.OUT
    val paid = d.payment != null
    FormDialog(d.bill.name, if (paid) "Bỏ đánh dấu" else if (out) "Đánh dấu đã trả" else "Đánh dấu đã nhận", true, close, { if (paid) vm.unmark(d) else vm.markPaid(d); close() }) {
        Text("Hạn ${d.date.show()}, ${money(d.bill.amount)}", style = MaterialTheme.typography.titleMedium)
        val t = d.transaction
        when {
            t != null -> {
                Muted("Khớp với giao dịch ${money(t.amount)} lúc ${time(t.occurredAt, "HH:mm dd/MM")}, ${t.bank}")
                t.description?.let { Muted("Ghi chú: $it") }
            }
            paid -> Muted("Bạn đã tự đánh dấu khoản này.")
            else -> Muted("Sẽ tự đánh dấu khi ghi chú giao dịch có: ${d.bill.keywords}")
        }
        TextButton(edit, Modifier.heightIn(min = 48.dp)) { Text("Sửa khoản này") }
    }
}

@Composable
private fun BillDialog(bill: Bill?, initial: LocalDate, close: () -> Unit, delete: () -> Unit, save: (Bill) -> Unit) {
    var name by remember { mutableStateOf(bill?.name.orEmpty()) }
    var amount by remember { mutableStateOf(bill?.amount?.toString().orEmpty()) }
    var direction by remember { mutableStateOf(bill?.direction ?: Direction.OUT) }
    var due by remember { mutableStateOf(bill?.firstDue ?: initial) }
    var repeat by remember { mutableStateOf(bill?.repeat ?: Repeat.MONTHLY) }
    var typed by remember { mutableStateOf(bill?.keywords) }
    var picking by remember { mutableStateOf(false) }
    val keywords = typed ?: name
    val value = amount.toLongOrNull()?.takeIf { it > 0 }
    FormDialog(if (bill == null) "Thêm khoản thu chi" else "Sửa khoản", "Lưu", name.isNotBlank() && value != null && Planner.parseKeywords(keywords).isNotEmpty(), close,
        { save(Bill(bill?.id ?: 0, name.trim(), direction, value!!, due, repeat, keywords.trim())) },
        delete = bill?.let { "Xoá khoản và mọi kỳ của nó" }, onDelete = delete) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Choice(direction == Direction.OUT, "Phải trả") { direction = Direction.OUT }
            Choice(direction == Direction.IN, "Sẽ nhận") { direction = Direction.IN }
        }
        OutlinedTextField(name, { name = it.take(40) }, Modifier.fillMaxWidth(), label = { Text("Tên khoản") }, singleLine = true)
        MoneyField(amount, { amount = it }, "Số tiền dự kiến (đồng)")
        OutlinedTextField(keywords, { typed = it.take(120) }, Modifier.fillMaxWidth(), label = { Text("Từ khoá trong ghi chú") },
            supportingText = { Text("Không cần dấu. Nhiều từ khoá thì cách nhau bằng dấu phẩy.") })
        WideOutlined("Hạn đầu tiên: ${due.show()}") { picking = true }
        Text("Lặp lại", style = MaterialTheme.typography.titleSmall)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Repeat.entries.forEach { Choice(repeat == it, it.label) { repeat = it } }
        }
    }
    if (picking) {
        val state = rememberDatePickerState(initialSelectedDateMillis = due.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog({ picking = false }, {
            TextButton({ state.selectedDateMillis?.let { due = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }; picking = false }) { Text("Chọn ngày này") }
        }, dismissButton = { TextButton({ picking = false }) { Text("Đóng") } }) { DatePicker(state, showModeToggle = false) }
    }
}
