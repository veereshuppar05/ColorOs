package com.custom.glasslauncher

import android.content.Context
import android.os.BatteryManager
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun GlassSurface(
    shape: RoundedCornerShape,
    modifier: Modifier = Modifier,
    darkTint: Boolean = false,
    content: @Composable () -> Unit
) {
    val fillBrush = if (darkTint) {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xCC161B26),
                Color(0xB80E121A)
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.26f),
                Color.White.copy(alpha = 0.12f)
            )
        )
    }
    val borderBrush = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.45f),
            Color.White.copy(alpha = 0.14f)
        )
    )
    Box(
        modifier = modifier
            .clip(shape)
            .background(fillBrush)
            .border(1.dp, borderBrush, shape)
    ) {
        content()
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GlassClockWidget(
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var timeText by remember { mutableStateOf("") }
    var dateText by remember { mutableStateOf("") }
    var batteryPct by remember { mutableIntStateOf(-1) }

    LaunchedEffect(Unit) {
        val timeFmt = SimpleDateFormat("hh:mm", Locale.getDefault())
        val dateFmt = SimpleDateFormat("EEEE, d MMM", Locale.getDefault())
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        while (true) {
            val now = Date()
            timeText = timeFmt.format(now)
            dateText = dateFmt.format(now)
            batteryPct = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
            delay(10_000L)
        }
    }

    GlassSurface(
        shape = RoundedCornerShape(30.dp),
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = {},
                onLongClick = onOpenSettings
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 18.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = timeText,
                    color = Color.White,
                    fontSize = 46.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-1.5).sp
                )
                Text(
                    text = dateText,
                    color = Color.White.copy(alpha = 0.88f),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Normal
                )
            }

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (batteryPct in 0..100) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.22f))
                            .padding(horizontal = 12.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "$batteryPct%",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.18f))
                        .clickable(onClick = onOpenSettings),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "Launcher settings",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppIconTile(
    app: AppEntry,
    settings: LauncherSettings,
    showLabel: Boolean,
    menuActions: List<Pair<String, () -> Unit>>,
    onClick: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Box(contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .width((settings.iconSizeDp + 18).dp)
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = { if (menuActions.isNotEmpty()) menuExpanded = true }
                )
        ) {
            Image(
                bitmap = app.icon.asImageBitmap(),
                contentDescription = app.label,
                modifier = Modifier
                    .size(settings.iconSizeDp.dp)
                    .clip(RoundedCornerShape(settings.iconCornerDp.dp))
            )
            if (showLabel && settings.showLabels) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = app.label,
                    color = Color.White,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }

        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false }
        ) {
            menuActions.forEach { (title, action) ->
                DropdownMenuItem(
                    text = { Text(title) },
                    onClick = {
                        menuExpanded = false
                        action()
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FolderTile(
    folder: HomeItem.Folder,
    appMap: Map<String, AppEntry>,
    settings: LauncherSettings,
    menuActions: List<Pair<String, () -> Unit>>,
    onOpen: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val previewApps = remember(folder.packages, appMap) {
        folder.packages.mapNotNull { appMap[it] }.take(4)
    }

    Box(contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .width((settings.iconSizeDp + 18).dp)
                .combinedClickable(
                    onClick = onOpen,
                    onLongClick = { if (menuActions.isNotEmpty()) menuExpanded = true }
                )
        ) {
            GlassSurface(
                shape = RoundedCornerShape(settings.iconCornerDp.dp),
                modifier = Modifier.size(settings.iconSizeDp.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    for (row in 0..1) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            for (col in 0..1) {
                                val app = previewApps.getOrNull(row * 2 + col)
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(6.dp))
                                ) {
                                    if (app != null) {
                                        Image(
                                            bitmap = app.icon.asImageBitmap(),
                                            contentDescription = app.label,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (settings.showLabels) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = folder.name,
                    color = Color.White,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }

        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false }
        ) {
            menuActions.forEach { (title, action) ->
                DropdownMenuItem(
                    text = { Text(title) },
                    onClick = {
                        menuExpanded = false
                        action()
                    }
                )
            }
        }
    }
}

@Composable
fun FolderModalOverlay(
    folder: HomeItem.Folder,
    appMap: Map<String, AppEntry>,
    settings: LauncherSettings,
    onDismiss: () -> Unit,
    onLaunch: (String) -> Unit,
    onRemoveApp: (String) -> Unit,
    onRequestRename: () -> Unit
) {
    val context = LocalContext.current
    val folderApps = remember(folder.packages, appMap) {
        folder.packages.mapNotNull { appMap[it] }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xA6070A10))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center
    ) {
        GlassSurface(
            shape = RoundedCornerShape(32.dp),
            darkTint = true,
            modifier = Modifier
                .fillMaxWidth(0.86f)
                .clickable(enabled = false) {}
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = folder.name,
                        color = Color.White,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable(onClick = onRequestRename)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close folder",
                            tint = Color.White
                        )
                    }
                }

                if (folderApps.isEmpty()) {
                    Text(
                        text = "Folder is empty",
                        color = Color.White.copy(alpha = 0.65f),
                        modifier = Modifier.padding(vertical = 28.dp)
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        modifier = Modifier.heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(folderApps, key = { it.packageName }) { app ->
                            AppIconTile(
                                app = app,
                                settings = settings,
                                showLabel = true,
                                onClick = {
                                    onDismiss()
                                    onLaunch(app.packageName)
                                },
                                menuActions = listOf(
                                    "Remove from folder" to { onRemoveApp(app.packageName) },
                                    "App info" to { openAppInfo(context, app.packageName) },
                                    "Uninstall" to { uninstallApp(context, app.packageName) }
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AddToFolderDialog(
    existingFolders: List<HomeItem.Folder>,
    onDismiss: () -> Unit,
    onSelectFolder: (String) -> Unit,
    onCreateNewFolder: (String) -> Unit
) {
    var newName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add to Folder") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (existingFolders.isNotEmpty()) {
                    Text(
                        text = "Existing folders",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                    existingFolders.forEach { folder ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.Gray.copy(alpha = 0.14f))
                                .clickable { onSelectFolder(folder.id) }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(folder.name, fontWeight = FontWeight.Medium)
                            Text("${folder.packages.size} apps", fontSize = 12.sp)
                        }
                    }
                }

                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Or create new folder") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val trimmed = newName.trim().ifEmpty { "Folder" }
                    onCreateNewFolder(trimmed)
                }
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun RenameFolderDialog(
    currentName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var name by remember { mutableStateOf(currentName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename Folder") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name.trim().ifEmpty { "Folder" }) }) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun SettingsOverlay(
    settings: LauncherSettings,
    pageCount: Int,
    onUpdate: (LauncherSettings) -> Unit,
    onAddPage: () -> Unit,
    onResetLayout: () -> Unit,
    onDismiss: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x9906090F))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter
    ) {
        GlassSurface(
            shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
            darkTint = true,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = false) {}
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Glass Launcher Settings",
                        color = Color.White,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close settings",
                            tint = Color.White
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Grid columns", color = Color.White, fontSize = 15.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(4, 5).forEach { cols ->
                            val selected = settings.gridColumns == cols
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        if (selected) Color.White else Color.White.copy(alpha = 0.16f)
                                    )
                                    .clickable { onUpdate(settings.copy(gridColumns = cols)) }
                                    .padding(horizontal = 18.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = "$cols",
                                    color = if (selected) Color.Black else Color.White,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                Column {
                    Text(
                        text = "Icon size: ${settings.iconSizeDp}dp",
                        color = Color.White,
                        fontSize = 14.sp
                    )
                    Slider(
                        value = settings.iconSizeDp.toFloat(),
                        onValueChange = { onUpdate(settings.copy(iconSizeDp = it.toInt())) },
                        valueRange = 46f..66f
                    )
                }

                Column {
                    Text(
                        text = "Icon shape (squircle -> circle): ${settings.iconCornerDp}dp",
                        color = Color.White,
                        fontSize = 14.sp
                    )
                    Slider(
                        value = settings.iconCornerDp.toFloat(),
                        onValueChange = { onUpdate(settings.copy(iconCornerDp = it.toInt())) },
                        valueRange = 8f..28f
                    )
                }

                Column {
                    Text(
                        text = "Wallpaper dim: ${(settings.wallpaperDimAlpha * 100).toInt()}%",
                        color = Color.White,
                        fontSize = 14.sp
                    )
                    Slider(
                        value = settings.wallpaperDimAlpha,
                        onValueChange = { onUpdate(settings.copy(wallpaperDimAlpha = it)) },
                        valueRange = 0f..0.55f
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Show app labels", color = Color.White, fontSize = 15.sp)
                    Switch(
                        checked = settings.showLabels,
                        onCheckedChange = { onUpdate(settings.copy(showLabels = it)) }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onAddPage,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add Page ($pageCount)")
                    }
                    OutlinedButton(
                        onClick = onResetLayout,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text("Reset Layout", color = Color.White)
                    }
                }
            }
        }
    }
}
