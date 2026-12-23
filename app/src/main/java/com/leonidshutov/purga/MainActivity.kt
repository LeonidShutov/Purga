package com.leonidshutov.purga

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.leonidshutov.purga.ui.theme.PurgaTheme
import timber.log.Timber
import kotlin.math.roundToInt

private const val PRIVACY_POLICY_URL = "https://github.com/LeonidShutov/Purga/blob/main/PRIVACY.md"

class MainActivity : ComponentActivity() {
    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            Timber.d("Notification permission granted")
            ForegroundService.sync(this)
        } else {
            Timber.d("Notification permission denied")
            Toast.makeText(
                this,
                getString(R.string.notification_permission_required),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private val themeManager by lazy { ThemeManager(this) }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LanguageManager.applyLocale(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (BuildConfig.DEBUG && Timber.forest().isEmpty()) {
            Timber.plant(Timber.DebugTree())
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        setContent {
            val darkTheme = when (themeManager.getSelectedTheme()) {
                "dark" -> true
                "light" -> false
                else -> isSystemInDarkTheme()
            }
            PurgaTheme(
                darkTheme = darkTheme,
                dynamicColor = false
            ) {
                MainScreen(
                    darkTheme = darkTheme,
                    onThemeSelected = { theme ->
                        themeManager.setSelectedTheme(theme)
                        recreate()
                    }
                )
            }
        }
    }
}

val timerDurations = listOf(10, 30, 60, 180)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    viewModel: MainViewModel = viewModel(),
    darkTheme: Boolean = isSystemInDarkTheme(),
    onThemeSelected: (String) -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity

    var showTimerDialog by remember { mutableStateOf(false) }
    var showSettingsScreen by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }
    var showActiveMixSheet by remember { mutableStateOf(false) }
    var soundToRename by remember { mutableStateOf<ButtonData?>(null) }
    var soundToDelete by remember { mutableStateOf<ButtonData?>(null) }

    val remainingTime by viewModel.remainingTimeSeconds
    val keepScreenOn by viewModel.keepScreenOn
    val masterVolume by viewModel.masterVolume

    val noSoundsSelectedMessage = stringResource(R.string.no_sounds_selected)
    val noFavoritesMessage = stringResource(R.string.no_favorites_yet)
    val customSoundErrorMessage = stringResource(R.string.custom_sound_error)
    val customAddedTemplate = stringResource(R.string.custom_sound_added)

    val importSoundLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val result = viewModel.importCustomSound(uri, context)
            result.onSuccess { added ->
                Toast.makeText(
                    context,
                    String.format(customAddedTemplate, added.label),
                    Toast.LENGTH_SHORT
                ).show()
            }.onFailure {
                Toast.makeText(context, customSoundErrorMessage, Toast.LENGTH_LONG).show()
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.initialize(context)
    }

    LaunchedEffect(keepScreenOn, activity) {
        activity?.window?.let { window ->
            if (keepScreenOn) {
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            } else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }

    ObserveLifecycle(
        lifecycleOwner = LocalLifecycleOwner.current,
        context = context,
        viewModel = viewModel
    )

    BackHandler(enabled = showSettingsScreen) {
        showSettingsScreen = false
    }

    val backgroundColors = if (darkTheme) {
        listOf(
            Color(0xFF0B1C0F),
            Color(0xFF142E1A),
            Color(0xFF0A160D)
        )
    } else {
        listOf(
            Color(0xFF2E7D32),
            Color(0xFF56A05B),
            Color(0xFF1F5B24)
        )
    }

    val allSounds = viewModel.mediaPlayersMap.values.toList()
    val activeSounds = allSounds.filter { it.isPlaying.value }.sortedBy { it.label }
    val favoriteSounds = allSounds.filter { it.isFavorite.value }.sortedBy { it.label }
    val customSounds = allSounds.filter { it.isCustom }.sortedBy { it.label }
    val isAnySoundPlaying = activeSounds.isNotEmpty()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(brush = Brush.verticalGradient(colors = backgroundColors))
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            TopAppBarContent(
                onTimerClick = { showTimerDialog = true },
                onSettingsClick = { showSettingsScreen = true },
                remainingTime = remainingTime,
                onCancelTimer = { viewModel.cancelTimer() }
            )

            // Quick Play / Stop All + Play Favorites action row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        if (isAnySoundPlaying) {
                            viewModel.stopAllPlayers(context)
                        } else if (!viewModel.resumePlayers(context)) {
                            Toast.makeText(context, noSoundsSelectedMessage, Toast.LENGTH_SHORT).show()
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isAnySoundPlaying) {
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.95f)
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        },
                        contentColor = if (isAnySoundPlaying) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        }
                    )
                ) {
                    Icon(
                        painter = painterResource(
                            id = if (isAnySoundPlaying) R.drawable.ic_stop else R.drawable.ic_media_play
                        ),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(if (isAnySoundPlaying) R.string.stop_all else R.string.play),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                FilledTonalButton(
                    onClick = {
                        if (!viewModel.playFavorites(context)) {
                            Toast.makeText(context, noFavoritesMessage, Toast.LENGTH_SHORT).show()
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = Color.White.copy(alpha = if (darkTheme) 0.14f else 0.22f),
                        contentColor = Color.White
                    )
                ) {
                    Icon(
                        painter = painterResource(
                            id = if (favoriteSounds.isNotEmpty()) R.drawable.ic_star else R.drawable.ic_star_outline
                        ),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.favorites),
                        maxLines = 1
                    )
                }
            }

            SoundGroups(
                allSounds = allSounds,
                favoriteSounds = favoriteSounds,
                customSounds = customSounds,
                viewModel = viewModel,
                onAddCustomSound = {
                    importSoundLauncher.launch(
                        arrayOf("audio/mpeg", "audio/mp3", "audio/mp4", "audio/x-m4a", "audio/ogg", "audio/wav", "audio/*")
                    )
                },
                onRenameCustomSound = { soundToRename = it },
                onDeleteCustomSound = { soundToDelete = it },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                bottomContentPadding = if (isAnySoundPlaying) 96.dp else 16.dp
            )
        }

        // Sticky Now Playing bottom mini-bar
        AnimatedVisibility(
            visible = isAnySoundPlaying,
            enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom),
            exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
                )
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            NowPlayingBar(
                activeSounds = activeSounds,
                onClick = { showActiveMixSheet = true },
                onStopAll = { viewModel.stopAllPlayers(context) }
            )
        }

        if (showSettingsScreen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { showSettingsScreen = false }
            ) {
                SettingsScreen(
                    onLanguageClick = {
                        showSettingsScreen = false
                        showLanguageDialog = true
                    },
                    onThemeClick = {
                        showSettingsScreen = false
                        showThemeDialog = true
                    },
                    onDismiss = { showSettingsScreen = false },
                    viewModel = viewModel
                )
            }
        }
    }

    if (showActiveMixSheet) {
        ModalBottomSheet(
            onDismissRequest = { showActiveMixSheet = false }
        ) {
            ActiveMixSheetContent(
                activeSounds = activeSounds,
                masterVolume = masterVolume,
                onMasterVolumeChange = { viewModel.setMasterVolume(it, context) },
                viewModel = viewModel,
                onStopAll = {
                    viewModel.stopAllPlayers(context)
                    showActiveMixSheet = false
                }
            )
        }
    }

    if (showTimerDialog) {
        SleepTimerDialog(
            onTimerSelected = { duration ->
                viewModel.startTimer(duration, context)
                showTimerDialog = false
            },
            onDismiss = { showTimerDialog = false }
        )
    }

    if (showLanguageDialog) {
        LanguageSelectionDialog(
            onLanguageSelected = { languageCode ->
                setAppLanguage(context, languageCode)
                showLanguageDialog = false
            },
            onDismiss = { showLanguageDialog = false }
        )
    }

    if (showThemeDialog) {
        ThemeSelectionDialog(
            onThemeSelected = { theme ->
                onThemeSelected(theme)
                showThemeDialog = false
            },
            onDismiss = { showThemeDialog = false }
        )
    }

    soundToRename?.let { target ->
        RenameSoundDialog(
            currentName = target.label,
            onConfirm = { newName ->
                viewModel.renameCustomSound(target.key, newName, context)
                soundToRename = null
            },
            onDismiss = { soundToRename = null }
        )
    }

    soundToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { soundToDelete = null },
            title = { Text(stringResource(R.string.delete_sound_title)) },
            text = { Text(stringResource(R.string.delete_sound_message, target.label)) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteCustomSound(target.key, context)
                        soundToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { soundToDelete = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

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
fun ActiveMixSheetContent(
    activeSounds: List<ButtonData>,
    masterVolume: Float,
    onMasterVolumeChange: (Float) -> Unit,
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
            TextButton(onClick = onStopAll) {
                Text(stringResource(R.string.stop_all))
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Master volume slider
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
            val sliderState = remember(buttonData.key) { SliderState(value = buttonData.volume) }
            Column(modifier = Modifier.padding(vertical = 4.dp)) {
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
                    IconButton(onClick = { viewModel.pauseSound(buttonData, context) }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_media_pause),
                            contentDescription = stringResource(R.string.pause)
                        )
                    }
                }
                Slider(
                    state = sliderState,
                    onValueChange = { newValue ->
                        sliderState.value = newValue
                        viewModel.setVolume(buttonData, newValue)
                    },
                    onValueChangeFinished = { viewModel.persistSoundVolumes() },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

private fun MainViewModel.pauseSound(buttonData: ButtonData, context: Context) {
    SoundManager.pauseSound(buttonData, context)
}

@Composable
fun SettingsScreen(
    onLanguageClick: () -> Unit,
    onThemeClick: () -> Unit,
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

        // Master volume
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
        SettingsSectionHeader(stringResource(R.string.section_about))

        Text(
            text = stringResource(R.string.app_version, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
            modifier = Modifier.padding(vertical = 4.dp)
        )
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

@Composable
fun ThemeSelectionDialog(
    onThemeSelected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val themes = listOf(
        "system" to stringResource(R.string.system_theme),
        "light" to stringResource(R.string.light_theme),
        "dark" to stringResource(R.string.dark_theme)
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.theme)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                themes.forEach { (themeCode, themeName) ->
                    Button(
                        onClick = {
                            onThemeSelected(themeCode)
                            onDismiss()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    ) {
                        Text(themeName)
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
fun LanguageSelectionDialog(
    onLanguageSelected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val languages = listOf(
        "system" to stringResource(R.string.system_language),
        "en" to stringResource(R.string.english),
        "ru" to stringResource(R.string.russian)
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.language)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                languages.forEach { (code, name) ->
                    Button(
                        onClick = {
                            onLanguageSelected(code)
                            onDismiss()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    ) {
                        Text(name)
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
fun RenameSoundDialog(
    currentName: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(currentName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.rename_sound)) },
        text = {
            TextField(
                value = name,
                onValueChange = { name = it.take(60) },
                label = { Text(stringResource(R.string.sound_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name) },
                enabled = name.trim().isNotEmpty()
            ) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
fun SleepTimerDialog(
    onTimerSelected: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var customDuration by remember { mutableStateOf("") }
    val parsedDuration = SleepTimerUtils.parseCustomMinutes(customDuration)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.set_sleep_timer)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                timerDurations.forEach { duration ->
                    Button(
                        onClick = { onTimerSelected(duration) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    ) {
                        Text("$duration ${stringResource(R.string.minutes)}")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                TextField(
                    value = customDuration,
                    onValueChange = { input ->
                        customDuration = input.filter { it.isDigit() }.take(4)
                    },
                    label = { Text(stringResource(R.string.custom_duration)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions.Default.copy(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        if (parsedDuration != null) {
                            onTimerSelected(parsedDuration)
                        }
                    },
                    enabled = parsedDuration != null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                ) {
                    Text(stringResource(R.string.set_custom_timer))
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
fun SoundGroups(
    allSounds: List<ButtonData>,
    favoriteSounds: List<ButtonData>,
    customSounds: List<ButtonData>,
    viewModel: MainViewModel,
    onAddCustomSound: () -> Unit,
    onRenameCustomSound: (ButtonData) -> Unit,
    onDeleteCustomSound: (ButtonData) -> Unit,
    modifier: Modifier = Modifier,
    bottomContentPadding: androidx.compose.ui.unit.Dp = 16.dp
) {
    val builtInSounds = allSounds.filterNot { it.isCustom }
    val groups = listOf(
        "birds" to (stringResource(R.string.group_birds) to builtInSounds.filter { it.fileName.startsWith("bird") }.sortedBy { it.label }),
        "water" to (stringResource(R.string.group_water) to builtInSounds.filter { it.fileName.startsWith("water") }.sortedBy { it.label }),
        "forest" to (stringResource(R.string.group_forest) to builtInSounds.filter { it.fileName.startsWith("forest") }.sortedBy { it.label }),
        "weather" to (stringResource(R.string.group_weather) to builtInSounds.filter { it.fileName.startsWith("weather") }.sortedBy { it.label }),
        "animals" to (stringResource(R.string.group_animals) to builtInSounds.filter { it.fileName.startsWith("animal") }.sortedBy { it.label })
    )
    val scrollState = rememberScrollState()

    Column(
        modifier = modifier
            .verticalScrollbar(scrollState)
            .verticalScroll(scrollState)
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
            )
            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = bottomContentPadding)
    ) {
        if (favoriteSounds.isNotEmpty()) {
            key("favorites") {
                ExpandableSoundGroup(
                    groupName = stringResource(R.string.favorites),
                    sounds = favoriteSounds,
                    viewModel = viewModel,
                    defaultExpanded = true,
                    onRenameCustomSound = onRenameCustomSound,
                    onDeleteCustomSound = onDeleteCustomSound
                )
            }
        }

        groups.forEach { (id, pair) ->
            key(id) {
                ExpandableSoundGroup(
                    groupName = pair.first,
                    sounds = pair.second,
                    viewModel = viewModel
                )
            }
        }

        key("custom") {
            ExpandableSoundGroup(
                groupName = stringResource(R.string.group_custom),
                sounds = customSounds,
                viewModel = viewModel,
                headerAction = {
                    IconButton(onClick = onAddCustomSound) {
                        Icon(
                            painter = painterResource(R.drawable.ic_add),
                            contentDescription = stringResource(R.string.add_custom_sound)
                        )
                    }
                },
                emptyContent = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = stringResource(R.string.no_custom_sounds),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        FilledTonalButton(
                            onClick = onAddCustomSound,
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_add),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.add_custom_sound))
                        }
                    }
                },
                footerContent = {
                    if (customSounds.isNotEmpty()) {
                        TextButton(
                            onClick = onAddCustomSound,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_add),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.add_custom_sound))
                        }
                    }
                },
                onRenameCustomSound = onRenameCustomSound,
                onDeleteCustomSound = onDeleteCustomSound
            )
        }
    }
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
    LaunchedEffect(buttonData.volume) {
        if (sliderState.value != buttonData.volume) {
            sliderState.value = buttonData.volume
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
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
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
                            (buttonData.volume * 100).roundToInt()
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.width(36.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TopAppBarContent(
    onTimerClick: () -> Unit,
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
                            color = Color.White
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

fun setAppLanguage(context: Context, languageCode: String) {
    LanguageManager.setSelectedLanguage(context, languageCode)
    (context as? Activity)?.recreate()
}

@Composable
fun ObserveLifecycle(
    lifecycleOwner: LifecycleOwner,
    context: Context,
    viewModel: MainViewModel
) {
    val activity = context as? Activity
    DisposableEffect(lifecycleOwner, activity, viewModel) {
        val lifecycleObserver = LifecycleEventObserver { _, event ->
            val isChangingConfigurations = activity?.isChangingConfigurations == true
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    if (!isChangingConfigurations && !viewModel.playInBackground.value) {
                        Timber.d("App backgrounded with background playback disabled; stopping sounds.")
                        viewModel.stopAllPlayers(context)
                    }
                }
                Lifecycle.Event.ON_DESTROY -> {
                    if (!isChangingConfigurations &&
                        (!viewModel.playInBackground.value || !SoundManager.isAnySoundPlaying())
                    ) {
                        Timber.d("Activity destroyed; stopping sounds and foreground service.")
                        viewModel.stopAllPlayers(context)
                    }
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
        }
    }
}

@Preview(showBackground = true)
@Composable
fun DefaultPreview() {
    MainScreen(onThemeSelected = {})
}
