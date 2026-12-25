package com.baijiu.shuyin.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.baijiu.shuyin.data.ChatMessage
import com.baijiu.shuyin.data.MessageTimeFormatter
import com.baijiu.shuyin.data.Room
import com.baijiu.shuyin.data.RoomMember
import com.baijiu.shuyin.data.SupabaseRepository
import kotlinx.coroutines.launch

enum class RoomSubPage {
    INFO,
    ESSENCE,
    SEARCH
}

private const val ROOM_COVER_UA =
    "Mozilla/5.0 (iPhone; CPU iPhone OS 17_5 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.5 Mobile/15E148 Safari/604.1"

/**
 * 群聊「聊天信息」页面（参考图三白卡分组样式）
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RoomInfoScreen(
    room: Room,
    essenceCount: Int,
    repo: SupabaseRepository,
    onRoomRenamed: (Room) -> Unit,
    onOpenEssence: () -> Unit,
    onOpenSearch: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showRenameDialog by remember { mutableStateOf(false) }
    var members by remember(room.id) { mutableStateOf<List<RoomMember>>(emptyList()) }
    var isLoadingMembers by remember(room.id) { mutableStateOf(true) }

    LaunchedEffect(room.id) {
        isLoadingMembers = true
        repo.fetchRoomMembers(room.id)
            .onSuccess { members = it }
        isLoadingMembers = false
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("聊天信息", fontSize = 18.sp, fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.White)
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
            // 群聊成员卡片（参考图三顶部成员头像墙）
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "群聊成员",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF1B1F1D)
                        )
                        Text(
                            text = if (isLoadingMembers) "加载中..." else "${members.size} 人",
                            fontSize = 12.sp,
                            color = Color(0xFF7B8781)
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    if (!isLoadingMembers && members.isEmpty()) {
                        Text(
                            text = "暂无成员记录",
                            fontSize = 12.sp,
                            color = Color(0xFF8A948E)
                        )
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            members.forEach { member ->
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.width(56.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = Color(0xFFE7F3EE),
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = member.nickname.take(1).ifBlank { "鼠" },
                                                fontSize = 17.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF2D5A4C)
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = member.nickname.ifBlank { "匿名" },
                                        fontSize = 11.sp,
                                        color = Color(0xFF333D38),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
            // 顶部群组概览卡片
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
                        modifier = Modifier.size(50.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = room.name.take(1).ifBlank { "鼠" },
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = room.name,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF1B1F1D)
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = "房间暗号：${room.code}",
                            fontSize = 12.sp,
                            color = Color(0xFF6B7771)
                        )
                    }
                    IconButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("room_code", room.code))
                            Toast.makeText(context, "已复制房间暗号：${room.code}", Toast.LENGTH_SHORT).show()
                        }
                    ) {
                        Icon(
                            Icons.Default.ContentCopy,
                            contentDescription = "复制暗号",
                            tint = Color(0xFF2D5A4C),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }

            // 群名称 / 群精华 / 查找聊天内容
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    RoomInfoRow(
                        icon = Icons.Default.Edit,
                        title = "群名称",
                        trailing = room.name,
                        onClick = { showRenameDialog = true }
                    )
                    HorizontalDivider(color = Color(0xFFF0F2F0), modifier = Modifier.padding(horizontal = 16.dp))
                    RoomInfoRow(
                        icon = Icons.Default.Star,
                        title = "群精华",
                        trailing = if (essenceCount > 0) "$essenceCount 条" else "暂无",
                        onClick = onOpenEssence
                    )
                    HorizontalDivider(color = Color(0xFFF0F2F0), modifier = Modifier.padding(horizontal = 16.dp))
                    RoomInfoRow(
                        icon = Icons.Default.Search,
                        title = "查找聊天内容",
                        trailing = "搜索 / 视频 / 图片",
                        onClick = onOpenSearch
                    )
                }
            }
        }
    }

    if (showRenameDialog) {
        var nameInput by remember(room.name) { mutableStateOf(room.name) }
        var busy by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { if (!busy) showRenameDialog = false },
            title = { Text("修改群名称") },
            text = {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    singleLine = true,
                    label = { Text("群名称") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    enabled = !busy && nameInput.isNotBlank(),
                    onClick = {
                        scope.launch {
                            busy = true
                            repo.renameRoom(room.id, nameInput)
                                .onSuccess { updated ->
                                    onRoomRenamed(updated)
                                    showRenameDialog = false
                                    Toast.makeText(context, "群名称已更新", Toast.LENGTH_SHORT).show()
                                }
                                .onFailure {
                                    Toast.makeText(context, it.message ?: "改名失败", Toast.LENGTH_SHORT).show()
                                }
                            busy = false
                        }
                    }
                ) {
                    Text(if (busy) "保存中..." else "保存")
                }
            },
            dismissButton = {
                TextButton(enabled = !busy, onClick = { showRenameDialog = false }) {
                    Text("取消")
                }
            }
        )
    }
}

@Composable
private fun RoomInfoRow(
    icon: ImageVector,
    title: String,
    trailing: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = Color(0xFF2D5A4C), modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(
            text = title,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            color = Color(0xFF1B1F1D),
            modifier = Modifier.weight(1f)
        )
        Text(
            text = trailing,
            fontSize = 13.sp,
            color = Color(0xFF7B8781),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.width(4.dp))
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = Color(0xFF9EA8A2),
            modifier = Modifier.size(18.dp)
        )
    }
}

/**
 * 群精华独立页面
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoomEssenceScreen(
    messages: List<ChatMessage>,
    onOpenVideo: (ChatMessage) -> Unit,
    onPreviewImage: (String) -> Unit,
    onLocateMessage: (String) -> Unit,
    onRemoveEssence: (ChatMessage) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val essenceList = remember(messages) {
        messages.filter { it.isEssence && !it.isRecalled }.reversed()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("群精华 (${essenceList.size})", fontSize = 18.sp, fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.White)
            )
        },
        containerColor = Color(0xFFF3F5F4)
    ) { innerPadding ->
        if (essenceList.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Default.Star,
                        contentDescription = null,
                        tint = Color(0xFFC5CEC9),
                        modifier = Modifier.size(44.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                    Text("还没有群精华内容", fontSize = 15.sp, color = Color(0xFF5A6660))
                    Spacer(Modifier.height(4.dp))
                    Text("在聊天中长按任意消息或视频即可设为精华", fontSize = 12.sp, color = Color(0xFF8A948E))
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                items(essenceList, key = { it.id }) { msg ->
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                when (msg.msgType) {
                                    "douyin" -> if (msg.douyinMeta != null) onOpenVideo(msg)
                                    "image" -> if (!msg.imageUrl.isNullOrBlank()) onPreviewImage(msg.imageUrl)
                                    else -> onLocateMessage(msg.id)
                                }
                            }
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = msg.senderName.ifBlank { "匿名" },
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFF2D5A4C)
                                    )
                                    val timeStr = remember(msg.createdAt) { MessageTimeFormatter.formatShort(msg.createdAt) }
                                    if (timeStr.isNotBlank()) {
                                        Text(
                                            text = timeStr,
                                            fontSize = 11.sp,
                                            color = Color(0xFF8A948E)
                                        )
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "定位",
                                        fontSize = 12.sp,
                                        color = Color(0xFF2D5A4C),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable { onLocateMessage(msg.id) }
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                    Text(
                                        text = "移出",
                                        fontSize = 12.sp,
                                        color = Color(0xFF9E5A5A),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable { onRemoveEssence(msg) }
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))

                            when (msg.msgType) {
                                "douyin" -> {
                                    val meta = msg.douyinMeta
                                    if (meta != null) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Box(
                                                modifier = Modifier
                                                    .size(width = 92.dp, height = 62.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(Color(0xFF1F2623))
                                            ) {
                                                if (meta.coverUrl.isNotBlank()) {
                                                    AsyncImage(
                                                        model = ImageRequest.Builder(context)
                                                            .data(meta.coverUrl)
                                                            .addHeader("User-Agent", ROOM_COVER_UA)
                                                            .addHeader("Referer", "https://www.douyin.com/")
                                                            .build(),
                                                        contentDescription = meta.title,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                }
                                                Icon(
                                                    Icons.Default.PlayArrow,
                                                    contentDescription = null,
                                                    tint = Color.White,
                                                    modifier = Modifier
                                                        .align(Alignment.Center)
                                                        .size(26.dp)
                                                )
                                            }
                                            Spacer(Modifier.width(10.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = meta.title.ifBlank { "分享视频" },
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Spacer(Modifier.height(3.dp))
                                                Text(
                                                    text = "@${meta.author}",
                                                    fontSize = 12.sp,
                                                    color = Color(0xFF6B7771)
                                                )
                                            }
                                        }
                                    }
                                }

                                "image" -> {
                                    AsyncImage(
                                        model = msg.imageUrl,
                                        contentDescription = "精华图片",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(160.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                    )
                                }

                                else -> {
                                    Text(
                                        text = msg.content.orEmpty(),
                                        fontSize = 14.sp,
                                        lineHeight = 20.sp,
                                        color = Color(0xFF1B1F1D)
                                    )
                                }
                            }

                            if (msg.essenceBy.isNotBlank()) {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = "由 ${msg.essenceBy} 设为精华",
                                    fontSize = 11.sp,
                                    color = Color(0xFF8A948E)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private enum class SearchFilterTab { ALL, VIDEOS, IMAGES }

/**
 * 查找聊天内容独立页面（参考图四：顶部搜索框 + 快捷查看视频/图片分类）
 */
