@file:OptIn(ExperimentalMaterial3Api::class)

package vn.mymoney.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import vn.mymoney.R
import vn.mymoney.core.*
import vn.mymoney.data.RawNotification
import vn.mymoney.data.TransactionRow
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

@Composable
internal fun RangePicker(vm: MoneyViewModel, overview: Overview) {
    var picking by remember { mutableStateOf(false) }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Range.entries.forEach { r ->
            FilterChip(
                selected = overview.range == r, onClick = { if (r == Range.CUSTOM) picking = true else vm.select(r) },
                label = { Text(r.label, style = MaterialTheme.typography.labelMedium) }, modifier = Modifier.heightIn(min = 48.dp),
            )
        }
    }
    if (picking) {
        val state = rememberDateRangePickerState(
            initialSelectedStartDateMillis = overview.period.from.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            initialSelectedEndDateMillis = overview.period.to.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        fun date(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(enabled = state.selectedStartDateMillis != null, onClick = {
                    val from = date(state.selectedStartDateMillis!!)
                    vm.selectCustom(Period(from, state.selectedEndDateMillis?.let(::date) ?: from))
                    picking = false
                }) { Text("Xem khoảng này") }
            },
            dismissButton = { TextButton({ picking = false }) { Text("Đóng") } },
        ) {
            DateRangePicker(state, Modifier.weight(1f), title = null, headline = {
                Text("Chọn ngày đầu và ngày cuối", Modifier.padding(20.dp), style = MaterialTheme.typography.titleMedium)
            }, showModeToggle = false)
        }
    }
}

@Composable
internal fun ListScreen(vm: MoneyViewModel, o: Overview, plan: Plan, review: List<RawNotification>, padding: PaddingValues) {
    var opened by remember { mutableStateOf<Long?>(null) }
    var resolving by remember { mutableStateOf<RawNotification?>(null) }
    var only by remember { mutableStateOf<Direction?>(null) }
    val days = remember(o.rows, only) { o.rows.filter { only == null || it.direction == only }.groupBy { local(it.occurredAt).toLocalDate() }.toList() }
    ScreenList(padding) {
        item {
            ScreenTitle("Giao dịch")
            Column(Modifier.fillMaxWidth().tourSpot(Spot.FILTERS)) {
            RangePicker(vm, o)
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Choice(only == null, "Tất cả") { only = null }
                Choice(only == Direction.IN, "Tiền vào") { only = Direction.IN }
                Choice(only == Direction.OUT, "Tiền ra") { only = Direction.OUT }
            }
            }
        }
        if (review.isNotEmpty()) {
            item { Heading("Cần xem lại", Modifier.padding(top = 24.dp)) }
            items(review, key = { "r${it.id}" }) { r ->
                Panel(Modifier.padding(top = 10.dp)) {
                    Muted("${r.bank}, ${time(r.postedAt, "HH:mm dd/MM")}")
                    Text(listOf(r.title, r.body).filter(String::isNotBlank).joinToString("\n"), style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button({ resolving = r }, Modifier.heightIn(min = 48.dp)) { Text("Ghi giao dịch") }
                        TextButton({ vm.dismiss(r.id) }, Modifier.heightIn(min = 48.dp)) { Text("Bỏ qua") }
                    }
                }
            }
        }
        if (days.isEmpty()) item { Muted("Không có giao dịch từ ${o.period.from.show()} đến ${o.period.to.show()}.", Modifier.padding(top = 28.dp)) }
        days.forEach { (day, rows) ->
            item(key = "d$day") {
                Text(day.format(DateTimeFormatter.ofPattern("EEEE, dd/MM/yyyy", vi)).replaceFirstChar { it.uppercase(vi) },
                    Modifier.padding(top = 24.dp, bottom = 4.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            }
            items(rows, key = { it.id }) { TransactionItem(it, plan.billNames[it.id], opened == it.id, { opened = if (opened == it.id) null else it.id }) { v -> vm.setExcluded(it.id, v) } }
        }
    }
    resolving?.let { r -> ResolveDialog(r, { resolving = null }) { d, a -> vm.resolve(r.id, d, a); resolving = null } }
}

@Composable
private fun TransactionItem(t: TransactionRow, billName: String?, open: Boolean, toggle: () -> Unit, exclude: (Boolean) -> Unit) {
    val colors = LocalFlowColors.current
    val income = t.direction == Direction.IN
    Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = if (open) "Thu gọn" else "Xem chi tiết", onClick = toggle).padding(vertical = 12.dp)) {
        Row {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(t.description ?: if (income) "Tiền vào" else "Tiền ra", style = MaterialTheme.typography.bodyLarge,
                    maxLines = if (open) Int.MAX_VALUE else 1, overflow = TextOverflow.Ellipsis)
                Muted("${t.bank}, ${time(t.occurredAt, "HH:mm")}")
                billName?.let { Text("Thuộc khoản: $it", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary) }
            }
            Text(signedMoney(if (income) t.amount else -t.amount), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.End,
                color = if (t.excluded) MaterialTheme.colorScheme.onSurfaceVariant else if (income) colors.income else colors.expense,
                textDecoration = if (t.excluded) TextDecoration.LineThrough else null)
        }
        if (open) {
            t.account?.let { Muted("Tài khoản …$it", Modifier.padding(top = 8.dp)) }
            t.balanceAfter?.let { Muted("Số dư sau giao dịch: ${money(it)}") }
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Tính vào tổng", style = MaterialTheme.typography.titleSmall)
                    Muted("Tắt khi bạn chuyển tiền giữa hai tài khoản của mình")
                }
                Switch(!t.excluded, { exclude(!it) })
            }
        }
    }
}

@Composable
private fun ResolveDialog(r: RawNotification, close: () -> Unit, save: (Direction, Long) -> Unit) {
    var text by remember { mutableStateOf(r.amountHint?.toString().orEmpty()) }
    var direction by remember { mutableStateOf<Direction?>(null) }
    val amount = text.toLongOrNull()?.takeIf { it > 0 }
    FormDialog("Ghi giao dịch ${r.bank}", "Lưu giao dịch", direction != null && amount != null, close, { save(direction!!, amount!!) }) {
        Muted(r.body)
        MoneyField(text, { text = it }, "Số tiền (đồng)")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Choice(direction == Direction.IN, "Tiền vào") { direction = Direction.IN }
            Choice(direction == Direction.OUT, "Tiền ra") { direction = Direction.OUT }
        }
    }
}
