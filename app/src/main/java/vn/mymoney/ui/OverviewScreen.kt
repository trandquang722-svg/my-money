package vn.mymoney.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import vn.mymoney.R
import vn.mymoney.core.*

@Composable
internal fun OverviewScreen(vm: MoneyViewModel, o: Overview, plan: Plan, reviewCount: Int, padding: PaddingValues, go: (Tab) -> Unit, openSettings: () -> Unit) {
    val access by vm.hasAccess.collectAsStateWithLifecycle()
    val last by vm.lastCheck.collectAsStateWithLifecycle()
    val colors = LocalFlowColors.current
    val upcoming = remember(plan) { plan.dues(plan.today.minusDays(31), plan.today.plusDays(7)).filter { it.payment == null } }
    if (!plan.loaded || !o.loaded) return
    ScreenList(padding) {
        item {
            ScreenTitle("Tổng quan") { IconButton(openSettings, Modifier.tourSpot(Spot.SETTINGS)) { Icon(painterResource(R.drawable.ic_settings), "Cài đặt") } }
            if (plan.accounts.isEmpty()) Panel(Modifier.padding(top = 8.dp).tourSpot(Spot.TOTAL)) {
                Text("Bạn đang có bao nhiêu tiền?", style = MaterialTheme.typography.titleMedium)
                Muted("Thêm tài khoản và số dư hiện tại, app sẽ tự cộng trừ từ đó.")
                Button({ go(Tab.ACCOUNTS) }, Modifier.heightIn(min = 48.dp)) { Text("Thêm tài khoản") }
            } else Column(Modifier.fillMaxWidth().tourSpot(Spot.TOTAL)) {
                Muted("Tổng tiền hiện có", Modifier.padding(top = 8.dp))
                BigMoney(money(plan.total))
                if (plan.inJars > 0) SplitBar(plan)
            }
            last?.let { r ->
                Muted("Kiểm tra lúc ${time(r.at, "HH:mm")}: " + when {
                    !r.listening -> "chưa quét được thanh thông báo, đang dùng dữ liệu đã lưu."
                    r.added == 0 -> "không có giao dịch mới."
                    else -> "đã thêm ${r.added} giao dịch."
                }, Modifier.padding(top = 12.dp))
            }
        }
        if (plan.shortage > 0) item { ShortagePanel(plan, Modifier.padding(top = 16.dp)) { go(Tab.JARS) } }
        if (!access) item {
            Panel(Modifier.padding(top = 16.dp)) {
                Text("App chưa được đọc thông báo", style = MaterialTheme.typography.titleMedium)
                Muted("Cần cấp quyền thì giao dịch mới được ghi tự động.")
                Button(openSettings, Modifier.heightIn(min = 48.dp)) { Text("Cấp quyền") }
            }
        }
        if (reviewCount > 0) item {
            Panel(Modifier.padding(top = 12.dp), onClick = { go(Tab.LIST) }) {
                Text("$reviewCount thông báo cần bạn xem lại", style = MaterialTheme.typography.titleMedium)
                Muted("Chưa được tính vào tổng. Chạm để xem.")
            }
        }
        item {
            Heading("Dòng tiền", Modifier.padding(top = 28.dp, bottom = 8.dp))
            Column(Modifier.fillMaxWidth().tourSpot(Spot.FLOW)) {
            RangePicker(vm, o)
            Muted(if (o.period.from == o.period.to) "Ngày ${o.period.from.show()}" else "${o.period.from.show()} đến ${o.period.to.show()}", Modifier.padding(top = 8.dp))
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.SpaceBetween) {
                Figure("Thu", money(o.summary.income), colors.income)
                Figure("Chi", money(o.summary.expense), colors.expense)
                Figure("Thu trừ chi", signedMoney(o.summary.net), MaterialTheme.colorScheme.onBackground)
            }
            }
            if (o.summary.count == 0) Muted("Chưa có giao dịch nào trong khoảng này.", Modifier.padding(top = 16.dp))
            else FlowChart(o.summary, Modifier.padding(top = 16.dp))
        }
        if (upcoming.isNotEmpty()) {
            item { Heading("Sắp đến hạn", Modifier.padding(top = 28.dp, bottom = 4.dp)) }
            items(upcoming.take(5), key = { "${it.bill.id}-${it.date}" }) { DueRow(it, plan.today) { go(Tab.CALENDAR) } }
        }
        if (o.summary.banks.isNotEmpty()) {
            item { Heading("Theo ngân hàng", Modifier.padding(top = 28.dp, bottom = 4.dp)) }
            items(o.summary.banks, key = { it.bank }) { b ->
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(b.bank, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Column(horizontalAlignment = Alignment.End) {
                        if (b.income > 0) Text(signedMoney(b.income), color = colors.income, style = MaterialTheme.typography.titleSmall)
                        if (b.expense > 0) Text(signedMoney(-b.expense), color = colors.expense, style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
        }
        if (o.gaps.isNotEmpty()) {
            item { Heading("Số dư không khớp", Modifier.padding(top = 28.dp)); Muted("Có thể đã sót giao dịch trong các khoảng sau.") }
            items(o.gaps) { g ->
                Column(Modifier.padding(top = 12.dp)) {
                    Text("${g.bank}${g.account?.let { " …$it" }.orEmpty()}: lệch ${signedMoney(g.difference)}", style = MaterialTheme.typography.titleSmall)
                    Muted("Từ ${time(g.after, "HH:mm dd/MM")} đến ${time(g.before, "HH:mm dd/MM")}")
                }
            }
        }
    }
}

@Composable
private fun Figure(label: String, value: String, color: Color) = Column {
    Muted(label)
    Text(value, color = color, style = MaterialTheme.typography.titleSmall)
}

/** Bình thường: phần trong hũ và phần còn tự do. Khi chi lẹm: phần hũ còn đủ tiền và phần đã bị lẹm. */
@Composable
internal fun SplitBar(plan: Plan) {
    val held = MaterialTheme.colorScheme.primary
    val short = plan.shortage > 0
    val rest = if (short) LocalFlowColors.current.expense else MaterialTheme.colorScheme.outlineVariant
    val covered = plan.inJars - plan.shortage
    val whole = if (short) plan.inJars else plan.total
    val share = if (whole <= 0) 0f else (covered.toFloat() / whole).coerceIn(0f, 1f)
    Column(Modifier.padding(top = 12.dp)) {
        Row(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(7.dp)).background(rest)) {
            Box(Modifier.fillMaxWidth(share).fillMaxHeight().background(held))
        }
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.SpaceBetween) {
            Legend(held, if (short) "Hũ còn đủ tiền" else "Trong hũ", covered)
            Legend(rest, if (short) "Đã bị lẹm" else "Chưa chia vào hũ", if (short) plan.shortage else plan.free)
        }
    }
}

@Composable
private fun Legend(color: Color, label: String, value: Long) = Row {
    Box(Modifier.padding(top = 6.dp, end = 8.dp).size(10.dp).clip(CircleShape).background(color))
    Column { Muted(label); Text(money(value), style = MaterialTheme.typography.titleSmall) }
}

@Composable
internal fun ShortagePanel(plan: Plan, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) = Panel(modifier, onClick) {
    Text("Đã chi lẹm ${money(plan.shortage)} vào hũ", style = MaterialTheme.typography.titleMedium, color = LocalFlowColors.current.expense)
    Muted("Bạn còn ${money(plan.total)}, trong khi các hũ đang giữ ${money(plan.inJars)}.")
}
