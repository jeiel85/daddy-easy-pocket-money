package com.jeiel85.daddypocket.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.jeiel85.daddypocket.domain.Days
import com.jeiel85.daddypocket.domain.ReceiptParser
import com.jeiel85.daddypocket.ui.components.AppIcons
import com.jeiel85.daddypocket.ui.components.Confirm
import com.jeiel85.daddypocket.ui.theme.LocalInk
import com.jeiel85.daddypocket.viewmodel.PocketViewModel
import com.jeiel85.daddypocket.viewmodel.Request
import kotlinx.coroutines.flow.collectLatest

/** [listening]은 휴대폰 설정에서 알림 접근이 켜져 있는지. 앱으로 돌아올 때마다 다시 본다. */
@Composable
fun AppScreen(vm: PocketViewModel, listening: Boolean) {
    val loaded by vm.pocket.collectAsStateWithLifecycle()
    val pocket = loaded ?: return
    val settings by vm.settings.collectAsStateWithLifecycle()
    val restore by vm.restoreRequest.collectAsStateWithLifecycle()
    val canUndoRestore by vm.canUndoRestore.collectAsStateWithLifecycle()
    val request by vm.request.collectAsStateWithLifecycle()
    val nav = rememberNavController()
    val go = remember(nav) { Navigator(nav) }
    val snackbar = remember { SnackbarHostState() }
    var sharedText by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(Unit) {
        // 이어서 적을 때 앞 알림이 끝나기를 기다리지 않고 바로 새 것으로 바꾼다.
        vm.messages.collectLatest { m ->
            val result = snackbar.showSnackbar(m.text, if (m.undo == null) null else "되돌리기", duration = if (m.undo == null) SnackbarDuration.Short else SnackbarDuration.Long)
            if (result == SnackbarResult.ActionPerformed) m.undo?.invoke()
        }
    }
    val createBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { it?.let(vm::chooseBackupFile) }
    val openBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(vm::openBackup) }
    val exportCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { it?.let(vm::exportCsv) }
    fun launch(action: () -> Unit) { runCatching(action).onFailure { vm.notify("파일을 고르는 앱이 없어요") } }
    val pickers = FilePickers(
        createBackup = { launch { createBackup.launch("아빠 용돈 백업.json") } },
        openBackup = { launch { openBackup.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) } },
        exportCsv = { launch { exportCsv.launch("아빠 용돈 ${Days.today()}.csv") } },
    )
    AskNotifications((settings.autoRecord && listening) || (settings.notifyBill && pocket.ledger.cards.any { it.credit && it.payDay > 0 }) || settings.notifyEvening)

    /** 받은 글이 한 건이면 적는 화면을, 여러 건이면 고르는 화면을 연다. */
    fun read(text: String) {
        val messages = ReceiptParser.split(text)
        sharedText = if (messages.size == 1) messages.single() else text
        if (messages.size > 1) go.paste() else go.entry(shared = true)
    }

    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    // 첫 화면이 놓인 뒤에, 그리고 용돈을 정한 뒤에 옮겨 간다.
    LaunchedEffect(request, pocket.hasBudget, route) {
        val asked = request
        if (asked == null || !pocket.hasBudget || route == null) return@LaunchedEffect
        vm.request.value = null
        when (asked) {
            is Request.Shared -> read(asked.text)
            is Request.Open -> if (pocket.ledger.entries.any { it.id == asked.entryId }) go.entry(asked.entryId)
            Request.Add -> go.entry()
        }
    }
    val tab = Tab.entries.firstOrNull { it.route == route }.takeIf { pocket.hasBudget }
    Scaffold(
        containerColor = LocalInk.current.paper,
        // 적는 화면에서는 맨 아래 '저장' 단추를 가리지 않게 그 위에 띄운다.
        snackbarHost = { SnackbarHost(snackbar, Modifier.padding(bottom = if (tab == null) 84.dp else 0.dp)) },
        bottomBar = { if (tab != null) Tabs(tab, go::tab) },
        floatingActionButton = { if (tab == Tab.TODAY || tab == Tab.HISTORY) AddButton(go) },
    ) { padding ->
        NavHost(
            nav, Tab.TODAY.route, Modifier.padding(padding).fillMaxSize(),
            enterTransition = { if (targetState.destination.route in TAB_ROUTES) EnterTransition.None else fadeIn() },
            exitTransition = { if (targetState.destination.route in TAB_ROUTES) ExitTransition.None else fadeOut() },
        ) {
            composable(Tab.TODAY.route) { if (pocket.hasBudget) TodayScreen(pocket, settings, listening, vm, go) else PlanScreen(pocket, vm, go, first = true, pickers.openBackup) }
            composable(Tab.HISTORY.route) { HistoryScreen(pocket, go) }
            composable(Tab.CARDS.route) { CardsScreen(pocket, go) }
            composable(Tab.MORE.route) { MoreScreen(pocket, settings, listening, vm, go, pickers, canUndoRestore) }
            composable("entry?id={id}&shared={shared}", listOf(id("id"), navArgument("shared") { type = NavType.BoolType; defaultValue = false })) {
                EntryScreen(pocket, vm, go, it.id("id"), if (it.arguments?.getBoolean("shared") == true) sharedText else "", { text -> go.back(); read(text) })
            }
            composable("paste") { PasteScreen(pocket, sharedText, vm, go) }
            composable("card/{id}", listOf(id("id"))) { CardScreen(pocket, go, it.id("id")) }
            composable("card/edit?id={id}", listOf(id("id"))) { CardEditScreen(pocket, vm, go, it.id("id")) }
            composable("fixed") { FixedScreen(pocket, go) }
            composable("fixed/edit?id={id}", listOf(id("id"))) { FixedEditScreen(pocket, vm, go, it.id("id")) }
            composable("plan") { PlanScreen(pocket, vm, go, first = false) }
            composable("auto") { AutoScreen(pocket, settings, listening, vm, go) }
            composable("stats") { StatsScreen(pocket, go) }
        }
    }

    restore?.let { r ->
        Confirm(
            "이 백업으로 되살릴까요?",
            "${r.fileName}\n기록 ${r.ledger.entries.size}건, 카드 ${r.ledger.cards.size}장, 고정비 ${r.ledger.fixed.size}개\n\n" +
                if (pocket.ledger.isEmpty) "지금 장부는 비어 있어요." else "지금 장부의 기록 ${pocket.ledger.entries.size}건은 이 백업으로 바뀌어요. '더보기'에서 되돌릴 수 있어요.",
            "되살리기", vm::confirmRestore, vm::cancelRestore,
        )
    }
}

