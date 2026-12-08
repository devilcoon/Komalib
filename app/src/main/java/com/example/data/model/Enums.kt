package com.example.data.model

enum class ReadingStatus(val labelResName: String) {
    READING("reading"),
    COMPLETED("completed"),
    PLANNED("planned"),
    DROPPED("dropped")
}

enum class SortOption {
    DATE_ADDED_DESC,
    DATE_ADDED_ASC,
    TITLE_ASC,
    TITLE_DESC
}

enum class ReaderMode {
    VERTICAL_STRIP,
    PAGED
}

enum class ReadingDirection {
    LTR,
    RTL
}

enum class AppThemeMode {
    DARK,
    LIGHT,
    SYSTEM
}

enum class ChapterSourceType {
    ARCHIVE,
    FOLDER,
    ONLINE
}

enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELLED
}
