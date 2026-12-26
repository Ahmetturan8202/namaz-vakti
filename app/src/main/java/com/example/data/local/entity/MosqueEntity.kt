package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Entity representing a favorite Mosque for Time-Bound Smart Geofencing.
 *
 * @param id Unique ID in Room database
 * @param name Mosque name (e.g. "Süleymaniye Camii", "Mahalle Camii")
 * @param latitude Latitude coordinate
 * @param longitude Longitude coordinate
 * @param address City/District or street description
 * @param radiusMeters Geofence radius in meters (defaults to strictly 100m as requested)
 * @param isEnabled Whether this mosque is actively tracked during prayer windows
 * @param createdAt Timestamp of creation
 */
@Entity(tableName = "mosques")
data class MosqueEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val address: String = "",
    val radiusMeters: Float = 100f,
    val isEnabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)
