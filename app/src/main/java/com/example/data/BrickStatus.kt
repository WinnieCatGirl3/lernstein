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

    fun nextStudentSafe(): BrickStatus = when (this) {
        NOT_LEARNED -> IN_PROGRESS
        IN_PROGRESS -> NOT_LEARNED
        MASTERED -> IN_PROGRESS
    }
}

enum class BrickType {
    THEORY,
    WORKSHEET
}

enum class TeacherBrickReview {
    NONE,
    CONFIRMED,
    REJECTED
}

enum class UploadMaterialKind {
    THEORY_SHEET,
    WORKSHEET,
    MIXED
}

enum class BrickLayoutMode {
    WALL,
    TOWER,
    PATH
}

enum class UserRole {
    STUDENT,
    TEACHER,
    ADMIN,
    LANGUAGE_LEARNER
}

enum class LearningFocusMode {
    BALANCED,
    EXAM_PREP,
    STEP_BY_STEP
}

enum class MainNavTab {
    CLASSES,
    LANGUAGES,
    LEARN,
    PROFILE
}
