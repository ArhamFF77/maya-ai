package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.configureAppCheck
import com.example.ui.screens.MayaSettingsSheet
import com.example.ui.screens.MayaVoiceScreen
import com.example.ui.theme.MayaAiTheme
import com.example.viewmodel.MayaViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent BEFORE Compose UI, ViewModels, or Firebase calls.
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        setContent {
            MayaAiTheme {
                val context = LocalContext.current
                val lifecycleOwner = LocalLifecycleOwner.current
                val viewModel: MayaViewModel = viewModel()
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()

                val micPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { granted ->
                    viewModel.onMicPermissionResult(granted)
                }

                val cameraPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { granted ->
                    viewModel.onCameraPermissionResult(granted)
                }

                DisposableEffect(lifecycleOwner) {
                    viewModel.attachLifecycleOwner(lifecycleOwner)
                    onDispose {
                        viewModel.detachLifecycleOwner()
                    }
                }

                LaunchedEffect(uiState.showMicPermissionRationale) {
                    if (uiState.showMicPermissionRationale) {
                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                }

                LaunchedEffect(uiState.showCameraPermissionNotice) {
                    if (uiState.showCameraPermissionNotice) {
                        viewModel.consumeCameraPermissionNotice()
                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    }
                }

                MayaVoiceScreen(
                    uiState = uiState,
                    onMicClick = {
                        val hasMic = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        viewModel.onMicButtonTapped(hasMicPermission = hasMic)
                    },
                    onMuteClick = viewModel::toggleMute,
                    onStopClick = viewModel::stopLiveMode,
                    onConfirmAction = viewModel::confirmPendingAction,
                    onCancelAction = viewModel::cancelPendingAction,
                    onOpenSettings = viewModel::openSettings,
                    onRequestMicPermission = {
                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                )

                if (uiState.showSettings) {
                    MayaSettingsSheet(
                        uiState = uiState,
                        onDismiss = viewModel::closeSettings,
                        onVoiceStyleChange = viewModel::setVoiceStyle,
                        onVoiceSpeedChange = viewModel::setVoiceSpeed,
                        onVoicePitchChange = viewModel::setVoicePitch,
                        onLanguageModeChange = viewModel::setLanguageMode,
                        onLiveAutoResumeChange = viewModel::setLiveAutoResume,
                        onLipSyncChange = viewModel::setLipSyncEnabled,
                        onMemoryEnabledChange = viewModel::setMemoryEnabled,
                        onClearMemory = viewModel::clearAllMemory,
                        onToggleCameraEmotion = { enable ->
                            if (enable) {
                                val hasCam = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.CAMERA
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasCam) {
                                    viewModel.setCameraEmotionEnabled(true)
                                } else {
                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                }
                            } else {
                                viewModel.setCameraEmotionEnabled(false)
                            }
                        },
                        onSaveElevenLabsConfig = viewModel::saveElevenLabsConfig,
                        onClearElevenLabsKey = viewModel::clearElevenLabsKey,
                        onTestVoice = viewModel::testVoiceOutput
                    )
                }
            }
        }
    }
}
