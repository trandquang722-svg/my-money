package vn.mymoney.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import vn.mymoney.core.money
import vn.mymoney.core.vi
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

internal fun local(t: Long) = Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault())
internal fun time(t: Long, pattern: String): String = local(t).format(DateTimeFormatter.ofPattern(pattern, vi))
internal fun LocalDate.show(pattern: String = "dd/MM/yyyy"): String = format(DateTimeFormatter.ofPattern(pattern, vi))
internal fun String.digits(max: Int = 13) = filter(Char::isDigit).take(max)

@Composable
internal fun ScreenList(padding: PaddingValues, content: LazyListScope.() -> Unit) = LazyColumn(
    Modifier.fillMaxSize().consumeWindowInsets(padding),
    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = padding.calculateTopPadding() + 12.dp, bottom = padding.calculateBottomPadding() + 24.dp),
    content = content,
)

@Composable
internal fun ScreenTitle(text: String, action: @Composable RowScope.() -> Unit = {}) =
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
        action()
    }

@Composable
internal fun Heading(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)

@Composable
internal fun Muted(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
internal fun BigMoney(value: String, color: Color = MaterialTheme.colorScheme.onBackground) = Text(
    value, color = color, maxLines = 1,
    style = if (value.length > 14) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.displayMedium,
)

@Composable
internal fun Panel(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    val color = MaterialTheme.colorScheme.surfaceContainerHigh
    val body = @Composable { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content) }
    if (onClick == null) Surface(modifier.fillMaxWidth(), shape, color, content = body)
    else Surface(onClick, modifier.fillMaxWidth(), shape = shape, color = color, content = body)
}

@Composable
internal fun WideButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Button(onClick, modifier.fillMaxWidth().heightIn(min = 52.dp), shape = RoundedCornerShape(14.dp)) { Text(text, style = MaterialTheme.typography.titleMedium) }

@Composable
internal fun WideOutlined(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) =
    OutlinedButton(onClick, modifier.fillMaxWidth().heightIn(min = 50.dp), shape = RoundedCornerShape(14.dp)) { Text(text) }

@Composable
internal fun MoneyField(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, help: String? = null, error: Boolean = false) =
    OutlinedTextField(
        value, { onChange(it.digits()) }, modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true, isError = error,
        supportingText = { Text(listOfNotNull(value.toLongOrNull()?.let(::money), help).joinToString(". ")) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    )

@Composable
internal fun Choice(selected: Boolean, text: String, onClick: () -> Unit) =
    FilterChip(selected, onClick, { Text(text, style = MaterialTheme.typography.labelMedium) }, Modifier.heightIn(min = 48.dp))

/** Hộp thoại nhập liệu, có thể kèm nút xoá hai bước. */
@Composable
internal fun FormDialog(
    title: String, save: String, canSave: Boolean, close: () -> Unit, onSave: () -> Unit, delete: String? = null, onDelete: () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    var sure by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = close, title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                content()
                delete?.let {
                    TextButton({ if (sure) onDelete() else sure = true }, Modifier.heightIn(min = 48.dp)) {
                        Text(if (sure) "Chạm lần nữa để xoá" else it, color = LocalFlowColors.current.expense)
                    }
                }
            }
        },
        confirmButton = { TextButton(onSave, enabled = canSave) { Text(save) } },
        dismissButton = { TextButton(close) { Text("Đóng") } },
    )
}
