package com.baijiu.shuyin

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.core.content.ContextCompat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.baijiu.shuyin.data.AppRelease
import com.baijiu.shuyin.data.ChangelogData
import com.baijiu.shuyin.data.DouyinLinkDetector
import com.baijiu.shuyin.data.DouyinMeta
import com.baijiu.shuyin.data.LocalPrefs
import com.baijiu.shuyin.data.PlayerEntry
import com.baijiu.shuyin.data.PlayerPlaylist
import com.baijiu.shuyin.data.Room
import com.baijiu.shuyin.data.SupabaseRepository
import com.baijiu.shuyin.player.ShuyinMusicController
import com.baijiu.shuyin.player.ShuyinMusicService
import com.baijiu.shuyin.ui.AccountSettingsScreen
import com.baijiu.shuyin.ui.CacheSettingsScreen
import com.baijiu.shuyin.ui.ChangelogScreen
import com.baijiu.shuyin.ui.ChatScreen
import com.baijiu.shuyin.ui.DownloadsSettingsScreen
import com.baijiu.shuyin.ui.HomeScreen
import com.baijiu.shuyin.ui.MusicPlayerScreen
import com.baijiu.shuyin.ui.PlayerScreen
import com.baijiu.shuyin.ui.SettingsDrawerOverlay
import com.baijiu.shuyin.ui.SettingsPage
import com.baijiu.shuyin.ui.UpdateAnnouncementModal
import com.baijiu.shuyin.ui.UpdateAvailableDialog
import com.baijiu.shuyin.ui.theme.ShuyinTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private lateinit var prefs: LocalPrefs
    private lateinit var repo: SupabaseRepository

    private var incomingShareUrl = mutableStateOf<String?>(null)
    private var clipboardDouyinUrl = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        prefs = LocalPrefs(applicationContext)
        repo = SupabaseRepository(prefs)
        ShuyinMusicController.init(applicationContext)

        handleShareIntent(intent)
        handleMusicIntent(intent)

        setContent {
            ShuyinTheme {
                ShuyinRoot(
                    prefs = prefs,
                    repo = repo,
                    incomingShareUrl = incomingShareUrl.value,
                    clipboardDouyinUrl = clipboardDouyinUrl.value,
                    onClearIncomingShare = { incomingShareUrl.value = null },
                    onDismissClipboard = { url ->
                        prefs.setLastIgnoredClipboard(url)
                        clipboardDouyinUrl.value = null
                    },
                    onRequestShareUrl = { url ->
                        incomingShareUrl.value = url
                    },
                    onToast = { msg ->
                        Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShareIntent(intent)
        handleMusicIntent(intent)
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            ShuyinMusicController.onAppMovedToBackground()
        }
    }

    private fun handleMusicIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(ShuyinMusicService.EXTRA_OPEN_MUSIC_PLAYER, false) == true) {
            ShuyinMusicController.expandPlayer()
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            checkClipboardForDouyin()
        }
    }

    private fun handleShareIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
            val url = DouyinLinkDetector.extractUrl(sharedText)
            if (url != null) {
                incomingShareUrl.value = url
            }
        }
    }

    private fun checkClipboardForDouyin() {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        val clip = cm.primaryClip ?: return
        if (clip.itemCount <= 0) return
        val text = clip.getItemAt(0).coerceToText(this)?.toString() ?: return
        val url = DouyinLinkDetector.extractUrl(text) ?: return
        if (url != prefs.getLastIgnoredClipboard()) {
            clipboardDouyinUrl.value = url
        }
    }
}

