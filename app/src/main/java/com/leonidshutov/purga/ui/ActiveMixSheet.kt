package com.leonidshutov.purga.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.leonidshutov.purga.ButtonData
import com.leonidshutov.purga.MainViewModel
import com.leonidshutov.purga.R
import kotlin.math.roundToInt

@Composable
fun ActiveMixSheetContent(
    activeSounds: List<ButtonData>,
    masterVolume: Float,
    onMasterVolumeChange: (Float) -> Unit,
    onSaveMixClick: () -> Unit,
    viewModel: MainViewModel,
    onStopAll: () -> Unit
) {
    val context = LocalContext.current
    val masterSliderState = remember { SliderState(value = masterVolume) }
    LaunchedEffect(masterVolume) {
        if (masterSliderState.value != masterVolume) {
            masterSliderState.value = masterVolume
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.active_mix),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilledTonalButton(onClick = onSaveMixClick) {
                    Icon(
                        painter = painterResource(R.drawable.ic_save),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.save_mix))
                }
                TextButton(onClick = onStopAll) {
                    Text(stringResource(R.string.stop_all))
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.master_volume),
                style = MaterialTheme.typography.labelLarge
            )
            Text(
                text = stringResource(R.string.volume_percent, (masterVolume * 100).roundToInt()),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            state = masterSliderState,
            onValueChange = { newValue ->
                masterSliderState.value = newValue
                onMasterVolumeChange(newValue)
            },
            modifier = Modifier.fillMaxWidth()
        )

        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

        activeSounds.forEach { buttonData ->
            val volSliderState = remember(buttonData.key) { SliderState(value = buttonData.volume) }
            val panSliderState = remember(buttonData.key) {
                SliderState(value = buttonData.pan, trackRange = -1f..1f)
            }
            LaunchedEffect(buttonData.volume) {
                if (volSliderState.value != buttonData.volume) {
                    volSliderState.value = buttonData.volume
                }
            }
            LaunchedEffect(buttonData.pan) {
                if (panSliderState.value != buttonData.pan) {
                    panSliderState.value = buttonData.pan
                }
            }

            Column(modifier = Modifier.padding(vertical = 6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = buttonData.label,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.volume_percent, (volSliderState.value * 100).roundToInt()),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    IconButton(onClick = { viewModel.pauseSound(buttonData, context) }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_media_pause),
                            contentDescription = stringResource(R.string.pause)
                        )
                    }
                }
                Slider(
                    state = volSliderState,
                    onValueChange = { newValue ->
                        volSliderState.value = newValue
                        viewModel.setVolume(buttonData, newValue)
                    },
                    onValueChangeFinished = { viewModel.persistSoundVolumes() },
                    modifier = Modifier.fillMaxWidth()
                )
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
