package com.fpsmonitor.app.ui.screen

import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.fpsmonitor.app.R
import com.fpsmonitor.app.model.FpsSessionRecord
import com.fpsmonitor.app.util.BenchmarkCardGenerator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

/**
 * Consolidated performance record for a single app across all its recorded sessions.
 */
data class GroupedGameRecord(
    val packageName: String,
    val appName: String,
    val sessionCount: Int,
    val totalDurationSeconds: Long,
    val overallAvgFps: Int,
    val peakFps: Int,
    val lowestFps: Int,
    val lastPlayedTime: Long,
    val sessions: List<FpsSessionRecord>
)

fun groupSessionsByApp(sessions: List<FpsSessionRecord>): List<GroupedGameRecord> {
    return sessions.groupBy { it.packageName }
        .map { (pkg, appSessions) ->
            val sorted = appSessions.sortedByDescending { it.startTime }
            val first = sorted.first()
            val totalSeconds = sorted.sumOf { it.durationSeconds }
            val totalFrames = sorted.sumOf { it.avgFps * it.durationSeconds }
            val overallAvg = if (totalSeconds > 0) {
                (totalFrames / totalSeconds).toInt()
            } else {
                sorted.map { it.avgFps }.average().toInt()
            }
            val peak = sorted.maxOfOrNull { it.maxFps } ?: 0
            val low = sorted.minOfOrNull { it.minFps } ?: 0
            GroupedGameRecord(
                packageName = pkg,
                appName = first.appName,
                sessionCount = sorted.size,
                totalDurationSeconds = totalSeconds,
                overallAvgFps = overallAvg,
                peakFps = peak,
                lowestFps = low,
                lastPlayedTime = first.startTime,
                sessions = sorted
            )
        }
        .sortedByDescending { it.lastPlayedTime }
}

/**
 * Displays recorded gameplay sessions grouped by app with sparkline previews and analytics drill down.
 */
