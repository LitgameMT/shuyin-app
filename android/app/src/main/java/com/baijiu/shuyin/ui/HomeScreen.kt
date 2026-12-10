package com.baijiu.shuyin.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.baijiu.shuyin.data.DouyinMeta
import com.baijiu.shuyin.data.LocalPrefs
import com.baijiu.shuyin.data.Room
import com.baijiu.shuyin.data.SupabaseRepository
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    prefs: LocalPrefs,
    repo: SupabaseRepository,
    rooms: List<Room>,
    clipboardDouyinUrl: String?,
    onRoomsChanged: () -> Unit,
    onOpenRoom: (Room) -> Unit,
    onOpenPlayer: (DouyinMeta) -> Unit,
    onShareClipboardUrl: (String) -> Unit,
    onDismissClipboard: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var showRoomDialog by remember { mutableStateOf(false) }
    var showQuickPlayDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showNicknameDialog by remember { mutableStateOf(prefs.getNickname().isBlank()) }
    var roomToRemove by remember { mutableStateOf<Room?>(null) }
    var isQuickParsing by remember { mutableStateOf(false) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("鼠音", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        val nick = prefs.getNickname()
                        if (nick.isNotBlank()) {
                            Text(
                                text = "当前称呼：$nick",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    TextButton(onClick = { showQuickPlayDialog = true }) {
                        Icon(
                            Icons.Default.Link,
                            contentDescription = "链接快播",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("快播")
                    }
                    IconButton(onClick = { showSettingsDialog = true }) {
                        Icon(Icons.Default.Settings, contentDescription = "设置")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showRoomDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Icon(Icons.Default.Add, contentDescription = "加入或创建频道")
            }
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // 未配置 Supabase 提示条
            if (!prefs.isConfigured()) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "尚未配置云端地址，请点右上角「设置」填入 Supabase 信息",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { showSettingsDialog = true }) {
                            Text("去设置")
                        }
                    }
                }
            }

            // 剪贴板自动识别抖音链接横幅
            if (!clipboardDouyinUrl.isNullOrBlank()) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.PlayCircleOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "检测到剪贴板里有抖音链接",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { onDismissClipboard(clipboardDouyinUrl) },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "忽略", modifier = Modifier.size(16.dp))
                            }
                        }
                        Text(
                            text = clipboardDouyinUrl,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                enabled = !isQuickParsing,
                                onClick = {
                                    scope.launch {
                                        isQuickParsing = true
                                        repo.parseDouyin(urlOrText = clipboardDouyinUrl)
                                            .onSuccess {
                                                onDismissClipboard(clipboardDouyinUrl)
                                                onOpenPlayer(it)
                                            }
                                            .onFailure {
                                                snackbarHostState.showSnackbar(it.message ?: "解析失败")
                                            }
                                        isQuickParsing = false
                                    }
                                }
                            ) {
                                if (isQuickParsing) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                } else {
                                    Text("立即播放")
                                }
                            }
                            if (rooms.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = { onShareClipboardUrl(clipboardDouyinUrl) }
                                ) {
                                    Text("转发到频道")
                                }
                            }
                        }
                    }
                }
            }

            // 频道列表
            if (rooms.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "还没有加入任何频道",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "点右下角「+」输入暗号即可加入或创建专属频道，也可以点右上角「快播」直接粘贴抖音链接看视频",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = { showRoomDialog = true }) {
                            Text("加入 / 创建频道")
                        }
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(rooms, key = { it.id }) { room ->
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surface
                            ),
                            shape = RoundedCornerShape(16.dp),
                            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .combinedClickable(
                                    onClick = { onOpenRoom(room) },
                                    onLongClick = { roomToRemove = room }
                                )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = room.name.take(1).ifBlank { "鼠" },
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 18.sp
                                        )
                                    }
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = room.name,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 16.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = "房间暗号：${room.code}",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // 首次设置昵称弹窗
    if (showNicknameDialog) {
        var nickInput by remember { mutableStateOf(prefs.getNickname()) }
        AlertDialog(
            onDismissRequest = { if (prefs.getNickname().isNotBlank()) showNicknameDialog = false },
            title = { Text("欢迎来到鼠音") },
            text = {
                Column {
                    Text("无需注册账号，给自己起一个好友能认出的称呼即可：", fontSize = 13.sp)
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = nickInput,
                        onValueChange = { nickInput = it },
                        singleLine = true,
                        placeholder = { Text("例如：白玖") }
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = nickInput.isNotBlank(),
                    onClick = {
                        prefs.setNickname(nickInput)
                        showNicknameDialog = false
                    }
                ) {
                    Text("开始使用")
                }
            }
        )
    }

    // 加入 / 创建频道弹窗
    if (showRoomDialog) {
        var tabIndex by remember { mutableIntStateOf(0) }
        var codeInput by remember { mutableStateOf("") }
        var nameInput by remember { mutableStateOf("") }
        var busy by remember { mutableStateOf(false) }
        var errMsg by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { if (!busy) showRoomDialog = false },
            title = { Text(if (tabIndex == 0) "加入频道" else "创建频道") },
            text = {
                Column {
                    TabRow(selectedTabIndex = tabIndex) {
                        Tab(selected = tabIndex == 0, onClick = { tabIndex = 0; errMsg = null }, text = { Text("输入暗号加入") })
                        Tab(selected = tabIndex == 1, onClick = { tabIndex = 1; errMsg = null }, text = { Text("新建频道") })
                    }
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = codeInput,
                        onValueChange = { codeInput = it; errMsg = null },
                        label = { Text("房间暗号（2~32位）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (tabIndex == 1) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = nameInput,
                            onValueChange = { nameInput = it },
                            label = { Text("频道名称（如：摸鱼专递）") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (errMsg != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(errMsg ?: "", color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !busy && codeInput.isNotBlank(),
                    onClick = {
                        scope.launch {
                            busy = true
                            errMsg = null
                            val res = if (tabIndex == 0) {
                                repo.joinRoomByCode(codeInput)
                            } else {
                                repo.createRoom(codeInput, nameInput)
                            }
                            res.onSuccess { room ->
                                onRoomsChanged()
                                showRoomDialog = false
                                onOpenRoom(room)
                            }.onFailure {
                                errMsg = it.message ?: "操作失败"
                            }
                            busy = false
                        }
                    }
                ) {
                    Text(if (busy) "处理中..." else "确定")
                }
            },
            dismissButton = {
                TextButton(enabled = !busy, onClick = { showRoomDialog = false }) {
                    Text("取消")
                }
            }
        )
    }

    // 链接快播弹窗
    if (showQuickPlayDialog) {
        var linkInput by remember { mutableStateOf("") }
        var busy by remember { mutableStateOf(false) }
        var errMsg by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { if (!busy) showQuickPlayDialog = false },
            title = { Text("链接快播") },
            text = {
                Column {
                    Text("粘贴抖音分享口令或链接，直接无水印播放：", fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = linkInput,
                        onValueChange = { linkInput = it; errMsg = null },
                        placeholder = { Text("https://v.douyin.com/...") },
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (errMsg != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(errMsg ?: "", color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !busy && linkInput.isNotBlank(),
                    onClick = {
                        scope.launch {
                            busy = true
                            errMsg = null
                            repo.parseDouyin(urlOrText = linkInput)
                                .onSuccess { meta ->
                                    showQuickPlayDialog = false
                                    onOpenPlayer(meta)
                                }
                                .onFailure {
                                    errMsg = it.message ?: "解析失败"
                                }
                            busy = false
                        }
                    }
                ) {
                    Text(if (busy) "解析中..." else "立即播放")
                }
            },
            dismissButton = {
                TextButton(enabled = !busy, onClick = { showQuickPlayDialog = false }) {
                    Text("取消")
                }
            }
        )
    }

    // 设置弹窗（修改昵称 + 配置 Supabase 连接）
    if (showSettingsDialog) {
        var nick by remember { mutableStateOf(prefs.getNickname()) }
        var url by remember { mutableStateOf(prefs.getSupabaseUrl()) }
        var anonKey by remember { mutableStateOf(prefs.getSupabaseAnonKey()) }

        AlertDialog(
            onDismissRequest = { showSettingsDialog = false },
            title = { Text("鼠音设置") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = nick,
                        onValueChange = { nick = it },
                        label = { Text("我的称呼") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        label = { Text("Supabase URL") },
                        placeholder = { Text("https://xxxx.supabase.co") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = anonKey,
                        onValueChange = { anonKey = it },
                        label = { Text("Supabase Anon Key") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (nick.isNotBlank()) prefs.setNickname(nick)
                        prefs.setSupabaseConfig(url, anonKey)
                        showSettingsDialog = false
                    }
                ) {
                    Text("保存")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSettingsDialog = false }) {
                    Text("取消")
                }
            }
        )
    }

    // 长按移出本地频道列表确认
    if (roomToRemove != null) {
        val target = roomToRemove!!
        AlertDialog(
            onDismissRequest = { roomToRemove = null },
            title = { Text("移除频道") },
            text = { Text("将「${target.name}」从本机列表移除？（不会删除云端聊天记录，随时可用暗号重新加入）") },
            confirmButton = {
                Button(
                    onClick = {
                        prefs.removeRoom(target.id)
                        onRoomsChanged()
                        roomToRemove = null
                    }
                ) {
                    Text("移除")
                }
            },
            dismissButton = {
                TextButton(onClick = { roomToRemove = null }) {
                    Text("取消")
                }
            }
        )
    }
}
