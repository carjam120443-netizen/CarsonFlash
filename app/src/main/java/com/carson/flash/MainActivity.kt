package com.carson.flash

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.os.Bundle
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Background = Color(0xFF080D18)
private val Panel = Color(0xFF121B2B)
private val PanelRaised = Color(0xFF1A2940)
private val Accent = Color(0xFF78E5F2)
private val TextPrimary = Color(0xFFF3F7FC)
private val TextMuted = Color(0xFF9AA9BD)

private enum class LightMode { LED, SCREEN }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val notificationPermissionLauncher = registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) {
            launchFloatingSpotlightIfAllowed()
        }
        setContent {
            CarsonFlashApp(
                onFloatingSpotlight = {
                    if (Build.VERSION.SDK_INT >= 33 &&
                        checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                    ) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        launchFloatingSpotlightIfAllowed()
                    }
                },
                onScreenLightChanged = { enabled ->
                    window.attributes = window.attributes.apply {
                        screenBrightness = if (enabled) {
                            WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL
                        } else {
                            WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                        }
                    }
                }
            )
        }
    }

    private fun launchFloatingSpotlightIfAllowed() {
        if (Settings.canDrawOverlays(this)) {
            val intent = Intent(this, FloatingSpotlightService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(intent)
            } else {
                startService(intent)
            }
        } else {
            startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
            )
        }
    }
}

@Composable
private fun CarsonFlashApp(
    onFloatingSpotlight: () -> Unit,
    onScreenLightChanged: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val cameraManager = remember { context.getSystemService(CameraManager::class.java) }

    val flashCameraId = remember(cameraManager) {
        runCatching {
            cameraManager.cameraIdList.firstOrNull { id ->
                cameraManager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        }.getOrNull()
    }

    val maxTorchLevel = remember(cameraManager, flashCameraId) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && flashCameraId != null) {
            runCatching {
                cameraManager.getCameraCharacteristics(flashCameraId)
                    .get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL) ?: 1
            }.getOrDefault(1).coerceAtLeast(1)
        } else {
            1
        }
    }

    var mode by remember { mutableStateOf(LightMode.LED) }
    var torchOn by remember { mutableStateOf(false) }
    var screenLightOn by remember { mutableStateOf(false) }
    var torchLevel by remember { mutableFloatStateOf(maxTorchLevel.toFloat()) }
    var selectedScreenColor by remember { mutableIntStateOf(0) }
    var status by remember {
        mutableStateOf(if (flashCameraId == null) "No camera flashlight detected" else "Ready when you are")
    }

    val hasCameraPermission = remember {
        context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    }
    var cameraPermissionGranted by remember { mutableStateOf(hasCameraPermission) }

    val screenColors = listOf(
        Color(0xFFFFFFFF),
        Color(0xFFFFE9C9),
        Color(0xFFD9F2FF),
        Color(0xFFFFDADA)
    )
    val screenColorNames = listOf("Cool", "Warm", "Ice", "Soft")

    fun turnTorchOff() {
        val id = flashCameraId ?: return
        try {
            cameraManager.setTorchMode(id, false)
            torchOn = false
        } catch (_: Exception) {
            status = "Couldn't switch the LED off"
        }
    }

    fun turnTorchOn(level: Int = torchLevel.toInt().coerceIn(1, maxTorchLevel)) {
        val id = flashCameraId
        if (id == null) {
            status = "This device doesn't report a camera flash"
            return
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && maxTorchLevel > 1) {
                cameraManager.turnOnTorchWithStrengthLevel(id, level.coerceIn(1, maxTorchLevel))
            } else {
                cameraManager.setTorchMode(id, true)
            }
            torchOn = true
            status = if (maxTorchLevel > 1) "LED on · Level $level of $maxTorchLevel" else "LED on"
        } catch (_: SecurityException) {
            status = "Camera permission is required"
            torchOn = false
        } catch (_: CameraAccessException) {
            status = "Camera is busy or unavailable"
            torchOn = false
        } catch (_: IllegalArgumentException) {
            status = "Flashlight control isn't supported"
            torchOn = false
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        cameraPermissionGranted = granted
        if (granted) turnTorchOn() else status = "Camera permission wasn't granted"
    }

    LaunchedEffect(screenLightOn) {
        onScreenLightChanged(screenLightOn)
    }

    DisposableEffect(cameraManager, flashCameraId) {
        onDispose {
            flashCameraId?.let { id -> runCatching { cameraManager.setTorchMode(id, false) } }
            onScreenLightChanged(false)
        }
    }

    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize(), color = Background) {
            if (screenLightOn) {
                ScreenLightView(
                    color = screenColors[selectedScreenColor],
                    colorNames = screenColorNames,
                    selectedColor = selectedScreenColor,
                    onColorSelected = { selectedScreenColor = it },
                    onClose = {
                        screenLightOn = false
                        status = "Screen light off"
                    }
                )
            } else {
                MainLightView(
                    mode = mode,
                    torchOn = torchOn,
                    torchAvailable = flashCameraId != null,
                    torchLevel = torchLevel,
                    maxTorchLevel = maxTorchLevel,
                    status = status,
                    selectedColor = selectedScreenColor,
                    colorNames = screenColorNames,
                    onModeSelected = { nextMode ->
                        if (nextMode == LightMode.SCREEN && torchOn) turnTorchOff()
                        mode = nextMode
                    },
                    onToggle = {
                        if (mode == LightMode.SCREEN) {
                            screenLightOn = true
                            status = "Screen light on"
                        } else if (torchOn) {
                            turnTorchOff()
                            status = "LED off"
                        } else if (cameraPermissionGranted) {
                            turnTorchOn()
                        } else {
                            permissionLauncher.launch(Manifest.permission.CAMERA)
                        }
                    },
                    onTorchLevelChanged = { value ->
                        torchLevel = value
                        if (torchOn && maxTorchLevel > 1) turnTorchOn(value.toInt())
                    },
                    onScreenColorSelected = { selectedScreenColor = it },
                    onFloatingSpotlight = onFloatingSpotlight
                )
            }
        }
    }
}

