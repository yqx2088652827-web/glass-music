package com.yinyue.music.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yinyue.music.data.settings.AppSettings
import com.yinyue.music.ui.theme.MusicCornerRadius

/**
 * Lightweight first-run guide. It never requests permissions by itself; the parent screen starts
 * the audio/SAF flow only after the user picks a concrete action.
 */
@Composable
fun OnboardingScreen(
    settings: AppSettings,
    onCloudMatchingChange: (Boolean) -> Unit,
    onScan: () -> Unit,
    onImportFolder: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var step by remember { mutableIntStateOf(0) }
    val palette = listOf(Color(0xFFE7374C), Color(0xFF7D334B), Color(0xFF17171B))
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(palette)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp),
        ) {
            Spacer(Modifier.height(30.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = Color.White,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    text = "音乐",
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.weight(1f))
            when (step) {
                0 -> OnboardingPage(
                    icon = Icons.Rounded.Lock,
                    title = "把音乐留在本地",
                    body = "扫描、播放、歌词和封面都不依赖网络。音频文件始终留在你的设备上，" +
                        "不会上传到任何服务器。",
                )

                1 -> OnboardingPage(
                    icon = Icons.Rounded.CloudQueue,
                    title = "云端只补信息",
                    body = "开启云端匹配后，只发送歌名、歌手、专辑和时长，用于查找更准确的歌曲信息、" +
                        "封面与歌词。音频内容永不上传，也可以一直保持关闭。",
                    extra = {
                        Spacer(Modifier.height(20.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(MusicCornerRadius))
                                .background(Color.White.copy(alpha = 0.10f))
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = "允许云端信息补全",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                )
                                Text(
                                    text = "默认关闭，可随时在设置中更改",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.65f),
                                )
                            }
                            Switch(
                                checked = settings.cloudMatchingEnabled,
                                onCheckedChange = onCloudMatchingChange,
                            )
                        }
                    },
                )

                else -> OnboardingPage(
                    icon = Icons.Rounded.Search,
                    title = "开始整理你的资料库",
                    body = "从系统媒体库扫描已有音乐，或选择一个文件夹导入。默认会忽略铃声、提示音和" +
                        "过短的片段。",
                    extra = {
                        Spacer(Modifier.height(24.dp))
                        Button(
                            onClick = onScan,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("扫描设备音乐")
                        }
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = onImportFolder,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("选择文件夹导入")
                        }
                        Spacer(Modifier.height(10.dp))
                        TextButton(
                            onClick = onSkip,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("暂不导入", color = Color.White.copy(alpha = 0.75f))
                        }
                    },
                )
            }
            Spacer(Modifier.weight(1f))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
            ) {
                repeat(3) { index ->
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 4.dp)
                            .size(width = if (index == step) 22.dp else 7.dp, height = 7.dp)
                            .clip(CircleShape)
                            .background(
                                if (index == step) Color.White
                                else Color.White.copy(alpha = 0.35f),
                            ),
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
            if (step < 2) {
                Button(
                    onClick = { step++ },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(if (step == 0) "继续" else "下一步") }
            } else {
                Text(
                    text = "你可以在设置中随时重新查看这些说明。",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.6f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
private fun OnboardingPage(
    icon: ImageVector,
    title: String,
    body: String,
    extra: @Composable (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(MusicCornerRadius))
                .background(Color.White.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(30.dp))
        }
        Spacer(Modifier.height(22.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.displaySmall,
            color = Color.White,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyLarge,
            color = Color.White.copy(alpha = 0.78f),
        )
        extra?.invoke()
    }
}
