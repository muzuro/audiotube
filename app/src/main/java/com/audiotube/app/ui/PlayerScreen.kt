package com.audiotube.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Forward
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.audiotube.app.data.HistoryItem
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(viewModel: PlayerViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val scrollState = rememberScrollState()

    fun playFromHistory(item: HistoryItem) = viewModel.playFromHistory(item)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Filled.Headphones,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.size(8.dp))
            Text(
                text = "AudioTube",
                style = MaterialTheme.typography.headlineMedium
            )
        }
        Text(
            text = "только звук из видео • ${com.audiotube.app.BuildConfig.VERSION_NAME}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(20.dp))

        when {
            state.isLoading -> {
                CircularProgressIndicator()
                Spacer(Modifier.height(12.dp))
                Text("Получаем аудиопоток…", style = MaterialTheme.typography.bodyMedium)
            }

            // Карточка важнее ошибки: иначе после сбоя восстановления пропадает
            // кнопка Play, через которую работает повторная попытка
            state.video != null -> {
                PlayerCard(
                    state = state,
                    onPlayPause = viewModel::playPause,
                    onSeek = viewModel::seekTo,
                    onSkip = viewModel::skipBy,
                    onSpeed = viewModel::setPlaybackSpeed,
                    onStop = viewModel::stop
                )
                state.error?.let { error ->
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = error,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            state.error != null -> {
                Text(
                    text = state.error ?: "",
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            else -> {
                Text(
                    text = "Поделись видео из приложения-источника\n(кнопка «Поделиться» → AudioTube) — звук заиграет сам",
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }

        if (state.history.isNotEmpty()) {
            Spacer(Modifier.height(20.dp))
            Text(
                text = "История",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.align(Alignment.Start)
            )
            Spacer(Modifier.height(8.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(state.history, key = { it.id }) { item ->
                    HistoryCard(item = item, onClick = { playFromHistory(item) })
                }
            }
        }
    }
}

@Composable
private fun HistoryCard(item: HistoryItem, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(148.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
    ) {
        AsyncImage(
            model = item.thumbnailUrl,
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(10.dp))
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = item.title,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        val position = item.lastPositionMs
        if (position > 0 && (item.durationSeconds == null || position < item.durationSeconds * 1000 - 3000)) {
            Text(
                text = "на ${formatTime(position)}" +
                    (item.durationSeconds?.let { " из ${formatTime(it * 1000)}" } ?: ""),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PlayerCard(
    state: PlayerViewModel.PlayerUiState,
    onPlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onSkip: (Long) -> Unit,
    onSpeed: (Float) -> Unit,
    onStop: () -> Unit
) {
    val video = state.video ?: return

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ThumbnailWithTapZones(
                thumbnailUrl = video.thumbnailUrl,
                videoId = video.id,
                seekEnabled = !video.isLive,
                onSkip = onSkip
            )

            Spacer(Modifier.height(12.dp))

            Text(
                text = video.title,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center
            )
            Text(
                text = if (video.isLive) "${video.author} • LIVE" else video.author,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(8.dp))

            // Контрол точного перехода: ввод в диалоге — он гарантированно
            // поднимается над клавиатурой, в отличие от inline-полей
            if (!video.isLive && state.durationMs > 0L) {
                TimeJumpRow(
                    positionMs = state.positionMs,
                    videoId = video.id,
                    onSeek = onSeek
                )
                Spacer(Modifier.height(4.dp))
            }

            if (video.isLive || state.durationMs <= 0L) {
                if (state.isBuffering) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            } else {
                var dragValue by remember { mutableStateOf<Float?>(null) }
                val sliderValue = dragValue ?: run {
                    if (state.durationMs == 0L) 0f
                    else state.positionMs.toFloat() / state.durationMs.toFloat()
                }
                Slider(
                    value = sliderValue.coerceIn(0f, 1f),
                    onValueChange = { dragValue = it },
                    onValueChangeFinished = {
                        dragValue?.let { value ->
                            onSeek((value * state.durationMs).toLong())
                        }
                        dragValue = null
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        formatTime(state.positionMs),
                        style = MaterialTheme.typography.labelMedium
                    )
                    Text(
                        formatTime(state.durationMs),
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }

            if (!video.isLive) {
                Spacer(Modifier.height(8.dp))
                SpeedRow(current = state.playbackSpeed, onSelect = onSpeed)
            }

            Spacer(Modifier.height(4.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                IconButton(onClick = onStop) {
                    Icon(Icons.Filled.Stop, contentDescription = "Стоп")
                }
                IconButton(
                    onClick = onPlayPause,
                    modifier = Modifier.size(72.dp)
                ) {
                    Icon(
                        imageVector = if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (state.isPlaying) "Пауза" else "Играть",
                        modifier = Modifier.size(56.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(Modifier.size(48.dp))
            }
        }
    }
}

/** Выбор скорости воспроизведения. Прокручивается, если не влезает на узком экране. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SpeedRow(current: Float, onSelect: (Float) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.horizontalScroll(rememberScrollState())
    ) {
        PlaybackSpeeds.forEach { speed ->
            FilterChip(
                selected = current == speed,
                onClick = { onSelect(speed) },
                label = { Text(speedLabel(speed)) }
            )
        }
    }
}

private val PlaybackSpeeds = listOf(1f, 1.25f, 1.5f, 1.75f, 2f)

private fun speedLabel(speed: Float): String =
    if (speed % 1f == 0f) "${speed.toInt()}×" else "$speed×"

/**
 * Превью видео с зонами перемотки как в видеоприложении: тапы по левой половине —
 * назад, по правой — вперёд. Двойной тап = 10 секунд, каждый следующий
 * тап в серии добавляет ещё 10 (тройной = 20с, четвёрной = 30с…);
 * одиночный тап ничего не делает. Серия живёт 600 мс.
 */
@Composable
private fun ThumbnailWithTapZones(
    thumbnailUrl: String?,
    videoId: String,
    seekEnabled: Boolean,
    onSkip: (Long) -> Unit
) {
    // Ключ по видео: незакрытая серия тапов не должна выстрелить на новом треке
    var pendingTaps by remember(videoId) { mutableIntStateOf(0) }
    var tapSide by remember(videoId) { mutableIntStateOf(0) } // -1 назад, +1 вперёд
    var indicatorVisible by remember(videoId) { mutableStateOf(false) }
    var debounceJob by remember(videoId) { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()

    fun handleTap(side: Int) {
        if (!seekEnabled) return
        if (pendingTaps > 0 && side != tapSide) pendingTaps = 0
        tapSide = side
        pendingTaps++
        indicatorVisible = pendingTaps >= 2
        debounceJob?.cancel()
        debounceJob = scope.launch {
            delay(600)
            if (pendingTaps >= 2) {
                onSkip(tapSide * (pendingTaps - 1) * 10_000L)
                delay(400)
            }
            pendingTaps = 0
            indicatorVisible = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(12.dp))
    ) {
        AsyncImage(
            model = thumbnailUrl,
            contentDescription = "Обложка видео",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        if (seekEnabled) {
            Row(modifier = Modifier.matchParentSize()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .pointerInput(Unit) {
                            detectTapGestures(onTap = { handleTap(-1) })
                        }
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .pointerInput(Unit) {
                            detectTapGestures(onTap = { handleTap(1) })
                        }
                )
            }
            AnimatedVisibility(
                visible = indicatorVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.matchParentSize()
            ) {
                val backward = tapSide < 0
                Box(modifier = Modifier.fillMaxSize()) {
                    // Визуальный индикатор: Box с фоном вместо Surface — не перехватывает
                    // касания, чтобы серия тапов по одному месту не прерывалась
                    Box(
                        modifier = Modifier
                            .align(if (backward) Alignment.CenterStart else Alignment.CenterEnd)
                            .padding(horizontal = 20.dp)
                            .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = if (backward) Icons.Filled.Replay else Icons.Filled.Forward,
                                contentDescription = null,
                                tint = Color.White
                            )
                            Text(
                                text = "${(pendingTaps - 1) * 10} сек",
                                color = Color.White,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Переход на произвольную позицию: кнопка открывает диалог с полями
 * «минута : секунда». Диалог сам поднимается над клавиатурой.
 */
@Composable
private fun TimeJumpRow(
    positionMs: Long,
    videoId: String,
    onSeek: (Long) -> Unit
) {
    var dialogVisible by rememberSaveable { mutableStateOf(false) }

    OutlinedButton(onClick = { dialogVisible = true }) {
        Icon(
            imageVector = Icons.Filled.Schedule,
            contentDescription = null,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.size(6.dp))
        Text("Перейти к минуте…")
    }

    if (dialogVisible) {
        TimeJumpDialog(
            positionMs = positionMs,
            videoId = videoId,
            onSeek = onSeek,
            onDismiss = { dialogVisible = false }
        )
    }
}

@Composable
private fun TimeJumpDialog(
    positionMs: Long,
    videoId: String,
    onSeek: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    var minutesText by remember(videoId) { mutableStateOf("") }
    var secondsText by remember(videoId) { mutableStateOf("") }

    // Предзаполнение текущей позицией при открытии на новом треке
    LaunchedEffect(videoId) {
        minutesText = (positionMs / 60_000).toString()
        secondsText = ((positionMs % 60_000) / 1000).toString().padStart(2, '0')
    }

    fun jump() {
        val minutes = minutesText.toIntOrNull() ?: 0
        val seconds = (secondsText.toIntOrNull() ?: 0).coerceAtMost(59)
        onSeek((minutes * 60 + seconds) * 1000L)
        onDismiss()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Перейти к позиции") },
        text = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = minutesText,
                    onValueChange = { minutesText = it.filter { ch -> ch.isDigit() }.take(3) },
                    modifier = Modifier.width(84.dp),
                    label = { Text("мин") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
                Text(":", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(
                    value = secondsText,
                    onValueChange = { new ->
                        val filtered = new.filter { ch -> ch.isDigit() }.take(2)
                        // Авто-jump только при ДОписывании второй цифры:
                        // при редактировании (удалил цифру → дописал) не срабатывает
                        if (filtered.length == 2 && secondsText.length == 1) {
                            secondsText = filtered
                            jump()
                        } else {
                            secondsText = filtered
                        }
                    },
                    modifier = Modifier.width(84.dp),
                    label = { Text("сек") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
            }
        },
        confirmButton = {
            TextButton(onClick = ::jump) { Text("Перейти") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}

private fun formatTime(ms: Long): String {
    val totalSeconds = ms / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return if (minutes >= 60) {
        val hours = minutes / 60
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes % 60, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}
