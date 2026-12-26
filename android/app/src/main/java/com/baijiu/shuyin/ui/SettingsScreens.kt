package com.baijiu.shuyin.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Headset
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Switch
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.baijiu.shuyin.player.ShuyinMusicController
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.baijiu.shuyin.BuildConfig
import com.baijiu.shuyin.data.AppRelease
import com.baijiu.shuyin.data.AppUser
import com.baijiu.shuyin.data.CacheStats
import com.baijiu.shuyin.data.ChangelogData
import com.baijiu.shuyin.data.ChangelogRelease
import com.baijiu.shuyin.data.LocalPrefs
import com.baijiu.shuyin.data.ShuyinCacheManager
import com.baijiu.shuyin.data.ShuyinDownloadManager
import com.baijiu.shuyin.data.SupabaseRepository
import kotlinx.coroutines.launch
import java.io.File

enum class SettingsPage {
    ACCOUNT,
    DOWNLOADS,
    CHANGELOG,
    CACHE
}

/**
 * 右侧滑出设置抽屉（参考抖音侧边栏白卡分组风格）
 */
@Composable
fun SettingsDrawerOverlay(
    visible: Boolean,
    currentUser: AppUser?,
    availableUpdate: AppRelease?,
    isCheckingUpdate: Boolean,
    onDismiss: () -> Unit,
    onSelectPage: (SettingsPage) -> Unit,
    onCheckUpdate: () -> Unit
) {
    val context = LocalContext.current
    val localPrefs = remember(context) { LocalPrefs(context) }
    var cacheTotalText by remember { mutableStateOf("计算中...") }
    var showGateKeyDialog by remember { mutableStateOf(false) }
    var hasGateKey by remember { mutableStateOf(localPrefs.getMusicGateKey().isNotBlank()) }

    LaunchedEffect(visible) {
        if (visible) {
            val stats = ShuyinCacheManager.computeStats(context)
            cacheTotalText = ShuyinCacheManager.formatBytes(stats.totalBytes)
            hasGateKey = localPrefs.getMusicGateKey().isNotBlank()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // 半透明遮罩
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.42f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
            )
        }

        // 右侧滑出抽屉主体
        AnimatedVisibility(
            visible = visible,
            enter = slideInHorizontally(initialOffsetX = { it }),
            exit = slideOutHorizontally(targetOffsetX = { it }),
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            Surface(
                color = Color(0xFFF3F5F4),
                shadowElevation = 12.dp,
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(0.80f)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 顶部胶囊头部
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = Color.White,
                            shadowElevation = 0.5.dp
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Icon(
                                    Icons.Default.Settings,
                                    contentDescription = null,
                                    tint = Color(0xFF1B1F1D),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "设置",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF1B1F1D)
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = Color.White
                        ) {
                            Text(
                                text = "v${BuildConfig.VERSION_NAME}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color(0xFF2D5A4C),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }

                    // 分组 1：账号信息
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        DrawerMenuItem(
                            icon = Icons.Default.Person,
                            title = "账号信息",
                            trailingText = currentUser?.let { "@${it.username}" } ?: "未登录",
                            onClick = {
                                onDismiss()
                                onSelectPage(SettingsPage.ACCOUNT)
                            }
                        )
                    }

                    // 分组 2：更新日志 + 缓存设置
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            DrawerMenuItem(
                                icon = Icons.Default.History,
                                title = "更新日志",
                                trailingText = "v${ChangelogData.latest.versionName}",
                                onClick = {
                                    onDismiss()
                                    onSelectPage(SettingsPage.CHANGELOG)
                                }
                            )
                            HorizontalDivider(
                                color = Color(0xFFF0F2F0),
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                            val dlTasks by ShuyinDownloadManager.tasks.collectAsState()
                            val activeDl = dlTasks.filter { it.isActive }
                            val firstActive = activeDl.firstOrNull { it.progress >= 0f }
                            val dlTrailing = when {
                                activeDl.isNotEmpty() && firstActive != null ->
                                    "下载中 ${activeDl.size} · ${(firstActive.progress * 100).toInt()}%"
                                activeDl.isNotEmpty() -> "下载中 ${activeDl.size}"
                                dlTasks.isNotEmpty() -> "共 ${dlTasks.size} 项"
                                else -> "路径与队列"
                            }
                            DrawerMenuItem(
                                icon = Icons.Default.Download,
                                title = "下载管理",
                                trailingText = dlTrailing,
                                highlightTrailing = activeDl.isNotEmpty(),
                                onClick = {
                                    onDismiss()
                                    onSelectPage(SettingsPage.DOWNLOADS)
                                }
                            )
                            HorizontalDivider(
                                color = Color(0xFFF0F2F0),
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                            DrawerMenuItem(
                                icon = Icons.Default.CleaningServices,
                                title = "缓存设置",
                                trailingText = cacheTotalText,
                                onClick = {
                                    onDismiss()
                                    onSelectPage(SettingsPage.CACHE)
                                }
                            )
                            HorizontalDivider(
                                color = Color(0xFFF0F2F0),
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                            DrawerMenuItem(
                                icon = Icons.Default.SystemUpdate,
                                title = "检查更新",
                                trailingText = when {
                                    isCheckingUpdate -> "检测中..."
                                    availableUpdate != null -> "发现 v${availableUpdate.versionName}"
                                    else -> "v${BuildConfig.VERSION_NAME}"
                                },
                                highlightTrailing = availableUpdate != null && !isCheckingUpdate,
                                onClick = {
                                    if (!isCheckingUpdate) {
                                        onCheckUpdate()
                                    }
                                }
                            )
                            HorizontalDivider(
                                color = Color(0xFFF0F2F0),
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                            val musicBgState by ShuyinMusicController.state.collectAsState()
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        ShuyinMusicController.setBackgroundPlayEnabled(!musicBgState.backgroundPlayEnabled)
                                    }
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                            ) {
                                Icon(
                                    Icons.Default.Headset,
                                    contentDescription = null,
                                    tint = Color(0xFF2D5A4C),
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "音乐后台播放",
                                        fontSize = 15.sp,
                                        color = Color(0xFF1B1F1D)
                                    )
                                    Text(
                                        text = "默认开启 · 切出后在通知栏继续播控",
                                        fontSize = 11.sp,
                                        color = Color(0xFF8A948E)
                                    )
                                }
                                Switch(
                                    checked = musicBgState.backgroundPlayEnabled,
                                    onCheckedChange = { ShuyinMusicController.setBackgroundPlayEnabled(it) }
                                )
                            }
                            HorizontalDivider(
                                color = Color(0xFFF0F2F0),
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                            DrawerMenuItem(
                                icon = Icons.Default.Key,
                                title = "解析口令",
                                trailingText = if (hasGateKey) "已配置" else "未配置",
                                highlightTrailing = hasGateKey,
                                onClick = { showGateKeyDialog = true }
                            )
                        }
                    }

                    Spacer(Modifier.weight(1f))

                    // 底部品牌签名与私域用途声明
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .padding(bottom = 6.dp)
                    ) {
                        Text(
                            text = "鼠音 · 轻量全平台聚合播放轻社交软件",
                            fontSize = 11.sp,
                            color = Color(0xFF8A948E)
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "私域小工具 · 仅限本人与朋友交流使用，无批量下载",
                            fontSize = 10.sp,
                            color = Color(0xFFA2ACA6)
                        )
                    }
                }
            }
        }
    }

    if (showGateKeyDialog) {
        var gateInput by remember(showGateKeyDialog) { mutableStateOf(localPrefs.getMusicGateKey()) }
        AlertDialog(
            onDismissRequest = { showGateKeyDialog = false },
            title = { Text("高级 · 解析口令") },
            text = {
                Column {
                    Text(
                        text = "仅限私域朋友填写，用于开启网易云高清直链解析；不填仍可正常使用其他功能。口令仅保存在本机。",
                        fontSize = 12.sp,
                        color = Color(0xFF5E6A64)
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = gateInput,
                        onValueChange = { gateInput = it },
                        label = { Text("解析口令（留空清除）") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    localPrefs.setMusicGateKey(gateInput.trim())
                    hasGateKey = gateInput.trim().isNotBlank()
                    showGateKeyDialog = false
                    Toast.makeText(
                        context,
                        if (hasGateKey) "已保存解析口令" else "已清除解析口令",
                        Toast.LENGTH_SHORT
                    ).show()
                }) {
                    Text("保存")
                }
            },
            dismissButton = {
                TextButton(onClick = { showGateKeyDialog = false }) {
                    Text("取消")
                }
            }
        )
    }
}

