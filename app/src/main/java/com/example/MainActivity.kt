package com.example

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import com.example.ui.theme.CyberVoid
import com.example.ui.theme.TextPrimary
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import android.app.Activity
import android.content.pm.ActivityInfo
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.GpsFixed
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.AppViewModel
import com.example.ui.components.CyberBackdrop
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.ArmoryScreen
import com.example.ui.screens.BattleScreen
import com.example.ui.screens.LobbyScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.SupplyDropsScreen
import com.example.ui.screens.TagCardScreen
import com.example.ui.screens.multiplayer.MultiplayerRootFlow
import com.example.ui.theme.CyberNavyDeep
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.RedLineTheme
import com.example.ui.theme.TextSecondary

private enum class AppRootScreen { SPLASH, MAIN, BATTLE, MULTIPLAYER }

private enum class MainTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
) {
    LOBBY(R.string.nav_battle, Icons.Filled.GpsFixed, Icons.Outlined.GpsFixed, "tab_battle"),
    ARMORY(R.string.nav_armory, Icons.Filled.Build, Icons.Outlined.Build, "tab_armory"),
    DROPS(R.string.nav_drops, Icons.Filled.CardGiftcard, Icons.Outlined.CardGiftcard, "tab_drops"),
    TAG_CARD(R.string.nav_tag_card, Icons.Filled.Badge, Icons.Outlined.Badge, "tab_tag_card"),
    ABOUT(R.string.nav_about, Icons.Filled.Info, Icons.Outlined.Info, "tab_about")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        enableEdgeToEdge()
        setContent {
            RedLineTheme {
                RedLineApp()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (requestedOrientation != ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
    }
}

@Composable
private fun RedLineApp(viewModel: AppViewModel = viewModel()) {
    val context = LocalContext.current
    val playerState by viewModel.playerState.collectAsStateWithLifecycle()
    val careerStats by viewModel.careerStats.collectAsStateWithLifecycle()
    val recentMatches by viewModel.recentMatches.collectAsStateWithLifecycle()
    val selectedMode by viewModel.selectedMode.collectAsStateWithLifecycle()
    val lastDropResult by viewModel.lastDropResult.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()

    var rootScreen by rememberSaveable { mutableStateOf(AppRootScreen.SPLASH) }
    var currentTab by rememberSaveable { mutableStateOf(MainTab.LOBBY) }
    var lastBackPressMs by remember { mutableLongStateOf(0L) }

    // Solo battle: keep the screen awake and hide system bars.
    val view = LocalView.current
    DisposableEffect(rootScreen) {
        val window = (context as? Activity)?.window
        val bars = window?.let { WindowCompat.getInsetsController(it, view) }
        val inBattle = rootScreen == AppRootScreen.BATTLE
        if (inBattle) {
            view.keepScreenOn = true
            bars?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            bars?.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            if (inBattle) {
                view.keepScreenOn = false
                bars?.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    LaunchedEffect(toastMessage) {
        toastMessage?.let { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            viewModel.consumeToast()
        }
    }

    // Double-back press to exit when on main lobby; secondary tabs return to Lobby first.
    BackHandler(enabled = rootScreen == AppRootScreen.MAIN) {
        if (currentTab != MainTab.LOBBY) {
            currentTab = MainTab.LOBBY
        } else {
            val now = System.currentTimeMillis()
            if (now - lastBackPressMs < 2000L) {
                (context as? Activity)?.finish()
            } else {
                lastBackPressMs = now
                Toast.makeText(
                    context,
                    context.getString(R.string.press_back_again_exit),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    when (rootScreen) {
        AppRootScreen.SPLASH -> {
            SplashScreen(onFinished = { rootScreen = AppRootScreen.MAIN })
        }

        AppRootScreen.BATTLE -> {
            BattleScreen(
                mode = selectedMode,
                playerState = playerState,
                soundAndHaptics = viewModel.soundAndHaptics,
                onMatchFinished = { summary ->
                    viewModel.recordBattleResult(
                        mode = summary.mode,
                        score = summary.score,
                        eliminations = summary.eliminations,
                        headshots = summary.headshots,
                        accuracyPercent = summary.accuracyPercent,
                        waveReached = summary.waveReached,
                        victory = summary.victory,
                        evenFooting = summary.evenFooting,
                        weaponCode = summary.weaponCode,
                        xpEarned = summary.xpEarned,
                        coinsEarned = summary.coinsEarned
                    )
                },
                onExitBattle = { rootScreen = AppRootScreen.MAIN }
            )
        }

        AppRootScreen.MULTIPLAYER -> {
            MultiplayerRootFlow(
                playerState = playerState,
                soundAndHaptics = viewModel.soundAndHaptics,
                onExitToMain = { rootScreen = AppRootScreen.MAIN }
            )
        }

        AppRootScreen.MAIN -> {
            CyberBackdrop(modifier = Modifier.fillMaxSize()) {
                // Landscape game: a side rail leaves the full height to the content.
                Row(modifier = Modifier.fillMaxSize()) {
                    MainSidebar(current = currentTab, onSelect = { currentTab = it })
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.statusBars.only(WindowInsetsSides.Top))
                            .windowInsetsPadding(
                                WindowInsets.navigationBars
                                    .union(WindowInsets.displayCutout)
                                    .only(WindowInsetsSides.End + WindowInsetsSides.Bottom)
                            )
                    ) {
                        when (currentTab) {
                            MainTab.LOBBY -> LobbyScreen(
                                playerState = playerState,
                                careerStats = careerStats,
                                selectedMode = selectedMode,
                                onSelectMode = viewModel::selectMode,
                                onToggleEvenFooting = viewModel::setEvenFooting,
                                onToggleSound = viewModel::setSoundEnabled,
                                onToggleHaptics = viewModel::setHapticsEnabled,
                                onSensitivityChange = viewModel::setAimSensitivity,
                                onAcceptSafety = viewModel::acceptSafety,
                                onOpenArmory = { currentTab = MainTab.ARMORY },
                                onOpenAbout = { currentTab = MainTab.ABOUT },
                                onStartBattle = { rootScreen = AppRootScreen.BATTLE },
                                onOpenMultiplayer = { rootScreen = AppRootScreen.MULTIPLAYER }
                            )
                            MainTab.ARMORY -> ArmoryScreen(
                                playerState = playerState,
                                onEquipPrimary = viewModel::equipWeaponAsPrimary,
                                onEquipSecondary = viewModel::equipWeaponAsSecondary,
                                onUnlockWeapon = viewModel::unlockWeapon,
                                onEquipPart = viewModel::equipPart
                            )
                            MainTab.DROPS -> SupplyDropsScreen(
                                playerState = playerState,
                                lastDropResult = lastDropResult,
                                onOpenSupplyDrop = { viewModel.openSupplyDrop() },
                                onDismissDropResult = viewModel::clearDropResult
                            )
                            MainTab.TAG_CARD -> TagCardScreen(
                                playerState = playerState,
                                careerStats = careerStats,
                                recentMatches = recentMatches,
                                onCallsignChange = viewModel::setCallsign,
                                onSelectBadge = viewModel::setActiveBadge,
                                onSelectAccentColor = viewModel::setTagCardAccent
                            )
                            MainTab.ABOUT -> AboutScreen()
                        }
                    }
                }
            }
        }
    }
}

/** Persistent side menu: every section is one tap away, with a full-width touch target. */
@Composable
private fun MainSidebar(current: MainTab, onSelect: (MainTab) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxHeight()
            .background(CyberNavyDeep)
            .windowInsetsPadding(
                WindowInsets.statusBars
                    .union(WindowInsets.navigationBars)
                    .union(WindowInsets.displayCutout)
                    .only(WindowInsetsSides.Start + WindowInsetsSides.Vertical)
            )
            .width(152.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary,
            maxLines = 2,
            modifier = Modifier.padding(start = 12.dp, bottom = 8.dp)
        )
        MainTab.entries.forEach { tab ->
            val selected = tab == current
            val tint = if (selected) CyberVoid else TextSecondary
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (selected) NeonCyan else Color.Transparent)
                    .selectable(selected = selected, role = Role.Tab, onClick = { onSelect(tab) })
                    .testTag(tab.tag)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = stringResource(tab.labelRes),
                    style = MaterialTheme.typography.labelLarge,
                    color = tint,
                    maxLines = 1
                )
            }
        }
    }
}