@Composable
private fun MainLightView(
    mode: LightMode,
    torchOn: Boolean,
    torchAvailable: Boolean,
    torchLevel: Float,
    maxTorchLevel: Int,
    status: String,
    selectedColor: Int,
    colorNames: List<String>,
    onModeSelected: (LightMode) -> Unit,
    onToggle: () -> Unit,
    onTorchLevelChanged: (Float) -> Unit,
    onScreenColorSelected: (Int) -> Unit,
    onFloatingSpotlight: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().background(Background).padding(horizontal = 24.dp, vertical = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text("CARSON", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                Text("Flash", color = TextPrimary, fontSize = 29.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.weight(1f))
            Box(modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Panel).padding(horizontal = 12.dp, vertical = 8.dp)) {
                Text("V1.0", color = TextMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        Spacer(modifier = Modifier.height(30.dp))

        Row(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Panel).padding(5.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            ModeButton("LED Flash", Icons.Rounded.FlashlightOn, mode == LightMode.LED, Modifier.weight(1f)) {
                onModeSelected(LightMode.LED)
            }
            ModeButton("Screen", Icons.Rounded.LightMode, mode == LightMode.SCREEN, Modifier.weight(1f)) {
                onModeSelected(LightMode.SCREEN)
            }
        }

        Spacer(modifier = Modifier.weight(1f))
        Text(
            if (mode == LightMode.LED) {
                if (torchOn) "ILLUMINATING" else "READY TO LIGHT UP"
            } else "DISPLAY LIGHT",
            color = TextMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 2.sp
        )
        Spacer(modifier = Modifier.height(24.dp))

        Box(
            modifier = Modifier.size(218.dp).clip(CircleShape)
                .background(if (torchOn && mode == LightMode.LED) Color(0xFF173947) else Panel)
                .border(
                    1.dp,
                    if (torchOn && mode == LightMode.LED) Accent.copy(alpha = 0.6f) else PanelRaised,
                    CircleShape
                )
                .clickable(enabled = mode == LightMode.SCREEN || torchAvailable) { onToggle() },
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                androidx.compose.material3.Icon(
                    imageVector = if (mode == LightMode.SCREEN) Icons.Rounded.LightMode else Icons.Rounded.Bolt,
                    contentDescription = null,
                    tint = if (torchOn && mode == LightMode.LED) Accent else TextPrimary,
                    modifier = Modifier.size(62.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    if (mode == LightMode.LED) {
                        if (torchOn) "TURN OFF" else "TURN ON"
                    } else "OPEN LIGHT",
                    color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
        Text(
            status,
            color = if (status.contains("busy") || status.contains("permission") || status.contains("doesn't")) {
                Color(0xFFFFB7A8)
            } else TextMuted,
            fontSize = 13.sp
        )
        Spacer(modifier = Modifier.weight(1f))

        if (mode == LightMode.LED) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = Panel)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("LED brightness", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                            Text(
                                if (maxTorchLevel > 1) {
                                    "Hardware level ${torchLevel.toInt()} / $maxTorchLevel"
                                } else "On/off control on this device",
                                color = TextMuted, fontSize = 12.sp
                            )
                        }
                        Text(
                            if (maxTorchLevel > 1) "${(torchLevel / maxTorchLevel * 100).toInt()}%" else "100%",
                            color = Accent, fontWeight = FontWeight.Bold
                        )
                    }
                    Slider(
                        value = torchLevel,
                        onValueChange = onTorchLevelChanged,
                        valueRange = 1f..maxTorchLevel.coerceAtLeast(2).toFloat(),
                        enabled = maxTorchLevel > 1,
                        steps = (maxTorchLevel - 2).coerceAtLeast(0)
                    )
                }
            }
        } else {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = Panel)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text("Screen tone", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                    Spacer(modifier = Modifier.height(14.dp))
                    ColorChoices(colorNames, selectedColor, onScreenColorSelected)
                }
            }
        }

        Button(
            onClick = onFloatingSpotlight,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = PanelRaised, contentColor = Accent),
            shape = RoundedCornerShape(16.dp)
        ) {
            Text("Launch floating spotlight", modifier = Modifier.padding(vertical = 5.dp), fontWeight = FontWeight.SemiBold)
        }

        Spacer(modifier = Modifier.height(14.dp))
        Text("CARSONFLASH  •  VERSION 1.0.0", color = TextMuted.copy(alpha = 0.65f), fontSize = 10.sp, letterSpacing = 1.3.sp)
    }
}

