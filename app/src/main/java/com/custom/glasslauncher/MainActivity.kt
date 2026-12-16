package com.custom.glasslauncher

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.util.UUID

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            MaterialTheme {
                GlassLauncherRoot()
            }
        }
    }
}

@Composable
fun GlassLauncherRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var apps by remember { mutableStateOf<List<AppEntry>>(emptyList()) }
    val appMap = remember(apps) { apps.associateBy { it.packageName } }

    var settings by remember { mutableStateOf(LauncherStorage.loadSettings(context)) }
    var layout by remember {
        mutableStateOf(
            LauncherStorage.loadLayout(context)
                ?: LauncherLayout(emptyList(), listOf(emptyList()))
        )
    }

    var drawerOpen by remember { mutableStateOf(false) }
    var settingsOpen by remember { mutableStateOf(false) }
    var activeFolderId by remember { mutableStateOf<String?>(null) }
    var folderTargetPkg by remember { mutableStateOf<String?>(null) }
    var renamingFolderId by remember { mutableStateOf<String?>(null) }

    fun updateLayout(transform: (LauncherLayout) -> LauncherLayout) {
        val next = transform(layout)
        layout = next
        LauncherStorage.saveLayout(context, next)
    }

    fun updateSettings(next: LauncherSettings) {
        settings = next
        LauncherStorage.saveSettings(context, next)
    }

    suspend fun reloadApps() {
        val loaded = loadInstalledApps(context)
        apps = loaded
        if (LauncherStorage.loadLayout(context) == null && loaded.isNotEmpty()) {
            val initial = createDefaultLayout(loaded)
            layout = initial
            LauncherStorage.saveLayout(context, initial)
        }
    }

    LaunchedEffect(Unit) {
        reloadApps()
    }

    DisposableEffect(context) {
        val receiver = registerPackageChangeReceiver(context) {
            scope.launch { reloadApps() }
        }
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    val pagerState = rememberPagerState(
        initialPage = 0,
        pageCount = { layout.pages.size.coerceAtLeast(1) }
    )

    val allFolders = remember(layout) {
        layout.pages.flatten().filterIsInstance<HomeItem.Folder>()
    }
    val activeFolder = remember(allFolders, activeFolderId) {
        allFolders.firstOrNull { it.id == activeFolderId }
    }
    val renamingFolder = remember(allFolders, renamingFolderId) {
        allFolders.firstOrNull { it.id == renamingFolderId }
    }

    BackHandler(enabled = settingsOpen || activeFolderId != null || drawerOpen || pagerState.currentPage != 0) {
        when {
            settingsOpen -> settingsOpen = false
            activeFolderId != null -> activeFolderId = null
            drawerOpen -> drawerOpen = false
            pagerState.currentPage != 0 -> scope.launch { pagerState.animateScrollToPage(0) }
        }
    }

    fun pinToHome(pkg: String, pageIdx: Int = pagerState.currentPage) {
        updateLayout { cur ->
            val pages = cur.pages.toMutableList()
            val safeIdx = pageIdx.coerceIn(0, pages.lastIndex)
            val items = pages[safeIdx].toMutableList()
            if (items.none { it is HomeItem.App && it.packageName == pkg }) {
                items.add(HomeItem.App(pkg))
                pages[safeIdx] = items
            }
            cur.copy(pages = pages)
        }
    }

    fun pinToDock(pkg: String) {
        updateLayout { cur ->
            if (pkg in cur.dockPackages) cur
            else cur.copy(dockPackages = (cur.dockPackages + pkg).take(5))
        }
    }

    fun moveItemInPage(pageIdx: Int, itemIdx: Int, delta: Int) {
        updateLayout { cur ->
            val pages = cur.pages.toMutableList()
            val items = pages.getOrNull(pageIdx)?.toMutableList() ?: return@updateLayout cur
            val target = itemIdx + delta
            if (target !in items.indices) return@updateLayout cur
            val item = items.removeAt(itemIdx)
            items.add(target, item)
            pages[pageIdx] = items
            cur.copy(pages = pages)
        }
    }

    fun moveItemToPage(fromPage: Int, itemIdx: Int, toPage: Int) {
        updateLayout { cur ->
            val pages = cur.pages.toMutableList()
            while (pages.size <= toPage) pages.add(emptyList())
            val src = pages[fromPage].toMutableList()
            if (itemIdx !in src.indices) return@updateLayout cur
            val item = src.removeAt(itemIdx)
            pages[fromPage] = src
            pages[toPage] = pages[toPage] + item
            cur.copy(pages = pages)
        }
    }

    fun removeItemFromPage(pageIdx: Int, itemIdx: Int) {
        updateLayout { cur ->
            val pages = cur.pages.toMutableList()
            val items = pages.getOrNull(pageIdx)?.toMutableList() ?: return@updateLayout cur
            if (itemIdx !in items.indices) return@updateLayout cur
            items.removeAt(itemIdx)
            pages[pageIdx] = items
            cur.copy(pages = pages)
        }
    }

    fun addPkgToExistingFolder(folderId: String, pkg: String) {
        updateLayout { cur ->
            val pages = cur.pages.map { page ->
                page.map { item ->
                    if (item is HomeItem.Folder && item.id == folderId && pkg !in item.packages) {
                        item.copy(packages = item.packages + pkg)
                    } else item
                }
            }
            cur.copy(pages = pages)
        }
    }

    fun createFolderWithPkg(name: String, pkg: String) {
        updateLayout { cur ->
            val pages = cur.pages.toMutableList()
            val pageIdx = pagerState.currentPage.coerceIn(0, pages.lastIndex)
            val newFolder = HomeItem.Folder(
                id = UUID.randomUUID().toString(),
                name = name,
                packages = listOf(pkg)
            )
            pages[pageIdx] = pages[pageIdx] + newFolder
            cur.copy(pages = pages)
        }
    }

    fun removePkgFromFolder(folderId: String, pkg: String) {
        updateLayout { cur ->
            val pages = cur.pages.map { page ->
                page.mapNotNull { item ->
                    if (item is HomeItem.Folder && item.id == folderId) {
                        val updated = item.packages.filterNot { it == pkg }
                        if (updated.isEmpty()) null else item.copy(packages = updated)
                    } else item
                }
            }
            cur.copy(pages = pages)
        }
    }

    fun renameFolder(folderId: String, newName: String) {
        updateLayout { cur ->
            val pages = cur.pages.map { page ->
                page.map { item ->
                    if (item is HomeItem.Folder && item.id == folderId) item.copy(name = newName)
                    else item
                }
            }
            cur.copy(pages = pages)
        }
    }

    fun ungroupFolder(pageIdx: Int, folder: HomeItem.Folder) {
        updateLayout { cur ->
            val pages = cur.pages.toMutableList()
            val items = pages.getOrNull(pageIdx)?.toMutableList() ?: return@updateLayout cur
            val idx = items.indexOfFirst { it is HomeItem.Folder && it.id == folder.id }
            if (idx >= 0) {
                items.removeAt(idx)
                items.addAll(idx, folder.packages.map { HomeItem.App(it) })
                pages[pageIdx] = items
            }
            cur.copy(pages = pages)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = settings.wallpaperDimAlpha))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f)
            ) { pageIndex ->
                val pageItems = layout.pages.getOrElse(pageIndex) { emptyList() }
                Column(modifier = Modifier.fillMaxSize()) {
                    if (pageIndex == 0) {
                        GlassClockWidget(
                            onOpenSettings = { settingsOpen = true },
                            modifier = Modifier.padding(top = 6.dp, bottom = 16.dp)
                        )
                    }

                    LazyVerticalGrid(
                        columns = GridCells.Fixed(settings.gridColumns),
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(top = 6.dp, bottom = 12.dp)
                    ) {
                        itemsIndexed(
                            items = pageItems,
                            key = { idx, item -> "${pageIndex}_${idx}_${item.stableId}" }
                        ) { idx, item ->
                            when (item) {
                                is HomeItem.App -> {
                                    val app = appMap[item.packageName]
                                    if (app != null) {
                                        val actions = buildList {
                                            if (idx > 0) add("Move Left" to { moveItemInPage(pageIndex, idx, -1) })
                                            if (idx < pageItems.lastIndex) add("Move Right" to { moveItemInPage(pageIndex, idx, 1) })
                                            add("Move to Next Page" to { moveItemToPage(pageIndex, idx, pageIndex + 1) })
                                            if (pageIndex > 0) add("Move to Prev Page" to { moveItemToPage(pageIndex, idx, pageIndex - 1) })
                                            add("Add to Folder" to { folderTargetPkg = app.packageName })
                                            add("Pin to Dock" to { pinToDock(app.packageName) })
                                            add("Remove from Home" to { removeItemFromPage(pageIndex, idx) })
                                            add("App Info" to { openAppInfo(context, app.packageName) })
                                            add("Uninstall" to { uninstallApp(context, app.packageName) })
                                        }
                                        AppIconTile(
                                            app = app,
                                            settings = settings,
                                            showLabel = true,
                                            menuActions = actions,
                                            onClick = { launchApp(context, app.packageName) }
                                        )
                                    }
                                }
                                is HomeItem.Folder -> {
                                    val actions = buildList {
                                        add("Rename Folder" to { renamingFolderId = item.id })
                                        if (idx > 0) add("Move Left" to { moveItemInPage(pageIndex, idx, -1) })
                                        if (idx < pageItems.lastIndex) add("Move Right" to { moveItemInPage(pageIndex, idx, 1) })
                                        add("Ungroup Folder" to { ungroupFolder(pageIndex, item) })
                                    }
                                    FolderTile(
                                        folder = item,
                                        appMap = appMap,
                                        settings = settings,
                                        menuActions = actions,
                                        onOpen = { activeFolderId = item.id }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        detectVerticalDragGestures { _, dragAmount ->
                            if (dragAmount < -22f) drawerOpen = true
                        }
                    }
            ) {
                if (layout.pages.size > 1) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(bottom = 8.dp)
                    ) {
                        repeat(layout.pages.size) { index ->
                            val selected = pagerState.currentPage == index
                            Box(
                                modifier = Modifier
                                    .height(6.dp)
                                    .width(if (selected) 18.dp else 6.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (selected) Color.White else Color.White.copy(alpha = 0.4f)
                                    )
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .padding(bottom = 10.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.22f))
                        .clickable { drawerOpen = true }
                        .padding(horizontal = 14.dp, vertical = 5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowUp,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Apps",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                val dockEntries = layout.dockPackages.mapNotNull { appMap[it] }
                GlassSurface(
                    shape = RoundedCornerShape(30.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        dockEntries.forEachIndexed { idx, app ->
                            val dockActions = buildList {
                                if (idx > 0) {
                                    add("Move Left" to {
                                        updateLayout { cur ->
                                            val list = cur.dockPackages.toMutableList()
                                            val p = list.removeAt(idx)
                                            list.add(idx - 1, p)
                                            cur.copy(dockPackages = list)
                                        }
                                    })
                                }
                                if (idx < dockEntries.lastIndex) {
                                    add("Move Right" to {
                                        updateLayout { cur ->
                                            val list = cur.dockPackages.toMutableList()
                                            val p = list.removeAt(idx)
                                            list.add(idx + 1, p)
                                            cur.copy(dockPackages = list)
                                        }
                                    })
                                }
                                add("Remove from Dock" to {
                                    updateLayout { cur ->
                                        cur.copy(dockPackages = cur.dockPackages.filterNot { it == app.packageName })
                                    }
                                })
                                add("App Info" to { openAppInfo(context, app.packageName) })
                            }
                            AppIconTile(
                                app = app,
                                settings = settings,
                                showLabel = false,
                                menuActions = dockActions,
                                onClick = { launchApp(context, app.packageName) }
                            )
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = drawerOpen,
            enter = slideInVertically { it / 3 } + fadeIn(),
            exit = slideOutVertically { it / 3 } + fadeOut()
        ) {
            AppDrawerOverlay(
                apps = apps,
                settings = settings,
                onLaunch = { pkg ->
                    drawerOpen = false
                    launchApp(context, pkg)
                },
                onAddToHome = { pkg ->
                    pinToHome(pkg)
                    drawerOpen = false
                },
                onPinToDock = { pkg ->
                    pinToDock(pkg)
                    drawerOpen = false
                },
                onAddToFolder = { pkg ->
                    folderTargetPkg = pkg
                },
                onOpenSettings = {
                    drawerOpen = false
                    settingsOpen = true
                },
                onClose = { drawerOpen = false }
            )
        }

        AnimatedVisibility(
            visible = activeFolder != null,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            activeFolder?.let { folder ->
                FolderModalOverlay(
                    folder = folder,
                    appMap = appMap,
                    settings = settings,
                    onDismiss = { activeFolderId = null },
                    onLaunch = { pkg -> launchApp(context, pkg) },
                    onRemoveApp = { pkg ->
                        removePkgFromFolder(folder.id, pkg)
                        if (folder.packages.size <= 1) activeFolderId = null
                    },
                    onRequestRename = { renamingFolderId = folder.id }
                )
            }
        }

        AnimatedVisibility(
            visible = settingsOpen,
            enter = slideInVertically { it / 2 } + fadeIn(),
            exit = slideOutVertically { it / 2 } + fadeOut()
        ) {
            SettingsOverlay(
                settings = settings,
                pageCount = layout.pages.size,
                onUpdate = { updateSettings(it) },
                onAddPage = {
                    updateLayout { cur -> cur.copy(pages = cur.pages + listOf(emptyList())) }
                },
                onResetLayout = {
                    LauncherStorage.clearLayout(context)
                    val fresh = createDefaultLayout(apps)
                    layout = fresh
                    LauncherStorage.saveLayout(context, fresh)
                    settingsOpen = false
                },
                onDismiss = { settingsOpen = false }
            )
        }

        folderTargetPkg?.let { pkg ->
            AddToFolderDialog(
                existingFolders = allFolders,
                onDismiss = { folderTargetPkg = null },
                onSelectFolder = { folderId ->
                    addPkgToExistingFolder(folderId, pkg)
                    folderTargetPkg = null
                },
                onCreateNewFolder = { name ->
                    createFolderWithPkg(name, pkg)
                    folderTargetPkg = null
                }
            )
        }

        renamingFolder?.let { folder ->
            RenameFolderDialog(
                currentName = folder.name,
                onDismiss = { renamingFolderId = null },
                onConfirm = { newName ->
                    renameFolder(folder.id, newName)
                    renamingFolderId = null
                }
            )
        }
    }
}

@Composable
fun AppDrawerOverlay(
    apps: List<AppEntry>,
    settings: LauncherSettings,
    onLaunch: (String) -> Unit,
    onAddToHome: (String) -> Unit,
    onPinToDock: (String) -> Unit,
    onAddToFolder: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var selectedLetter by remember { mutableStateOf("All") }

    val letters = remember(apps) {
        val available = apps.mapNotNull { it.label.firstOrNull()?.uppercaseChar() }
            .filter { it in 'A'..'Z' }
            .distinct()
            .sorted()
            .map { it.toString() }
        listOf("All") + available
    }

    val filteredApps = remember(apps, query, selectedLetter) {
        apps.filter { app ->
            val matchesQuery = query.isBlank() || app.label.contains(query, ignoreCase = true)
            val matchesLetter = selectedLetter == "All" ||
                app.label.startsWith(selectedLetter, ignoreCase = true)
            matchesQuery && matchesLetter
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xE60D1119))
            .systemBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GlassSurface(
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text(
                                text = "Search ${apps.size} apps...",
                                color = Color.White.copy(alpha = 0.55f),
                                fontSize = 15.sp
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = {
                                query = it
                                if (it.isNotEmpty()) selectedLetter = "All"
                            },
                            singleLine = true,
                            cursorBrush = SolidColor(Color.White),
                            textStyle = TextStyle(color = Color.White, fontSize = 15.sp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.14f))
            ) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = "Settings",
                    tint = Color.White
                )
            }

            IconButton(
                onClick = onClose,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.14f))
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Close drawer",
                    tint = Color.White
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(bottom = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            letters.forEach { letter ->
                val selected = selectedLetter == letter
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (selected) Color.White else Color.White.copy(alpha = 0.14f)
                        )
                        .clickable { selectedLetter = letter }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = letter,
                        color = if (selected) Color.Black else Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(settings.gridColumns),
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            items(filteredApps, key = { it.packageName }) { app ->
                AppIconTile(
                    app = app,
                    settings = settings,
                    showLabel = true,
                    onClick = { onLaunch(app.packageName) },
                    menuActions = listOf(
                        "Add to Home" to { onAddToHome(app.packageName) },
                        "Pin to Dock" to { onPinToDock(app.packageName) },
                        "Add to Folder" to { onAddToFolder(app.packageName) },
                        "App Info" to { openAppInfo(context, app.packageName) },
                        "Uninstall" to { uninstallApp(context, app.packageName) }
                    )
                )
            }
        }
    }
}
