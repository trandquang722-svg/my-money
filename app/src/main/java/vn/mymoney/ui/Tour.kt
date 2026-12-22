package vn.mymoney.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateRectAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

internal enum class Spot { TOTAL, FLOW, CALCULATE, SETTINGS, FILTERS, ADD_ACCOUNT, ADD_JAR, MONTH, ADD_BILL, NAV_LIST, NAV_ACCOUNTS, NAV_JARS, NAV_CALENDAR, NAV_OVERVIEW }

internal data class TourStep(val tab: Tab, val spot: Spot, val title: String, val text: String)

internal val tourSteps = listOf(
    TourStep(Tab.OVERVIEW, Spot.TOTAL, "Tổng tiền của bạn", "Đây là tổng số dư của mọi tài khoản. Khi có hũ tiền, bạn sẽ thấy phần nào còn tiêu được."),
    TourStep(Tab.OVERVIEW, Spot.FLOW, "Dòng tiền theo thời gian", "Chọn hôm nay, tuần, tháng hoặc khoảng ngày riêng để xem đã thu và chi bao nhiêu."),
    TourStep(Tab.OVERVIEW, Spot.CALCULATE, "Nút Tính toán", "Giao dịch được ghi tự động. Bấm nút này khi muốn quét lại các thông báo còn trên máy và kiểm tra số dư."),
    TourStep(Tab.LIST, Spot.FILTERS, "Lịch sử giao dịch", "Lọc theo thời gian, tiền vào hoặc tiền ra. Chạm một giao dịch để xem chi tiết."),
    TourStep(Tab.ACCOUNTS, Spot.ADD_ACCOUNT, "Thêm tài khoản", "Chọn ngân hàng và điền số dư hiện tại. Sau đó mỗi thông báo biến động sẽ tự cộng trừ."),
    TourStep(Tab.JARS, Spot.ADD_JAR, "Hũ tiền", "Để dành cho từng việc như tiền nhà, du lịch. App báo ngay khi bạn chi lẹm vào tiền trong hũ."),
    TourStep(Tab.CALENDAR, Spot.MONTH, "Lịch thu chi", "Ngày có chấm là ngày có khoản cần trả hoặc sẽ nhận. Chạm vào ngày để xem."),
    TourStep(Tab.CALENDAR, Spot.ADD_BILL, "Tự đánh dấu đã trả", "Thêm khoản kèm từ khoá, ví dụ “tiền điện”. Giao dịch có ghi chú đó sẽ tự được xếp vào."),
    TourStep(Tab.OVERVIEW, Spot.SETTINGS, "Bước cuối: cấp quyền", "Mở Cài đặt để cho app đọc thông báo ngân hàng. Bạn cũng có thể xem lại hướng dẫn này ở đó."),
)

@Stable
internal class TourState {
    var step by mutableStateOf<Int?>(null)
    val bounds = mutableStateMapOf<Spot, Rect>()
}

internal val LocalTour = staticCompositionLocalOf { TourState() }

/** Ghi lại vị trí của một ô để hướng dẫn có thể chiếu sáng nó. */
internal fun Modifier.tourSpot(spot: Spot): Modifier = composed {
    val tour = LocalTour.current
    DisposableEffect(spot) { onDispose { tour.bounds.remove(spot) } }
    onGloballyPositioned { tour.bounds[spot] = it.boundsInRoot() }
}

internal val Tab.spot get() = when (this) {
    Tab.OVERVIEW -> Spot.NAV_OVERVIEW; Tab.LIST -> Spot.NAV_LIST; Tab.ACCOUNTS -> Spot.NAV_ACCOUNTS
    Tab.JARS -> Spot.NAV_JARS; Tab.CALENDAR -> Spot.NAV_CALENDAR
}

@Composable
internal fun TourOverlay(tour: TourState, show: (Tab) -> Unit, finish: (completed: Boolean) -> Unit) {
    val index = tour.step ?: return
    val step = tourSteps[index]
    var ready by remember { mutableStateOf(false) }
    LaunchedEffect(index) { show(step.tab); delay(60); ready = true }
    BackHandler { if (index > 0) tour.step = index - 1 else finish(false) }

    BoxWithConstraints(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } }) {
        val density = LocalDensity.current
        val height = constraints.maxHeight.toFloat()
        val nav = tour.bounds[step.tab.spot]
        // Ô nằm ngoài màn hình hoặc bị thanh dưới che thì chiếu vào tab tương ứng.
        val inBar = step.spot == Spot.CALCULATE
        val target = tour.bounds[step.spot]?.takeIf { it.height > 0 && (inBar || nav == null || it.bottom <= nav.top) } ?: nav ?: Rect.Zero
        val pad = with(density) { 6.dp.toPx() }
        val hole by animateRectAsState(target.inflate(pad), spring(stiffness = 300f), label = "spot")
        val dim by animateFloatAsState(if (ready) .72f else 0f, label = "dim")
        val ring = Color(0xFF8FE0C2)

        Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
            val radius = CornerRadius(18.dp.toPx())
            drawRect(Color.Black.copy(alpha = dim))
            if (hole.width > 0) {
                drawRoundRect(Color.Transparent, hole.topLeft, Size(hole.width, hole.height), radius, blendMode = BlendMode.Clear)
                drawRoundRect(ring, hole.topLeft, Size(hole.width, hole.height), radius, style = Stroke(2.5.dp.toPx()))
            }
        }

        val below = target.top < height - target.bottom
        val gap = with(density) { 16.dp.toPx() }
        val space = with(density) { (if (below) height - target.bottom - gap else target.top - gap).coerceAtLeast(0f).toDp() }
        Box(
            Modifier.align(if (below) Alignment.BottomCenter else Alignment.TopCenter).fillMaxWidth().height(space)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(if (below) WindowInsetsSides.Bottom else WindowInsetsSides.Top)).padding(horizontal = 20.dp),
            contentAlignment = if (below) Alignment.TopCenter else Alignment.BottomCenter,
        ) {
            Surface(Modifier.widthIn(max = 460.dp).fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 8.dp)) {
                    Column(Modifier.padding(end = 8.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
                        Text("Bước ${index + 1} trên ${tourSteps.size}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(step.title, Modifier.padding(top = 2.dp, bottom = 4.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                        Text(step.text, style = MaterialTheme.typography.bodyLarge)
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        val end = index == tourSteps.lastIndex
                        if (!end) TextButton({ finish(false) }, Modifier.heightIn(min = 48.dp).offset(x = (-12).dp)) { Text("Bỏ qua") }
                        Spacer(Modifier.weight(1f))
                        if (index > 0) TextButton({ tour.step = index - 1 }, Modifier.heightIn(min = 48.dp)) { Text("Quay lại") }
                        Button({ if (end) finish(true) else tour.step = index + 1 }, Modifier.padding(start = 4.dp).heightIn(min = 48.dp), shape = RoundedCornerShape(12.dp)) {
                            Text(if (end) "Mở Cài đặt" else "Tiếp")
                        }
                    }
                }
            }
        }
    }
}