@Composable
private fun DrawerMenuItem(
    icon: ImageVector,
    title: String,
    trailingText: String = "",
    highlightTrailing: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color(0xFF1F2623),
            modifier = Modifier.size(21.dp)
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = title,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            color = Color(0xFF1B1F1D),
            modifier = Modifier.weight(1f)
        )
        if (trailingText.isNotBlank()) {
            Text(
                text = trailingText,
                fontSize = 12.sp,
                fontWeight = if (highlightTrailing) FontWeight.SemiBold else FontWeight.Normal,
                color = if (highlightTrailing) Color(0xFF2D5A4C) else Color(0xFF7B8781),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.width(4.dp))
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = Color(0xFF9EA8A2),
            modifier = Modifier.size(18.dp)
        )
    }
}

/**
 * 2.1 账号信息独立页面
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountSettingsScreen(
    prefs: LocalPrefs,
    repo: SupabaseRepository,
    onUserChanged: () -> Unit,
    onRequestLogin: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var currentUser by remember { mutableStateOf(prefs.getCurrentUser()) }
    var nick by remember { mutableStateOf(prefs.getNickname()) }
    var url by remember { mutableStateOf(prefs.getSupabaseUrl()) }
    var anonKey by remember { mutableStateOf(prefs.getSupabaseAnonKey()) }
    var isSaving by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("账号信息", fontSize = 18.sp, fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        containerColor = Color(0xFFF3F5F4)
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 账号概览卡
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = (currentUser?.nickname ?: nick).take(1).ifBlank { "鼠" },
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = currentUser?.nickname ?: "未登录",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF1B1F1D)
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = currentUser?.let { "账号：@${it.username}" }
                                ?: "登录后可与电脑端无缝同步频道与消息方向",
                            fontSize = 12.sp,
                            color = Color(0xFF6B7771)
                        )
                    }
                }
            }

            // 资料与云端配置卡
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "个人资料与连接配置",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF1B1F1D)
                    )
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
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        enabled = !isSaving,
                        onClick = {
                            scope.launch {
                                isSaving = true
                                prefs.setSupabaseConfig(url, anonKey)
                                if (nick.isNotBlank()) {
                                    repo.updateNickname(nick)
                                        .onSuccess {
                                            currentUser = prefs.getCurrentUser()
                                            onUserChanged()
                                            Toast.makeText(context, "账号信息已保存", Toast.LENGTH_SHORT).show()
                                        }
                                        .onFailure {
                                            Toast.makeText(context, it.message ?: "保存失败", Toast.LENGTH_SHORT).show()
                                        }
                                } else {
                                    Toast.makeText(context, "配置已保存", Toast.LENGTH_SHORT).show()
                                }
                                isSaving = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (isSaving) "保存中..." else "保存修改")
                    }
                }
            }

            // 账号切换 / 退出登录
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    OutlinedButton(
                        onClick = {
                            prefs.logout()
                            currentUser = null
                            onUserChanged()
                            onBack()
                            onRequestLogin()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (currentUser != null) "退出登录 / 切换账号" else "去登录 / 注册账号")
                    }
                }
            }
        }
    }
}

/**
 * 2.2 更新日志独立页面
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChangelogScreen(
    onBack: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("更新日志", fontSize = 18.sp, fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        containerColor = Color(0xFFF3F5F4)
    ) { innerPadding ->
        LazyColumn(
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            items(ChangelogData.releases, key = { it.versionCode }) { release ->
                val isLatest = release.versionCode == ChangelogData.latest.versionCode
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "v${release.versionName}",
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF1B1F1D)
                                )
                                if (isLatest) {
                                    Spacer(Modifier.width(8.dp))
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = Color(0xFF2D5A4C)
                                    ) {
                                        Text(
                                            text = "当前最新",
                                            color = Color.White,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Medium,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            Text(
                                text = release.date,
                                fontSize = 12.sp,
                                color = Color(0xFF7B8781)
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = release.title,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFF2D5A4C)
                        )
                        Spacer(Modifier.height(10.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            release.highlights.forEach { item ->
                                Row(verticalAlignment = Alignment.Top) {
                                    Text(
                                        text = "•",
                                        fontSize = 14.sp,
                                        color = Color(0xFF2D5A4C),
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(end = 6.dp)
                                    )
                                    Text(
                                        text = item,
                                        fontSize = 13.sp,
                                        lineHeight = 19.sp,
                                        color = Color(0xFF333D38)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 2.3 缓存设置独立页面
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CacheSettingsScreen(
    repo: SupabaseRepository,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var stats by remember { mutableStateOf(CacheStats()) }
    var isScanning by remember { mutableStateOf(true) }
    var isClearing by remember { mutableStateOf(false) }

    fun refreshStats() {
        scope.launch {
            isScanning = true
            stats = ShuyinCacheManager.computeStats(context)
            isScanning = false
        }
    }

    LaunchedEffect(Unit) { refreshStats() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("缓存设置", fontSize = 18.sp, fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        containerColor = Color(0xFFF3F5F4)
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 总缓存占用卡
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "当前本地缓存总占用",
                        fontSize = 13.sp,
                        color = Color(0xFF6B7771)
                    )
                    Spacer(Modifier.height(6.dp))
                    if (isScanning) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
                    } else {
                        Text(
                            text = ShuyinCacheManager.formatBytes(stats.totalBytes),
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF1B1F1D)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "已开启流畅优先策略：看过的视频、封面与评论会自动缓存到本地，回看秒开不转圈",
                        fontSize = 12.sp,
                        color = Color(0xFF7B8781),
                        lineHeight = 18.sp
                    )
                }
            }

            // 分类占用明细卡
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    CacheCategoryRow(
                        icon = Icons.Default.VideoLibrary,
                        title = "视频流缓存",
                        subtitle = "已观看视频的本地持久化缓存（上限 512 MB）",
                        sizeText = ShuyinCacheManager.formatBytes(stats.videoBytes),
                        enabled = !isClearing && stats.videoBytes > 0,
                        onClear = {
                            scope.launch {
                                isClearing = true
                                ShuyinCacheManager.clearVideoCache(context)
                                stats = ShuyinCacheManager.computeStats(context)
                                isClearing = false
                                Toast.makeText(context, "已清理视频缓存", Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                    HorizontalDivider(color = Color(0xFFF0F2F0), modifier = Modifier.padding(horizontal = 16.dp))
                    CacheCategoryRow(
                        icon = Icons.Default.Image,
                        title = "图片与封面缓存",
                        subtitle = "视频封面、作者头像与聊天图片（上限 200 MB）",
                        sizeText = ShuyinCacheManager.formatBytes(stats.imageBytes),
                        enabled = !isClearing && stats.imageBytes > 0,
                        onClear = {
                            scope.launch {
                                isClearing = true
                                ShuyinCacheManager.clearImageCache(context)
                                stats = ShuyinCacheManager.computeStats(context)
                                isClearing = false
                                Toast.makeText(context, "已清理图片与封面缓存", Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                    HorizontalDivider(color = Color(0xFFF0F2F0), modifier = Modifier.padding(horizontal = 16.dp))
                    CacheCategoryRow(
                        icon = Icons.Default.Storage,
                        title = "会话、点赞与评论缓存",
                        subtitle = "历史消息、视频互动数据与评论区本地副本",
                        sizeText = ShuyinCacheManager.formatBytes(stats.dataBytes),
                        enabled = !isClearing && stats.dataBytes > 0,
                        onClear = {
                            scope.launch {
                                isClearing = true
                                ShuyinCacheManager.clearDataCache(context)
                                repo.clearMemoryCaches()
                                stats = ShuyinCacheManager.computeStats(context)
                                isClearing = false
                                Toast.makeText(context, "已清理数据与评论缓存", Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                }
            }

            // 一键清理全部缓存按钮
            Button(
                enabled = !isClearing && !isScanning,
                onClick = {
                    scope.launch {
                        isClearing = true
                        val before = stats.totalBytes
                        ShuyinCacheManager.clearAll(context)
                        repo.clearMemoryCaches()
                        stats = ShuyinCacheManager.computeStats(context)
                        isClearing = false
                        val freed = (before - stats.totalBytes).coerceAtLeast(0L)
                        Toast.makeText(
                            context,
                            if (freed > 0) "已清理 ${ShuyinCacheManager.formatBytes(freed)} 缓存" else "缓存已经很干净啦",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF2D5A4C),
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (isClearing) "正在清理..." else "一键清理全部缓存", fontSize = 15.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun CacheCategoryRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    sizeText: String,
    enabled: Boolean,
    onClear: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color(0xFF2D5A4C),
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color(0xFF1B1F1D)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = sizeText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF2D5A4C)
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = Color(0xFF7B8781),
                lineHeight = 16.sp
            )
        }
        TextButton(enabled = enabled, onClick = onClear) {
            Text("清理", fontSize = 13.sp)
        }
    }
}

/**
 * 3. 版本更新后首次进入软件的更新公告 Modal 弹窗
 */