@Composable
fun HistoryScreen(
    sessions: List<FpsSessionRecord>,
    onDeleteSession: (String) -> Unit,
    onClearAllSessions: () -> Unit,
    onNavigateToGames: () -> Unit,
    modifier: Modifier = Modifier,
    selectedGamePackage: String? = null,
    onSelectGamePackage: (String?) -> Unit = {}
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var searchQuery by remember { mutableStateOf("") }
    var confirmClearAll by remember { mutableStateOf(false) }
    var gameToDelete by remember { mutableStateOf<GroupedGameRecord?>(null) }
    var sessionToPreview by remember { mutableStateOf<FpsSessionRecord?>(null) }
    var internalSelectedGamePackage by rememberSaveable { mutableStateOf<String?>(null) }

    val effectiveSelectedGamePackage = selectedGamePackage ?: internalSelectedGamePackage
    val updateSelectedGamePackage: (String?) -> Unit = { pkg ->
        internalSelectedGamePackage = pkg
        onSelectGamePackage(pkg)
    }

    val groupedGames = remember(sessions) { groupSessionsByApp(sessions) }

    if (effectiveSelectedGamePackage != null) {
        val selectedGame = groupedGames.firstOrNull { it.packageName == effectiveSelectedGamePackage }
        if (selectedGame != null) {
            BackHandler {
                updateSelectedGamePackage(null)
            }
            GameAnalyticsScreen(
                game = selectedGame,
                onNavigateBack = { updateSelectedGamePackage(null) },
                onDeleteSession = onDeleteSession,
                modifier = modifier
            )
            return
        } else {
            updateSelectedGamePackage(null)
        }
    }

    val filteredGames = remember(searchQuery, groupedGames) {
        if (searchQuery.isBlank()) {
            groupedGames
        } else {
            groupedGames.filter {
                it.appName.contains(searchQuery, ignoreCase = true) ||
                        it.packageName.contains(searchQuery, ignoreCase = true)
            }
        }
    }

    gameToDelete?.let { game ->
        AlertDialog(
            onDismissRequest = { gameToDelete = null },
            icon = {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(28.dp)
                )
            },
            title = {
                Text(stringResource(R.string.delete_session_title), fontWeight = FontWeight.Bold)
            },
            text = {
                Text(stringResource(R.string.delete_session_msg, game.appName))
            },
            confirmButton = {
                Button(
                    onClick = {
                        game.sessions.forEach { s -> onDeleteSession(s.id) }
                        gameToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(stringResource(R.string.common_delete))
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { gameToDelete = null },
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }

    sessionToPreview?.let { session ->
        AlertDialog(
            onDismissRequest = { sessionToPreview = null },
            title = {
                Text(
                    text = stringResource(R.string.share_benchmark_scorecard),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    var previewBitmap by remember(session.id) { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
                    var isGenerating by remember(session.id) { mutableStateOf(true) }

                    LaunchedEffect(session.id) {
                        isGenerating = true
                        withContext(Dispatchers.IO) {
                            try {
                                val bmp = BenchmarkCardGenerator.generateCardBitmap(context, session)
                                previewBitmap = bmp.asImageBitmap()
                            } catch (_: Exception) {
                            } finally {
                                isGenerating = false
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1080f / 620f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        if (previewBitmap != null) {
                            Image(
                                bitmap = previewBitmap!!,
                                contentDescription = session.appName,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else if (isGenerating) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(32.dp),
                                strokeWidth = 2.5.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val current = sessionToPreview
                        sessionToPreview = null
                        if (current != null) {
                            coroutineScope.launch {
                                BenchmarkCardGenerator.shareSessionCard(context, current)
                            }
                        }
                    },
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.common_share))
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { sessionToPreview = null },
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }

    if (confirmClearAll) {
        AlertDialog(
            onDismissRequest = { confirmClearAll = false },
            icon = {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(28.dp)
                )
            },
            title = {
                Text(stringResource(R.string.clear_all_title), fontWeight = FontWeight.Bold)
            },
            text = {
                Text(stringResource(R.string.clear_all_msg))
            },
            confirmButton = {
                Button(
                    onClick = {
                        onClearAllSessions()
                        confirmClearAll = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(stringResource(R.string.clear_all))
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { confirmClearAll = false },
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }

    val dateFormat = remember { SimpleDateFormat("MMM dd | h:mm a", Locale.getDefault()) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (sessions.isNotEmpty()) {
            val totalGames = groupedGames.size
            val totalSessions = sessions.size
            val overallAvgFps = (sessions.map { it.avgFps }.average()).toInt()
            val peakFpsOverall = sessions.maxOfOrNull { it.maxFps } ?: 0

            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "SESSION PODIUM",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            Text(
                                text = stringResource(R.string.clear_all).uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .clickable { confirmClearAll = true }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            PodiumMetricBox(
                                label = "AVG FPS",
                                value = "$overallAvgFps",
                                accent = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            PodiumMetricBox(
                                label = "PEAK FPS",
                                value = "$peakFpsOverall",
                                accent = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "$totalGames APPS TRACKED",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "$totalSessions LOGGED RUNS",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(stringResource(R.string.search_recorded)) },
                    singleLine = true,
                    leadingIcon = {
                        Icon(
                            Icons.Default.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Clear, contentDescription = null)
                            }
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp)
                )
            }
        }

        if (groupedGames.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Surface(
                            modifier = Modifier.size(68.dp),
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.QueryStats,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }
                        Text(
                            stringResource(R.string.no_session_logs),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            stringResource(R.string.no_session_logs_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(4.dp))
                        Button(
                            onClick = onNavigateToGames,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(
                                Icons.Default.SportsEsports,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.configure_games))
                        }
                    }
                }
            }
        } else if (filteredGames.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 40.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        stringResource(R.string.no_games_match, searchQuery),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(filteredGames, key = { it.packageName }) { game ->
                SparklineGameCard(
                    game = game,
                    formattedLastPlayed = dateFormat.format(Date(game.lastPlayedTime)),
                    onClick = {
                        updateSelectedGamePackage(game.packageName)
                    },
                    onShareLatest = {
                        sessionToPreview = game.sessions.firstOrNull()
                    },
                    onDeleteAll = {
                        gameToDelete = game
                    }
                )
            }
        }
    }
}

@Composable
private fun PodiumMetricBox(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
                color = accent
            )
        }
    }
}

internal object AppIconCache {
    private val cache = LruCache<String, androidx.compose.ui.graphics.ImageBitmap>(100)

    fun get(pkg: String): androidx.compose.ui.graphics.ImageBitmap? = cache.get(pkg)
    fun put(pkg: String, bitmap: androidx.compose.ui.graphics.ImageBitmap) {
        cache.put(pkg, bitmap)
    }
}

@Composable
internal fun AppIconImage(
    packageName: String,
    appName: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var iconBitmap by remember(packageName) { mutableStateOf(AppIconCache.get(packageName)) }

    LaunchedEffect(packageName) {
        if (iconBitmap == null) {
            val bitmap = withContext(Dispatchers.IO) {
                try {
                    val drawable = context.packageManager.getApplicationIcon(packageName)
                    drawable.toBitmap(width = 120, height = 120).asImageBitmap()
                } catch (_: Exception) {
                    null
                }
            }
            if (bitmap != null) {
                AppIconCache.put(packageName, bitmap)
                iconBitmap = bitmap
            }
        }
    }

    if (iconBitmap != null) {
        Image(
            bitmap = iconBitmap!!,
            contentDescription = appName,
            modifier = modifier.clip(RoundedCornerShape(8.dp))
        )
    } else {
        Surface(
            modifier = modifier,
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.SportsEsports,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun SparklineGameCard(
    game: GroupedGameRecord,
    formattedLastPlayed: String,
    onClick: () -> Unit,
    onShareLatest: () -> Unit,
    onDeleteAll: () -> Unit
) {
    val totalMin = game.totalDurationSeconds / 60
    val totalSec = game.totalDurationSeconds % 60
    val durationText = if (totalMin > 0) "${totalMin}m ${totalSec}s" else "${totalSec}s"

    val avgColor = when {
        game.overallAvgFps >= 60 -> Color(0xFF8ED8B8)
        game.overallAvgFps >= 45 -> Color(0xFF8EC5EC)
        game.overallAvgFps >= 30 -> Color(0xFFE8C07D)
        else -> Color(0xFFE6A1AA)
    }

    val latestSamples = remember(game.sessions) {
        val raw = game.sessions.firstOrNull()?.fpsSamples.orEmpty()
        if (raw.size >= 2) raw.takeLast(30)
        else listOf(game.lowestFps, game.overallAvgFps, game.peakFps, game.overallAvgFps)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppIconImage(
                    packageName = game.packageName,
                    appName = game.appName,
                    modifier = Modifier.size(42.dp)
                )

                Spacer(Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = game.appName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$formattedLastPlayed  •  ${game.sessionCount} runs  •  $durationText",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(onClick = onShareLatest, modifier = Modifier.size(30.dp)) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = stringResource(R.string.share_benchmark_card),
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(17.dp)
                    )
                }
                IconButton(onClick = onDeleteAll, modifier = Modifier.size(30.dp)) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = stringResource(R.string.delete_session),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }

            // Inline FPS sparkline plus min/avg/peak readout
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFF242A36))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(6.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .height(30.dp)
                ) {
                    val maxVal = (latestSamples.maxOrNull() ?: 60).coerceAtLeast(30).toFloat()
                    val minVal = 0f
                    val range = (maxVal - minVal).coerceAtLeast(1f)
                    val path = Path()
                    val stepX = if (latestSamples.size > 1) size.width / (latestSamples.size - 1) else size.width
                    latestSamples.forEachIndexed { idx, v ->
                        val x = idx * stepX
                        val norm = ((v - minVal) / range).coerceIn(0f, 1f)
                        val y = size.height * (1f - norm)
                        if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(
                        path = path,
                        color = avgColor,
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${game.overallAvgFps} FPS",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = avgColor
                    )
                    Text(
                        text = "L ${game.lowestFps} / P ${game.peakFps}",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        color = Color(0xFF94A3B8)
                    )
                }
            }
        }
    }
}
