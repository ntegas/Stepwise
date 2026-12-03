package com.stepwise.core.database

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import com.stepwise.core.model.AppTheme
import com.stepwise.core.model.Settings
import com.stepwise.core.model.UnitSystem
import com.stepwise.core.model.UserId
import com.stepwise.core.model.WidgetDetailLevel

// Keyed by userId itself, not a separate client-generated id - a Settings row is always 1:1
// with the account (ADR-021), so there is nothing a second id would disambiguate.
@Entity(tableName = "settings")
data class SettingsEntity(
    @PrimaryKey val userId: String,
    val language: String,
    val units: String,
    val currency: String,
    val theme: String,
    val notificationsEnabled: Boolean,
    val widgetDetailLevel: String,
    @Embedded val sync: SyncColumns,
)

fun SettingsEntity.toDomain(): Settings =
    Settings(
        userId = UserId(userId),
        language = language,
        units = UnitSystem.valueOf(units),
        currency = currency,
        theme = AppTheme.valueOf(theme),
        notificationsEnabled = notificationsEnabled,
        widgetDetailLevel = WidgetDetailLevel.valueOf(widgetDetailLevel),
        sync = sync.toDomain(),
    )

fun Settings.toEntity(): SettingsEntity =
    SettingsEntity(
        userId = userId.value,
        language = language,
        units = units.name,
        currency = currency,
        theme = theme.name,
        notificationsEnabled = notificationsEnabled,
        widgetDetailLevel = widgetDetailLevel.name,
        sync = sync.toColumns(),
    )

@Dao
interface SettingsDao {
    @Upsert
    suspend fun upsert(settings: SettingsEntity)

    @Query("SELECT * FROM settings WHERE userId = :userId")
    suspend fun getByUserId(userId: String): SettingsEntity?
}
