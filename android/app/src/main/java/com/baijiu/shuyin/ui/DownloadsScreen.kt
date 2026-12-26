package com.baijiu.shuyin.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.baijiu.shuyin.data.DownloadStatus
import com.baijiu.shuyin.data.DownloadTask
import com.baijiu.shuyin.data.LocalPrefs
import com.baijiu.shuyin.data.ShuyinCacheManager
import com.baijiu.shuyin.data.ShuyinDownloadManager
import com.baijiu.shuyin.data.SupabaseRepository

private val ForestPrimary = Color(0xFF2D5A4C)
private val ForestSoftBg = Color(0xFFE7F3EE)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsSettingsScreen(
    prefs: LocalPrefs,
    repo: SupabaseRepository,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val tasks by ShuyinDownloadManager.tasks.collectAsState()
    var filterIndex by remember { mutableIntStateOf(0) } // 0=全部 1=进行中 2=已完成

    var videoMode by remember { mutableStateOf(prefs.getVideoDownloadMode()) }
    var videoRelPath by remember { mutableStateOf(prefs.getVideoDownloadRelativePath()) }
    var videoDisplayPath by remember { mutableStateOf(prefs.getVideoDownloadDisplayPath()) }

    var audioMode by remember { mutableStateOf(prefs.getAudioDownloadMode()) }
    var audioRelPath by remember { mutableStateOf(prefs.getAudioDownloadRelativePath()) }
    var audioDisplayPath by remember { mutableStateOf(prefs.getAudioDownloadDisplayPath()) }

    fun syncPathState() {
        videoMode = prefs.getVideoDownloadMode()
        videoRelPath = prefs.getVideoDownloadRelativePath()
        videoDisplayPath = prefs.getVideoDownloadDisplayPath()
        audioMode = prefs.getAudioDownloadMode()
        audioRelPath = prefs.getAudioDownloadRelativePath()
        audioDisplayPath = prefs.getAudioDownloadDisplayPath()
    }

    val videoDirPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            prefs.setVideoDownloadTreeUri(uri.toString())
            syncPathState()
            Toast.makeText(context, "视频下载位置已更新", Toast.LENGTH_SHORT).show()
        }
    }

    val audioDirPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            prefs.setAudioDownloadTreeUri(uri.toString())
            syncPathState()
            Toast.makeText(context, "音频下载位置已更新", Toast.LENGTH_SHORT).show()
        }
    }

    val activeCount = tasks.count { it.isActive }
    val completedCount = tasks.count { it.status == DownloadStatus.COMPLETED }
    val filteredTasks = remember(tasks, filterIndex) {
        when (filterIndex) {
            1 -> tasks.filter { it.isActive }
            2 -> tasks.filter { it.status == DownloadStatus.COMPLETED }
            else -> tasks
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("下载管理", fontSize = 18.sp, fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    if (completedCount > 0) {
                        TextButton(onClick = {
                            ShuyinDownloadManager.clearCompleted()
                            Toast.makeText(context, "已清空已完成记录", Toast.LENGTH_SHORT).show()
                        }) {
                            Text("清空已完成", fontSize = 13.sp, color = ForestPrimary)
                        }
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
            // 下载地址设置卡片
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "下载保存位置",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF1B1F1D)
                        )
                        Spacer(Modifier.height(12.dp))

                        DownloadPathSection(
                            icon = Icons.Default.VideoFile,
                            label = "视频下载位置",
                            currentPath = videoDisplayPath,
                            isCustomSaf = videoMode == "saf",
                            presets = listOf("Movies/Shuyin", "Download/Shuyin", "DCIM/Shuyin"),
                            selectedPreset = if (videoMode == "preset") videoRelPath else "",
                            onSelectPreset = { p ->
                                prefs.setVideoDownloadPreset(p)
                                syncPathState()
                            },
                            onPickCustomFolder = { videoDirPicker.launch(null) },
                            onResetDefault = {
                                prefs.setVideoDownloadPreset(LocalPrefs.DEFAULT_VIDEO_DIR)
                                syncPathState()
                            }
                        )

                        Spacer(Modifier.height(14.dp))
                        HorizontalDivider(color = Color(0xFFF0F2F0))
                        Spacer(Modifier.height(14.dp))

                        DownloadPathSection(
                            icon = Icons.Default.AudioFile,
                            label = "音频下载位置",
                            currentPath = audioDisplayPath,
                            isCustomSaf = audioMode == "saf",
                            presets = listOf("Music/Shuyin", "Download/Shuyin"),
                            selectedPreset = if (audioMode == "preset") audioRelPath else "",
                            onSelectPreset = { p ->
                                prefs.setAudioDownloadPreset(p)
                                syncPathState()
                            },
                            onPickCustomFolder = { audioDirPicker.launch(null) },
                            onResetDefault = {
                                prefs.setAudioDownloadPreset(LocalPrefs.DEFAULT_AUDIO_DIR)
                                syncPathState()
                            }
                        )

                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "提示：选择自定义文件夹后，后续新下载的视频/音频将直接保存到对应目录；已下载文件不会自动移动。",
                            fontSize = 11.sp,
                            lineHeight = 16.sp,
                            color = Color(0xFF8A948E)
                        )
                    }
                }
            }

            // 下载队列标题与筛选
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (activeCount > 0) "下载队列（进行中 $activeCount）" else "下载队列（共 ${tasks.size}）",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF1B1F1D)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("全部", "进行中", "已完成").forEachIndexed { idx, label ->
                            FilterChip(
                                selected = filterIndex == idx,
                                onClick = { filterIndex = idx },
                                label = { Text(label, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ForestSoftBg,
                                    selectedLabelColor = ForestPrimary
                                ),
                                modifier = Modifier.height(28.dp)
                            )
                        }
                    }
                }
            }

            if (filteredTasks.isEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 36.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = when (filterIndex) {
                                    1 -> "当前没有正在下载的任务"
                                    2 -> "还没有已完成的下载记录"
                                    else -> "下载队列为空，在视频/音乐中点击下载后会在此显示进度"
                                },
                                fontSize = 13.sp,
                                color = Color(0xFF8A948E)
                            )
                        }
                    }
                }
            } else {
                items(filteredTasks, key = { it.id }) { task ->
                    DownloadTaskCard(
                        task = task,
                        onCancel = { ShuyinDownloadManager.cancel(task.id) },
                        onRetry = { ShuyinDownloadManager.retry(context, repo, task.id) },
                        onRemove = { ShuyinDownloadManager.remove(task.id) },
                        onOpen = {
                            if (task.savedUri.isNotBlank()) {
                                val mime = when (task.mediaType) {
                                    "audio" -> "audio/mpeg"
                                    "gallery" -> "image/*"
                                    else -> "video/mp4"
                                }
                                runCatching {
                                    val intent = Intent(Intent.ACTION_VIEW).apply {
                                        setDataAndType(Uri.parse(task.savedUri), mime)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(intent)
                                }.onFailure {
                                    Toast.makeText(context, "无法直接打开，请前往系统文件管理查看", Toast.LENGTH_SHORT).show()
                                }
                            } else {
                                Toast.makeText(context, "请前往系统相册查看：${task.savedLocation}", Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun DownloadPathSection(
    icon: ImageVector,
    label: String,
    currentPath: String,
    isCustomSaf: Boolean,
    presets: List<String>,
    selectedPreset: String,
    onSelectPreset: (String) -> Unit,
    onPickCustomFolder: () -> Unit,
    onResetDefault: () -> Unit
) {
    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(icon, contentDescription = null, tint = ForestPrimary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text = label,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = Color(0xFF1B1F1D),
                modifier = Modifier.weight(1f)
            )
            if (isCustomSaf) {
                Surface(shape = RoundedCornerShape(6.dp), color = ForestSoftBg) {
                    Text(
                        text = "自定义目录",
                        fontSize = 10.sp,
                        color = ForestPrimary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = Color(0xFFF3F5F4),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = currentPath,
                fontSize = 12.sp,
                color = Color(0xFF2D3833),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            presets.forEach { preset ->
                FilterChip(
                    selected = !isCustomSaf && selectedPreset == preset,
                    onClick = { onSelectPreset(preset) },
                    label = { Text(preset, fontSize = 11.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ForestSoftBg,
                        selectedLabelColor = ForestPrimary
                    ),
                    modifier = Modifier.height(30.dp)
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = onPickCustomFolder,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.height(36.dp)
            ) {
                Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(5.dp))
                Text("选择自定义文件夹", fontSize = 12.sp)
            }
            TextButton(
                onClick = onResetDefault,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier.height(36.dp)
            ) {
                Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("恢复默认", fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun DownloadTaskCard(
    task: DownloadTask,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onRemove: () -> Unit,
    onOpen: () -> Unit
) {
    val icon = when (task.mediaType) {
        "audio" -> Icons.Default.AudioFile
        "gallery" -> Icons.Default.Image
        else -> Icons.Default.VideoFile
    }
    val statusColor = when (task.status) {
        DownloadStatus.COMPLETED -> ForestPrimary
        DownloadStatus.FAILED -> Color(0xFFC62828)
        DownloadStatus.CANCELLED -> Color(0xFF7B8781)
        else -> Color(0xFF1E6B52)
    }
    val statusLabel = when (task.status) {
        DownloadStatus.QUEUED -> "排队中"
        DownloadStatus.DOWNLOADING -> if (task.progress >= 0f) "${(task.progress * 100).toInt()}%" else "下载中"
        DownloadStatus.COMPLETED -> "已完成"
        DownloadStatus.FAILED -> "失败"
        DownloadStatus.CANCELLED -> "已取消"
    }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = CircleShape,
                    color = ForestSoftBg,
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(icon, contentDescription = null, tint = ForestPrimary, modifier = Modifier.size(19.dp))
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.title,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFF1B1F1D),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (task.author.isNotBlank()) {
                        Text(
                            text = task.author,
                            fontSize = 11.sp,
                            color = Color(0xFF8A948E),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = statusColor.copy(alpha = 0.12f)
                ) {
                    Text(
                        text = statusLabel,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }

            if (task.status == DownloadStatus.DOWNLOADING || task.status == DownloadStatus.QUEUED) {
                Spacer(Modifier.height(10.dp))
                if (task.status == DownloadStatus.DOWNLOADING && task.progress < 0f) {
                    LinearProgressIndicator(
                        color = ForestPrimary,
                        trackColor = Color(0xFFE3EAE6),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                } else {
                    LinearProgressIndicator(
                        progress = { task.progress.coerceIn(0f, 1f) },
                        color = ForestPrimary,
                        trackColor = Color(0xFFE3EAE6),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val metricText = when {
                        task.status == DownloadStatus.QUEUED -> "等待前序任务完成..."
                        task.mediaType == "gallery" && task.totalBytes > 0 ->
                            "第 ${task.downloadedBytes} / ${task.totalBytes} 张"
                        task.totalBytes > 0 ->
                            "${ShuyinCacheManager.formatBytes(task.downloadedBytes)} / ${ShuyinCacheManager.formatBytes(task.totalBytes)}"
                        else -> ShuyinCacheManager.formatBytes(task.downloadedBytes)
                    }
                    val speedText = ShuyinDownloadManager.formatSpeed(task.speedBytesPerSec)
                    Text(
                        text = if (speedText.isNotBlank()) "$metricText · $speedText" else metricText,
                        fontSize = 11.sp,
                        color = Color(0xFF5A6660)
                    )
                    TextButton(
                        onClick = onCancel,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        modifier = Modifier.height(26.dp)
                    ) {
                        Icon(Icons.Default.Cancel, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("取消", fontSize = 11.sp)
                    }
                }
            } else {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (task.status == DownloadStatus.COMPLETED) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                        contentDescription = null,
                        tint = statusColor,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = when (task.status) {
                            DownloadStatus.COMPLETED -> task.savedLocation.ifBlank { "已保存到本地" }
                            else -> task.errorMessage.ifBlank { "下载未完成" }
                        },
                        fontSize = 11.5.sp,
                        color = if (task.status == DownloadStatus.COMPLETED) Color(0xFF5A6660) else statusColor,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (task.status == DownloadStatus.COMPLETED) {
                        TextButton(
                            onClick = onOpen,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier.height(28.dp)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(2.dp))
                            Text("打开", fontSize = 11.sp)
                        }
                    } else if (task.meta != null) {
                        TextButton(
                            onClick = onRetry,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier.height(28.dp)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(2.dp))
                            Text("重试", fontSize = 11.sp)
                        }
                    }
                    IconButton(onClick = onRemove, modifier = Modifier.size(28.dp)) {
                        Icon(
                            Icons.Default.DeleteOutline,
                            contentDescription = "删除记录",
                            tint = Color(0xFF8A948E),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}
