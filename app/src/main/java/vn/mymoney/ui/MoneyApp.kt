package vn.mymoney.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import vn.mymoney.R

internal enum class Tab(val label: String, val icon: Int) {
    OVERVIEW("Tổng quan", R.drawable.ic_flow), LIST("Giao dịch", R.drawable.ic_list), ACCOUNTS("Ngân hàng", R.drawable.ic_source),
    JARS("Hũ tiền", R.drawable.ic_jar), CALENDAR("Lịch", R.drawable.ic_calendar),
}

@Composable
fun MoneyApp(vm: MoneyViewModel = viewModel()) {
    var tab by rememberSaveable { mutableStateOf(Tab.OVERVIEW) }
    var settings by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val message by vm.message.collectAsStateWithLifecycle()
    val overview by vm.overview.collectAsStateWithLifecycle()
    val plan by vm.plan.collectAsStateWithLifecycle()
    val review by vm.review.collectAsStateWithLifecycle()
    val checking by vm.checking.collectAsStateWithLifecycle()

    LifecycleResumeEffect(Unit) { vm.onResume(); onPauseOrDispose { } }
    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); vm.message.value = null } }
    BackHandler(settings || tab != Tab.OVERVIEW) { if (settings) settings = false else tab = Tab.OVERVIEW }

    val tour = remember { TourState() }
    LaunchedEffect(Unit) { if (vm.needsTour) tour.step = 0 }

    CompositionLocalProvider(LocalTour provides tour) { Box {
    Scaffold(
        // Khi đang hướng dẫn, trình đọc màn hình chỉ đọc lời hướng dẫn.
        modifier = if (tour.step != null) Modifier.clearAndSetSemantics { } else Modifier,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            Column(Modifier.background(MaterialTheme.colorScheme.background)) {
                if (tab == Tab.OVERVIEW && !settings) Button(
                    vm::calculate, Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).tourSpot(Spot.CALCULATE).heightIn(min = 52.dp),
                    enabled = !checking, shape = RoundedCornerShape(14.dp),
                ) { Text(if (checking) "Đang kiểm tra…" else "Tính toán", style = MaterialTheme.typography.titleMedium) }
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    Tab.entries.forEach {
                        val alert = when (it) { Tab.LIST -> review.size; Tab.JARS -> if (plan.shortage > 0) 1 else 0; else -> 0 }
                        NavigationBarItem(
                            modifier = Modifier.tourSpot(it.spot),
                            selected = !settings && tab == it, onClick = { tab = it; settings = false },
                            label = { Text(it.label, style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false) },
                            icon = {
                                BadgedBox({ if (alert > 0) Badge { Text(if (it == Tab.JARS) "!" else "$alert") } }) { Icon(painterResource(it.icon), null) }
                            },
                        )
                    }
                }
            }
        },
    ) { padding ->
        if (settings) SettingsScreen(vm, padding, { settings = false; tour.step = 0 }) { settings = false }
        else when (tab) {
            Tab.OVERVIEW -> OverviewScreen(vm, overview, plan, review.size, padding, { tab = it }) { settings = true }
            Tab.LIST -> ListScreen(vm, overview, plan, review, padding)
            Tab.ACCOUNTS -> AccountsScreen(vm, plan, padding)
            Tab.JARS -> JarsScreen(vm, plan, padding) { tab = Tab.ACCOUNTS }
            Tab.CALENDAR -> CalendarScreen(vm, plan, padding)
        }
    }
    TourOverlay(tour, show = { tab = it; settings = false }) { completed ->
        tour.step = null
        vm.tourDone()
        if (completed) settings = true else tab = Tab.OVERVIEW
    }
    } }
}
