package com.iptv.player
import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    IptvApp()
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
fun IptvApp() {
    val context = LocalContext.current
    val activity = context as? Activity
    val configuration = LocalConfiguration.current
    val scope = rememberCoroutineScope()
    val prefs = remember { AppPreferences(context) }

    // Estados inicializados com os valores guardados
    var m3uUrl by remember { mutableStateOf(prefs.savedM3uUrl) }
    var channels by remember { mutableStateOf<List<Channel>>(emptyList()) }
    var selectedChannel by remember { mutableStateOf<Channel?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("Todas") }
    var isLoading by remember { mutableStateOf(false) }

    // Estados do Filtro Anti-Ruído guardados
    var denoiseEnabled by remember { mutableStateOf(prefs.denoiseEnabled) }
    var denoiseStrength by remember { mutableFloatStateOf(prefs.denoiseStrength) }

    // Seletor de ficheiros locais (.m3u / .m3u8)
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let {
            isLoading = true
            scope.launch {
                try {
                    channels = M3uParser.parseFromUri(context, it)
                    selectedCategory = "Todas"
                    m3uUrl = "Ficheiro local carregado"
                } catch (e: Exception) {
                    e.printStackTrace()
                } finally {
                    isLoading = false
                }
            }
        }
    }

    // Carrega a última lista em cache assim que a app abre
    LaunchedEffect(Unit) {
        val cached = M3uParser.loadCachedPlaylist(context)
        if (cached.isNotEmpty()) {
            channels = cached
        }
    }

    // Estado de Ecrã Inteiro
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    var isFullscreen by remember { mutableStateOf(isLandscape) }

    LaunchedEffect(isLandscape) {
        isFullscreen = isLandscape
    }

    LaunchedEffect(isFullscreen) {
        activity?.window?.let { window ->
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            if (isFullscreen) {
                controller.hide(WindowInsetsCompat.Type.systemBars())
                controller.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            } else {
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    BackHandler(enabled = isFullscreen) {
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        isFullscreen = false
    }

    val categories by remember(channels) {
        derivedStateOf {
            listOf("Todas") + channels.map { it.group }.distinct().sorted()
        }
    }

    val filteredChannels by remember(channels, selectedCategory, searchQuery) {
        derivedStateOf {
            channels.filter { channel ->
                val matchesCat = selectedCategory == "Todas" || channel.group == selectedCategory
                val matchesQuery = searchQuery.isBlank() ||
                        channel.name.contains(searchQuery, ignoreCase = true)
                matchesCat && matchesQuery
            }
        }
    }

    val exoPlayer = remember {
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(1500, 15000, 1000, 1500)
            .build()
        ExoPlayer.Builder(context).setLoadControl(loadControl).build()
    }

    LaunchedEffect(selectedChannel) {
        selectedChannel?.let { channel ->
            exoPlayer.setMediaItem(MediaItem.fromUri(channel.streamUrl))
            exoPlayer.prepare()
            exoPlayer.playWhenReady = true
        }
    }

    // Aplica o filtro e guarda as preferências automaticamente
    LaunchedEffect(denoiseEnabled, denoiseStrength) {
        prefs.denoiseEnabled = denoiseEnabled
        prefs.denoiseStrength = denoiseStrength

        if (denoiseEnabled) {
            exoPlayer.setVideoEffects(listOf(DenoiseGlEffect(strength = denoiseStrength)))
        } else {
            exoPlayer.setVideoEffects(emptyList())
        }
    }

    DisposableEffect(Unit) {
        onDispose { exoPlayer.release() }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // 1. ÁREA DO PLAYER
        Box(
            modifier = if (isFullscreen) {
                Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            } else {
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(Color.Black)
            }
        ) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        player = exoPlayer
                        useController = true
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            IconButton(
                onClick = {
                    if (isFullscreen) {
                        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                        isFullscreen = false
                    } else {
                        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                        isFullscreen = true
                    }
                },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
            ) {
                Icon(
                    imageVector = if (isFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                    contentDescription = "Ecrã Inteiro",
                    tint = Color.White
                )
            }
        }

        if (!isFullscreen) {
            // 2. CONTROLO DO FILTRO ANTI-RUÍDO + SLIDER
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (denoiseEnabled) "Anti-Ruído GPU: ${(denoiseStrength * 100).toInt()}%" else "Anti-Ruído GPU (Desligado)",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Switch(
                        checked = denoiseEnabled,
                        onCheckedChange = { denoiseEnabled = it }
                    )
                }

                if (denoiseEnabled) {
                    Slider(
                        value = denoiseStrength,
                        onValueChange = { denoiseStrength = it },
                        valueRange = 0.05f..0.35f,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            HorizontalDivider()

            // 3. CARREGADOR DE LISTA M3U (URL + FICHEIRO LOCAL)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = m3uUrl,
                    onValueChange = { m3uUrl = it },
                    label = { Text("URL da lista M3U") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(6.dp))

                // Botão para abrir ficheiro .m3u local do telemóvel
                IconButton(
