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

enum class RetroPalette {
    TERMINAL,
    AMBER,
    GAME_BOY,
    NES
}

enum class LibraryViewStyle {
    CARTRIDGE,
    CASSETTE,
    COVER_ONLY
}

enum class ChapterSourceType {
    ARCHIVE,
    FOLDER
}

enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELLED
}
