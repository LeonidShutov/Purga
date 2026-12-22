package com.leonidshutov.purga

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.leonidshutov.purga.ui.theme.PurgaTheme
import timber.log.Timber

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

        if (Timber.forest().isEmpty()) {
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

@Composable
fun MainScreen(
    viewModel: MainViewModel = viewModel(),
    onThemeSelected: (String) -> Unit
) {
    val context = LocalContext.current
    var showTimerDialog by remember { mutableStateOf(false) }
    var showSettingsScreen by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }
    val remainingTime by viewModel.remainingTimeSeconds

    LaunchedEffect(Unit) {
        viewModel.initialize(context)
    }

    ObserveLifecycle(
        lifecycleOwner = LocalLifecycleOwner.current,
        context = context,
        viewModel = viewModel
    )

    Box(
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF4CAF50),
                            Color(0xFF81C784),
                            Color(0xFF388E3C)
                        )
                    )
                )
        ) {
            TopAppBarContent(
                onTimerClick = { showTimerDialog = true },
                onSettingsClick = { showSettingsScreen = true },
                remainingTime = remainingTime,
                onCancelTimer = { viewModel.cancelTimer() }
            )

            val isAnySoundPlaying = viewModel.mediaPlayersMap.values.any { it.isPlaying.value }
            Button(
                onClick = {
                    if (isAnySoundPlaying) {
                        viewModel.stopAllPlayers(context)
                    } else {
                        viewModel.resumePlayers(context)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Text(
                    text = if (isAnySoundPlaying) {
                        stringResource(R.string.stop_all)
                    } else {
                        stringResource(R.string.play)
                    },
                    fontSize = 14.sp
                )
            }

            SoundGroups(
                mediaPlayersMap = viewModel.mediaPlayersMap,
                viewModel = viewModel,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            )
        }

        if (showSettingsScreen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.5f))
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
}

@Composable
fun SettingsScreen(
    onLanguageClick: () -> Unit,
    onThemeClick: () -> Unit,
    onDismiss: () -> Unit,
    viewModel: MainViewModel
) {
    val playInBackground by viewModel.playInBackground

    Column(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .padding(16.dp)
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { }
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Button(
            onClick = onLanguageClick,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
        ) {
            Text(text = stringResource(R.string.language))
        }

        Button(
            onClick = onThemeClick,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
        ) {
            Text(text = stringResource(R.string.theme))
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.play_in_background),
                color = MaterialTheme.colorScheme.onSurface
            )
            Switch(
                checked = playInBackground,
                onCheckedChange = { enabled ->
                    viewModel.setPlayInBackground(enabled)
                }
            )
        }

        Button(
            onClick = onDismiss,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
        ) {
            Text(text = stringResource(R.string.close))
        }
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
fun SleepTimerDialog(
    onTimerSelected: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var customDuration by remember { mutableStateOf("") }
    val parsedDuration = customDuration.toIntOrNull()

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
                    onValueChange = { customDuration = it },
                    label = { Text(stringResource(R.string.custom_duration)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions.Default.copy(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        if (parsedDuration != null && parsedDuration > 0) {
                            onTimerSelected(parsedDuration)
                        }
                    },
                    enabled = parsedDuration != null && parsedDuration > 0,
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
    mediaPlayersMap: Map<Int, ButtonData>,
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val groups = listOf(
        stringResource(R.string.group_birds) to mediaPlayersMap.values.filter { it.fileName.startsWith("bird") },
        stringResource(R.string.group_water) to mediaPlayersMap.values.filter { it.fileName.startsWith("water") },
        stringResource(R.string.group_forest) to mediaPlayersMap.values.filter { it.fileName.startsWith("forest") },
        stringResource(R.string.group_weather) to mediaPlayersMap.values.filter { it.fileName.startsWith("weather") },
        stringResource(R.string.group_animals) to mediaPlayersMap.values.filter { it.fileName.startsWith("animal") }
    )
    val scrollState = rememberScrollState()

    Column(
        modifier = modifier
            .verticalScrollbar(scrollState)
            .verticalScroll(scrollState)
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
            )
            .padding(16.dp)
    ) {
        groups.forEach { (groupName, sounds) ->
            key(groupName) {
                ExpandableSoundGroup(groupName, sounds, viewModel)
            }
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
        else -> 0.55f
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
fun ExpandableSoundGroup(groupName: String, sounds: List<ButtonData>, viewModel: MainViewModel) {
    var isExpanded by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        shape = RoundedCornerShape(8.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column {
            ListItem(
                headlineContent = { Text(text = groupName, style = MaterialTheme.typography.titleMedium) },
                trailingContent = {
                    IconButton(onClick = { isExpanded = !isExpanded }) {
                        Icon(
                            painter = painterResource(
                                id = if (isExpanded) R.drawable.baseline_expand_less_24 else R.drawable.baseline_expand_more_24
                            ),
                            contentDescription = if (isExpanded) "Collapse" else "Expand"
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { isExpanded = !isExpanded }
            )
            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                Column {
                    val context = LocalContext.current
                    sounds.forEach { buttonData ->
                        SoundButton(buttonData = buttonData, viewModel = viewModel, context = context)
                    }
                }
            }
        }
    }
}

@Composable
fun SoundButton(buttonData: ButtonData, viewModel: MainViewModel, context: Context) {
    val sliderValue = remember(buttonData.rawResourceId) { mutableFloatStateOf(buttonData.volume) }

    val backgroundColor by animateColorAsState(
        targetValue = if (buttonData.isPlaying.value) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surface
        },
        animationSpec = tween(durationMillis = 300),
        label = ""
    )

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        shape = RoundedCornerShape(8.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        colors = CardDefaults.cardColors(
            containerColor = backgroundColor
        )
    ) {
        Column {
            Button(
                onClick = { viewModel.toggleSound(buttonData, context) },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.Transparent,
                    contentColor = MaterialTheme.colorScheme.onSurface
                ),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Icon(
                        painter = painterResource(
                            id = if (buttonData.isPlaying.value) R.drawable.ic_pause else R.drawable.ic_play
                        ),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = buttonData.label,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            AnimatedVisibility(
                visible = buttonData.isPlaying.value,
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                Slider(
                    value = sliderValue.floatValue,
                    onValueChange = { newValue ->
                        sliderValue.floatValue = newValue
                        buttonData.volume = newValue
                        buttonData.mediaPlayer.setVolume(newValue, newValue)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                )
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
        title = { Text(stringResource(R.string.app_name)) },
        actions = {
            if (remainingTime != null) {
                val minutes = remainingTime / 60
                val seconds = remainingTime % 60
                val locale = LocalConfiguration.current.locales[0]
                val formattedTime = String.format(locale, "%02d:%02d", minutes, seconds)
                Text(
                    text = stringResource(R.string.remaining_time, formattedTime),
                    modifier = Modifier.padding(end = 16.dp)
                )
                IconButton(onClick = onCancelTimer) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.cancel_timer)
                    )
                }
            }
            IconButton(onClick = onTimerClick) {
                Icon(
                    imageVector = Icons.Default.DateRange,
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
