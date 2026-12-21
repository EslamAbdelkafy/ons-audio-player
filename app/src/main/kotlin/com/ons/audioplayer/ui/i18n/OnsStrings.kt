package com.ons.audioplayer.ui.i18n

import androidx.compose.runtime.staticCompositionLocalOf
import com.ons.audioplayer.model.AppLanguage
import com.ons.audioplayer.model.LibraryTab
import com.ons.audioplayer.model.MainDestination
import com.ons.audioplayer.model.PlayerLayoutStyle
import com.ons.audioplayer.model.RepeatModeUi
import com.ons.audioplayer.model.SortOption
import com.ons.audioplayer.model.ThemeMode
import com.ons.audioplayer.model.VisualizerStyle

data class OnsStrings(
    val appName: String,
    val audioFilesCount: (Int) -> String,
    val tracksCount: (Int) -> String,
    val selectedCount: (Int) -> String,
    // Nav & Tabs
    val navLibrary: String,
    val navPlaylists: String,
    val navSettings: String,
    val tabTracks: String,
    val tabFolders: String,
    val tabArtists: String,
    val tabAlbums: String,
    // Search & Sort
    val searchPlaceholder: String,
    val sortTitle: String,
    val sortArtist: String,
    val sortNewest: String,
    val sortLongest: String,
    val shufflePlay: String,
    val refresh: String,
    val selectMode: String,
    val selectAll: String,
    val clearSelection: String,
    val playSelected: String,
    val addSelectedToPlaylist: String,
    val addSelectedToQueue: String,
    val deleteSelected: String,
    // Empty / Permissions
    val permissionTitle: String,
    val permissionSubtitle: String,
    val grantPermission: String,
    val importFolderManual: String,
    val noSearchResults: String,
    val noSearchResultsSub: String,
    val noAudioYet: String,
    val noAudioYetSub: String,
    val importFolder: String,
    val importFiles: String,
    val rescan: String,
    // Track actions & dialogs
    val addToQueue: String,
    val addToPlaylist: String,
    val trackDetails: String,
    val editFile: String,
    val renameAndEditTitle: String,
    val fileNameLabel: String,
    val titleLabel: String,
    val artistLabel: String,
    val albumLabel: String,
    val durationLabel: String,
    val folderLabel: String,
    val typeLabel: String,
    val sizeLabel: String,
    val playCountLabel: String,
    val deleteFile: String,
    val confirmDeleteTitle: String,
    val confirmDeleteSingle: (String) -> String,
    val confirmDeleteMultiple: (Int) -> String,
    val removeFromPlaylist: String,
    val save: String,
    val cancel: String,
    val close: String,
    val delete: String,
    val create: String,
    val back: String,
    val options: String,
    // Playlists
    val playlistsTitle: String,
    val newPlaylist: String,
    val smartPlaylists: String,
    val favorites: String,
    val mostPlayed: String,
    val recentlyPlayed: String,
    val customPlaylists: (Int) -> String,
    val noCustomPlaylists: String,
    val noCustomPlaylistsSub: String,
    val playlistEmpty: String,
    val playAll: String,
    val createPlaylistTitle: String,
    val renamePlaylistTitle: String,
    val playlistNameHint: String,
    val addTracksToPlaylistTitle: (Int) -> String,
    val addTrackToPlaylistTitle: (String) -> String,
    val noPlaylistsYetHint: String,
    // Now Playing
    val nowPlayingHeader: String,
    val panelPlayer: String,
    val panelLyrics: String,
    val panelQueue: String,
    val liveSpectrum: String,
    val equalizerLabel: String,
    val sleepTimerLabel: String,
    val lyricsLabel: String,
    val playbackSpeedTitle: String,
    val playbackSpeedHint: String,
    val sleepTimerTitle: String,
    val remainingTime: (String) -> String,
    val cancelTimer: String,
    val minutesShort: (Int) -> String,
    val noLyricsYet: String,
    val noEmbeddedLyrics: String,
    val noEmbeddedLyricsSub: String,
    val importLrc: String,
    val addText: String,
    val editLyricsTitle: String,
    val editLyricsHint: String,
    val queueEmpty: String,
    // Equalizer
    val eqTitle: String,
    val eqActiveDesc: String,
    val eqOffDesc: String,
    val eqPresetsLabel: String,
    val eqBandsLabel: String,
    val bassBoostLabel: String,
    val eqPresetNames: Map<Int, String>,
    // Settings
    val settingsTitle: String,
    val languageSection: String,
    val arabicLabel: String,
    val englishLabel: String,
    val themeSection: String,
    val themeDark: String,
    val themeLight: String,
    val themeSystem: String,
    val playerLayoutSection: String,
    val playerLayoutSpacious: String,
    val playerLayoutCompact: String,
    val playerLayoutHint: String,
    val audioAndVisualSection: String,
    val visualizerStyleLabel: String,
    val visBars: String,
    val visWave: String,
    val visOrbit: String,
    val openEqualizer: String,
    val enableLiveSpectrum: String,
    val dynamicIslandSection: String,
    val notificationsTitle: String,
    val notificationsGrantedSub: String,
    val notificationsDeniedSub: String,
    val enableNotifications: String,
    val openNotificationSettings: String,
    val librarySection: String,
    val hideShortClipsTitle: String,
    val hideShortClipsSub: String,
    val hideWhatsAppTitle: String,
    val hideWhatsAppSub: String,
    val importedSourcesTitle: (Int) -> String,
    val importedFolderType: String,
    val importedFileType: String,
    val aboutSection: String,
    val aboutDesc: String,
    val versionLabel: String,
    // Repeat & messages
    val repeatOff: String,
    val repeatAll: String,
    val repeatOne: String,
    val pressBackAgainToExit: String,
    val unknownArtist: String,
    val unknownAlbum: String,
    val dynamicIslandOpenApp: String,
) {
    fun label(tab: LibraryTab): String = when (tab) {
        LibraryTab.TRACKS -> tabTracks
        LibraryTab.FOLDERS -> tabFolders
        LibraryTab.ARTISTS -> tabArtists
        LibraryTab.ALBUMS -> tabAlbums
    }

    fun label(dest: MainDestination): String = when (dest) {
        MainDestination.LIBRARY -> navLibrary
        MainDestination.PLAYLISTS -> navPlaylists
        MainDestination.SETTINGS -> navSettings
    }

    fun label(sort: SortOption): String = when (sort) {
        SortOption.TITLE_ASC -> sortTitle
        SortOption.ARTIST_ASC -> sortArtist
        SortOption.DATE_ADDED_DESC -> sortNewest
        SortOption.DURATION_DESC -> sortLongest
    }

    fun label(theme: ThemeMode): String = when (theme) {
        ThemeMode.DARK -> themeDark
        ThemeMode.LIGHT -> themeLight
        ThemeMode.SYSTEM -> themeSystem
    }

    fun label(style: VisualizerStyle): String = when (style) {
        VisualizerStyle.BARS -> visBars
        VisualizerStyle.WAVE -> visWave
        VisualizerStyle.ORBIT -> visOrbit
    }

    fun label(repeat: RepeatModeUi): String = when (repeat) {
        RepeatModeUi.OFF -> repeatOff
        RepeatModeUi.ALL -> repeatAll
        RepeatModeUi.ONE -> repeatOne
    }

    fun label(layout: PlayerLayoutStyle): String = when (layout) {
        PlayerLayoutStyle.SPACIOUS -> playerLayoutSpacious
        PlayerLayoutStyle.COMPACT -> playerLayoutCompact
    }

    fun presetName(id: Int): String = eqPresetNames[id] ?: eqPresetNames[0].orEmpty()

    fun displayArtist(raw: String): String {
        val trimmed = raw.trim()
        return if (trimmed.isEmpty() ||
            trimmed == "غير معروف" ||
            trimmed.equals("Unknown", ignoreCase = true) ||
            trimmed.equals("<unknown>", ignoreCase = true)
        ) {
            unknownArtist
        } else {
            raw
        }
    }

    fun displayAlbum(raw: String): String {
        val trimmed = raw.trim()
        return if (trimmed.isEmpty() ||
            trimmed == "بدون ألبوم" ||
            trimmed.equals("No Album", ignoreCase = true) ||
            trimmed.equals("<unknown>", ignoreCase = true)
        ) {
            unknownAlbum
        } else {
            raw
        }
    }

    fun displayLyricsSource(raw: String): String {
        val trimmed = raw.trim()
        val isEn = appName == "Ons"
        return when {
            trimmed.isEmpty() -> panelLyrics
            trimmed == "مدمجة في الملف (ID3)" -> if (isEn) "Embedded (ID3)" else trimmed
            trimmed == "محفوظة في أُنس" || trimmed == "Saved in Ons" -> if (isEn) "Saved in Ons" else "محفوظة في أُنس"
            trimmed == "ملف مستورد" || trimmed == "Imported file" -> if (isEn) "Imported file" else "ملف مستورد"
            trimmed.startsWith("ملف ") -> if (isEn) "${trimmed.removePrefix("ملف ")} File" else trimmed
            else -> raw
        }
    }
}

