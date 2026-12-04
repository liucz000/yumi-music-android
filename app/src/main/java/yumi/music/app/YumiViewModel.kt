package yumi.music.app

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import yumi.music.app.data.HomeFeed
import yumi.music.app.data.MusicRepository
import yumi.music.app.design.GlassStyle
import yumi.music.app.data.PlaylistInfo
import yumi.music.app.data.uid
import yumi.music.app.playback.PlayerController
import yumi.music.app.playback.PlaybackUiState
import yumi.music.model.CatalogItem
import yumi.music.model.Lyric
import yumi.music.model.Song

enum class Tab { Listen, Search, Library, Studio }

data class HomeUiState(
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val feed: HomeFeed = HomeFeed(),
    val recent: List<Song> = emptyList(),
    val error: String? = null,
)

data class SearchUiState(
    val query: String = "",
    val sourceIndex: Int = 0,
    val results: List<Song> = emptyList(),
    val history: List<String> = emptyList(),
    val loading: Boolean = false,
    val searched: Boolean = false,
    val error: String? = null,
)

data class LibraryUiState(
    val favorites: List<Song> = emptyList(),
    val playlists: List<PlaylistInfo> = emptyList(),
    val recent: List<Song> = emptyList(),
) {
    fun isFavorite(song: Song?): Boolean =
        song != null && favorites.any { it.id == song.id }
}

data class CollectionDetail(
    val title: String,
    val subtitle: String = "",
    val cover: String = "",
    val songs: List<Song> = emptyList(),
    val loading: Boolean = false,
    val localPlaylist: String? = null,
    val error: String? = null,
)

class YumiViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = app.getSharedPreferences("yumi_modern", Context.MODE_PRIVATE)
    val repository = MusicRepository(app)
    val player = PlayerController(app)

    private val _tab = MutableStateFlow(Tab.Listen)
    val tab: StateFlow<Tab> = _tab.asStateFlow()

    private val _home = MutableStateFlow(HomeUiState(recent = repository.recentSongs()))
    val home: StateFlow<HomeUiState> = _home.asStateFlow()

    private val _search = MutableStateFlow(
        SearchUiState(sourceIndex = repository.sourceIndex, history = repository.searchHistory())
    )
    val search: StateFlow<SearchUiState> = _search.asStateFlow()

    private val _library = MutableStateFlow(LibraryUiState())
    val library: StateFlow<LibraryUiState> = _library.asStateFlow()

    private val _detail = MutableStateFlow<CollectionDetail?>(null)
    val detail: StateFlow<CollectionDetail?> = _detail.asStateFlow()

    private val _showPlayer = MutableStateFlow(false)
    val showPlayer: StateFlow<Boolean> = _showPlayer.asStateFlow()

    private val _showQueue = MutableStateFlow(false)
    val showQueue: StateFlow<Boolean> = _showQueue.asStateFlow()

    private val _lyrics = MutableStateFlow<List<Lyric>>(emptyList())
    val lyrics: StateFlow<List<Lyric>> = _lyrics.asStateFlow()

    private val _darkTheme = MutableStateFlow(prefs.getBoolean("dark", true))
    val darkTheme: StateFlow<Boolean> = _darkTheme.asStateFlow()

    private val _glassTheme = MutableStateFlow(repository.glassEnabled)
    val glassTheme: StateFlow<Boolean> = _glassTheme.asStateFlow()

    private val _glassStyle = MutableStateFlow(
        if (prefs.getInt("glass_style", 0) == 1) GlassStyle.Clear else GlassStyle.Frosted
    )
    val glassStyle: StateFlow<GlassStyle> = _glassStyle.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private var searchJob: Job? = null
    private var lyricJob: Job? = null
    private var lastRecordedKey: String? = null

    init {
        player.start()
        refreshHome(initial = true)
        refreshLibrary()
        viewModelScope.launch {
            player.state
                .map { it.song?.uid() }
                .distinctUntilChanged()
                .collect { key ->
                    val song = player.state.value.song
                    if (song != null && key != null) {
                        if (key != lastRecordedKey) {
                            lastRecordedKey = key
                            repository.recordRecent(song)
                            _home.value = _home.value.copy(recent = repository.recentSongs())
                            _library.value = _library.value.copy(recent = repository.recentSongs())
                        }
                        loadLyrics(song)
                    }
                }
        }
    }

    // ---------------- 导航 ----------------

    fun selectTab(next: Tab) {
        _tab.value = next
        if (next == Tab.Library) refreshLibrary()
    }

    fun openPlayer() {
        _showPlayer.value = true
    }

    fun closePlayer() {
        _showPlayer.value = false
    }

    fun toggleQueue(show: Boolean = !_showQueue.value) {
        _showQueue.value = show
    }

    fun openDetail(detail: CollectionDetail) {
        _detail.value = detail
    }

    fun openLocalPlaylist(name: String) {
        _detail.value = CollectionDetail(
            title = name,
            subtitle = "我的歌单",
            cover = repository.playlistSongs(name).firstOrNull()?.picUrl.orEmpty(),
            songs = repository.playlistSongs(name),
            localPlaylist = name,
        )
    }

    fun openRemotePlaylist(item: CatalogItem) {
        _detail.value = CollectionDetail(
            title = item.name ?: "歌单",
            subtitle = item.desc ?: "",
            cover = item.picUrl ?: "",
            loading = true,
        )
        viewModelScope.launch {
            val songs = repository.loadPlaylistSongs(item.id)
            _detail.value = _detail.value?.copy(
                songs = songs,
                loading = false,
                error = if (songs.isEmpty()) "这个歌单暂时无法加载" else null,
            )
        }
    }

    fun closeDetail() {
        _detail.value = null
    }

    // ---------------- 首页 ----------------

    fun refreshHome(initial: Boolean = false) {
        val current = _home.value
        _home.value = if (initial) current.copy(loading = true, error = null)
        else current.copy(refreshing = true, error = null)
        viewModelScope.launch {
            val feed = runCatching { repository.loadHome() }
            feed.onSuccess {
                _home.value = _home.value.copy(
                    loading = false,
                    refreshing = false,
                    feed = it,
                    recent = repository.recentSongs(),
                    error = null,
                )
            }.onFailure {
                _home.value = _home.value.copy(
                    loading = false,
                    refreshing = false,
                    recent = repository.recentSongs(),
                    error = "网络没有回应，稍后再试一次",
                )
            }
        }
    }

    // ---------------- 搜索 ----------------

    fun onQueryChange(value: String) {
        _search.value = _search.value.copy(query = value, error = null)
        scheduleSearch()
    }

    fun submitSearch() {
        val kw = _search.value.query.trim()
        if (kw.isEmpty()) return
        repository.addSearchHistory(kw)
        _search.value = _search.value.copy(history = repository.searchHistory())
        runSearch(kw)
    }

    fun tapHistory(keyword: String) {
        _search.value = _search.value.copy(query = keyword)
        submitSearch()
    }

    fun clearHistory() {
        repository.clearSearchHistory()
        _search.value = _search.value.copy(history = emptyList())
    }

    fun selectSource(index: Int) {
        repository.sourceIndex = index
        _search.value = _search.value.copy(sourceIndex = index)
        val kw = _search.value.query.trim()
        if (kw.isNotEmpty()) runSearch(kw)
    }

    private fun scheduleSearch() {
        searchJob?.cancel()
        val kw = _search.value.query.trim()
        if (kw.isEmpty()) {
            _search.value = _search.value.copy(results = emptyList(), searched = false, loading = false)
            return
        }
        searchJob = viewModelScope.launch {
            delay(420)
            runSearch(kw)
        }
    }

    private fun runSearch(keyword: String) {
        searchJob?.cancel()
        _search.value = _search.value.copy(loading = true, error = null)
        searchJob = viewModelScope.launch {
            runCatching { repository.search(keyword) }
                .onSuccess { songs ->
                    if (_search.value.query.trim() != keyword) return@onSuccess
                    _search.value = _search.value.copy(
                        loading = false,
                        searched = true,
                        results = songs,
                        error = null,
                    )
                }
                .onFailure {
                    _search.value = _search.value.copy(
                        loading = false,
                        searched = true,
                        results = emptyList(),
                        error = "搜索失败，检查网络或换个关键词",
                    )
                }
        }
    }

    // ---------------- 收藏 / 歌单 ----------------

    fun refreshLibrary() {
        _library.value = LibraryUiState(
            favorites = repository.favorites(),
            playlists = repository.playlists(),
            recent = repository.recentSongs(),
        )
    }

    fun toggleFavorite(song: Song) {
        val added = repository.toggleFavorite(song)
        refreshLibrary()
        _messages.tryEmit(if (added) "已收藏 · ${song.name}" else "已取消收藏")
    }

    fun createPlaylist(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        if (repository.createPlaylist(trimmed)) {
            refreshLibrary()
            _messages.tryEmit("歌单「$trimmed」已创建")
        } else {
            _messages.tryEmit("歌单已存在")
        }
    }

    fun addToPlaylist(playlist: String, song: Song) {
        val ok = repository.addToPlaylist(playlist, song)
        refreshLibrary()
        _messages.tryEmit(if (ok) "已加入「$playlist」" else "「$playlist」里已经有这首歌")
    }

    fun removeFromPlaylist(playlist: String, song: Song) {
        repository.removeFromPlaylist(playlist, song)
        refreshLibrary()
        _detail.value = _detail.value?.let {
            if (it.localPlaylist == playlist) {
                it.copy(songs = repository.playlistSongs(playlist))
            } else it
        }
    }

    fun removePlaylist(name: String) {
        repository.removePlaylist(name)
        refreshLibrary()
        _detail.value = null
        _messages.tryEmit("已删除歌单「$name」")
    }

    // ---------------- 播放 ----------------

    fun playFrom(list: List<Song>, index: Int) {
        if (list.isEmpty()) return
        player.play(list, index.coerceIn(0, list.size - 1))
    }

    fun playSong(list: List<Song>, song: Song) {
        val index = list.indexOfFirst { it.uid() == song.uid() }
        playFrom(list, if (index >= 0) index else 0)
    }

    fun togglePlay() = player.toggle()

    fun next() = player.next()

    fun previous() = player.previous()

    fun seekTo(ms: Int) = player.seekTo(ms)

    fun cycleMode() = player.cycleMode()

    fun clearRecent() {
        repository.clearRecent()
        refreshLibrary()
        _home.value = _home.value.copy(recent = emptyList())
        _messages.tryEmit("最近播放已清空")
    }

    // ---------------- 音质 / 主题 ----------------

    fun setQuality(index: Int) {
        repository.qualityIndex = index
        _messages.tryEmit("默认音质：${repository.qualityLabels[index]}")
    }

    fun setSource(index: Int) {
        selectSource(index)
        _messages.tryEmit("音源：${repository.sourceLabel(index)}")
    }

    fun toggleTheme() {
        val next = !_darkTheme.value
        _darkTheme.value = next
        prefs.edit().putBoolean("dark", next).apply()
    }

    fun toggleGlass() {
        val next = !_glassTheme.value
        _glassTheme.value = next
        repository.glassEnabled = next
        _messages.tryEmit(if (next) "液态玻璃：已开启" else "液态玻璃：已关闭")
    }

    fun setGlassStyle(style: GlassStyle) {
        if (_glassStyle.value == style) return
        _glassStyle.value = style
        prefs.edit().putInt("glass_style", if (style == GlassStyle.Frosted) 0 else 1).apply()
        _messages.tryEmit("玻璃质感：${style.label}")
    }

    fun showMessage(text: String) {
        _messages.tryEmit(text)
    }

    private fun loadLyrics(song: Song) {
        lyricJob?.cancel()
        _lyrics.value = emptyList()
        lyricJob = viewModelScope.launch {
            _lyrics.value = repository.loadLyrics(song)
        }
    }

    override fun onCleared() {
        player.stopBinding()
        super.onCleared()
    }
}
