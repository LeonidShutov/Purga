package com.leonidshutov.purga.ui

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.leonidshutov.purga.ButtonData
import com.leonidshutov.purga.MainViewModel
import com.leonidshutov.purga.R
import com.leonidshutov.purga.SavedMix
import com.leonidshutov.purga.SleepTimerUtils
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun NowPlayingBar(
    activeSounds: List<ButtonData>,
    onClick: () -> Unit,
    onStopAll: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
        tonalElevation = 8.dp,
        shadowElevation = 10.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_media_play),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = pluralStringResource(
                        R.plurals.playing_sounds_count,
                        activeSounds.size,
                        activeSounds.size
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = activeSounds.joinToString(", ") { it.label },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onStopAll) {
                Icon(
                    painter = painterResource(R.drawable.ic_stop),
                    contentDescription = stringResource(R.string.stop_all),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
fun MixCard(
    mix: SavedMix,
    onPlay: () -> Unit,
    onRename: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clickable { onPlay() },
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_media_play),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(16.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = mix.name,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val countText = pluralStringResource(
                    R.plurals.mix_sounds_count,
                    mix.sounds.size,
                    mix.sounds.size
                )
                Text(
                    text = if (mix.isBuiltIn) {
                        "${stringResource(R.string.built_in_preset)} • $countText"
                    } else {
                        countText
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                )
            }
            if (onRename != null) {
                IconButton(onClick = onRename) {
                    Icon(
                        painter = painterResource(R.drawable.ic_edit),
                        contentDescription = stringResource(R.string.rename_mix),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            if (onDelete != null) {
                IconButton(onClick = onDelete) {
                    Icon(
                        painter = painterResource(R.drawable.ic_delete),
                        contentDescription = stringResource(R.string.delete),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun ExpandableSoundGroup(
    groupName: String,
    sounds: List<ButtonData>,
    viewModel: MainViewModel,
    defaultExpanded: Boolean = false,
    headerAction: (@Composable () -> Unit)? = null,
    emptyContent: (@Composable () -> Unit)? = null,
    footerContent: (@Composable () -> Unit)? = null,
    onRenameCustomSound: ((ButtonData) -> Unit)? = null,
    onDeleteCustomSound: ((ButtonData) -> Unit)? = null
) {
    var isExpanded by rememberSaveable { mutableStateOf(defaultExpanded) }
    val playingCount = sounds.count { it.isPlaying.value }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        shape = RoundedCornerShape(18.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
        )
    ) {
        Column {
            ListItem(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { isExpanded = !isExpanded },
                trailingContent = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (playingCount > 0) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = pluralStringResource(
                                        R.plurals.active_badge,
                                        playingCount,
                                        playingCount
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        headerAction?.invoke()
                        IconButton(onClick = { isExpanded = !isExpanded }) {
                            Icon(
                                painter = painterResource(
                                    id = if (isExpanded) R.drawable.baseline_expand_less_24 else R.drawable.baseline_expand_more_24
                                ),
                                contentDescription = stringResource(
                                    id = if (isExpanded) R.string.collapse else R.string.expand
                                )
                            )
                        }
                    }
                }
            ) {
                Text(
                    text = groupName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                    if (sounds.isEmpty() && emptyContent != null) {
                        emptyContent()
                    } else {
                        val context = LocalContext.current
                        sounds.forEach { buttonData ->
                            SoundButton(
                                buttonData = buttonData,
                                viewModel = viewModel,
                                context = context,
                                onRename = if (buttonData.isCustom) {
                                    { onRenameCustomSound?.invoke(buttonData) }
                                } else null,
                                onDelete = if (buttonData.isCustom) {
                                    { onDeleteCustomSound?.invoke(buttonData) }
                                } else null
                            )
                        }
                        footerContent?.invoke()
                    }
                }
            }
        }
    }
}

@Composable
fun SoundButton(
    buttonData: ButtonData,
    viewModel: MainViewModel,
    context: Context,
    onRename: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null
) {
    val sliderState = remember(buttonData.key) { SliderState(value = buttonData.volume) }
    val panSliderState = remember(buttonData.key) {
        SliderState(value = buttonData.pan, trackRange = -1f..1f)
    }
    LaunchedEffect(buttonData.volume) {
        if (sliderState.value != buttonData.volume) {
            sliderState.value = buttonData.volume
        }
    }
    LaunchedEffect(buttonData.pan) {
        if (panSliderState.value != buttonData.pan) {
            panSliderState.value = buttonData.pan
        }
    }

    val isPlaying = buttonData.isPlaying.value
    val isFavorite = buttonData.isFavorite.value

    val backgroundColor by animateColorAsState(
        targetValue = if (isPlaying) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surface
        },
        animationSpec = tween(durationMillis = 250),
        label = "soundCardBg"
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        shape = RoundedCornerShape(14.dp),
        color = backgroundColor,
        tonalElevation = if (isPlaying) 4.dp else 1.dp
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { viewModel.toggleSound(buttonData, context) }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(
                            if (isPlaying) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.secondaryContainer
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(
                            id = if (isPlaying) R.drawable.ic_media_pause else R.drawable.ic_media_play
                        ),
                        contentDescription = null,
                        tint = if (isPlaying) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = buttonData.label,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (isPlaying) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurface,
                    fontWeight = if (isPlaying) FontWeight.Medium else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (onRename != null) {
                    IconButton(onClick = onRename) {
                        Icon(
                            painter = painterResource(R.drawable.ic_edit),
                            contentDescription = stringResource(R.string.rename_sound),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                if (onDelete != null) {
                    IconButton(onClick = onDelete) {
                        Icon(
                            painter = painterResource(R.drawable.ic_delete),
                            contentDescription = stringResource(R.string.delete),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                IconButton(onClick = { viewModel.toggleFavorite(buttonData, context) }) {
                    Icon(
                        painter = painterResource(
                            id = if (isFavorite) R.drawable.ic_star else R.drawable.ic_star_outline
                        ),
                        contentDescription = stringResource(
                            id = if (isFavorite) R.string.remove_from_favorites else R.string.add_to_favorites
                        ),
                        tint = if (isFavorite) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            AnimatedVisibility(
                visible = isPlaying,
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Slider(
                            state = sliderState,
                            onValueChange = { newValue ->
                                sliderState.value = newValue
                                viewModel.setVolume(buttonData, newValue)
                            },
                            onValueChangeFinished = { viewModel.persistSoundVolumes() },
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(
                                R.string.volume_percent,
                                (sliderState.value * 100).roundToInt()
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.width(36.dp)
                        )
                    }
                    StereoPanRow(
                        panSliderState = panSliderState,
                        onPanChange = { newPan ->
                            panSliderState.value = newPan
                            viewModel.setPan(buttonData, newPan)
                        },
                        onPanChangeFinished = { viewModel.persistSoundPans() }
                    )
                }
            }
        }
    }
}

@Composable
fun StereoPanRow(
    panSliderState: SliderState,
    onPanChange: (Float) -> Unit,
    onPanChangeFinished: () -> Unit
) {
    val label = when {
        abs(panSliderState.value) < 0.05f -> stringResource(R.string.pan_center)
        panSliderState.value < 0f -> "${stringResource(R.string.pan_left)} ${(abs(panSliderState.value) * 100).roundToInt()}"
        else -> "${stringResource(R.string.pan_right)} ${(panSliderState.value * 100).roundToInt()}"
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(R.string.stereo_pan),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
            modifier = Modifier.width(52.dp)
        )
        Slider(
            state = panSliderState,
            onValueChange = { raw ->
                // Snap subtly to center when very close to 0
                val snapped = if (abs(raw) < 0.06f) 0f else raw
                onPanChange(snapped)
            },
            onValueChangeFinished = onPanChangeFinished,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.width(36.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TopAppBarContent(
    onTimerClick: () -> Unit,
    onAdd15Minutes: () -> Unit,
    onSettingsClick: () -> Unit,
    remainingTime: Int?,
    onCancelTimer: () -> Unit
) {
    TopAppBar(
        title = {
            Text(
                text = stringResource(R.string.app_name),
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.5.sp
            )
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = Color.Transparent,
            titleContentColor = Color.White,
            actionIconContentColor = Color.White
        ),
        actions = {
            if (remainingTime != null) {
                val locale = LocalConfiguration.current.locales[0]
                val formattedTime = SleepTimerUtils.formatRemainingTime(remainingTime, locale)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White.copy(alpha = 0.2f),
                    modifier = Modifier.padding(end = 4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(start = 10.dp, end = 2.dp, top = 2.dp, bottom = 2.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.remaining_time, formattedTime),
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            modifier = Modifier.clickable { onAdd15Minutes() }
                        )
                        IconButton(
                            onClick = onCancelTimer,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.cancel_timer),
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
            IconButton(onClick = onTimerClick) {
                Icon(
                    painter = painterResource(R.drawable.ic_sleep_timer),
                    contentDescription = stringResource(R.string.sleep_timer)
                )
            }
            IconButton(onClick = onSettingsClick) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = stringResource(R.string.settings)
                )
            }
        }
    )
}

@Composable
fun Modifier.verticalScrollbar(
    scrollState: ScrollState,
    widthDp: Float = 4f
): Modifier {
    val targetAlpha = when {
        scrollState.maxValue <= 0 -> 0f
        scrollState.isScrollInProgress -> 0.9f
        else -> 0.5f
    }
    val alpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = tween(durationMillis = 250),
        label = "scrollbarAlpha"
    )

    return drawWithContent {
        drawContent()
        if (alpha > 0f && scrollState.maxValue > 0) {
            val viewportHeight = size.height
            val totalContentHeight = viewportHeight + scrollState.maxValue
            val scrollbarWidthPx = widthDp.dp.toPx()
            val minThumbHeightPx = 28.dp.toPx()
            val thumbHeight = ((viewportHeight / totalContentHeight) * viewportHeight)
                .coerceIn(minThumbHeightPx, viewportHeight)
            val scrollFraction = scrollState.value.toFloat() / scrollState.maxValue.toFloat()
            val thumbOffsetY = scrollFraction * (viewportHeight - thumbHeight)
            val rightPaddingPx = 4.dp.toPx()

            drawRoundRect(
                color = Color.White.copy(alpha = alpha),
                topLeft = Offset(
                    x = size.width - scrollbarWidthPx - rightPaddingPx,
                    y = thumbOffsetY
                ),
                size = Size(width = scrollbarWidthPx, height = thumbHeight),
                cornerRadius = CornerRadius(scrollbarWidthPx / 2f, scrollbarWidthPx / 2f)
            )
        }
    }
}
