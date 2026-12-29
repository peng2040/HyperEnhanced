package com.hyper.enhanced.contract

/**
 * Minimal value object representing a single course slot exchanged across feature boundaries.
 */
data class ExternalCourseSlot(
    val name: String,
    val location: String = "",
    val teacher: String = "",
    val dayOfWeek: Int,
    val startTime: String,
    val endTime: String,
    val startSection: Int = 1,
    val endSection: Int = startSection,
    val weeks: List<Int> = emptyList()
)

/**
 * Minimal value object describing the outcome of a course import operation.
 */
data class CourseImportOutcome(
    val success: Boolean,
    val importedCount: Int = 0,
    val calendarId: Long? = null,
    val message: String = "",
    val warnings: List<String> = emptyList()
)

/**
 * Abstraction decoupling reminder/alarm scheduling from a concrete course source (e.g. XiaoAi).
 */
interface ExternalCourseSource {
    val sourceId: String
    suspend fun loadActiveCourses(): List<ExternalCourseSlot>
}

/**
 * Abstraction decoupling course importers from concrete storage targets (e.g. system Calendar).
 */
interface CourseImportTarget {
    val targetId: String
    suspend fun importCourses(
        scheduleName: String,
        semesterStartDate: String,
        courses: List<ExternalCourseSlot>
    ): CourseImportOutcome
}
