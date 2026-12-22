package vn.mymoney.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import vn.mymoney.core.money
import vn.mymoney.data.Jar

@Composable
internal fun JarsScreen(vm: MoneyViewModel, plan: Plan, padding: PaddingValues, openAccounts: () -> Unit) {
    var opened by remember { mutableStateOf<Long?>(null) }
    var editing by remember { mutableStateOf<Jar?>(null) }
    var creating by remember { mutableStateOf(false) }
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    if (!plan.loaded) return
    ScreenList(padding) {
        item {
            ScreenTitle("Hũ tiền")
            if (plan.accounts.isEmpty()) Panel(Modifier.padding(top = 8.dp)) {
                Text("Thêm tài khoản trước", style = MaterialTheme.typography.titleMedium)
                Muted("App cần biết số dư thì mới chia tiền vào hũ và cảnh báo khi chi lẹm.")
                Button(openAccounts, Modifier.heightIn(min = 48.dp)) { Text("Thêm tài khoản") }
            } else {
                Muted("Còn tiêu được, không lẹm vào hũ", Modifier.padding(top = 8.dp))
                BigMoney(money(plan.free.coerceAtLeast(0)))
                if (plan.inJars > 0) SplitBar(plan)
                if (plan.shortage > 0) {
                    ShortagePanel(plan, Modifier.padding(top = 16.dp))
                    Muted("Để hết cảnh báo, hãy rút bớt tiền khỏi một hũ hoặc nạp thêm vào tài khoản.", Modifier.padding(top = 8.dp))
                }
            }
        }
        items(plan.jars.chunked(2), key = { it.first().id }) { pair ->
            Row(Modifier.fillMaxWidth().padding(top = 12.dp).height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEach { JarCard(it, Modifier.weight(1f).fillMaxHeight()) { opened = it.id } }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        item {
            if (plan.jars.isEmpty()) Muted("Hũ giúp bạn để dành tiền cho một việc, như tiền nhà hay du lịch. Tiền vẫn nằm trong ngân hàng, app chỉ đánh dấu là đã có chỗ dùng.", Modifier.padding(top = 20.dp))
            WideButton("Tạo hũ mới", Modifier.padding(top = 16.dp).tourSpot(Spot.ADD_JAR)) { creating = true }
        }
    }
    plan.jars.firstOrNull { it.id == opened }?.let { jar ->
        MoveDialog(jar, plan, { opened = null }, { opened = null; editing = jar }) { vm.moveJar(jar.id, it); opened = null }
    }
    if (creating || editing != null) JarDialog(editing, { creating = false; editing = null }, { editing?.let(vm::delete); editing = null }) { name, target ->
        if (Build.VERSION.SDK_INT >= 33) askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
        vm.saveJar(editing, name, target); creating = false; editing = null
    }
}

@Composable
private fun JarCard(jar: Jar, modifier: Modifier, onClick: () -> Unit) {
    val ratio = jar.target?.takeIf { it > 0 }?.let { (jar.amount.toFloat() / it).coerceIn(0f, 1f) }
    Surface(onClick, modifier, shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            JarPicture(ratio ?: if (jar.amount > 0) 1f else 0f, Modifier.size(84.dp, 104.dp))
            Text(jar.name, Modifier.padding(top = 10.dp), style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            Text(money(jar.amount), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            jar.target?.let { Text("${(jar.amount * 100 / it).coerceAtMost(999)}% của ${money(it)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center) }
        }
    }
}

/** Mực nước trong hũ là phần mục tiêu đã đạt. */
@Composable
private fun JarPicture(level: Float, modifier: Modifier) {
    val fill by animateFloatAsState(level, spring(stiffness = 120f, dampingRatio = .75f), label = "jar")
    val water = LocalFlowColors.current.income
    val glass = MaterialTheme.colorScheme.outline
    val empty = MaterialTheme.colorScheme.surfaceContainerHighest
    Canvas(modifier) {
        val s = 2.dp.toPx(); val neck = size.height * .15f
        val body = Path().apply { addRoundRect(RoundRect(s, neck + s, size.width - s, size.height - s, CornerRadius(20.dp.toPx()))) }
        drawPath(body, empty)
        clipPath(body) {
            val h = (size.height - neck - 2 * s) * fill.coerceIn(0f, 1f)
            drawRect(water, Offset(0f, size.height - s - h), Size(size.width, h))
        }
        drawPath(body, glass, style = Stroke(s))
        drawRoundRect(glass, Offset(size.width * .2f, s), Size(size.width * .6f, neck - 2 * s), CornerRadius(4.dp.toPx()))
    }
}

@Composable
private fun MoveDialog(jar: Jar, plan: Plan, close: () -> Unit, edit: () -> Unit, move: (Long) -> Unit) {
    var text by remember { mutableStateOf("") }
    var adding by remember { mutableStateOf(true) }
    val amount = text.toLongOrNull() ?: 0
    val limit = if (adding) plan.free.coerceAtLeast(0) else jar.amount
    FormDialog(jar.name, if (adding) "Thêm vào hũ" else "Rút khỏi hũ", amount in 1..limit, close, { move(if (adding) amount else -amount) }) {
        Text("Đang có ${money(jar.amount)}", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Choice(adding, "Thêm tiền") { adding = true }
            Choice(!adding, "Rút tiền") { adding = false }
        }
        MoneyField(text, { text = it }, "Số tiền (đồng)", help = if (adding) "Còn ${money(limit)} chưa chia" else "Rút được tối đa ${money(limit)}", error = amount > limit)
        TextButton(edit, Modifier.heightIn(min = 48.dp)) { Text("Sửa tên, mục tiêu") }
    }
}

@Composable
private fun JarDialog(jar: Jar?, close: () -> Unit, delete: () -> Unit, save: (String, Long?) -> Unit) {
    var name by remember { mutableStateOf(jar?.name.orEmpty()) }
    var target by remember { mutableStateOf(jar?.target?.toString().orEmpty()) }
    FormDialog(if (jar == null) "Tạo hũ mới" else "Sửa hũ", "Lưu", name.isNotBlank(), close, { save(name, target.toLongOrNull()?.takeIf { it > 0 }) },
        delete = jar?.let { "Xoá hũ, trả tiền về phần chưa chia" }, onDelete = delete) {
        OutlinedTextField(name, { name = it.take(40) }, Modifier.fillMaxWidth(), label = { Text("Tên hũ") }, singleLine = true)
        MoneyField(target, { target = it }, "Mục tiêu (không bắt buộc)")
    }
}
