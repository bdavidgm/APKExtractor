package com.bdavidgm.extractorapk

import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.bdavidgm.extractorapk.ui.theme.ExtractorAPKTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.Collator

data class InstalledAppRow(
    val packageName: String,
    val label: String,
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ExtractorAPKTheme {
                ExtractorAppScreen()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExtractorAppScreen() {
    val context = LocalContext.current
    val packageManager = context.packageManager
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var apps by remember { mutableStateOf<List<InstalledAppRow>>(emptyList()) }
    var isLoadingList by remember { mutableStateOf(true) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var isExporting by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    val filteredApps = remember(apps, searchQuery) {
        apps.filter { AppSearch.matches(it, searchQuery) }
    }

    LaunchedEffect(Unit) {
        apps = loadInstalledApps(packageManager)
        isLoadingList = false
    }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { treeUri: Uri? ->
        if (treeUri == null || selected.isEmpty()) return@rememberLauncherForActivityResult
        val toExport = selected.toList()
        scope.launch {
            isExporting = true
            val summary = ApkExporter.exportPackages(context, treeUri, toExport)
            isExporting = false
            val message = when {
                summary.successCount == 0 ->
                    context.getString(R.string.export_failed)

                summary.failureCount == 0 ->
                    context.getString(R.string.export_success, summary.successCount)

                else ->
                    context.getString(
                        R.string.export_partial,
                        summary.successCount,
                        summary.failureCount,
                    )
            }
            snackbarHostState.showSnackbar(message)
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            Column {
                TopAppBar(
                    title = { Text(stringResource(R.string.screen_title)) },
                )
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    placeholder = { Text(stringResource(R.string.search_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier.semantics {
                                    contentDescription =
                                        context.getString(R.string.search_clear)
                                },
                            ) {
                                Text(
                                    text = "×",
                                    style = MaterialTheme.typography.titleLarge,
                                )
                            }
                        }
                    },
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            Surface(
                tonalElevation = 3.dp,
                shadowElevation = 8.dp,
            ) {
                Row(
                    modifier = Modifier
                        .navigationBarsPadding()
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = { folderPicker.launch(null) },
                        enabled = selected.isNotEmpty() && !isExporting && !isLoadingList,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (isExporting) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier
                                        .size(20.dp)
                                        .padding(end = 10.dp),
                                    strokeWidth = 2.dp,
                                )
                                Text(stringResource(R.string.export_in_progress))
                            }
                        } else {
                            Text(stringResource(R.string.action_obtener_apk))
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            when {
                isLoadingList -> {
                    CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.Center),
                    )
                }

                apps.isEmpty() -> {
                    Text(
                        text = stringResource(R.string.empty_app_list),
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp),
                    )
                }

                filteredApps.isEmpty() -> {
                    Text(
                        text = stringResource(R.string.search_no_results),
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp),
                    )
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 8.dp),
                    ) {
                        items(
                            items = filteredApps,
                            key = { it.packageName },
                        ) { app ->
                            AppRow(
                                app = app,
                                packageManager = packageManager,
                                checked = selected.contains(app.packageName),
                                onToggle = { checked ->
                                    selected = if (checked) {
                                        selected + app.packageName
                                    } else {
                                        selected - app.packageName
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppRow(
    app: InstalledAppRow,
    packageManager: PackageManager,
    checked: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle(!checked) }
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onToggle,
        )
        Image(
            painter = rememberAppIconPainter(packageManager, app.packageName),
            contentDescription = null,
            modifier = Modifier
                .size(48.dp)
                .padding(end = 12.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = app.label,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = app.packageName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun rememberAppIconPainter(
    packageManager: PackageManager,
    packageName: String,
): Painter {
    val context = LocalContext.current
    return remember(packageName) {
        try {
            val drawable = packageManager.getApplicationIcon(packageName)
            val sizePx = (48f * context.resources.displayMetrics.density).toInt().coerceAtLeast(1)
            val bitmap = drawableToBitmap(drawable, sizePx)
            BitmapPainter(bitmap.asImageBitmap())
        } catch (_: Exception) {
            ColorPainter(Color.LightGray)
        }
    }
}

private fun drawableToBitmap(drawable: Drawable, sizePx: Int): Bitmap {
    return try {
        drawable.toBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    } catch (_: Exception) {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        bitmap
    }
}

private suspend fun loadInstalledApps(packageManager: PackageManager): List<InstalledAppRow> =
    withContext(Dispatchers.Default) {
        val flags = PackageManager.GET_META_DATA
        val collator = Collator.getInstance()
        packageManager.getInstalledApplications(flags)
            .mapNotNull { appInfo ->
                try {
                    val rawLabel = packageManager.getApplicationLabel(appInfo)?.toString()?.trim()
                    val label = if (rawLabel.isNullOrEmpty()) "Sin nombre" else rawLabel
                    InstalledAppRow(
                        packageName = appInfo.packageName,
                        label = label,
                    )
                } catch (_: Exception) {
                    null
                }
            }
            .sortedWith { a, b ->
                val byLabel = collator.compare(a.label.lowercase(), b.label.lowercase())
                if (byLabel != 0) byLabel else a.packageName.compareTo(b.packageName)
            }
    }