@Composable
private fun ShuyinRoot(
    prefs: LocalPrefs,
    repo: SupabaseRepository,
    incomingShareUrl: String?,
    clipboardDouyinUrl: String?,
    onClearIncomingShare: () -> Unit,
    onDismissClipboard: (String) -> Unit,
    onRequestShareUrl: (String) -> Unit,
    onToast: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    val musicState by ShuyinMusicController.state.collectAsState()
    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }
    var notifAsked by remember { mutableStateOf(false) }
    LaunchedEffect(musicState.currentTrack?.awemeId) {
        if (musicState.currentTrack != null && !notifAsked && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifAsked = true
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
    var rooms by remember { mutableStateOf(prefs.getSavedRooms()) }
    var activeRoom by remember { mutableStateOf<Room?>(null) }
    var activePlaylist by remember { mutableStateOf<PlayerPlaylist?>(null) }
    var showSettingsDrawer by remember { mutableStateOf(false) }
    var activeSettingsPage by remember { mutableStateOf<SettingsPage?>(null) }
    var userRefreshKey by remember { mutableIntStateOf(0) }
    var forceAuthDialogKey by remember { mutableIntStateOf(0) }
    var showUpdateModal by remember {
        mutableStateOf(BuildConfig.VERSION_CODE > prefs.getLastSeenVersionCode())
    }
    var availableUpdate by remember { mutableStateOf<AppRelease?>(null) }
    var updateDialogRelease by remember { mutableStateOf<AppRelease?>(null) }
    var isCheckingUpdate by remember { mutableStateOf(false) }

    fun checkForUpdates(manual: Boolean) {
        if (!prefs.isConfigured() || isCheckingUpdate) return
        scope.launch {
            isCheckingUpdate = true
            repo.fetchLatestRelease("android")
                .onSuccess { remote ->
                    if (remote != null && remote.versionCode > BuildConfig.VERSION_CODE) {
                        availableUpdate = remote
                        if (manual || remote.versionCode != prefs.getSkippedUpdateVersionCode()) {
                            updateDialogRelease = remote
                        }
                    } else {
                        availableUpdate = null
                        if (manual) {
                            onToast("当前已是最新版本 v${BuildConfig.VERSION_NAME}")
                        }
                    }
                }
                .onFailure {
                    if (manual) {
                        onToast(it.message ?: "检查更新失败")
                    }
                }
            isCheckingUpdate = false
        }
    }

    // 启动时自动静默检查更新
    LaunchedEffect(Unit) {
        checkForUpdates(manual = false)
    }

    BackHandler(
        enabled = activePlaylist != null || activeSettingsPage != null || showSettingsDrawer || activeRoom != null
    ) {
        when {
            activePlaylist != null -> activePlaylist = null
            activeSettingsPage != null -> activeSettingsPage = null
            showSettingsDrawer -> showSettingsDrawer = false
            activeRoom != null -> activeRoom = null
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (activeRoom != null) {
            ChatScreen(
                room = activeRoom!!,
                mySenderId = prefs.getSenderId(),
                repo = repo,
                onRoomRenamed = { updated ->
                    activeRoom = updated
                    rooms = prefs.getSavedRooms()
                },
                onOpenPlaylist = { playlist -> activePlaylist = playlist },
                onBack = { activeRoom = null }
            )
        } else {
            HomeScreen(
                prefs = prefs,
                repo = repo,
                rooms = rooms,
                userRefreshKey = userRefreshKey,
                forceAuthDialogKey = forceAuthDialogKey,
                clipboardDouyinUrl = clipboardDouyinUrl,
                onRoomsChanged = { rooms = prefs.getSavedRooms() },
                onUserChanged = { userRefreshKey++ },
                onOpenRoom = { activeRoom = it },
                onOpenPlayer = { meta ->
                    if (meta.isAudio) {
                        ShuyinMusicController.playQueue(context, listOf(meta), 0, expand = true)
                    } else {
                        activePlaylist = PlayerPlaylist(listOf(PlayerEntry(meta)), 0, roomId = null)
                    }
                },
                onOpenSettingsDrawer = { showSettingsDrawer = true },
                onShareClipboardUrl = { onRequestShareUrl(it) },
                onDismissClipboard = onDismissClipboard
            )
        }

        // 右侧滑出设置抽屉
        SettingsDrawerOverlay(
            visible = showSettingsDrawer,
            currentUser = remember(userRefreshKey) { prefs.getCurrentUser() },
            availableUpdate = availableUpdate,
            isCheckingUpdate = isCheckingUpdate,
            onDismiss = { showSettingsDrawer = false },
            onSelectPage = { page -> activeSettingsPage = page },
            onCheckUpdate = {
                showSettingsDrawer = false
                checkForUpdates(manual = true)
            }
        )

        // 设置子页面（独立页面覆盖）
        when (activeSettingsPage) {
            SettingsPage.ACCOUNT -> AccountSettingsScreen(
                prefs = prefs,
                repo = repo,
                onUserChanged = {
                    userRefreshKey++
                    rooms = prefs.getSavedRooms()
                },
                onRequestLogin = { forceAuthDialogKey++ },
                onBack = { activeSettingsPage = null }
            )

            SettingsPage.DOWNLOADS -> DownloadsSettingsScreen(
                prefs = prefs,
                repo = repo,
                onBack = { activeSettingsPage = null }
            )

            SettingsPage.CHANGELOG -> ChangelogScreen(
                onBack = { activeSettingsPage = null }
            )

            SettingsPage.CACHE -> CacheSettingsScreen(
                repo = repo,
                onBack = { activeSettingsPage = null }
            )

            null -> {}
        }

        // 播放器作为全屏叠加层覆盖在聊天页上方，返回时 ChatScreen 零销毁零重载
        if (activePlaylist != null) {
            PlayerScreen(
                playlist = activePlaylist!!,
                repo = repo,
                onBack = { activePlaylist = null }
            )
        }

        // Apple Music × 鼠音风格全屏音乐播放器（收起后不中断后台播放）
        if (musicState.isExpanded && musicState.currentTrack != null) {
            MusicPlayerScreen(
                repo = repo,
                onCollapse = { ShuyinMusicController.collapsePlayer() }
            )
        }
    }

    // 版本更新后首次启动弹出更新公告 Modal
    if (showUpdateModal) {
        UpdateAnnouncementModal(
            release = ChangelogData.latest,
            onConfirm = {
                prefs.setLastSeenVersionCode(BuildConfig.VERSION_CODE)
                showUpdateModal = false
            }
        )
    }

    // 发现新版本更新弹窗（自动检测或手动点击「检查更新」触发）
    if (!showUpdateModal && updateDialogRelease != null) {
        val targetRelease = updateDialogRelease!!
        UpdateAvailableDialog(
            release = targetRelease,
            repo = repo,
            onSkip = {
                prefs.setSkippedUpdateVersionCode(targetRelease.versionCode)
                updateDialogRelease = null
            },
            onDismiss = { updateDialogRelease = null }
        )
    }

    // 接收来自抖音「分享 → 更多 → 鼠音」或剪贴板转发的投递弹窗
    if (!incomingShareUrl.isNullOrBlank()) {
        var selectedRoomId by remember(incomingShareUrl, rooms) {
            mutableStateOf(activeRoom?.id ?: rooms.firstOrNull()?.id)
        }
        var noteInput by remember(incomingShareUrl) { mutableStateOf("") }
        var busy by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { if (!busy) onClearIncomingShare() },
            title = { Text("投递到鼠音") },
            text = {
                Column {
                    Text(
                        text = incomingShareUrl,
                        fontSize = 12.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(10.dp))
                    if (rooms.isEmpty()) {
                        Text("你尚未加入任何频道，可直接点击「自己播放」观看。", fontSize = 13.sp)
                    } else {
                        Text("选择目标频道：", fontSize = 13.sp)
                        rooms.forEach { r ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedRoomId = r.id }
                                    .padding(vertical = 2.dp)
                            ) {
                                RadioButton(
                                    selected = selectedRoomId == r.id,
                                    onClick = { selectedRoomId = r.id }
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(r.name, fontSize = 14.sp)
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = noteInput,
                            onValueChange = { noteInput = it },
                            label = { Text("附带一句留言（可选）") },
                            placeholder = { Text("例如：快看第15秒哈哈") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                if (rooms.isNotEmpty() && selectedRoomId != null) {
                    Button(
                        enabled = !busy,
                        onClick = {
                            scope.launch {
                                busy = true
                                val targetRoom = rooms.first { it.id == selectedRoomId }
                                repo.sendDouyinMessage(
                                    roomId = targetRoom.id,
                                    urlOrText = incomingShareUrl,
                                    note = noteInput
                                ).onSuccess {
                                    onToast("已投递到「${targetRoom.name}」")
                                    onDismissClipboard(incomingShareUrl)
                                    onClearIncomingShare()
                                    activeRoom = targetRoom
                                }.onFailure {
                                    onToast(it.message ?: "投递失败")
                                }
                                busy = false
                            }
                        }
                    ) {
                        Text(if (busy) "解析投递中..." else "一键投递")
                    }
                }
            },
            dismissButton = {
                Row {
                    OutlinedButton(
                        enabled = !busy,
                        onClick = {
                            scope.launch {
                                busy = true
                                repo.parseDouyin(urlOrText = incomingShareUrl)
                                    .onSuccess { meta ->
                                        onDismissClipboard(incomingShareUrl)
                                        onClearIncomingShare()
                                        if (meta.isAudio) {
                                            ShuyinMusicController.playQueue(context, listOf(meta), 0, expand = true)
                                        } else {
                                            activePlaylist = PlayerPlaylist(listOf(PlayerEntry(meta)), 0, roomId = null)
                                        }
                                    }
                                    .onFailure {
                                        onToast(it.message ?: "解析失败")
                                    }
                                busy = false
                            }
                        }
                    ) {
                        Text("自己播放")
                    }
                    Spacer(Modifier.width(6.dp))
                    TextButton(enabled = !busy, onClick = { onClearIncomingShare() }) {
                        Text("取消")
                    }
                }
            }
        )
    }
}