@Composable
fun RoomSearchScreen(
    messages: List<ChatMessage>,
    onOpenVideo: (ChatMessage) -> Unit,
    onPreviewImage: (String) -> Unit,
    onLocateMessage: (String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var activeTab by remember { mutableStateOf(SearchFilterTab.ALL) }

    val validMessages = remember(messages) { messages.filterNot { it.isRecalled } }
    val videoMessages = remember(validMessages) {
        validMessages.filter { it.msgType == "douyin" && it.douyinMeta != null }.reversed()
    }
    val imageMessages = remember(validMessages) {
        validMessages.filter { it.msgType == "image" && !it.imageUrl.isNullOrBlank() }.reversed()
    }

    val searchResults = remember(validMessages, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) emptyList()
        else validMessages.filter { msg ->
            msg.content.orEmpty().lowercase().contains(q) ||
                msg.senderName.lowercase().contains(q) ||
                msg.douyinMeta?.title.orEmpty().lowercase().contains(q) ||
                msg.douyinMeta?.author.orEmpty().lowercase().contains(q)
        }.reversed()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
            .statusBarsPadding()
    ) {
        // 顶部搜索栏（参考图四）
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    if (activeTab != SearchFilterTab.ALL) {
                        activeTab = SearchFilterTab.ALL
                    } else {
                        onBack()
                    }
                }
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFFF2F3F4),
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp)
                ) {
                    Icon(
                        Icons.Default.Search,
                        contentDescription = null,
                        tint = Color(0xFF8A948E),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text(
                                text = when (activeTab) {
                                    SearchFilterTab.VIDEOS -> "在视频中搜索..."
                                    SearchFilterTab.IMAGES -> "查看全部图片"
                                    SearchFilterTab.ALL -> "搜索聊天内容"
                                },
                                fontSize = 14.sp,
                                color = Color(0xFF8A948E)
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = {
                                query = it
                                if (it.isNotBlank()) activeTab = SearchFilterTab.ALL
                            },
                            singleLine = true,
                            textStyle = TextStyle(fontSize = 14.sp, color = Color(0xFF1B1F1D)),
                            cursorBrush = SolidColor(Color(0xFF2D5A4C)),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (query.isNotEmpty()) {
                        IconButton(
                            onClick = { query = "" },
                            modifier = Modifier.size(22.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "清空", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
        }

        HorizontalDivider(color = Color(0xFFF0F2F0))

        when {
            // 模式 1：有关键词 → 展示实时搜索结果
            query.isNotBlank() -> {
                if (searchResults.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("未找到包含「$query」的聊天内容", fontSize = 14.sp, color = Color(0xFF8A948E))
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xFFF3F5F4))
                    ) {
                        items(searchResults, key = { it.id }) { msg ->
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        when (msg.msgType) {
                                            "douyin" -> if (msg.douyinMeta != null) onOpenVideo(msg)
                                            "image" -> if (!msg.imageUrl.isNullOrBlank()) onPreviewImage(msg.imageUrl)
                                            else -> onLocateMessage(msg.id)
                                        }
                                    }
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = msg.senderName.ifBlank { "匿名" },
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Color(0xFF2D5A4C)
                                            )
                                            val timeStr = remember(msg.createdAt) { MessageTimeFormatter.formatShort(msg.createdAt) }
                                            if (timeStr.isNotBlank()) {
                                                Text(
                                                    text = timeStr,
                                                    fontSize = 10.sp,
                                                    color = Color(0xFF8A948E)
                                                )
                                            }
                                        }
                                        Text(
                                            text = when (msg.msgType) {
                                                "douyin" -> if (msg.douyinMeta?.isAudio == true) "音乐" else "视频"
                                                "image" -> "图片"
                                                else -> "定位原文 ›"
                                            },
                                            fontSize = 11.sp,
                                            color = Color(0xFF7B8781)
                                        )
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = when (msg.msgType) {
                                            "douyin" -> {
                                                val prefix = if (msg.douyinMeta?.isAudio == true) "[音乐]" else "[视频]"
                                                "$prefix ${msg.douyinMeta?.title.orEmpty()} · @${msg.douyinMeta?.author.orEmpty()}"
                                            }
                                            "image" -> "[图片]"
                                            else -> msg.content.orEmpty()
                                        },
                                        fontSize = 14.sp,
                                        color = Color(0xFF1B1F1D),
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 模式 2：快捷分类 - 分享的视频
            activeTab == SearchFilterTab.VIDEOS -> {
                if (videoMessages.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("本频道还没有分享过视频", fontSize = 14.sp, color = Color(0xFF8A948E))
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xFFF3F5F4))
                    ) {
                        items(videoMessages, key = { it.id }) { msg ->
                            val meta = msg.douyinMeta!!
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenVideo(msg) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(width = 104.dp, height = 68.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color(0xFF1F2623))
                                    ) {
                                        if (meta.coverUrl.isNotBlank()) {
                                            AsyncImage(
                                                model = ImageRequest.Builder(context)
                                                    .data(meta.coverUrl)
                                                    .addHeader("User-Agent", ROOM_COVER_UA)
                                                    .addHeader("Referer", "https://www.douyin.com/")
                                                    .build(),
                                                contentDescription = meta.title,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                        Icon(
                                            Icons.Default.PlayArrow,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier
                                                .align(Alignment.Center)
                                                .size(28.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = meta.title.ifBlank { "分享视频" },
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        val timeStr = remember(msg.createdAt) { MessageTimeFormatter.formatShort(msg.createdAt) }
                                        Text(
                                            text = buildString {
                                                append("@${meta.author} · ${msg.senderName} 分享")
                                                if (timeStr.isNotBlank()) append(" · $timeStr")
                                            },
                                            fontSize = 11.sp,
                                            color = Color(0xFF7B8781),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 模式 3：快捷分类 - 聊天的图片（3 列网格）
            activeTab == SearchFilterTab.IMAGES -> {
                if (imageMessages.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("本频道还没有发送过图片", fontSize = 14.sp, color = Color(0xFF8A948E))
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        contentPadding = PaddingValues(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(imageMessages, key = { it.id }) { msg ->
                            AsyncImage(
                                model = msg.imageUrl,
                                contentDescription = "聊天图片",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { msg.imageUrl?.let(onPreviewImage) }
                            )
                        }
                    }
                }
            }

            // 模式 4：默认空搜索页（严格参考图四：快速搜索聊天内容 + 视频/图片双快捷入口）
            else -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 42.dp, start = 24.dp, end = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "快速搜索聊天内容",
                        fontSize = 13.sp,
                        color = Color(0xFF7B8781)
                    )
                    Spacer(Modifier.height(28.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        QuickSearchCategoryItem(
                            icon = Icons.Default.PlayCircleOutline,
                            label = "分享的视频",
                            count = videoMessages.size,
                            onClick = { activeTab = SearchFilterTab.VIDEOS }
                        )
                        QuickSearchCategoryItem(
                            icon = Icons.Default.Image,
                            label = "聊天的图片",
                            count = imageMessages.size,
                            onClick = { activeTab = SearchFilterTab.IMAGES }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickSearchCategoryItem(
    icon: ImageVector,
    label: String,
    count: Int,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 14.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = Color(0xFF2A332E),
            modifier = Modifier.size(30.dp)
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = label,
            fontSize = 13.sp,
            color = Color(0xFF5A6660)
        )
        Text(
            text = "$count",
            fontSize = 11.sp,
            color = Color(0xFF9EA8A2)
        )
    }
}
