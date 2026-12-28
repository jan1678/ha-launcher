package de.halauncher

import android.appwidget.AppWidgetProviderInfo
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DrawerState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import kotlinx.coroutines.launch

private const val APPS = "apps"
private const val SETTINGS = "settings"
private const val NOTES = "notifications"
private const val CONFIG = "config"
private const val LOGIN = "ha-login"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LauncherApp(
    repository: AppRepository,
    layout: LayoutStore,
    widgets: Widgets,
    notifications: Notifications,
    widgetIds: Map<String, Int>,
    sync: ConfigSync,
    server: HaClient,
    onLocalNetwork: (then: () -> Unit) -> Unit,
    onAddWidget: (String, AppWidgetProviderInfo) -> Unit,
    onSetupWidget: (Card.Widget) -> Unit,
    onOpenFile: () -> Unit,
    onCreateFile: () -> Unit,
    homePresses: Int,
    isDefaultHome: Boolean,
    onRequestHome: () -> Unit,
) {
    val ha = LocalHaColors.current
    val scope = rememberCoroutineScope()
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val snackbar = remember { SnackbarHostState() }
    val appsByKey = remember(repository.apps) { repository.index(repository.apps) }

    val data = layout.data
    val settings = data.settings
    val badges = if (settings.badges) notifications.badges else emptyMap()
    val start = data.startPage.id
    var current by rememberSaveable { mutableStateOf(start) }
    var dialog by remember { mutableStateOf<Dialog?>(null) }
    var edit by rememberSaveable { mutableStateOf(false) }
    var focusSearch by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf<Sheet?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var editSidebar by remember { mutableStateOf(false) }

    fun open(id: String, search: Boolean = false) {
        current = id
        edit = false
        focusSearch = search
        scope.launch { drawer.close() }
    }

    fun hint(text: String) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(text)
        }
    }

    // Home-Taste: zurück zur ersten Ansicht der Startseite.
    var handledPresses by rememberSaveable { mutableIntStateOf(homePresses) }
    LaunchedEffect(homePresses) {
        if (homePresses != handledPresses) {
            sheet = null
            dialog = null
            editSidebar = false
            open(start)
        }
    }

    // Die angezeigte Seite wurde gelöscht.
    LaunchedEffect(data.pages) {
        if (current !in listOf(APPS, SETTINGS, NOTES, CONFIG, LOGIN) && data.pages.none { it.id == current }) current = start
    }
    LaunchedEffect(Unit) { layout.problem?.let { hint(it) } }

    fun addPage() {
        scope.launch { drawer.close() }
        dialog = Dialog.Name(tr("Neue Seite", "New page"), "") { name ->
            val view = ViewDef(newId(), "Start", listOf(Section(newId(), tr("Favoriten", "Favorites"))))
            val page = Page(newId(), name.ifEmpty { tr("Neue Seite", "New page") }, "view-dashboard", listOf(view))
            layout.update { it.copy(pages = it.pages + page) }
            open(page.id)
        }
    }

    val onApp: (AppEntry) -> Unit = { repository.launch(it) }
    val appMenu: (AppEntry) -> Unit = { sheet = Sheet.AppMenu(it.ref, null) }

    // Als Startbildschirm darf „Zurück“ die Startseite nicht schließen.
    BackHandler(enabled = isDefaultHome) {}
    BackHandler(enabled = current != start && !drawer.isOpen) { open(start) }
    BackHandler(enabled = edit && !drawer.isOpen) { edit = false }
    BackHandler(enabled = drawer.isOpen) { scope.launch { drawer.close() } }

    /** Von „navigate“: gesuchte Ansicht, Rückweg und eine HA-Seite ohne eigene Entsprechung. */
    var wantedView by remember { mutableStateOf<String?>(null) }
    var returnTo by remember { mutableStateOf<Pair<String, String?>?>(null) }
    var webPath by remember { mutableStateOf<String?>(null) }

    ModalNavigationDrawer(
        drawerState = drawer,
        // Im eingebetteten Dashboard gehört das Wischen der Webseite.
        gesturesEnabled = drawer.isOpen || data.pages.none { it.id == current && it.path != null },
        drawerContent = {
            Sidebar(
                drawer, data.pages.filter { !it.hidden || it.id == start }, settings, current, badges.values.sum(),
                onSelect = { returnTo = null; open(it) },
                onAddPage = ::addPage,
                onEditSidebar = { editSidebar = true },
                onPageMenu = { sheet = Sheet.PageMenu(it) },
            )
        },
    ) {
        val page = data.pages.firstOrNull { it.id == current }
        val title = page?.title ?: when (current) {
            APPS -> "Apps"
            SETTINGS -> tr("Einstellungen", "Settings")
            CONFIG -> "YAML"
            LOGIN -> tr("Anmelden", "Sign in")
            else -> tr("Benachrichtigungen", "Notifications")
        }
        key(current) {
            val views = page?.views.orEmpty()
            val pager = rememberPagerState { views.size }
            val shownView = views.getOrNull(pager.currentPage.coerceAtMost(views.lastIndex))

            fun addSection() {
                val view = shownView ?: return
                dialog = Dialog.Name(tr("Neuer Abschnitt", "New section"), "") { name ->
                    val section = Section(newId(), name.ifEmpty { tr("Abschnitt", "Section") })
                    layout.update { it.updateView(view.id) { v -> v.copy(sections = v.sections + section) } }
                }
            }

            fun addView() {
                val owner = page ?: return
                dialog = Dialog.Name(tr("Neue Ansicht", "New view"), "") { name ->
                    val view = ViewDef(newId(), name.ifEmpty { tr("Ansicht", "View") }, listOf(Section(newId(), tr("Favoriten", "Favorites"))))
                    layout.update { it.updatePage(owner.id) { p -> p.copy(views = p.views + view) } }
                    scope.launch { pager.animateScrollToPage(views.size) }
                }
            }

            /** Widget aus dem Menü: in den ersten Abschnitt der Ansicht, notfalls in einen neuen. */
            fun addWidgetToView() {
                val view = shownView ?: return
                val section = view.sections.firstOrNull() ?: Section(newId(), "Widgets", "widgets-outline").also { created ->
                    layout.update { it.updateView(view.id) { v -> v.copy(sections = listOf(created)) } }
                }
                sheet = Sheet.PickWidget(section.id)
            }
            /** Zeigt die Ansicht zu einem HA-Pfad: eine importierte, eine eingebundene Seite oder die HA-Oberfläche. */
            fun navigate(path: String) {
                val pages = layout.data.pages
                val owner = pages.firstOrNull { p -> p.views.any { it.path == path } }
                val embedded = pages.firstOrNull { it.path == path }
                when {
                    owner != null -> {
                        returnTo = current to shownView?.id
                        wantedView = owner.views.first { it.path == path }.id
                        if (owner.id != current) open(owner.id)
                    }
                    embedded != null -> open(embedded.id)
                    else -> webPath = path
                }
            }

            fun runAction(action: HaAction, entity: String?) {
                val target = action.target ?: entity?.ifEmpty { null }
                fun run() {
                    when (action.kind) {
                        ActionKind.MORE_INFO -> target?.let { sheet = Sheet.Entity(it) }
                        ActionKind.TOGGLE -> target?.let { id ->
                            val toggle = tapToggle(server.states[id], server.states::get)
                            // Schlösser und Tore schalten nie von selbst; dann öffnet sich der Dialog.
                            if (toggle != null) server.call(toggle.first, toggle.second, id, failed = ::hint) else sheet = Sheet.Entity(id)
                        }
                        ActionKind.PERFORM -> action.service?.let { service ->
                            // Ohne eigenes Ziel meint die Aktion keine Entität, etwa bei Skripten mit Daten.
                            server.call(service.substringBefore('.'), service.substringAfter('.'), action.target.orEmpty(), JSONObject(action.data), ::hint)
                        }
                        ActionKind.NAVIGATE -> action.path?.let(::navigate)
                        ActionKind.URL -> action.path?.let { repository.openLink(it) }
                        ActionKind.NONE -> Unit
                    }
                }
                val targets = actionTargets(action)
                val sensitive = action.kind == ActionKind.PERFORM && action.service != null &&
                    needsConfirmation(action.service, targets, server.states::get)
                if (action.confirm || sensitive) {
                    // Bei Diensten steht im Dialog, was wirklich angesprochen wird, nicht die Entität der Karte.
                    val named = if (action.kind == ActionKind.PERFORM) targets.entities + targets.indirect else listOfNotNull(target)
                    val what = (listOfNotNull(action.service) + named.map { server.states[it]?.name ?: it }).joinToString(" · ")
                    dialog = Dialog.Confirm(tr("Wirklich ausführen?", "Really run this?"), what, tr("Ausführen", "Run")) { run() }
                } else {
                    run()
                }
            }

            // Nach „navigate“ die gesuchte Ansicht aufschlagen.
            LaunchedEffect(wantedView, views) {
                val index = views.indexOfFirst { it.id == wantedView }
                if (index >= 0) {
                    pager.scrollToPage(index)
                    wantedView = null
                }
            }
            BackHandler(enabled = returnTo != null && !drawer.isOpen) {
                returnTo?.let { (page, view) ->
                    wantedView = view
                    if (page != current) open(page)
                }
                returnTo = null
            }
            LaunchedEffect(homePresses) {
                if (homePresses != handledPresses) {
                    handledPresses = homePresses
                    if (views.isNotEmpty()) pager.scrollToPage(0)
                }
            }
            Scaffold(
                containerColor = ha.background,
                snackbarHost = { SnackbarHost(snackbar) },
                topBar = {
                    Column(Modifier.background(ha.card).statusBarsPadding()) {
                        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            MdiButton("menu", tr("Seitenleiste öffnen", "Open sidebar"), { scope.launch { drawer.open() } })
                            Text(
                                if (edit) tr("Bearbeiten", "Edit") else title,
                                fontSize = 20.sp,
                                color = ha.text,
                                modifier = Modifier.weight(1f).padding(start = 12.dp),
                            )
                            if (page?.path != null) {
                                OverflowMenu(
                                    listOf<Pair<String, () -> Unit>>(
                                        tr("Neu laden", "Reload") to { reload++ },
                                        tr("Seite bearbeiten", "Edit page") to { sheet = Sheet.PageMenu(page.id) },
                                        tr("Einstellungen", "Settings") to { open(SETTINGS) },
                                    ),
                                )
                            } else if (page != null) {
                                if (edit) {
                                    MdiButton("check", tr("Bearbeiten beenden", "Finish editing"), { edit = false }, ha.primary)
                                } else {
                                    MdiButton("magnify", tr("Apps suchen", "Search apps"), { open(APPS, search = true) })
                                    MdiButton("pencil", tr("Seite bearbeiten", "Edit page"), { edit = true })
                                }
                                OverflowMenu(
                                    if (edit) {
                                        listOf<Pair<String, () -> Unit>>(
                                            tr("Abschnitt hinzufügen", "Add section") to ::addSection,
                                            tr("Ansicht hinzufügen", "Add view") to ::addView,
                                            tr("Ansicht bearbeiten", "Edit view") to { shownView?.let { sheet = Sheet.ViewMenu(it.id) } },
                                            tr("Seite hinzufügen", "Add page") to ::addPage,
                                            tr("Seite bearbeiten", "Edit page") to { sheet = Sheet.PageMenu(page.id) },
                                        )
                                    } else {
                                        listOf<Pair<String, () -> Unit>>(
                                            tr("Widget hinzufügen", "Add widget") to ::addWidgetToView,
                                            tr("Einstellungen", "Settings") to { open(SETTINGS) },
                                        )
                                    },
                                )
                            }
                        }
                        if (views.size > 1) {
                            SecondaryScrollableTabRow(
                                selectedTabIndex = pager.currentPage.coerceAtMost(views.lastIndex),
                                containerColor = ha.card,
                                edgePadding = 8.dp,
                                divider = {},
                            ) {
                                views.forEachIndexed { index, view ->
                                    Tab(
                                        selected = index == pager.currentPage,
                                        onClick = { scope.launch { pager.animateScrollToPage(index) } },
                                        text = { Text(view.title) },
                                        selectedContentColor = ha.primary,
                                        unselectedContentColor = ha.secondaryText,
                                    )
                                }
                            }
                        }
                        HorizontalDivider(color = ha.divider)
                    }
                },
            ) { padding ->
                Box(Modifier.fillMaxSize().padding(padding)) {
                    if (page?.path != null) {
                        HaWebPage(server, page.path, reload) { open(SETTINGS) }
                    } else if (page != null) {
                        // Wischen: nach rechts auf der ersten Ansicht öffnet die Seitenleiste, nach oben die Suche.
                        val threshold = with(LocalDensity.current) { 64.dp.toPx() }
                        val swipeRight = remember(pager, drawer) {
                            SwipeAction(threshold, { if (pager.currentPage == 0 && layout.data.settings.swipeRightSidebar) it.x else 0f }) { scope.launch { drawer.open() } }
                        }
                        val swipeUp = remember(pager) { SwipeAction(threshold * 2, { if (layout.data.settings.swipeUpSearch) -it.y else 0f }) { open(APPS, search = true) } }
                        HorizontalPager(
                            pager,
                            Modifier.fillMaxSize().nestedScroll(swipeRight),
                            overscrollEffect = null,
                            key = { views.getOrNull(it)?.id ?: it },
                        ) { index ->
                            val view = views.getOrNull(index) ?: return@HorizontalPager
                            DashboardView(
                                view = view,
                                layout = data,
                                apps = appsByKey,
                                repository = repository,
                                widgets = widgets,
                                widgetIds = widgetIds,
                                notifications = notifications,
                                ha = server,
                                notice = when {
                                    current != start || index != 0 -> null
                                    sync.conflict -> tr("Handy und Drive haben unterschiedliche Konfigurationen.", "Phone and Drive have different configurations.")
                                    else -> sync.error
                                },
                                edit = edit,
                                showHomeHint = !isDefaultHome && current == start && index == 0,
                                actions = DashboardActions(
                                    open = { card ->
                                        when (card) {
                                            is Card.App -> appsByKey[card.app]?.let(onApp)
                                            is Card.Folder -> sheet = Sheet.OpenFolder(card.id)
                                            is Card.Shortcut -> repository.launchShortcut(card)
                                            is Card.Link -> repository.openLink(card.url)
                                            is Card.Widget -> Unit
                                            is Card.Latest -> open(NOTES)
                                            is Card.Entity -> {
                                                val tap = card.tap
                                                val toggle = tapToggle(server.states[card.entity], server.states::get)
                                                if (tap != null) runAction(tap, card.entity)
                                                else if (card.kind == EntityKind.BUTTON && toggle != null) {
                                                    server.call(toggle.first, toggle.second, card.entity, failed = ::hint)
                                                } else sheet = Sheet.Entity(card.entity)
                                            }
                                            is Card.Weather -> sheet = Sheet.Entity(card.entity)
                                            is Card.History -> card.rows.singleOrNull()?.let { sheet = Sheet.Entity(it.entity) }
                                            is Card.Entities, is Card.Glance, is Card.Chips, is Card.Heading, is Card.Placed -> Unit
                                        }
                                    },
                                    menu = { card ->
                                        sheet = if (card is Card.App && card.app in appsByKey) Sheet.AppMenu(card.app, card.id)
                                        else Sheet.CardMenu(card.id)
                                    },
                                    edit = { sheet = Sheet.CardMenu(it.id) },
                                    change = { card -> layout.update { it.updateCard(card) } },
                                    remove = { card -> layout.update { it.removeCard(card.id) } },
                                    shift = { card, by -> layout.update { it.shiftCard(card.id, by) } },
                                    drop = { dragged, target -> layout.update { it.dropOnCard(dragged, target) } },
                                    addCard = { sheet = Sheet.AddCard(it.id) },
                                    editSection = { sheet = Sheet.SectionMenu(it.id) },
                                    addSection = ::addSection,
                                    requestHome = onRequestHome,
                                    setupWidget = onSetupWidget,
                                    openSettings = { open(SETTINGS) },
                                    entity = { sheet = Sheet.Entity(it) },
                                    hint = ::hint,
                                    action = ::runAction,
                                ),
                                modifier = if (edit) Modifier else Modifier.nestedScroll(swipeUp),
                            )
                        }
                    } else {
                        when (current) {
                            APPS -> AppsScreen(repository.apps, data, badges, focusSearch, onApp, appMenu, { repository.openStore() }, repository)
                            SETTINGS -> SettingsScreen(
                                data, repository.apps, sync, server, isDefaultHome,
                                SettingsActions(
                                    theme = { mode -> layout.update { it.copy(settings = it.settings.copy(theme = mode)) } },
                                    swipeUpSearch = { on -> layout.update { it.copy(settings = it.settings.copy(swipeUpSearch = on)) } },
                                    requestHome = onRequestHome,
                                    androidSettings = { repository.openAndroidSettings(it) },
                                    unhide = { app -> layout.update { it.updateApp(app.refs) { c -> c.copy(hidden = false) } } },
                                    openFile = onOpenFile,
                                    createFile = onCreateFile,
                                    editConfig = { open(CONFIG) },
                                    login = { config ->
                                        layout.update { it.copy(homeAssistant = config) }
                                        if (config.internalUrl != null) onLocalNetwork { open(LOGIN) } else open(LOGIN)
                                    },
                                    addDashboard = { sheet = Sheet.PickDashboard },
                                    importDashboard = { sheet = Sheet.ImportDashboard },
                                ),
                            )
                            CONFIG -> ConfigEditor(layout) {
                                open(SETTINGS)
                                hint(tr("Konfiguration übernommen", "Configuration applied"))
                                sync.onEdit()
                            }
                            LOGIN -> LoginScreen(server, data.homeAssistant.urls) {
                                open(SETTINGS)
                                hint(tr("Bei Home Assistant angemeldet", "Signed in to Home Assistant"))
                            }
                            NOTES -> NotificationsScreen(notifications, repository.apps, data)
                        }
                    }
                }
            }
        }
    }

    webPath?.let { path ->
        // Zuerst angemeldet: „Zurück“ in der Webseite hat Vorrang vor dem Schließen.
        BackHandler { webPath = null }
        Column(Modifier.fillMaxSize().background(ha.card).statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                MdiButton("close", tr("Schließen", "Close"), { webPath = null })
                Text("Home Assistant", fontSize = 20.sp, color = ha.text, modifier = Modifier.padding(start = 12.dp))
            }
            HaWebPage(server, path, 0) { webPath = null; open(SETTINGS) }
        }
    }

    sheet?.let { shown ->
        // Blätter mit Suchfeld oder langer Liste öffnen gleich in voller Höhe.
        val full = shown !is Sheet.CardMenu && shown !is Sheet.AddCard && shown !is Sheet.PickAction
        key(shown::class) {
            ModalBottomSheet(
                onDismissRequest = { sheet = null },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = full),
                containerColor = ha.card,
            ) {
                SheetContent(
                    shown,
                    SheetEnvironment(layout, badges, repository, widgets, show = { sheet = it }, ask = { dialog = it }, hint = ::hint, addWidget = onAddWidget, ha = server, open = { open(it) }),
                )
            }
        }
    }

    dialog?.let { LauncherDialog(it) { dialog = null } }
    if (editSidebar) {
        SidebarEditor(data.pages, start, onSave = { edited -> layout.update { it.arrangePages(edited) } }) { editSidebar = false }
    }
}