private val TAB_ROUTES = Tab.entries.map { it.route }

private fun id(name: String) = navArgument(name) { type = NavType.LongType; defaultValue = 0L }

private fun NavBackStackEntry.id(name: String) = arguments?.getLong(name) ?: 0L

@Composable
fun Tabs(selected: Tab, onSelect: (Tab) -> Unit) {
    val ink = LocalInk.current
    Column {
        HorizontalDivider(color = ink.line)
        NavigationBar(containerColor = ink.paper, tonalElevation = 0.dp) {
            Tab.entries.forEach { tab ->
                NavigationBarItem(
                    tab == selected, { onSelect(tab) },
                    icon = { Icon(when (tab) { Tab.TODAY -> AppIcons.Note; Tab.HISTORY -> AppIcons.Ledger; Tab.CARDS -> AppIcons.Card; Tab.MORE -> AppIcons.More }, null) },
                    label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = ink.ink, selectedTextColor = ink.ink, indicatorColor = ink.fill, unselectedIconColor = ink.soft, unselectedTextColor = ink.soft,
                    ),
                )
            }
        }
    }
}

/** 이 단추는 [text]를 화면 읽기에 넘기지 않아 아이콘에 이름을 붙인다. */
@Composable
fun AddButton(go: Navigator) = ExtendedFloatingActionButton(
    text = { Text("적기", style = MaterialTheme.typography.labelLarge) }, icon = { Icon(AppIcons.Plus, "적기") },
    onClick = { go.entry() }, shape = RoundedCornerShape(12.dp), containerColor = LocalInk.current.ink, contentColor = LocalInk.current.onInk,
)

/** 알릴 일이 처음 생겼을 때 한 번만 묻는다. 켜자마자 묻지 않는다. */
@Composable
private fun AskNotifications(needed: Boolean) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    var asked by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(needed) {
        // 이미 허용했거나 두 번 거절한 기기에서는 시스템이 창을 띄우지 않고 바로 답한다.
        if (needed && !asked) { asked = true; ask.launch(Manifest.permission.POST_NOTIFICATIONS) }
    }
}
