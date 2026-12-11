package com.example.data

enum class BrickStatus {
    NOT_LEARNED,
    IN_PROGRESS,
    MASTERED;

    fun next(): BrickStatus = when (this) {
        NOT_LEARNED -> IN_PROGRESS
        IN_PROGRESS -> MASTERED
        MASTERED -> NOT_LEARNED
    }
}

enum class BrickLayoutMode {
    WALL,
    TOWER,
    PATH
}
