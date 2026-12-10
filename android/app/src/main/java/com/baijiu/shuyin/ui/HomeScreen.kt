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
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.baijiu.shuyin.data.AppUser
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

    var currentUser by remember { mutableStateOf<AppUser?>(prefs.getCurrentUser()) }
    var showAuthDialog by remember { mutableStateOf(prefs.getCurrentUser() == null) }
    var showRoomDialog by remember { mutableStateOf(false) }
    var showQuickPlayDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var roomToRemove by remember { mutableStateOf<Room?>(null) }
    var isQuickParsing by remember { mutableStateOf(false) }
    var isSyncingRooms by remember { mutableStateOf(false) }

    fun syncRoomsFromCloud() {
        if (prefs.getCurrentUser() == null || !prefs.isConfigured()) return
        scope.launch {
            isSyncingRooms = true
            repo.syncUserRooms()
                .onSuccess { onRoomsChanged() }
                .onFailure { snackbarHostState.showSnackbar(it.message ?: "同步频道失败") }
            isSyncingRooms = false
        }
    }

    LaunchedEffect(currentUser?.id) {
        if (currentUser != null) {
            syncRoomsFromCloud()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("鼠音", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        val user = currentUser
                        if (user != null) {
                            Text(
                                text = "${user.nickname} (@${user.username})",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Text(
                                text = "未登录（点设置登录同步多端）",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        enabled = !isSyncingRooms,
                        onClick = { syncRoomsFromCloud() }
                    ) {
                        if (isSyncingRooms) {
                            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = "同步频道")
                        }
                    }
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
                onClick = {
                    if (currentUser == null) {
                        showAuthDialog = true
                    } else {
                        showRoomDialog = true
                    }
                },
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

            if (rooms.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (currentUser == null) "登录以同步手机与电脑频道" else "还没有加入任何频道",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "登录同一账号后，手机和电脑发的消息自动都在右边，频道也会云端同步",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(16.dp))
                        if (currentUser == null) {
                            Button(onClick = { showAuthDialog = true }) {
                                Text("登录 / 注册账号")
                            }
                        } else {
                            Button(onClick = { showRoomDialog = true }) {
                                Text("加入 / 创建频道")
                            }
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

    // 极简账号登录 / 注册弹窗（无需邮箱/手机号）
    if (showAuthDialog) {
        var tabIndex by remember { mutableIntStateOf(0) } // 0=登录, 1=注册
        var usernameInput by remember { mutableStateOf("") }
        var passwordInput by remember { mutableStateOf("") }
        var nicknameInput by remember { mutableStateOf("") }
        var busy by remember { mutableStateOf(false) }
        var errMsg by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { if (!busy && currentUser != null) showAuthDialog = false },
            title = { Text(if (tabIndex == 0) "登录鼠音" else "注册鼠音账号") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TabRow(selectedTabIndex = tabIndex) {
                        Tab(selected = tabIndex == 0, onClick = { tabIndex = 0; errMsg = null }, text = { Text("登录") })
                        Tab(selected = tabIndex == 1, onClick = { tabIndex = 1; errMsg = null }, text = { Text("注册（免邮箱）") })
                    }
                    OutlinedTextField(
                        value = usernameInput,
                        onValueChange = { usernameInput = it; errMsg = null },
                        label = { Text("账号（2~32位）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = passwordInput,
                        onValueChange = { passwordInput = it; errMsg = null },
                        label = { Text("密码（至少4位）") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (tabIndex == 1) {
                        OutlinedTextField(
                            value = nicknameInput,
                            onValueChange = { nicknameInput = it },
                            label = { Text("显示昵称（选填，如：白玖）") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (errMsg != null) {
                        Text(errMsg ?: "", color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !busy && usernameInput.isNotBlank() && passwordInput.length >= 4,
                    onClick = {
                        scope.launch {
                            busy = true
                            errMsg = null
                            val res = if (tabIndex == 0) {
                                repo.loginUser(usernameInput, passwordInput)
                            } else {
                                repo.registerUser(usernameInput, passwordInput, nicknameInput)
                            }
                            res.onSuccess { user ->
                                currentUser = user
                                showAuthDialog = false
                                syncRoomsFromCloud()
                            }.onFailure {
                                errMsg = it.message ?: "操作失败"
                            }
                            busy = false
                        }
                    }
                ) {
                    Text(if (busy) "请稍候..." else if (tabIndex == 0) "登录" else "注册并登录")
                }
            },
            dismissButton = {
                if (currentUser != null) {
                    TextButton(enabled = !busy, onClick = { showAuthDialog = false }) {
                        Text("取消")
                    }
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

    // 设置弹窗（账号切换、改昵称、Supabase 配置）
    if (showSettingsDialog) {
        var nick by remember { mutableStateOf(prefs.getNickname()) }
        var url by remember { mutableStateOf(prefs.getSupabaseUrl()) }
        var anonKey by remember { mutableStateOf(prefs.getSupabaseAnonKey()) }

        AlertDialog(
            onDismissRequest = { showSettingsDialog = false },
            title = { Text("鼠音设置") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val user = currentUser
                    if (user != null) {
                        Text("当前账号：@${user.username}", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                    OutlinedTextField(
                        value = nick,
                        onValueChange = { nick = it },
                        label = { Text("显示昵称") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        label = { Text("Supabase URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = anonKey,
                        onValueChange = { anonKey = it },
                        label = { Text("Supabase Key") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = {
                            prefs.logout()
                            currentUser = null
                            onRoomsChanged()
                            showSettingsDialog = false
                            showAuthDialog = true
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (user != null) "退出登录 / 切换账号" else "去登录 / 注册")
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        prefs.setSupabaseConfig(url, anonKey)
                        if (nick.isNotBlank()) {
                            scope.launch {
                                repo.updateNickname(nick)
                                currentUser = prefs.getCurrentUser()
                            }
                        }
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

    // 长按退出频道确认
    if (roomToRemove != null) {
        val target = roomToRemove!!
        AlertDialog(
            onDismissRequest = { roomToRemove = null },
            title = { Text("退出频道") },
            text = { Text("将「${target.name}」从你的频道列表移除？（不会删除聊天记录，随时可用暗号重新加入）") },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            repo.leaveUserRoom(target.id)
                            onRoomsChanged()
                            roomToRemove = null
                        }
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
