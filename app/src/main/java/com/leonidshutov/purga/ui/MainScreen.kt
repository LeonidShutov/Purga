package com.leonidshutov.purga.ui

import android.app.Activity
import android.content.Context
import android.net.Uri
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.leonidshutov.purga.ButtonData
import com.leonidshutov.purga.MainActivity
import com.leonidshutov.purga.MainViewModel
import com.leonidshutov.purga.R
import com.leonidshutov.purga.SavedMix
import com.leonidshutov.purga.SavedMixCodec
import com.leonidshutov.purga.SoundManager
import com.leonidshutov.purga.setAppLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.ByteArrayOutputStream

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    viewModel: MainViewModel = viewModel(),
    darkTheme: Boolean = isSystemInDarkTheme(),
    onThemeSelected: (String) -> Unit
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val activity = context as? Activity

    var showTimerDialog by remember { mutableStateOf(false) }
    var showSettingsScreen by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }
    var showActiveMixSheet by remember { mutableStateOf(false) }
    var showSaveMixDialog by remember { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }

    var soundToRename by remember { mutableStateOf<ButtonData?>(null) }
    var soundToDelete by remember { mutableStateOf<ButtonData?>(null) }
    var mixToRename by remember { mutableStateOf<SavedMix?>(null) }
    var mixToDelete by remember { mutableStateOf<SavedMix?>(null) }

    val remainingTime by viewModel.remainingTimeSeconds
    val keepScreenOn by viewModel.keepScreenOn
    val masterVolume by viewModel.masterVolume
    val lastCustomTimerMinutes by viewModel.lastCustomTimerMinutes

    val coroutineScope = rememberCoroutineScope()
    val noSoundsSelectedMessage = stringResource(R.string.no_sounds_selected)
    val noFavoritesMessage = stringResource(R.string.no_favorites_yet)
    val customSoundErrorMessage = stringResource(R.string.custom_sound_error)
    val timerAdded15Message = stringResource(R.string.timer_added_15)
    val mixDeletedMessage = stringResource(R.string.mix_deleted)
    val backupExportedMessage = stringResource(R.string.backup_exported)
    val backupErrorMessage = stringResource(R.string.backup_error)
    val playbackError by SoundManager.playbackError

    LaunchedEffect(playbackError) {
        val err = playbackError ?: return@LaunchedEffect
        Toast.makeText(
            context,
            resources.getString(R.string.playback_error, err.second),
            Toast.LENGTH_LONG
        ).show()
        SoundManager.clearPlaybackError()
    }

    val importSoundLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            coroutineScope.launch {
                val result = withContext(Dispatchers.IO) {
                    viewModel.importCustomSound(uri, context)
                }
                result.onSuccess { added ->
                    Toast.makeText(
                        context,
                        resources.getString(R.string.custom_sound_added, added.label),
                        Toast.LENGTH_SHORT
                    ).show()
                }.onFailure {
                    Toast.makeText(context, customSoundErrorMessage, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            coroutineScope.launch {
                val json = viewModel.exportBackupJson(context)
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(json.toByteArray(Charsets.UTF_8))
                        } ?: error("Output stream unavailable")
                    }
                }
                result.onSuccess {
                    Toast.makeText(context, backupExportedMessage, Toast.LENGTH_SHORT).show()
                }.onFailure { e ->
                    Timber.e(e, "Failed to export backup")
                    Toast.makeText(context, backupErrorMessage, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            coroutineScope.launch {
                val readResult = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            val buf = ByteArray(SavedMixCodec.MAX_BACKUP_BYTES + 1)
                            val out = ByteArrayOutputStream()
                            while (true) {
                                val read = input.read(buf)
                                if (read <= 0) break
                                out.write(buf, 0, read)
                                if (out.size() > SavedMixCodec.MAX_BACKUP_BYTES) {
                                    error("Backup file exceeds size limit")
                                }
                            }
                            out.toString(Charsets.UTF_8.name())
                        } ?: error("Input stream unavailable")
                    }
                }
                readResult.mapCatching { json ->
                    viewModel.importBackupJson(json, context).getOrThrow()
                }.onSuccess { newMixCount ->
                    Toast.makeText(
                        context,
                        resources.getString(R.string.backup_imported, newMixCount),
                        Toast.LENGTH_SHORT
                    ).show()
                }.onFailure { e ->
                    Timber.e(e, "Failed to import backup")
                    Toast.makeText(context, backupErrorMessage, Toast.LENGTH_LONG).show()
                }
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
    // Observe savedMixes snapshot state so recomposition triggers on add/rename/delete
    @Suppress("UNUSED_VARIABLE")
    val userMixCount = viewModel.savedMixes.size
    val allMixes = viewModel.getAllMixes(context)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(brush = Brush.verticalGradient(colors = backgroundColors))
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            TopAppBarContent(
                onTimerClick = { showTimerDialog = true },
                onAdd15Minutes = {
                    viewModel.addTimerMinutes(15, context)
                    Toast.makeText(context, timerAdded15Message, Toast.LENGTH_SHORT).show()
                },
                onSettingsClick = { showSettingsScreen = true },
                remainingTime = remainingTime,
                onCancelTimer = { viewModel.cancelTimer() }
            )

            // Quick Play / Stop All + Favorites + Random Mix action row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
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
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                FilledTonalIconButton(
                    onClick = {
                        val chosen = viewModel.playRandomMix(context)
                        if (chosen.isNotEmpty()) {
                            Toast.makeText(
                                context,
                                resources.getString(R.string.random_mix_started, chosen.joinToString(", ") { it.label }),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = Color.White.copy(alpha = if (darkTheme) 0.14f else 0.22f),
                        contentColor = Color.White
                    )
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_shuffle),
                        contentDescription = stringResource(R.string.random_mix),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Quick search / filter bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = {
                    Text(
                        text = stringResource(R.string.search_sounds),
                        color = Color.White.copy(alpha = 0.72f)
                    )
                },
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_search),
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(20.dp)
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.clear_search),
                                tint = Color.White
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = Color.White.copy(alpha = 0.75f),
                    unfocusedBorderColor = Color.White.copy(alpha = 0.35f),
                    cursorColor = Color.White,
                    focusedContainerColor = Color.White.copy(alpha = 0.10f),
                    unfocusedContainerColor = Color.White.copy(alpha = 0.08f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            )

            SoundGroups(
                allSounds = allSounds,
                favoriteSounds = favoriteSounds,
                customSounds = customSounds,
                allMixes = allMixes,
                searchQuery = searchQuery,
                viewModel = viewModel,
                onApplyMix = { mix ->
                    val missingCount = mix.sounds.count { viewModel.mediaPlayersMap[it.key] == null }
                    val started = viewModel.applyMix(mix, context)
                    if (!started && missingCount > 0) {
                        Toast.makeText(
                            context,
                            resources.getString(R.string.mix_missing_custom_sounds),
                            Toast.LENGTH_LONG
                        ).show()
                    } else if (started && missingCount > 0) {
                        Toast.makeText(
                            context,
                            resources.getString(R.string.mix_partial_missing_custom_sounds),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                },
                onSaveCurrentMix = { showSaveMixDialog = true },
                onRenameMix = { mixToRename = it },
                onDeleteMix = { mixToDelete = it },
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
                applyBottomInset = !isAnySoundPlaying
            )

            AnimatedVisibility(
                visible = isAnySoundPlaying,
                enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom),
                exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom),
                modifier = Modifier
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
        }

        if (showSettingsScreen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(brush = Brush.verticalGradient(colors = backgroundColors))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { showSettingsScreen = false }
            ) {
                SettingsScreen(
                    onLanguageClick = {
                        showLanguageDialog = true
                    },
                    onThemeClick = {
                        showThemeDialog = true
                    },
                    onExportBackup = {
                        exportBackupLauncher.launch("purga-backup.json")
                    },
                    onImportBackup = {
                        importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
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
                onSaveMixClick = { showSaveMixDialog = true },
                viewModel = viewModel,
                onStopAll = {
                    viewModel.stopAllPlayers(context)
                    showActiveMixSheet = false
                }
            )
        }
    }

    if (showSaveMixDialog) {
        TextInputDialog(
            title = stringResource(R.string.save_mix),
            label = stringResource(R.string.mix_name),
            maxLength = 48,
            onConfirm = { name ->
                val saved = viewModel.saveCurrentAsMix(name, context)
                if (saved != null) {
                    Toast.makeText(
                        context,
                        resources.getString(R.string.mix_saved, saved.name),
                        Toast.LENGTH_SHORT
                    ).show()
                }
                showSaveMixDialog = false
            },
            onDismiss = { showSaveMixDialog = false }
        )
    }

    mixToRename?.let { target ->
        TextInputDialog(
            title = stringResource(R.string.rename_mix),
            label = stringResource(R.string.mix_name),
            initialValue = target.name,
            maxLength = 48,
            onConfirm = { newName ->
                viewModel.renameMix(target.id, newName, context)
                mixToRename = null
            },
            onDismiss = { mixToRename = null }
        )
    }

    mixToDelete?.let { target ->
        ConfirmDeleteDialog(
            title = stringResource(R.string.delete_mix_title),
            message = stringResource(R.string.delete_mix_message, target.name),
            onConfirm = {
                if (viewModel.deleteMix(target.id, context)) {
                    Toast.makeText(context, mixDeletedMessage, Toast.LENGTH_SHORT).show()
                }
                mixToDelete = null
            },
            onDismiss = { mixToDelete = null }
        )
    }

    if (showTimerDialog) {
        SleepTimerDialog(
            lastCustomMinutes = lastCustomTimerMinutes,
            isTimerActive = remainingTime != null,
            onTimerSelected = { duration, isCustom ->
                viewModel.startTimer(duration, context, isCustom = isCustom)
                showTimerDialog = false
            },
            onAdd15Minutes = {
                viewModel.addTimerMinutes(15, context)
                Toast.makeText(context, timerAdded15Message, Toast.LENGTH_SHORT).show()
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
        TextInputDialog(
            title = stringResource(R.string.rename_sound),
            label = stringResource(R.string.sound_name),
            initialValue = target.label,
            onConfirm = { newName ->
                viewModel.renameCustomSound(target.key, newName, context)
                soundToRename = null
            },
            onDismiss = { soundToRename = null }
        )
    }

    soundToDelete?.let { target ->
        ConfirmDeleteDialog(
            title = stringResource(R.string.delete_sound_title),
            message = stringResource(R.string.delete_sound_message, target.label),
            onConfirm = {
                viewModel.deleteCustomSound(target.key, context)
                soundToDelete = null
            },
            onDismiss = { soundToDelete = null }
        )
    }
}

@Composable
private fun SoundGroups(
    allSounds: List<ButtonData>,
    favoriteSounds: List<ButtonData>,
    customSounds: List<ButtonData>,
    allMixes: List<SavedMix>,
    searchQuery: String,
    viewModel: MainViewModel,
    onApplyMix: (SavedMix) -> Unit,
    onSaveCurrentMix: () -> Unit,
    onRenameMix: (SavedMix) -> Unit,
    onDeleteMix: (SavedMix) -> Unit,
    onAddCustomSound: () -> Unit,
    onRenameCustomSound: (ButtonData) -> Unit,
    onDeleteCustomSound: (ButtonData) -> Unit,
    modifier: Modifier = Modifier,
    applyBottomInset: Boolean = true
) {
    val scrollState = rememberScrollState()
    val trimmedQuery = searchQuery.trim()
    val context = LocalContext.current

    Column(
        modifier = modifier
            .verticalScrollbar(scrollState)
            .verticalScroll(scrollState)
            .windowInsetsPadding(
                if (applyBottomInset) {
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
                } else {
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)
                }
            )
            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = if (applyBottomInset) 16.dp else 8.dp)
    ) {
        if (trimmedQuery.isNotEmpty()) {
            val matches = allSounds
                .filter { it.label.contains(trimmedQuery, ignoreCase = true) }
                .sortedBy { it.label }
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
                )
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    if (matches.isEmpty()) {
                        Text(
                            text = stringResource(R.string.no_search_results, trimmedQuery),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    } else {
                        matches.forEach { buttonData ->
                            SoundButton(
                                buttonData = buttonData,
                                viewModel = viewModel,
                                context = context,
                                onRename = if (buttonData.isCustom) {
                                    { onRenameCustomSound(buttonData) }
                                } else null,
                                onDelete = if (buttonData.isCustom) {
                                    { onDeleteCustomSound(buttonData) }
                                } else null
                            )
                        }
                    }
                }
            }
            return@Column
        }

        val builtInSounds = allSounds.filterNot { it.isCustom }
        val groups = listOf(
            "rain" to (stringResource(R.string.group_rain) to builtInSounds.filter { it.fileName.startsWith("rain_") }.sortedBy { it.label }),
            "water" to (stringResource(R.string.group_water) to builtInSounds.filter { it.fileName.startsWith("water_") || it.fileName == "weather_lakesounds" }.sortedBy { it.label }),
            "forest" to (stringResource(R.string.group_forest) to builtInSounds.filter { it.fileName.startsWith("forest_") }.sortedBy { it.label }),
            "weather" to (stringResource(R.string.group_weather) to builtInSounds.filter { it.fileName.startsWith("weather_") && it.fileName != "weather_lakesounds" }.sortedBy { it.label }),
            "birds" to (stringResource(R.string.group_birds) to builtInSounds.filter { it.fileName.startsWith("bird") }.sortedBy { it.label }),
            "animals" to (stringResource(R.string.group_animals) to builtInSounds.filter { it.fileName.startsWith("animal") }.sortedBy { it.label }),
            "ambience" to (stringResource(R.string.group_ambience) to builtInSounds.filter { it.fileName.startsWith("ambience_") }.sortedBy { it.label }),
            "noise" to (stringResource(R.string.group_noise) to builtInSounds.filter { it.fileName.startsWith("noise_") }.sortedBy { it.label })
        )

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

        key("mixes") {
            var mixesExpanded by rememberSaveable { mutableStateOf(false) }
            val hasActive = allSounds.any { it.isPlaying.value }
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
                            .clickable { mixesExpanded = !mixesExpanded },
                        trailingContent = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (hasActive) {
                                    IconButton(onClick = onSaveCurrentMix) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_save),
                                            contentDescription = stringResource(R.string.save_mix),
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                IconButton(onClick = { mixesExpanded = !mixesExpanded }) {
                                    Icon(
                                        painter = painterResource(
                                            id = if (mixesExpanded) R.drawable.baseline_expand_less_24
                                            else R.drawable.baseline_expand_more_24
                                        ),
                                        contentDescription = stringResource(
                                            id = if (mixesExpanded) R.string.collapse else R.string.expand
                                        )
                                    )
                                }
                            }
                        }
                    ) {
                        Text(
                            text = stringResource(R.string.group_mixes),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    AnimatedVisibility(
                        visible = mixesExpanded,
                        enter = expandVertically(),
                        exit = shrinkVertically()
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                            allMixes.forEach { mix ->
                                MixCard(
                                    mix = mix,
                                    onPlay = { onApplyMix(mix) },
                                    onRename = if (!mix.isBuiltIn) ({ onRenameMix(mix) }) else null,
                                    onDelete = if (!mix.isBuiltIn) ({ onDeleteMix(mix) }) else null
                                )
                            }
                        }
                    }
                }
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
                        androidx.compose.material3.TextButton(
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
private fun ObserveLifecycle(
    lifecycleOwner: LifecycleOwner,
    context: Context,
    viewModel: MainViewModel
) {
    val activity = context as? Activity
    DisposableEffect(lifecycleOwner, activity, viewModel) {
        val lifecycleObserver = LifecycleEventObserver { _, event ->
            val isChangingConfigurations =
                activity?.isChangingConfigurations == true || MainActivity.isRecreatingForSetting
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    if (!isChangingConfigurations && !viewModel.playInBackground.value) {
                        Timber.d("App backgrounded with background playback disabled; stopping sounds.")
                        viewModel.stopAllPlayers(context)
                    }
                }
                Lifecycle.Event.ON_DESTROY -> {
                    val isUserClosing = activity?.isFinishing == true && !isChangingConfigurations
                    if (isUserClosing ||
                        (!isChangingConfigurations &&
                            (!viewModel.playInBackground.value || !SoundManager.isAnySoundPlaying()))
                    ) {
                        Timber.d("Activity destroyed (isUserClosing=$isUserClosing); stopping sounds and foreground service.")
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
