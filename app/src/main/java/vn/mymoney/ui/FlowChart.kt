package vn.mymoney.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import vn.mymoney.core.Bucket
import vn.mymoney.core.BucketUnit
import vn.mymoney.core.Summary
import vn.mymoney.core.money
import java.time.format.DateTimeFormatter

/** Tiền vào mọc lên, tiền ra chảy xuống từ cùng một đường mốc thời gian. */
@Composable
fun FlowChart(summary: Summary, modifier: Modifier = Modifier) {
    val colors = LocalFlowColors.current
    val line = MaterialTheme.colorScheme.outline
    val focus = MaterialTheme.colorScheme.surfaceContainerHighest
    val buckets = summary.buckets
    val max = buckets.maxOfOrNull { maxOf(it.income, it.expense) } ?: 0L
    var selected by remember(buckets.size, buckets.firstOrNull()?.start) { mutableStateOf<Int?>(null) }
    val grow = remember { Animatable(0f) }
    LaunchedEffect(buckets) { grow.snapTo(0f); grow.animateTo(1f, spring(stiffness = 200f)) }

    Column(modifier) {
        val picked = selected?.let(buckets::getOrNull)
        Text(
            if (picked == null) "Chạm vào biểu đồ để xem từng ${summary.unit.word}"
            else "${label(picked, summary.unit)}: thu ${money(picked.income)}, chi ${money(picked.expense)}",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Canvas(
            Modifier.fillMaxWidth().height(168.dp)
                .semantics { contentDescription = "Biểu đồ dòng tiền. Thu ${money(summary.income)}, chi ${money(summary.expense)}" }
                .pointerInput(buckets.size) {
                    detectTapGestures { p ->
                        val i = (p.x / size.width * buckets.size).toInt().coerceIn(0, buckets.lastIndex)
                        selected = if (selected == i) null else i
                    }
                },
        ) {
            val slot = size.width / buckets.size
            val width = (slot * .68f).coerceAtMost(28.dp.toPx())
            val radius = CornerRadius(minOf(3.dp.toPx(), width / 2))
            val middle = size.height / 2
            val room = middle - 3.dp.toPx()
            selected?.let { drawRoundRect(focus, Offset(it * slot, 0f), Size(slot, size.height), CornerRadius(4.dp.toPx())) }
            if (max > 0) buckets.forEachIndexed { i, b ->
                val x = i * slot + (slot - width) / 2
                fun h(v: Long) = if (v == 0L) 0f else (v.toFloat() / max * room * grow.value).coerceAtLeast(2.dp.toPx())
                val up = h(b.income); val down = h(b.expense)
                if (up > 0) drawRoundRect(colors.income, Offset(x, middle - 2.dp.toPx() - up), Size(width, up), radius)
                if (down > 0) drawRoundRect(colors.expense, Offset(x, middle + 2.dp.toPx()), Size(width, down), radius)
            }
            drawLine(line, Offset(0f, middle), Offset(size.width, middle), 1.dp.toPx())
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.SpaceBetween) {
            listOfNotNull(buckets.firstOrNull(), buckets.getOrNull(buckets.size / 2), buckets.lastOrNull()).distinct().forEach {
                Text(short(it, summary.unit), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private val BucketUnit.word get() = when (this) { BucketUnit.HOUR -> "giờ"; BucketUnit.DAY -> "ngày"; BucketUnit.MONTH -> "tháng" }
private fun short(b: Bucket, unit: BucketUnit) = b.start.format(DateTimeFormatter.ofPattern(
    when (unit) { BucketUnit.HOUR -> "HH:mm"; BucketUnit.DAY -> "dd/MM"; BucketUnit.MONTH -> "MM/yyyy" }))
private fun label(b: Bucket, unit: BucketUnit) = when (unit) {
    BucketUnit.HOUR -> "Từ ${short(b, unit)}"; BucketUnit.DAY -> "Ngày ${short(b, unit)}"; BucketUnit.MONTH -> "Tháng ${short(b, unit)}"
}