val ArabicStrings = OnsStrings(
    appName = "أُنس",
    audioFilesCount = { "$it مقطع صوتي" },
    tracksCount = { "$it مقطع" },
    selectedCount = { "تم تحديد $it" },
    navLibrary = "المكتبة",
    navPlaylists = "القوائم",
    navSettings = "الإعدادات",
    tabTracks = "المقاطع",
    tabFolders = "المجلدات",
    tabArtists = "القارئ / المؤدي",
    tabAlbums = "الألبومات",
    searchPlaceholder = "ابحث باسم المقطع أو القارئ أو المجلد...",
    sortTitle = "الاسم (أ - ي)",
    sortArtist = "القارئ / المؤدي",
    sortNewest = "الأحدث إضافة",
    sortLongest = "الأطول مدة",
    shufflePlay = "تشغيل عشوائي",
    refresh = "تحديث",
    selectMode = "تحديد متعدد",
    selectAll = "تحديد الكل",
    clearSelection = "إلغاء التحديد",
    playSelected = "تشغيل المحدد",
    addSelectedToPlaylist = "إضافة لقائمة",
    addSelectedToQueue = "لقائمة الانتظار",
    deleteSelected = "حذف المحدد",
    permissionTitle = "السماح بقراءة الملفات الصوتية",
    permissionSubtitle = "امنح «أُنس» صلاحية الوصول للصوتيات على جهازك ليقوم بعرض جميع ملفات MP3 تلقائياً، أو استورد مجلداً يدوياً.",
    grantPermission = "منح الصلاحية",
    importFolderManual = "استيراد مجلد يدوياً",
    noSearchResults = "لا توجد نتائج للبحث",
    noSearchResultsSub = "جرّب كلمات بحث أخرى أو امسح مربع البحث.",
    noAudioYet = "لا توجد ملفات صوتية بعد",
    noAudioYetSub = "أضف ملفات MP3 على جهازك أو استورد مجلداً كاملاً للبدء بالاستماع.",
    importFolder = "استيراد مجلد",
    importFiles = "استيراد ملفات",
    rescan = "إعادة الفحص",
    addToQueue = "إضافة لقائمة الانتظار",
    addToPlaylist = "إضافة لقائمة استماع",
    trackDetails = "معلومات الملف (ID3)",
    editFile = "إعادة التسمية والتعديل",
    renameAndEditTitle = "تعديل بيانات واسم الملف",
    fileNameLabel = "اسم الملف (بدون الامتداد)",
    titleLabel = "عنوان المقطع",
    artistLabel = "القارئ / المؤدي",
    albumLabel = "الألبوم / السلسلة",
    durationLabel = "المدة",
    folderLabel = "المجلد",
    typeLabel = "النوع",
    sizeLabel = "الحجم",
    playCountLabel = "مرات الاستماع",
    deleteFile = "حذف الملف نهائياً",
    confirmDeleteTitle = "تأكيد الحذف",
    confirmDeleteSingle = { "هل تريد حذف «$it» من الجهاز نهائياً؟" },
    confirmDeleteMultiple = { "هل تريد حذف $it ملفات صوتية من الجهاز نهائياً؟" },
    removeFromPlaylist = "إزالة من القائمة",
    save = "حفظ",
    cancel = "إلغاء",
    close = "إغلاق",
    delete = "حذف",
    create = "إنشاء",
    back = "رجوع",
    options = "خيارات",
    playlistsTitle = "قوائم الاستماع",
    newPlaylist = "قائمة جديدة",
    smartPlaylists = "قوائم ذكية",
    favorites = "المفضلة",
    mostPlayed = "الأكثر استماعاً",
    recentlyPlayed = "استمعت مؤخراً",
    customPlaylists = { "قوائمك المخصصة ($it)" },
    noCustomPlaylists = "لا توجد قوائم مخصصة بعد",
    noCustomPlaylistsSub = "أنشئ قوائم مخصصة لتلاوات الفجر، الدروس العلمية، أو الأناشيد.",
    playlistEmpty = "هذه القائمة فارغة حالياً",
    playAll = "تشغيل الكل",
    createPlaylistTitle = "إنشاء قائمة استماع جديدة",
    renamePlaylistTitle = "إعادة تسمية القائمة",
    playlistNameHint = "اسم القائمة (مثلاً: تلاوات هادئة)",
    addTracksToPlaylistTitle = { "إضافة $it مقاطع لقائمة" },
    addTrackToPlaylistTitle = { "إضافة «$it» لقائمة" },
    noPlaylistsYetHint = "لا توجد قوائم بعد — اكتب اسماً بالأعلى لإنشاء أول قائمة.",
    nowPlayingHeader = "قيد الاستماع الآن",
    panelPlayer = "المشغّل",
    panelLyrics = "الكلمات / النص",
    panelQueue = "قائمة الانتظار",
    liveSpectrum = "طيف حي",
    equalizerLabel = "المعادل",
    sleepTimerLabel = "المؤقت",
    lyricsLabel = "الكلمات",
    playbackSpeedTitle = "سرعة التشغيل",
    playbackSpeedHint = "مفيدة جداً للاستماع للدروس والخطب والمراجعة.",
    sleepTimerTitle = "مؤقت النوم",
    remainingTime = { "الوقت المتبقي: $it" },
    cancelTimer = "إلغاء المؤقت",
    minutesShort = { "$it د" },
    noLyricsYet = "لا توجد كلمات بعد",
    noEmbeddedLyrics = "لا توجد كلمات مدمجة لهذا المقطع",
    noEmbeddedLyricsSub = "يمكنك استيراد ملف كلمات متزامن (.lrc أو .txt) أو كتابة النص يدوياً وسيتم حفظه تلقائياً.",
    importLrc = "استيراد LRC",
    addText = "إضافة نص",
    editLyricsTitle = "تعديل النص / الكلمات",
    editLyricsHint = "اكتب أو الصق النص هنا (يدعم صيغة [00:12.00] المتزامنة)...",
    queueEmpty = "قائمة الانتظار فارغة",
    eqTitle = "معادل الصوت (Equalizer)",
    eqActiveDesc = "مفعّل على الصوت الحالي",
    eqOffDesc = "معطّل (الصوت الأصلي)",
    eqPresetsLabel = "إعدادات جاهزة",
    eqBandsLabel = "نطاقات التردد (5-Band)",
    bassBoostLabel = "تعزيز العمق الصوتي (Bass Boost)",
    eqPresetNames = mapOf(
        0 to "عادي",
        1 to "صوت واضح / دروس",
        2 to "تلاوة دافئة",
        3 to "كلاسيك",
        4 to "عمق صوتي",
        5 to "مخصص",
    ),
    settingsTitle = "الإعدادات",
    languageSection = "اللغة (Language)",
    arabicLabel = "العربية",
    englishLabel = "English",
    themeSection = "المظهر (الوضع الليلي والنهاري)",
    themeDark = "ليلي",
    themeLight = "نهاري",
    themeSystem = "تلقائي",
    playerLayoutSection = "تخطيط أزرار شاشة الاستماع",
    playerLayoutSpacious = "مريح وموسّع",
    playerLayoutCompact = "مضغوط (الكلاسيكي)",
    playerLayoutHint = "اختر بين الأزرار الكبيرة بمسافات مريحة أو التخطيط المضغوط الكلاسيكي",
    audioAndVisualSection = "الصوت والمؤثرات البصرية",
    visualizerStyleLabel = "نمط المؤثر البصري (Visualizer)",
    visBars = "أعمدة طيفية",
    visWave = "موجات ناعمة",
    visOrbit = "هالة دائرية",
    openEqualizer = "فتح المعادل",
    enableLiveSpectrum = "تفعيل الطيف الحي",
    dynamicIslandSection = "إشعارات النظام و Dynamic Island",
    notificationsTitle = "مشغّل النظام وشاشة القفل والجزيرة التفاعلية",
    notificationsGrantedSub = "مفعّلة — يتكامل التطبيق مباشرة مع إشعار الموسيقى الرسمي وشاشة القفل والجزيرة التفاعلية في جهازك",
    notificationsDeniedSub = "الإشعارات غير مفعّلة — فعّلها ليظهر المشغّل في شريط الإشعارات وشاشة القفل والجزيرة التفاعلية للنظام",
    enableNotifications = "تفعيل الإشعارات",
    openNotificationSettings = "إعدادات إشعارات التطبيق",
    librarySection = "المكتبة الصوتية",
    hideShortClipsTitle = "إخفاء المقاطع القصيرة",
    hideShortClipsSub = "إخفاء الملفات الأقل من 30 ثانية (ومجلدات المقاطع القصيرة)",
    hideWhatsAppTitle = "إخفاء مجلدات الواتساب والنظام",
    hideWhatsAppSub = "عدم إظهار ملفات WhatsApp Audio و Voice Notes والنغمات والإشعارات",
    importedSourcesTitle = { "المجلدات والملفات المستوردة ($it)" },
    importedFolderType = "مجلد مستورد",
    importedFileType = "ملف صوتي مستورد",
    aboutSection = "عن تطبيق أُنس",
    aboutDesc = "أُنس — مشغّل صوتيات وملفات MP3 عصري وهادئ لأندرويد، يدعم التشغيل بالخلفية، Dynamic Island، قوائم الاستماع، التحديد المتعدد، تعديل وحذف الملفات، الكلمات المتزامنة (.lrc)، معادل الصوت، وسرعة التشغيل.",
    versionLabel = "الإصدار 1.1.3",
    repeatOff = "بدون تكرار",
    repeatAll = "تكرار القائمة",
    repeatOne = "تكرار المقطع",
    pressBackAgainToExit = "اضغط رجوع مرة أخرى للخروج",
    unknownArtist = "غير معروف",
    unknownAlbum = "بدون ألبوم",
    dynamicIslandOpenApp = "فتح التطبيق",
)

