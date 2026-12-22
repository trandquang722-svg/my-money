package vn.mymoney.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import vn.mymoney.core.*
import vn.mymoney.data.Account

private data class AccountEdit(val account: Account?, val bank: String, val balance: Long?)

@Composable
internal fun AccountsScreen(vm: MoneyViewModel, plan: Plan, padding: PaddingValues) {
    var editing by remember { mutableStateOf<AccountEdit?>(null) }
    if (!plan.loaded) return
    ScreenList(padding) {
        item {
            ScreenTitle("Ngân hàng")
            if (plan.accounts.isEmpty()) Muted("Thêm từng tài khoản cùng số dư hiện tại. Từ lúc đó, mỗi thông báo biến động sẽ tự cập nhật số dư.", Modifier.padding(bottom = 8.dp))
            else { Muted("Tổng số dư", Modifier.padding(top = 8.dp)); BigMoney(money(plan.total)) }
        }
        items(plan.accounts, key = { it.first.id }) { (a, b) ->
            Panel(Modifier.padding(top = 10.dp), onClick = { editing = AccountEdit(a, a.bank, b.amount) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(a.bank, style = MaterialTheme.typography.titleMedium)
                        Muted(a.tail?.let { "Tài khoản …$it" } ?: "Mọi giao dịch ${a.bank}")
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(money(b.amount), style = MaterialTheme.typography.titleMedium)
                        Muted("lúc ${time(b.updatedAt, "HH:mm dd/MM")}")
                    }
                }
            }
        }
        items(plan.unlinkedBanks, key = { "u$it" }) { bank ->
            Panel(Modifier.padding(top = 10.dp)) {
                Text("Đã có giao dịch từ $bank", style = MaterialTheme.typography.titleMedium)
                Muted("Thêm tài khoản này để tính vào tổng số dư.")
                OutlinedButton({ editing = AccountEdit(null, bank, null) }, Modifier.heightIn(min = 48.dp)) { Text("Thêm $bank") }
            }
        }
        item { WideButton("Thêm tài khoản", Modifier.padding(top = 16.dp).tourSpot(Spot.ADD_ACCOUNT)) { editing = AccountEdit(null, "", null) } }
    }
    editing?.let { AccountDialog(it, vm) { editing = null } }
}

@Composable
private fun AccountDialog(edit: AccountEdit, vm: MoneyViewModel, close: () -> Unit) {
    var bank by remember { mutableStateOf(edit.bank) }
    var tail by remember { mutableStateOf(edit.account?.tail.orEmpty()) }
    val before = edit.balance?.takeIf { it >= 0 }?.toString().orEmpty()
    var balance by remember { mutableStateOf(before) }
    val amount = balance.toLongOrNull()
    val known = remember { Banks.packages.values.toList() + "Tiền mặt" }
    val suggestions = known.filter { fold(nfc(bank)).let { q -> fold(it).contains(q) && it != bank } }
    val tailOk = tail.isEmpty() || tail.length >= 3
    FormDialog(
        if (edit.account == null) "Thêm tài khoản" else "Sửa tài khoản", "Lưu", bank.isNotBlank() && amount != null && tailOk, close,
        { vm.saveAccount(edit.account, bank, tail, amount!!, edit.account == null || balance != before); close() },
        delete = edit.account?.let { "Xoá tài khoản" }, onDelete = { edit.account?.let(vm::delete); close() },
    ) {
        OutlinedTextField(bank, { bank = it.take(40) }, Modifier.fillMaxWidth(), label = { Text("Ngân hàng hoặc ví") }, singleLine = true)
        if (suggestions.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            suggestions.forEach { Choice(false, it) { bank = it } }
        }
        MoneyField(balance, { balance = it }, "Số dư hiện tại (đồng)")
        OutlinedTextField(
            tail, { tail = it.digits(4) }, Modifier.fillMaxWidth(), label = { Text("Số cuối tài khoản (không bắt buộc)") }, singleLine = true, isError = !tailOk,
            supportingText = { Text("3 hoặc 4 số. Chỉ cần khi bạn có nhiều tài khoản cùng ngân hàng.") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
    }
}
