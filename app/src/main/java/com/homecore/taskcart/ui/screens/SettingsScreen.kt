package com.homecore.taskcart.ui.screens

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.homecore.taskcart.BuildConfig
import com.homecore.taskcart.assist.LocalModelManager
import com.homecore.taskcart.assist.ModelDownloadState
import com.homecore.taskcart.assist.TaskCartAccessibilityService
import com.homecore.taskcart.data.model.TaskCartSettings
import com.homecore.taskcart.location.LocationPermissionHelper
import com.homecore.taskcart.location.LocationPermissionState
import com.homecore.taskcart.ui.TaskCartUiState
import com.homecore.taskcart.ui.components.StatusTagBadge
import com.homecore.taskcart.ui.components.TaskCartFilterChip
import com.homecore.taskcart.ui.components.TaskCartMainTopBar
import com.homecore.taskcart.ui.components.UserInitialAvatar
import com.homecore.taskcart.ui.theme.AppThemeColor
import com.homecore.taskcart.ui.theme.AppThemeMode
import com.homecore.taskcart.ui.theme.AppThemeStyle
import com.homecore.taskcart.ui.theme.TaskCartTheme
import com.homecore.taskcart.ui.theme.ThemeConfig

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    uiState: TaskCartUiState,
    onUpdateSettings: (TaskCartSettings) -> Unit,
    onUpdateThemeConfig: (ThemeConfig) -> Unit,
    onUpdateServerUrl: (String) -> Unit,
    onUpdateAssistDefaultHour: (Int) -> Unit = {},
    onUpdateAssistModelUrl: (String) -> Unit = {},
    onUpdateAssistAutoDownload: (Boolean) -> Unit = {},
    onRefreshAssistHealth: () -> Unit = {},
    onLogout: () -> Unit
) {
    val context = LocalContext.current
    val settings = uiState.settings
    val themeConfig = uiState.themeConfig
    val extraColors = TaskCartTheme.extraColors

    var showRadiusDialog by remember { mutableStateOf(false) }
    var showServerDialog by remember { mutableStateOf(false) }
    var showAssistModelUrlDialog by remember { mutableStateOf(false) }
    var showBackgroundLocationRationale by remember { mutableStateOf(false) }
    var locationPermState by remember {
        mutableStateOf(LocationPermissionHelper.getLocationPermissionState(context))
    }
    var accessibilityEnabled by remember {
        mutableStateOf(TaskCartAccessibilityService.isServiceEnabled(context))
    }
    val modelDownloadState by LocalModelManager.state.collectAsState()

    LaunchedEffect(Unit) {
        LocalModelManager.refreshState(context)
        onRefreshAssistHealth()
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        locationPermState = LocationPermissionHelper.getLocationPermissionState(context)
        accessibilityEnabled = TaskCartAccessibilityService.isServiceEnabled(context)
        LocalModelManager.refreshState(context)
    }

    val backgroundLocationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        locationPermState = LocationPermissionHelper.getLocationPermissionState(context)
    }

    val foregroundLocationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        val updated = LocationPermissionHelper.getLocationPermissionState(context)
        locationPermState = updated
        if (updated == LocationPermissionState.FOREGROUND_ONLY &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        ) {
            showBackgroundLocationRationale = true
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }

    val startLocationPermissionFlow: () -> Unit = {
        when (locationPermState) {
            LocationPermissionState.NONE -> {
                foregroundLocationLauncher.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_COARSE_LOCATION,
                        Manifest.permission.ACCESS_FINE_LOCATION
                    )
                )
            }
            LocationPermissionState.FOREGROUND_ONLY -> {
                showBackgroundLocationRationale = true
            }
            LocationPermissionState.BACKGROUND_GRANTED -> {
                LocationPermissionHelper.openAppLocationSettings(context)
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TaskCartMainTopBar(
                title = "Ajustes",
                subtitle = "Aparência, localização e preferências",
                currentUser = uiState.currentUser
            )
        }
    ) { innerPadding ->
        val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .padding(bottom = 104.dp + navBarBottom),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            // Group 0: Aparência e Tema
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Aparência e Tema",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )

                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Tema do Android",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                AppThemeStyle.entries.forEach { style ->
                                    val selected = themeConfig.style == style
                                    Surface(
                                        shape = MaterialTheme.shapes.small,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.secondaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerHigh
                                        },
                                        border = BorderStroke(
                                            width = if (selected) 1.5.dp else 1.dp,
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                            }
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(MaterialTheme.shapes.small)
                                            .clickable {
                                                onUpdateThemeConfig(themeConfig.copy(style = style))
                                            }
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Text(
                                                    text = style.label,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = if (selected) {
                                                        MaterialTheme.colorScheme.onSecondaryContainer
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurface
                                                    },
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                if (selected) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.Check,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                            Text(
                                                text = style.subtitle,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (selected) {
                                                    MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Modo de exibição",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AppThemeMode.entries.forEach { mode ->
                                    TaskCartFilterChip(
                                        label = mode.label,
                                        selected = themeConfig.mode == mode,
                                        onClick = { onUpdateThemeConfig(themeConfig.copy(mode = mode)) }
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Palette,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Cor do tema",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            val availableColors = AppThemeColor.entries.filter {
                                it != AppThemeColor.DYNAMIC || Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                availableColors.forEach { colorOption ->
                                    val selected = themeConfig.color == colorOption
                                    val swatchColor = if (colorOption == AppThemeColor.DYNAMIC) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        Color(colorOption.previewHex)
                                    }
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier
                                            .widthIn(min = 56.dp)
                                            .clip(MaterialTheme.shapes.small)
                                            .clickable {
                                                onUpdateThemeConfig(themeConfig.copy(color = colorOption))
                                            }
                                            .padding(4.dp)
                                            .semantics {
                                                contentDescription = "Cor ${colorOption.label}"
                                            }
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(CircleShape)
                                                .background(swatchColor)
                                                .then(
                                                    if (selected) {
                                                        Modifier.border(
                                                            width = 2.5.dp,
                                                            color = MaterialTheme.colorScheme.onSurface,
                                                            shape = CircleShape
                                                        )
                                                    } else {
                                                        Modifier
                                                    }
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            when {
                                                selected -> Icon(
                                                    imageVector = Icons.Outlined.Check,
                                                    contentDescription = null,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                colorOption == AppThemeColor.DYNAMIC -> Icon(
                                                    imageVector = Icons.Outlined.AutoAwesome,
                                                    contentDescription = null,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = colorOption.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Group 1: Localização e Alertas
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Localização e Alertas",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )

                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        SettingsSwitchRow(
                            title = "Geolocalização em segundo plano",
                            subtitle = "Verificar supermercados próximos mesmo com o app fechado",
                            checked = settings.backgroundGeofenceEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled && locationPermState != LocationPermissionState.BACKGROUND_GRANTED) {
                                    startLocationPermissionFlow()
                                }
                                onUpdateSettings(settings.copy(backgroundGeofenceEnabled = enabled))
                            }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                        val (permBadgeText, permBg, permFg) = when (locationPermState) {
                            LocationPermissionState.BACKGROUND_GRANTED -> Triple(
                                "Permitir o tempo todo",
                                extraColors.successContainer,
                                extraColors.onSuccessContainer
                            )
                            LocationPermissionState.FOREGROUND_ONLY -> Triple(
                                "Apenas em uso · Ativar",
                                extraColors.warningContainer,
                                extraColors.onWarningContainer
                            )
                            LocationPermissionState.NONE -> Triple(
                                "Desativada · Conceder",
                                MaterialTheme.colorScheme.errorContainer,
                                MaterialTheme.colorScheme.onErrorContainer
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = startLocationPermissionFlow)
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "Permissão de localização",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (locationPermState == LocationPermissionState.BACKGROUND_GRANTED) {
                                        "Acesso permanente ativo para alertas automáticos"
                                    } else {
                                        "Necessária opção \"Permitir o tempo todo\" para checar em background"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusTagBadge(
                                text = permBadgeText,
                                containerColor = permBg,
                                contentColor = permFg
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        SettingsSwitchRow(
                            title = "Alertas de lembretes (Tarefas e Compras)",
                            subtitle = "Notificar na data e hora definidas em tarefas e itens de compra",
                            checked = settings.taskTimerAlertsEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                                onUpdateSettings(settings.copy(taskTimerAlertsEnabled = enabled))
                            }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showRadiusDialog = true }
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "Raio de detecção de mercado",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Distância do estabelecimento para disparar o alerta de compras",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusTagBadge(
                                text = "${settings.supermarketRadiusMeters} m",
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }

            // Group 2: Assistente de Captura (IA)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Assistente de Captura (IA)",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )

                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            }
                                        )
                                    }
                                }
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "Botão de acessibilidade",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (accessibilityEnabled) {
                                        "Serviço ativo para leitura por toque ou seleção de área"
                                    } else {
                                        "Toque para ativar em Acessibilidade > Apps instalados"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusTagBadge(
                                text = if (accessibilityEnabled) "Ativo" else "Ativar",
                                containerColor = if (accessibilityEnabled) {
                                    extraColors.successContainer
                                } else {
                                    MaterialTheme.colorScheme.secondaryContainer
                                },
                                contentColor = if (accessibilityEnabled) {
                                    extraColors.onSuccessContainer
                                } else {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                }
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "Modelo local 4-bit (MediaPipe)",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    val modelDesc = when (val st = modelDownloadState) {
                                        is ModelDownloadState.NotInstalled ->
                                            if (uiState.assistAutoDownloadModel) {
                                                "Download automático agendado no Wi-Fi (~521 MB)"
                                            } else {
                                                "Usando fallback heurístico até o download do modelo"
                                            }
                                        is ModelDownloadState.Downloading -> {
                                            val mbDone = st.bytesDownloaded / (1024 * 1024)
                                            val mbTotal = (st.totalBytes / (1024 * 1024)).coerceAtLeast(0L)
                                            if (mbTotal > 0L) "Baixando $mbDone MB de $mbTotal MB..." else "Baixando $mbDone MB..."
                                        }
                                        is ModelDownloadState.Installed ->
                                            "Instalado: ${st.fileName} (${st.sizeBytes / (1024 * 1024)} MB)"
                                        is ModelDownloadState.Error ->
                                            "Erro: ${st.message}"
                                    }
                                    Text(
                                        text = modelDesc,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                when (modelDownloadState) {
                                    is ModelDownloadState.Installed -> {
                                        TextButton(
                                            onClick = {
                                                onUpdateAssistAutoDownload(false)
                                                LocalModelManager.deleteModel(context)
                                            }
                                        ) {
                                            Text("Remover", color = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                    is ModelDownloadState.Downloading -> {
                                        StatusTagBadge(
                                            text = "${((modelDownloadState as ModelDownloadState.Downloading).progress * 100).toInt()}%",
                                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                    else -> {
                                        TextButton(
                                            onClick = {
                                                LocalModelManager.enqueueAutoDownload(context, forceNow = true)
                                            }
                                        ) {
                                            Text("Baixar")
                                        }
                                    }
                                }
                            }

                            if (modelDownloadState is ModelDownloadState.Downloading) {
                                val progress = (modelDownloadState as ModelDownloadState.Downloading).progress
                                if (progress > 0f) {
                                    LinearProgressIndicator(
                                        progress = { progress },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                } else {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                }
                            }

                            Text(
                                text = "Alterar URL do modelo (.task)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.clickable { showAssistModelUrlDialog = true }
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                        SettingsSwitchRow(
                            title = "Download automático no Wi-Fi",
                            subtitle = "Baixa o modelo local em segundo plano automaticamente quando conectado ao Wi-Fi",
                            checked = uiState.assistAutoDownloadModel,
                            onCheckedChange = { enabled ->
                                onUpdateAssistAutoDownload(enabled)
                                if (enabled) {
                                    LocalModelManager.enqueueAutoDownload(context, forceNow = false)
                                } else {
                                    LocalModelManager.cancelScheduledDownload(context)
                                }
                            }
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Horário padrão para datas relativas",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Aplicado quando o texto diz apenas \"amanhã\" sem horário explícito",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(8, 12).forEach { hour ->
                                    TaskCartFilterChip(
                                        label = String.format("%02d:00", hour),
                                        selected = uiState.assistDefaultHour == hour,
                                        onClick = { onUpdateAssistDefaultHour(hour) }
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onRefreshAssistHealth() }
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                val modelLabel = uiState.assistServerModel?.takeIf { it.isNotBlank() } ?: "Qwen3-4B"
                                Text(
                                    text = "LLM Servidor N100 ($modelLabel)",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Toque para verificar conexão com llama-server",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            val (statusLabel, bg, fg) = when (uiState.assistServerOnline) {
                                true -> Triple("Online", extraColors.successContainer, extraColors.onSuccessContainer)
                                false -> Triple("Offline", MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer)
                                null -> Triple("Verificar", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                            }
                            StatusTagBadge(text = statusLabel, containerColor = bg, contentColor = fg)
                        }
                    }
                }
            }

            // Group 3: Conta e Notificações
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Conta e Notificações",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )

                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        SettingsSwitchRow(
                            title = "Notificações push diárias",
                            subtitle = "Resumo matinal dos ${uiState.pendingItemsCount} itens pendentes e afazeres do dia",
                            checked = settings.dailyPushEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                                onUpdateSettings(settings.copy(dailyPushEnabled = enabled))
                            }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                UserInitialAvatar(
                                    user = uiState.currentUser,
                                    size = 40.dp,
                                    fontSize = 15.sp,
                                    bordered = true
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "Usuário conectado",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = uiState.currentUser?.email ?: "Conta sincronizada com o HomeCore",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Text(
                                text = uiState.currentUser?.displayName ?: "—",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showServerDialog = true }
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(
                                    text = "Servidor HomeCore",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = uiState.serverUrl,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = "Alterar",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(
                                    text = "Versão do app",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Build ${BuildConfig.VERSION_CODE}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = "v${BuildConfig.VERSION_NAME}",
                                style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = onLogout,
                shape = CircleShape,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
            ) {
                Text("Sair da conta", style = MaterialTheme.typography.labelLarge)
            }
        }
    }

    if (showBackgroundLocationRationale) {
        AlertDialog(
            onDismissRequest = { showBackgroundLocationRationale = false },
            title = { Text("Permissão de localização permanente") },
            text = {
                Text(
                    "O TaskCart coleta a localização em segundo plano periodicamente para identificar supermercados próximos e lembrar você dos itens pendentes da lista de compras, mesmo quando o aplicativo está fechado ou não está em uso. Escolha \"Permitir o tempo todo\" na tela seguinte.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showBackgroundLocationRationale = false
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            backgroundLocationLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                        } else {
                            LocationPermissionHelper.openAppLocationSettings(context)
                        }
                    }
                ) {
                    Text("Permitir o tempo todo")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showBackgroundLocationRationale = false
                        LocationPermissionHelper.openAppLocationSettings(context)
                    }
                ) {
                    Text("Abrir ajustes")
                }
            }
        )
    }

    if (showRadiusDialog) {
        val options = listOf(100, 250, 500, 1000)
        AlertDialog(
            onDismissRequest = { showRadiusDialog = false },
            title = { Text("Raio de detecção de mercado") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    options.forEach { meters ->
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = if (meters == settings.supermarketRadiusMeters) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onUpdateSettings(settings.copy(supermarketRadiusMeters = meters))
                                    showRadiusDialog = false
                                }
                        ) {
                            Text(
                                text = "$meters m",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showRadiusDialog = false }) {
                    Text("Fechar")
                }
            }
        )
    }

    if (showServerDialog) {
        var editedUrl by remember(uiState.serverUrl) { mutableStateOf(uiState.serverUrl) }
        AlertDialog(
            onDismissRequest = { showServerDialog = false },
            title = { Text("Servidor HomeCore") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Informe a URL do backend HomeCore (LAN ou externo HTTPS):",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedTextField(
                        value = editedUrl,
                        onValueChange = { editedUrl = it },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onUpdateServerUrl(editedUrl)
                        showServerDialog = false
                    }
                ) {
                    Text("Salvar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showServerDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    if (showAssistModelUrlDialog) {
        var editedModelUrl by remember(uiState.assistModelUrl) { mutableStateOf(uiState.assistModelUrl) }
        AlertDialog(
            onDismissRequest = { showAssistModelUrlDialog = false },
            title = { Text("URL do Modelo Local (.task)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Informe a URL HTTPS ou LAN do arquivo .task/.litertlm para o MediaPipe:",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = editedModelUrl,
                        onValueChange = { editedModelUrl = it },
                        singleLine = false,
                        maxLines = 4,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onUpdateAssistModelUrl(editedModelUrl)
                        showAssistModelUrlDialog = false
                    }
                ) {
                    Text("Salvar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAssistModelUrlDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 16.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = MaterialTheme.colorScheme.primary
            )
        )
    }
}