@Composable
fun UpdateAnnouncementModal(
    release: ChangelogRelease,
    onConfirm: () -> Unit
) {
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color.White,
            shadowElevation = 10.dp,
            modifier = Modifier
                .fillMaxWidth(0.88f)
                .padding(vertical = 24.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 22.dp, vertical = 22.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFFE7F3EE),
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.NewReleases,
                                contentDescription = null,
                                tint = Color(0xFF2D5A4C),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "鼠音 v${release.versionName} 更新公告",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF1B1F1D)
                        )
                        Text(
                            text = release.title,
                            fontSize = 12.sp,
                            color = Color(0xFF2D5A4C),
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))
                HorizontalDivider(color = Color(0xFFECEFED))
                Spacer(Modifier.height(12.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    release.highlights.forEachIndexed { idx, line ->
                        Row(verticalAlignment = Alignment.Top) {
                            Surface(
                                shape = CircleShape,
                                color = Color(0xFFE7F3EE),
                                modifier = Modifier
                                    .padding(top = 2.dp, end = 8.dp)
                                    .size(18.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "${idx + 1}",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF2D5A4C)
                                    )
                                }
                            }
                            Text(
                                text = line,
                                fontSize = 13.5.sp,
                                lineHeight = 20.sp,
                                color = Color(0xFF2A332E),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))

                Button(
                    onClick = onConfirm,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF2D5A4C),
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                ) {
                    Text(
                        text = "我知道了，进入软件",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

/**
 * 发现新版本更新弹窗：提供 GitHub 下载（推荐）与应用内一键安装双通道
 */
@Composable
fun UpdateAvailableDialog(
    release: AppRelease,
    repo: SupabaseRepository,
    onSkip: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var cachedApkFile by remember(release.versionName, release.fileSizeBytes) {
        mutableStateOf(
            repo.getDownloadedApkIfReady(context, release.versionName, release.fileSizeBytes)
        )
    }
    var isDownloading by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableStateOf(0f) }
    var errMsg by remember { mutableStateOf<String?>(null) }

    val githubUrl = "https://github.com/LitgameMT/shuyin-app/releases/latest"

    Dialog(
        onDismissRequest = { if (!isDownloading) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = !isDownloading,
            dismissOnClickOutside = !isDownloading,
            usePlatformDefaultWidth = false
        )
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color.White,
            shadowElevation = 10.dp,
            modifier = Modifier
                .fillMaxWidth(0.88f)
                .padding(vertical = 24.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFFE7F3EE),
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.SystemUpdate,
                                contentDescription = null,
                                tint = Color(0xFF2D5A4C),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "发现新版本 v${release.versionName}",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF1B1F1D)
                        )
                        val metaSub = buildString {
                            if (release.title.isNotBlank()) append(release.title)
                            if (release.fileSizeBytes > 0) {
                                if (isNotEmpty()) append(" · ")
                                append(ShuyinCacheManager.formatBytes(release.fileSizeBytes))
                            }
                        }
                        if (metaSub.isNotBlank()) {
                            Text(
                                text = metaSub,
                                fontSize = 12.sp,
                                color = Color(0xFF2D5A4C),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                // 免费服务器流量提示
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFFFF7E6),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "温馨提示：由于服务器是免费的、流量有限，方便的话建议优先在 GitHub 下载最新版安装包。",
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        color = Color(0xFF7A5200),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                    )
                }

                if (release.releaseNotes.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        release.releaseNotes.forEachIndexed { idx, note ->
                            Row(verticalAlignment = Alignment.Top) {
                                Text(
                                    text = "${idx + 1}.",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF2D5A4C),
                                    modifier = Modifier.padding(end = 6.dp)
                                )
                                Text(
                                    text = note,
                                    fontSize = 13.sp,
                                    lineHeight = 19.sp,
                                    color = Color(0xFF2A332E)
                                )
                            }
                        }
                    }
                }

                if (isDownloading) {
                    Spacer(Modifier.height(14.dp))
                    LinearProgressIndicator(
                        progress = { downloadProgress },
                        color = Color(0xFF2D5A4C),
                        trackColor = Color(0xFFE3EAE6),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "正在下载安装包... ${(downloadProgress * 100).toInt()}%",
                        fontSize = 12.sp,
                        color = Color(0xFF5A6660)
                    )
                }

                if (errMsg != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(errMsg ?: "", color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                }

                Spacer(Modifier.height(16.dp))

                // 推荐：前往 GitHub 下载最新版
                Button(
                    enabled = !isDownloading,
                    onClick = {
                        runCatching {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(githubUrl))
                            context.startActivity(intent)
                        }.onFailure {
                            Toast.makeText(context, "无法打开浏览器", Toast.LENGTH_SHORT).show()
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF2D5A4C),
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                ) {
                    Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "GitHub 下载最新版（推荐）",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (release.apkUrl.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        enabled = !isDownloading,
                        onClick = {
                            val ready = cachedApkFile
                                ?: repo.getDownloadedApkIfReady(context, release.versionName, release.fileSizeBytes)
                            if (ready != null) {
                                cachedApkFile = ready
                                installApkFile(context, ready)
                                return@OutlinedButton
                            }
                            scope.launch {
                                isDownloading = true
                                downloadProgress = 0f
                                errMsg = null
                                repo.downloadApkToCache(
                                    context = context,
                                    apkUrl = release.apkUrl,
                                    versionName = release.versionName,
                                    expectedSizeBytes = release.fileSizeBytes,
                                    onProgress = { p -> downloadProgress = p }
                                ).onSuccess { apkFile ->
                                    isDownloading = false
                                    cachedApkFile = apkFile
                                    installApkFile(context, apkFile)
                                }.onFailure {
                                    isDownloading = false
                                    errMsg = it.message ?: "下载失败，请尝试 GitHub 下载"
                                }
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                    ) {
                        Text(
                            text = when {
                                isDownloading -> "正在下载安装包..."
                                cachedApkFile != null -> "直接安装已下载安装包"
                                else -> "应用内一键下载并安装"
                            },
                            fontSize = 13.5.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(Modifier.height(4.dp))
                TextButton(
                    enabled = !isDownloading,
                    onClick = onSkip,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Text("暂不更新", fontSize = 13.sp, color = Color(0xFF7B8781))
                }
            }
        }
    }
}

fun installApkFile(context: Context, apkFile: File) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
        !context.packageManager.canRequestPackageInstalls()
    ) {
        Toast.makeText(context, "请先开启「允许鼠音安装应用」，开启后重新点击安装", Toast.LENGTH_LONG).show()
        runCatching {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(permIntent)
        }
        return
    }
    runCatching {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent)
    }.onFailure {
        Toast.makeText(context, "拉起安装器失败：${it.message}", Toast.LENGTH_LONG).show()
    }
}
