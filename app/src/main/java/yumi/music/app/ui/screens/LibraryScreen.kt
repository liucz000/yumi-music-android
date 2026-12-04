package yumi.music.app.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import yumi.music.app.LibraryUiState
import yumi.music.app.data.PlaylistInfo
import yumi.music.app.design.liquidClickable
import yumi.music.app.design.yumiColors
import yumi.music.app.design.yumiPanel
import yumi.music.app.playback.PlaybackUiState
import yumi.music.app.ui.components.CoverArt
import yumi.music.app.ui.components.EmptyState
import yumi.music.app.ui.components.Label
import yumi.music.app.ui.components.RoundIconButton
import yumi.music.app.ui.components.SongRow
import yumi.music.app.ui.components.YumiPill
import yumi.music.model.Song

@Composable
fun LibraryScreen(
    state: LibraryUiState,
    player: PlaybackUiState,
    wide: Boolean,
    bottomPadding: androidx.compose.ui.unit.Dp,
    onPlay: (List<Song>, Int) -> Unit,
    onToggleFavorite: (Song) -> Unit,
    onLongPress: (Song) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onClearRecent: () -> Unit,
) {
    val c = yumiColors
    var section by rememberSaveable { mutableIntStateOf(0) }
    var showCreate by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = if (wide) 40.dp else 20.dp,
            end = if (wide) 40.dp else 20.dp,
            top = if (wide) 30.dp else 14.dp,
            bottom = bottomPadding,
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Label("Library · 本地唱片架")
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "我的唱片架",
                        style = if (wide) MaterialTheme.typography.displayMedium
                        else MaterialTheme.typography.displaySmall,
                        color = c.text,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${state.favorites.size} 首收藏 · ${state.playlists.size} 张歌单",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textDim,
                    )
                }
                Box(
                    Modifier
                        .clip(CircleShape)
                        .background(c.accent)
                        .liquidClickable(
                            onClick = { showCreate = true },
                            pressedScale = 0.92f,
                            glow = 0.12f,
                            radius = 50.dp,
                        )
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.Add,
                            contentDescription = null,
                            tint = c.accentInk,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            "新建歌单",
                            style = MaterialTheme.typography.labelLarge,
                            color = c.accentInk,
                        )
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            Segmented(
                labels = listOf("收藏", "歌单", "最近"),
                selected = section,
                onSelect = { section = it },
            )
            Spacer(Modifier.height(10.dp))
        }

        when (section) {
            0 -> {
                if (state.favorites.isEmpty()) {
                    item {
                        EmptyState(
                            title = "还没有收藏",
                            subtitle = "在歌曲右侧点一下爱心，它就会留在这里",
                        )
                    }
                } else {
                    item {
                        ListActionBar(
                            text = "全部播放 · ${state.favorites.size} 首",
                            onClick = { onPlay(state.favorites, 0) },
                        )
                    }
                    items(state.favorites, key = { "fav-${it.source}-${it.sid}-${it.id}" }) { song ->
                        SongRow(
                            song = song,
                            isCurrent = player.song?.id == song.id,
                            isPlaying = player.playing && player.song?.id == song.id,
                            isFavorite = true,
                            index = state.favorites.indexOf(song),
                            modifier = Modifier.animateItem(),
                            onTap = {
                                val i = state.favorites.indexOf(song)
                                onPlay(state.favorites, if (i >= 0) i else 0)
                            },
                            onFavorite = { onToggleFavorite(song) },
                            onLongPress = { onLongPress(song) },
                        )
                    }
                }
            }
            1 -> {
                val columns = if (wide) 4 else 2
                val cells: List<PlaylistInfo?> = listOf(null) + state.playlists
                items(cells.chunked(columns)) { row ->
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            row.forEach { playlist ->
                                if (playlist == null) {
                                    NewPlaylistCard(
                                        modifier = Modifier.weight(1f),
                                        onClick = { showCreate = true },
                                    )
                                } else {
                                    LocalPlaylistCard(
                                        playlist = playlist,
                                        modifier = Modifier.weight(1f),
                                        onClick = { onOpenPlaylist(playlist.name) },
                                        onDelete = { pendingDelete = playlist.name },
                                    )
                                }
                            }
                            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                        Spacer(Modifier.height(14.dp))
                    }
                }
            }
            else -> {
                if (state.recent.isEmpty()) {
                    item {
                        EmptyState(
                            title = "最近很安静",
                            subtitle = "播放过的歌会自动出现在这里",
                        )
                    }
                } else {
                    item {
                        ListActionBar(text = "播放最近 · ${state.recent.size} 首", onClick = {
                            onPlay(state.recent, 0)
                        }, trailing = "清空", onTrailing = onClearRecent)
                    }
                    items(state.recent, key = { "recent-${it.source}-${it.sid}-${it.id}" }) { song ->
                        SongRow(
                            song = song,
                            isCurrent = player.song?.id == song.id,
                            isPlaying = player.playing && player.song?.id == song.id,
                            isFavorite = state.isFavorite(song),
                            index = state.recent.indexOf(song),
                            modifier = Modifier.animateItem(),
                            onTap = {
                                val i = state.recent.indexOf(song)
                                onPlay(state.recent, if (i >= 0) i else 0)
                            },
                            onFavorite = { onToggleFavorite(song) },
                            onLongPress = { onLongPress(song) },
                        )
                    }
                }
            }
        }
    }

    if (showCreate) {
        CreatePlaylistDialog(
            onDismiss = { showCreate = false },
            onConfirm = {
                showCreate = false
                onCreatePlaylist(it)
            },
        )
    }

    pendingDelete?.let { name ->
        DeletePlaylistDialog(
            name = name,
            onDismiss = { pendingDelete = null },
            onConfirm = {
                pendingDelete = null
                onDeletePlaylist(name)
            },
        )
    }
}