val EnglishStrings = OnsStrings(
    appName = "Ons",
    audioFilesCount = { "$it audio tracks" },
    tracksCount = { "$it tracks" },
    selectedCount = { "$it selected" },
    navLibrary = "Library",
    navPlaylists = "Playlists",
    navSettings = "Settings",
    tabTracks = "Tracks",
    tabFolders = "Folders",
    tabArtists = "Artists",
    tabAlbums = "Albums",
    searchPlaceholder = "Search title, reciter, artist, or folder...",
    sortTitle = "Title (A - Z)",
    sortArtist = "Artist / Reciter",
    sortNewest = "Recently Added",
    sortLongest = "Longest Duration",
    shufflePlay = "Shuffle Play",
    refresh = "Refresh",
    selectMode = "Multi-select",
    selectAll = "Select All",
    clearSelection = "Clear",
    playSelected = "Play Selected",
    addSelectedToPlaylist = "Add to Playlist",
    addSelectedToQueue = "Add to Queue",
    deleteSelected = "Delete Selected",
    permissionTitle = "Allow Audio Library Access",
    permissionSubtitle = "Grant Ons permission to scan your device MP3 and audio files automatically, or import a folder manually.",
    grantPermission = "Grant Permission",
    importFolderManual = "Import Folder Manually",
    noSearchResults = "No matching tracks",
    noSearchResultsSub = "Try a different keyword or clear the search bar.",
    noAudioYet = "No audio files yet",
    noAudioYetSub = "Add MP3 files to your device or import a folder to start listening.",
    importFolder = "Import Folder",
    importFiles = "Import Files",
    rescan = "Rescan",
    addToQueue = "Add to Queue",
    addToPlaylist = "Add to Playlist",
    trackDetails = "File Info (ID3)",
    editFile = "Rename & Edit Tags",
    renameAndEditTitle = "Rename & Edit Audio Info",
    fileNameLabel = "File name (without extension)",
    titleLabel = "Track title",
    artistLabel = "Reciter / Artist",
    albumLabel = "Album / Series",
    durationLabel = "Duration",
    folderLabel = "Folder",
    typeLabel = "Format",
    sizeLabel = "File Size",
    playCountLabel = "Play Count",
    deleteFile = "Delete File",
    confirmDeleteTitle = "Confirm Deletion",
    confirmDeleteSingle = { "Permanently delete \"$it\" from device storage?" },
    confirmDeleteMultiple = { "Permanently delete $it audio files from device storage?" },
    removeFromPlaylist = "Remove from Playlist",
    save = "Save",
    cancel = "Cancel",
    close = "Close",
    delete = "Delete",
    create = "Create",
    back = "Back",
    options = "Options",
    playlistsTitle = "Playlists",
    newPlaylist = "New Playlist",
    smartPlaylists = "Smart Playlists",
    favorites = "Favorites",
    mostPlayed = "Most Played",
    recentlyPlayed = "Recently Played",
    customPlaylists = { "Your Playlists ($it)" },
    noCustomPlaylists = "No custom playlists yet",
    noCustomPlaylistsSub = "Create custom playlists for recitations, lectures, or nasheeds.",
    playlistEmpty = "This playlist is empty",
    playAll = "Play All",
    createPlaylistTitle = "Create New Playlist",
    renamePlaylistTitle = "Rename Playlist",
    playlistNameHint = "Playlist name...",
    addTracksToPlaylistTitle = { "Add $it tracks to playlist" },
    addTrackToPlaylistTitle = { "Add \"$it\" to playlist" },
    noPlaylistsYetHint = "No playlists yet — enter a name above to create your first one.",
    nowPlayingHeader = "Now Playing",
    panelPlayer = "Player",
    panelLyrics = "Lyrics / Text",
    panelQueue = "Up Next",
    liveSpectrum = "Live FFT",
    equalizerLabel = "Equalizer",
    sleepTimerLabel = "Sleep",
    lyricsLabel = "Lyrics",
    playbackSpeedTitle = "Playback Speed",
    playbackSpeedHint = "Great for lectures, podcasts, and study sessions.",
    sleepTimerTitle = "Sleep Timer",
    remainingTime = { "Time remaining: $it" },
    cancelTimer = "Cancel Timer",
    minutesShort = { "${it}m" },
    noLyricsYet = "No lyrics yet",
    noEmbeddedLyrics = "No embedded lyrics found",
    noEmbeddedLyricsSub = "Import a synchronized .lrc / .txt file or type lyrics manually to save them.",
    importLrc = "Import LRC",
    addText = "Add Text",
    editLyricsTitle = "Edit Lyrics / Text",
    editLyricsHint = "Type or paste text here (supports [00:12.00] synced LRC format)...",
    queueEmpty = "Queue is empty",
    eqTitle = "Equalizer",
    eqActiveDesc = "Enabled for current playback",
    eqOffDesc = "Disabled (Original Audio)",
    eqPresetsLabel = "Presets",
    eqBandsLabel = "Frequency Bands (5-Band)",
    bassBoostLabel = "Bass Boost",
    eqPresetNames = mapOf(
        0 to "Normal",
        1 to "Clear Voice",
        2 to "Warm Recitation",
        3 to "Classic",
        4 to "Deep Bass",
        5 to "Custom",
    ),
    settingsTitle = "Settings",
    languageSection = "Language",
    arabicLabel = "العربية",
    englishLabel = "English",
    themeSection = "Appearance (Dark & Light)",
    themeDark = "Dark",
    themeLight = "Light",
    themeSystem = "System",
    playerLayoutSection = "Now Playing Controls Layout",
    playerLayoutSpacious = "Spacious",
    playerLayoutCompact = "Compact (Classic)",
    playerLayoutHint = "Switch between larger, well-spaced controls or the classic compact layout",
    audioAndVisualSection = "Audio & Visualizers",
    visualizerStyleLabel = "Visualizer Style",
    visBars = "Spectrum Bars",
    visWave = "Smooth Wave",
    visOrbit = "Circular Orbit",
    openEqualizer = "Open Equalizer",
    enableLiveSpectrum = "Enable Live FFT",
    dynamicIslandSection = "System Media Controls & Dynamic Island",
    notificationsTitle = "Lock Screen, Notifications & System Capsule",
    notificationsGrantedSub = "Active — integrates natively with your phone's official media notification, lock screen, and system Dynamic Island",
    notificationsDeniedSub = "Notifications are disabled — enable them so Ons appears in your phone's media player and system Dynamic Island",
    enableNotifications = "Enable Notifications",
    openNotificationSettings = "App Notification Settings",
    librarySection = "Audio Library",
    hideShortClipsTitle = "Hide Short Audio Clips",
    hideShortClipsSub = "Hide files shorter than 30 seconds and short-clip folders",
    hideWhatsAppTitle = "Hide WhatsApp & System Folders",
    hideWhatsAppSub = "Exclude WhatsApp Audio, Voice Notes, Ringtones, Alarms & Notifications",
    importedSourcesTitle = { "Imported Folders & Files ($it)" },
    importedFolderType = "Imported Folder",
    importedFileType = "Imported Audio File",
    aboutSection = "About Ons",
    aboutDesc = "Ons is a serene, modern native Android MP3 & audio player supporting background playback, Dynamic Island, playlists, multi-select, file editing & deletion, synced LRC lyrics, 5-band Equalizer, and playback speed.",
    versionLabel = "Version 1.1.3",
    repeatOff = "Repeat Off",
    repeatAll = "Repeat All",
    repeatOne = "Repeat One",
    pressBackAgainToExit = "Press back again to exit",
    unknownArtist = "Unknown",
    unknownAlbum = "No Album",
    dynamicIslandOpenApp = "Open App",
)

fun stringsFor(language: AppLanguage): OnsStrings = when (language) {
    AppLanguage.ARABIC -> ArabicStrings
    AppLanguage.ENGLISH -> EnglishStrings
}

val LocalOnsStrings = staticCompositionLocalOf { ArabicStrings }
