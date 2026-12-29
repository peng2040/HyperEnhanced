package com.hyper.enhanced.xiaoai

import kotlinx.serialization.Serializable

@Serializable
data class XiaoAiSectionEntity(
    val i: Int,
    val s: String,
    val e: String,
    val index: String
)

@Serializable
data class XiaoAiCourseItem(
    val ctId: Long,
    val day: Int,
    val id: String,
    val legal: Boolean = true,
    val name: String,
    val order: Int,
    val position: String,
    val sections: String,
    val sectionsData: XiaoAiSectionEntity,
    val style: String,
    val teacher: String,
    val weeks: String
)

@Serializable
data class XiaoAiCourseSetting(
    val presentWeek: Int,
    val rtPresentWeek: Int,
    val sectionTimes: String,
    val startSemester: String,
    val totalWeek: Int,
    val updateTime: Long,
    val weekStart: Int = 1
)

@Serializable
data class XiaoAiCourseInfo(
    val presentDay: Int,
    val rtPresentWeek: Int,
    val sectionTimes: List<XiaoAiSectionEntity>
)

@Serializable
data class XiaoAiCourseBeanDataEntity(
    val id: Long,
    val name: String,
    val current: Int = 1,
    val level: Long = 1L,
    val courses: List<XiaoAiCourseItem>,
    val setting: XiaoAiCourseSetting,
    val info: XiaoAiCourseInfo
)

@Serializable
data class XiaoAiCourseBeanEntity(
    val code: Int = 0,
    val data: XiaoAiCourseBeanDataEntity
)

data class XiaoAiImportResult(
    val success: Boolean,
    val courseCount: Int,
    val writtenPath: String,
    val broadcastSent: Boolean,
    val errorMessage: String? = null
)
