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

@Composable
internal fun SettingsScreen(vm: MoneyViewModel, padding: PaddingValues, startTour: () -> Unit, back: () -> Unit) {
    val context = LocalContext.current
    val access by vm.hasAccess.collectAsStateWithLifecycle()
    val apps by vm.apps.collectAsStateWithLifecycle()
    val sources by vm.sources.collectAsStateWithLifecycle()
    var adding by remember { mutableStateOf(false) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri -> uri?.let(vm::export) }
    val shown = apps.filter { it.packageName in Banks.packages || it.packageName in Banks.smsPackages || it.packageName in sources }

    ScreenList(padding) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(back, Modifier.offset(x = (-12).dp)) { Icon(painterResource(R.drawable.ic_back), "Quay lại") }
                Text("Cài đặt", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
            }
            Heading("Quyền đọc thông báo", Modifier.padding(top = 12.dp))
            Muted(if (access) "Đã cấp. Giao dịch mới được ghi tự động, dữ liệu chỉ nằm trên máy này." else "Chưa cấp. App chưa ghi được giao dịch nào.", Modifier.padding(top = 4.dp))
            Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!access) {
                    Button({ context.open(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }, Modifier.fillMaxWidth().heightIn(min = 50.dp)) { Text("Mở cài đặt quyền") }
                    Muted("Nếu công tắc bị mờ: mở Thông tin ứng dụng, chạm ⋮ ở góc trên, chọn “Cho phép cài đặt bị hạn chế”, rồi quay lại.")
                }
                OutlinedButton({ context.openAppInfo() }, Modifier.fillMaxWidth().heightIn(min = 50.dp)) { Text("Mở Thông tin ứng dụng") }
            }
        }
        item {
            Heading("Giữ app chạy nền", Modifier.padding(top = 32.dp))
            Muted("Trên Xiaomi, hãy bật Tự khởi chạy và đặt Tiết kiệm pin thành Không hạn chế để tránh sót giao dịch.", Modifier.padding(top = 4.dp))
            OutlinedButton({
                context.open(Intent().setComponent(ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")))
            }, Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 50.dp)) { Text("Mở Tự khởi chạy") }
        }
        item {
            Heading("Đọc thông báo từ", Modifier.padding(top = 32.dp))
            Muted("App chỉ lưu thông báo từ các mục đang bật.", Modifier.padding(top = 4.dp, bottom = 4.dp))
            if (shown.isEmpty()) Muted("Chưa tìm thấy app ngân hàng nào quen thuộc trên máy.", Modifier.padding(vertical = 8.dp))
        }
        items(shown, key = { it.packageName }) { a ->
            val sms = a.packageName in Banks.smsPackages
            val label = sources[a.packageName]?.label ?: Banks.packages[a.packageName] ?: a.name
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(label, style = MaterialTheme.typography.bodyLarge)
                    if (sms) Muted("Chỉ đọc tin có tên người gửi là ngân hàng") else if (a.name != label) Muted(a.name)
                }
                Switch(sources[a.packageName]?.enabled ?: true, { vm.saveSource(a.packageName, label, it) })
            }
        }
        item {
            OutlinedButton({ adding = true }, Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 50.dp)) { Text("Thêm app khác") }
            Heading("Hướng dẫn", Modifier.padding(top = 32.dp))
            WideOutlined("Xem lại hướng dẫn", Modifier.padding(top = 12.dp), startTour)
            Heading("Dữ liệu", Modifier.padding(top = 32.dp))
            Muted("Gỡ app là mất dữ liệu. Hãy lưu file CSV định kỳ để có bản giữ lại.", Modifier.padding(top = 4.dp))
            OutlinedButton({ export.launch("my-money-${LocalDate.now()}.csv") }, Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 50.dp)) { Text("Lưu file CSV") }
        }
    }
    if (adding) Dialog({ adding = false }, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            LazyColumn(Modifier.safeDrawingPadding(), contentPadding = PaddingValues(20.dp)) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Heading("Chọn app ngân hàng", Modifier.weight(1f))
                        TextButton({ adding = false }) { Text("Đóng") }
                    }
                }
                items(apps - shown.toSet(), key = { it.packageName }) { a ->
                    Text(a.name, Modifier.fillMaxWidth().clickable { vm.saveSource(a.packageName, a.name, true); adding = false }.padding(vertical = 14.dp),
                        style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

private fun Context.openAppInfo() = open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))

/** Máy không có màn hình riêng của Xiaomi thì mở Thông tin ứng dụng. */
private fun Context.open(intent: Intent) {
    runCatching { startActivity(intent) }.onFailure {
        if (intent.action != Settings.ACTION_APPLICATION_DETAILS_SETTINGS) openAppInfo()
    }
}