/** Löst einmal je Geste aus, wenn der nicht verbrauchte Weg in eine Richtung die Schwelle erreicht. */
private class SwipeAction(
    private val threshold: Float,
    private val along: (Offset) -> Float,
    private val action: () -> Unit,
) : NestedScrollConnection {
    private var distance = 0f

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        val step = along(available)
        if (source == NestedScrollSource.UserInput && step > 0f) {
            val before = distance
            distance += step
            if (before < threshold && distance >= threshold) action()
        }
        return Offset.Zero
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        distance = 0f
        return Velocity.Zero
    }
}

@Composable
private fun OverflowMenu(entries: List<Pair<String, () -> Unit>>) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        MdiButton("dots-vertical", tr("Weitere Optionen", "More options"), { expanded = true })
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            entries.forEach { (label, action) ->
                DropdownMenuItem(text = { Text(label) }, onClick = { expanded = false; action() })
            }
        }
    }
}

@Composable
private fun Sidebar(
    drawer: DrawerState,
    pages: List<Page>,
    settings: Settings,
    current: String,
    noteCount: Int,
    onSelect: (String) -> Unit,
    onAddPage: () -> Unit,
    onEditSidebar: () -> Unit,
    onPageMenu: (String) -> Unit,
) {
    val ha = LocalHaColors.current
    ModalDrawerSheet(
        drawerState = drawer,
        modifier = Modifier.width(256.dp),
        drawerShape = RoundedCornerShape(0.dp),
        drawerContainerColor = ha.card,
        windowInsets = WindowInsets(0.dp),
    ) {
        Column(Modifier.fillMaxHeight().windowInsetsPadding(WindowInsets.statusBars).navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                MdiButton("menu-open", tr("Seitenleiste schließen", "Close sidebar"), { onSelect(current) })
                // Langer Druck auf den Titel, wie in Home Assistant.
                Box(
                    Modifier.weight(1f).fillMaxHeight()
                        .combinedClickable(onClick = {}, onLongClickLabel = tr("Seitenleiste bearbeiten", "Edit sidebar"), onLongClick = onEditSidebar)
                        .padding(start = 12.dp),
                    contentAlignment = Alignment.CenterStart,
                ) { Text(settings.title, fontSize = 20.sp, color = ha.text, maxLines = 1) }
            }
            HorizontalDivider(color = ha.divider)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 4.dp)) {
                pages.forEach { SidebarItem(it.icon, it.title, current == it.id, onLongClick = { onPageMenu(it.id) }) { onSelect(it.id) } }
                if (settings.showApps) SidebarItem("apps", "Apps", current == APPS) { onSelect(APPS) }
                if (settings.showAddPage) SidebarItem("plus", tr("Seite hinzufügen", "Add page"), false, onClick = onAddPage)
            }
            HorizontalDivider(color = ha.divider)
            SidebarItem("cog", tr("Einstellungen", "Settings"), current == SETTINGS) { onSelect(SETTINGS) }
            if (settings.showNotifications) SidebarItem("bell", tr("Benachrichtigungen", "Notifications"), current == NOTES, noteCount) { onSelect(NOTES) }
            if (settings.showUser) SidebarItem("account-circle", settings.userName, false) { onSelect(SETTINGS) }
        }
    }
}

@Composable
private fun SidebarItem(
    icon: String,
    label: String,
    selected: Boolean,
    badge: Int = 0,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val ha = LocalHaColors.current
    Row(
        Modifier.padding(horizontal = 4.dp, vertical = 2.dp).fillMaxWidth().height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) ha.primary.copy(alpha = 0.12f) else ha.card)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MdiIcon(icon, tint = if (selected) ha.primary else ha.secondaryText)
        Spacer(Modifier.width(16.dp))
        Text(
            label,
            Modifier.weight(1f),
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = if (selected) ha.primary else ha.text,
            maxLines = 1,
        )
        if (badge > 0) Badge(badge)
    }
}
