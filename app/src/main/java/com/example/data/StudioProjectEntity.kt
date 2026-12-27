package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "studio_projects")
data class StudioProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val updatedAtMs: Long = System.currentTimeMillis(),
    val builtInScene: String,
    val backgroundImagePath: String?,
    val audioPath: String?,
    val audioDisplayName: String,
    val audioDurationMs: Long,
    val aspectRatio: String,
    val subtitleSize: String,
    val lipSyncPreset: String,
    val autoChoreography: Boolean,
    val subtitlesJson: String,
    val timelineJson: String,
    val activeScriptName: String,
    val girlJson: String,
    val boyJson: String,
    val thirdJson: String
)