@Composable
private fun ModeButton(
    title: String,
    icon: ImageVector,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier.clip(RoundedCornerShape(14.dp))
            .background(if (selected) PanelRaised else Color.Transparent)
            .clickable(onClick = onClick).padding(vertical = 13.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        androidx.compose.material3.Icon(
            imageVector = icon, contentDescription = null,
            tint = if (selected) Accent else TextMuted, modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.size(8.dp))
        Text(title, color = if (selected) TextPrimary else TextMuted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ColorChoices(names: List<String>, selected: Int, onSelected: (Int) -> Unit) {
    val swatches = listOf(
        Color(0xFFFFFFFF), Color(0xFFFFE9C9), Color(0xFFD9F2FF), Color(0xFFFFDADA)
    )
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        swatches.forEachIndexed { index, color ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.clickable { onSelected(index) }
            ) {
                Box(
                    modifier = Modifier.size(42.dp).clip(CircleShape).background(color)
                        .border(
                            if (selected == index) 3.dp else 1.dp,
                            if (selected == index) Accent else Color.White.copy(alpha = 0.25f),
                            CircleShape
                        )
                )
                Spacer(modifier = Modifier.height(7.dp))
                Text(names[index], color = if (selected == index) TextPrimary else TextMuted, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun ScreenLightView(
    color: Color,
    colorNames: List<String>,
    selectedColor: Int,
    onColorSelected: (Int) -> Unit,
    onClose: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize().background(color).padding(24.dp)) {
        Text(
            "CARSONFLASH · SCREEN LIGHT",
            color = Color(0xFF26313C).copy(alpha = 0.55f),
            fontSize = 10.sp, letterSpacing = 1.5.sp,
            modifier = Modifier.align(Alignment.TopCenter)
        )
        Column(modifier = Modifier.align(Alignment.BottomCenter), horizontalAlignment = Alignment.CenterHorizontally) {
            ColorChoices(colorNames, selectedColor, onColorSelected)
            Spacer(modifier = Modifier.height(22.dp))
            Button(
                onClick = onClose,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF182433), contentColor = Color.White),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text("Close screen light", modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
            }
        }
    }
}
