package com.flysmart.crewwatch.ui

import androidx.compose.ui.graphics.Color
import com.flysmart.crewwatch.model.DutyType

/** 디자인 캔버스와 같은 색 (에어버스 ECAM 색 규칙 참고) */
object Palette {
    val Black = Color(0xFF000000)
    val White = Color(0xFFF2F2F2)
    val Cyan = Color(0xFF4FD1E8)
    val Amber = Color(0xFFFFB547)
    val AmberBg = Color(0xFF2B2111)
    val Magenta = Color(0xFFE86BFF)
    val Violet = Color(0xFFB79CFF)
    val VioletBg = Color(0xFF241C3A)
    val Pink = Color(0xFFFF8FB8)
    val PinkBg = Color(0xFF3A1C2A)
    val Green = Color(0xFF6BE3A4)
    val GreenBg = Color(0xFF12301F)
    val Gray = Color(0xFFA6A6AD)
    val Dim = Color(0xFF8A8A92)
    val Card = Color(0xFF15151A)
    val Line = Color(0xFF2E2E33)

    fun dutyColor(t: DutyType): Color = when (t) {
        DutyType.FLIGHT -> Cyan
        DutyType.HOME_SBY -> Violet
        DutyType.COMPANY_SBY -> Pink
        DutyType.RESERVE -> Green
        DutyType.LAYOVER, DutyType.OFF -> Dim
    }

    fun dutyBg(t: DutyType): Color = when (t) {
        DutyType.HOME_SBY -> VioletBg
        DutyType.COMPANY_SBY -> PinkBg
        DutyType.RESERVE -> GreenBg
        else -> Card
    }
}
