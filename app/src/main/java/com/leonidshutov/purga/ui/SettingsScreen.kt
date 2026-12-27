package com.leonidshutov.purga.ui

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.leonidshutov.purga.BuildConfig
import com.leonidshutov.purga.MainViewModel
import com.leonidshutov.purga.R
import com.leonidshutov.purga.SoundPreferences
import timber.log.Timber
import kotlin.math.roundToInt

private const val PRIVACY_POLICY_URL = "https://github.com/LeonidShutov/Purga/blob/main/PRIVACY.md"
private const val SOUND_CREDITS_URL = "https://github.com/LeonidShutov/Purga/blob/main/SOUND_CREDITS.md"

@Composable
fun SettingsScreen(
    onLanguageClick: () -> Unit,
    onThemeClick: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onDismiss: () -> Unit,
    viewModel: MainViewModel
) {
    val context = LocalContext.current
    val playInBackground by viewModel.playInBackground
    val fadeDurationSeconds by viewModel.fadeDurationSeconds
    val mixWithOtherApps by viewModel.mixWithOtherApps
    val autoResume by viewModel.autoResumeOnLaunch
    val keepScreenOn by viewModel.keepScreenOn
    val masterVolume by viewModel.masterVolume
    val volumesResetMessage = stringResource(R.string.volumes_reset)

    val masterSliderState = remember { SliderState(value = masterVolume) }
    LaunchedEffect(masterVolume) {
        if (masterSliderState.value != masterVolume) {
            masterSliderState.value = masterVolume
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .padding(16.dp)
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(24.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { }
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.settings),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold
            )
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.close),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        SettingsSectionHeader(stringResource(R.string.section_appearance))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FilledTonalButton(
                onClick = onLanguageClick,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(stringResource(R.string.language))
            }
            FilledTonalButton(
                onClick = onThemeClick,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(stringResource(R.string.theme))
            }
        }

        Spacer(modifier = Modifier.height(18.dp))
        SettingsSectionHeader(stringResource(R.string.section_audio))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.master_volume),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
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
                viewModel.setMasterVolume(newValue, context)
            },
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.fade_duration),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SoundPreferences.FADE_OPTIONS_SECONDS.forEach { seconds ->
                FilterChip(
                    selected = fadeDurationSeconds == seconds,
                    onClick = { viewModel.setFadeDurationSeconds(seconds) },
                    label = {
                        Text(
                            if (seconds == 0) stringResource(R.string.fade_off)
                            else stringResource(R.string.fade_seconds, seconds)
                        )
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        SettingsSwitchRow(
            title = stringResource(R.string.play_in_background),
            checked = playInBackground,
            onCheckedChange = { viewModel.setPlayInBackground(it) }
        )
        SettingsSwitchRow(
            title = stringResource(R.string.mix_with_other_apps),
            subtitle = stringResource(R.string.mix_with_other_apps_desc),
            checked = mixWithOtherApps,
            onCheckedChange = { viewModel.setMixWithOtherApps(it, context) }
        )
        SettingsSwitchRow(
            title = stringResource(R.string.auto_resume),
            subtitle = stringResource(R.string.auto_resume_desc),
            checked = autoResume,
            onCheckedChange = { viewModel.setAutoResumeOnLaunch(it) }
        )

        OutlinedButton(
            onClick = {
                viewModel.resetAllVolumes(context)
                Toast.makeText(context, volumesResetMessage, Toast.LENGTH_SHORT).show()
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text(stringResource(R.string.reset_volumes))
        }

        Spacer(modifier = Modifier.height(18.dp))
        SettingsSectionHeader(stringResource(R.string.section_display))

        SettingsSwitchRow(
            title = stringResource(R.string.keep_screen_on),
            subtitle = stringResource(R.string.keep_screen_on_desc),
            checked = keepScreenOn,
            onCheckedChange = { viewModel.setKeepScreenOn(it) }
        )

        Spacer(modifier = Modifier.height(18.dp))
        SettingsSectionHeader(stringResource(R.string.section_backup))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FilledTonalButton(
                onClick = onExportBackup,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(stringResource(R.string.export_backup))
            }
            FilledTonalButton(
                onClick = onImportBackup,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(stringResource(R.string.import_backup))
            }
        }
        Text(
            text = stringResource(R.string.backup_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
            modifier = Modifier.padding(top = 8.dp)
        )

        Spacer(modifier = Modifier.height(18.dp))
        SettingsSectionHeader(stringResource(R.string.section_about))

        Text(
            text = stringResource(R.string.app_version, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
            modifier = Modifier.padding(vertical = 4.dp)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            TextButton(
                onClick = {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, PRIVACY_POLICY_URL.toUri()))
                    }.onFailure { e ->
                        Timber.w(e, "Could not open privacy policy URL")
                    }
                },
                contentPadding = PaddingValues(0.dp)
            ) {
                Text(stringResource(R.string.privacy_policy))
            }
            TextButton(
                onClick = {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, SOUND_CREDITS_URL.toUri()))
                    }.onFailure { e ->
                        Timber.w(e, "Could not open sound credits URL")
                    }
                },
                contentPadding = PaddingValues(0.dp)
            ) {
                Text(stringResource(R.string.sound_credits))
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Button(
            onClick = onDismiss,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text(text = stringResource(R.string.close))
        }
    }
}

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(bottom = 8.dp)
    )
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f)
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}
