package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.DiyanetLocationCatalog
import com.example.data.repository.PrayerRepository
import com.example.qibla.QiblaCompassManager
import com.example.qibla.QiblaCompassState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class QiblaViewModel(application: Application) : AndroidViewModel(application) {

    private val compassManager = QiblaCompassManager(application)
    private val repository = PrayerRepository(application)

    val state: StateFlow<QiblaCompassState> = compassManager.state

    init {
        // Synchronize with active city/district coordinates from DB/Catalog
        viewModelScope.launch {
            val settings = repository.getSettings()
            val city = settings.selectedCity.ifBlank { "İstanbul" }
            val district = settings.selectedDistrict.ifBlank { "Bağcılar" }

            val catalogDistrict = DiyanetLocationCatalog.findDistrictByName(city, district)
            if (catalogDistrict != null) {
                compassManager.setCustomLocation(
                    catalogDistrict.latitude,
                    catalogDistrict.longitude,
                    "$city, $district"
                )
            } else {
                val catalogCity = DiyanetLocationCatalog.findCityByName(city)
                if (catalogCity != null) {
                    compassManager.setCustomLocation(
                        catalogCity.latitude,
                        catalogCity.longitude,
                        city
                    )
                }
            }
        }
    }

    fun startCompass(displayRotation: Int? = null) {
        compassManager.startListening(displayRotation = displayRotation)
    }

    fun updateDisplayRotation(displayRotation: Int) {
        compassManager.updateDisplayRotation(displayRotation)
    }

    fun stopCompass() {
        compassManager.stopListening()
    }

    fun dismissCalibrationWarning() {
        compassManager.dismissCalibrationWarning()
    }

    override fun onCleared() {
        super.onCleared()
        compassManager.stopListening()
    }
}
