package com.example.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.example.R
import com.example.data.CefrLevels

/**
 * Display labels for course level codes. The internal codes (A0..C2, S8, ...)
 * stay untouched in the database and for the AI - the UI shows friendly,
 * localized step labels instead:
 *
 * - [courseStepLabel]   -> "Schritt 1"            (compact badges)
 * - [courseLevelLabel]  -> "Schritt 1 · Erste Schritte"  (course picker chips)
 * - [courseLevelName]   -> "Erste Schritte"        (sentences, e.g. celebration)
 */

@Composable
fun courseStepLabel(code: String): String =
    stringResource(R.string.course_step_label, CefrLevels.stepOf(code))

@Composable
fun courseLevelLabel(code: String): String {
    val step = CefrLevels.stepOf(code)
    val name = courseLevelNameRes(step)?.let { stringResource(it) }
    return if (name == null) {
        courseStepLabel(code)
    } else {
        stringResource(R.string.course_step_label_named, step, name)
    }
}

@Composable
fun courseLevelName(code: String): String =
    courseLevelNameRes(CefrLevels.stepOf(code))?.let { stringResource(it) }
        ?: courseStepLabel(code)

@StringRes
private fun courseLevelNameRes(step: Int): Int? = when (step) {
    1 -> R.string.course_step_1_name
    2 -> R.string.course_step_2_name
    3 -> R.string.course_step_3_name
    4 -> R.string.course_step_4_name
    5 -> R.string.course_step_5_name
    6 -> R.string.course_step_6_name
    7 -> R.string.course_step_7_name
    else -> null
}