@Composable
private fun Segmented(
    labels: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    val c = yumiColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .yumiPanel(16.dp, solid = c.surface)
            .padding(4.dp),
    ) {
        labels.forEachIndexed { index, label ->
            val active = index == selected
            val alpha by animateFloatAsState(if (active) 1f else 0f, label = "seg")
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(13.dp))
                    .background(c.accent.copy(alpha = alpha))
                    .liquidClickable(
                        onClick = { onSelect(index) },
                        pressedScale = 0.95f,
                        glow = 0.08f,
                        radius = 13.dp,
                    )
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (active) c.accentInk else c.textDim,
                )
            }
        }
    }
}

@Composable
private fun ListActionBar(
    text: String,
    onClick: () -> Unit,
    trailing: String? = null,
    onTrailing: (() -> Unit)? = null,
) {
    val c = yumiColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .clip(RoundedCornerShape(50))
                .background(c.accent)
                .liquidClickable(
                    onClick = onClick,
                    pressedScale = 0.92f,
                    glow = 0.12f,
                    radius = 50.dp,
                )
                .padding(horizontal = 14.dp, vertical = 9.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = c.accentInk,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(text, style = MaterialTheme.typography.labelLarge, color = c.accentInk)
            }
        }
        Spacer(Modifier.weight(1f))
        if (trailing != null && onTrailing != null) {
            Text(
                text = trailing,
                style = MaterialTheme.typography.labelLarge,
                color = c.textDim,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .liquidClickable(
                        onClick = onTrailing,
                        pressedScale = 0.92f,
                        glow = 0.07f,
                        radius = 50.dp,
                    )
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun LocalPlaylistCard(
    playlist: PlaylistInfo,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val c = yumiColors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .liquidClickable(
                onClick = onClick,
                pressedScale = 0.97f,
                glow = 0.06f,
                radius = 22.dp,
            ),
    ) {
        Box {
            CoverArt(
                url = playlist.cover,
                seed = playlist.name,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f),
                shape = RoundedCornerShape(22.dp),
                showNote = true,
            )
            RoundIconButton(
                icon = Icons.Rounded.DeleteOutline,
                contentDescription = "删除歌单",
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp),
                size = 30.dp,
                tint = Color.White.copy(alpha = 0.85f),
                background = Color.Black.copy(alpha = 0.35f),
                onClick = onDelete,
            )
        }
        Spacer(Modifier.height(9.dp))
        Text(
            text = playlist.name,
            style = MaterialTheme.typography.titleSmall,
            color = c.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = "${playlist.count} 首",
            style = MaterialTheme.typography.bodySmall,
            color = c.textFaint,
        )
    }
}

@Composable
private fun NewPlaylistCard(modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = yumiColors
    Column(
        modifier = modifier
            .aspectRatio(0.82f)
            .yumiPanel(22.dp, solid = c.surface)
            .border(1.dp, c.hairline, RoundedCornerShape(22.dp))
            .liquidClickable(
                onClick = onClick,
                pressedScale = 0.97f,
                glow = 0.07f,
                radius = 22.dp,
            )
            .padding(16.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(c.accent.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.Add,
                contentDescription = null,
                tint = c.accent,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = "新建歌单",
            style = MaterialTheme.typography.titleSmall,
            color = c.text,
        )
        Text(
            text = "把喜欢的歌收进来",
            style = MaterialTheme.typography.bodySmall,
            color = c.textFaint,
        )
    }
}

@Composable
private fun CreatePlaylistDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val c = yumiColors
    var name by remember { mutableStateOf("") }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .yumiPanel(26.dp, solid = c.surface)
                .border(1.dp, c.hairline, RoundedCornerShape(26.dp))
                .padding(22.dp),
        ) {
            Text("新建歌单", style = MaterialTheme.typography.headlineSmall, color = c.text)
            Spacer(Modifier.height(6.dp))
            Text(
                "给这段私人电台起个名字。",
                style = MaterialTheme.typography.bodySmall,
                color = c.textDim,
            )
            Spacer(Modifier.height(16.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .yumiPanel(14.dp, strength = 0.7f)
                    .border(1.dp, c.hairline, RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 13.dp),
            ) {
                if (name.isEmpty()) {
                    Text(
                        "例如：深夜巡航",
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.textFaint,
                    )
                }
                BasicTextField(
                    value = name,
                    onValueChange = { name = it.take(24) },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.text),
                    cursorBrush = SolidColor(c.accent),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .border(1.dp, c.hairline, RoundedCornerShape(14.dp))
                        .liquidClickable(
                            onClick = onDismiss,
                            pressedScale = 0.95f,
                            glow = 0.06f,
                            radius = 14.dp,
                        )
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("取消", style = MaterialTheme.typography.labelLarge, color = c.textDim)
                }
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (name.isBlank()) c.accent.copy(alpha = 0.3f) else c.accent)
                        .liquidClickable(
                            onClick = { onConfirm(name) },
                            enabled = name.isNotBlank(),
                            pressedScale = 0.95f,
                            glow = 0.12f,
                            radius = 14.dp,
                        )
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "创建",
                        style = MaterialTheme.typography.labelLarge,
                        color = c.accentInk,
                    )
                }
            }
        }
    }
}

@Composable
private fun DeletePlaylistDialog(name: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val c = yumiColors
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .yumiPanel(26.dp, solid = c.surface)
                .border(1.dp, c.hairline, RoundedCornerShape(26.dp))
                .padding(22.dp),
        ) {
            Text("删除歌单？", style = MaterialTheme.typography.headlineSmall, color = c.text)
            Spacer(Modifier.height(8.dp))
            Text(
                "「$name」会从本地移除，收藏与最近播放不受影响。",
                style = MaterialTheme.typography.bodyMedium,
                color = c.textDim,
            )
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .border(1.dp, c.hairline, RoundedCornerShape(14.dp))
                        .liquidClickable(
                            onClick = onDismiss,
                            pressedScale = 0.95f,
                            glow = 0.06f,
                            radius = 14.dp,
                        )
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("保留", style = MaterialTheme.typography.labelLarge, color = c.textDim)
                }
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(c.ember)
                        .liquidClickable(
                            onClick = onConfirm,
                            pressedScale = 0.95f,
                            glow = 0.14f,
                            radius = 14.dp,
                        )
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("删除", style = MaterialTheme.typography.labelLarge, color = Color.White)
                }
            }
        }
    }
}
