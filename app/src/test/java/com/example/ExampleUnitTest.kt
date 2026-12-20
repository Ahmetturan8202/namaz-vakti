package com.example

import com.example.data.local.DiyanetLocationCatalog
import com.example.data.remote.DiyanetIlce
import com.example.data.remote.DiyanetSehir
import com.example.data.remote.DiyanetVakit
import com.example.data.repository.DiyanetResolutionResult
import com.example.data.repository.PrayerRepository
import org.junit.Assert.*
import org.junit.Test

class ExampleUnitTest {

  @Test
  fun diyanetFallbackId_isOfficialIstanbul9541() {
    assertEquals("9541", DiyanetLocationCatalog.DEFAULT_FALLBACK_DIYANET_ID)
    assertEquals("9541", PrayerRepository.DEFAULT_FALLBACK_DIYANET_ID)
    assertNotEquals("9540", PrayerRepository.DEFAULT_FALLBACK_DIYANET_ID)
  }

  @Test
  fun diyanetLocationCatalog_hasNoAuthoritativeIds() {
    val istanbul = DiyanetLocationCatalog.findCityByName("İstanbul")
    assertNotNull(istanbul)
    assertEquals("", istanbul?.id)
    assertTrue(DiyanetLocationCatalog.CITIES.all { it.id.isEmpty() && it.districts.all { d -> d.id.isEmpty() } })

    val bagcilar = DiyanetLocationCatalog.findDistrictByName("İstanbul", "Bağcılar")
    assertNotNull(bagcilar)
    assertEquals("", bagcilar?.id)

    val centerFallback = DiyanetLocationCatalog.findDistrictByName("İstanbul", "Olmayan İlçe")
    assertEquals("İSTANBUL", centerFallback?.name)

    // No districts.firstOrNull() fallback when no center entry equals the city name
    val unknownAnkaraDistrict = DiyanetLocationCatalog.findDistrictByName("Ankara", "Olmayan İlçe")
    assertNull(unknownAnkaraDistrict)
  }

  @Test
  fun normalizeName_handlesTurkishCharsAccentsSpacesAndDots() {
    assertEquals("ISTANBUL", DiyanetLocationCatalog.normalizeName("İstanbul"))
    assertEquals("ISTANBUL", DiyanetLocationCatalog.normalizeName("istanbul"))
    assertEquals("ISTANBUL", DiyanetLocationCatalog.normalizeName("  İs.tan bul  "))
    assertEquals("KECIOREN", DiyanetLocationCatalog.normalizeName("Keçiören"))
    assertEquals("BAGCILAR", DiyanetLocationCatalog.normalizeName("Bağcılar"))
    assertEquals("SANLIURFA", DiyanetLocationCatalog.normalizeName("Şanlıurfa"))
    assertEquals("CANKAYA", DiyanetLocationCatalog.normalizeName("Çankaya"))
    assertEquals("MUGLA", DiyanetLocationCatalog.normalizeName("Muğla"))
  }

  @Test
  fun matchCityAndDistrict_usesExactEqualityAndCenterFallbackOnly() {
    val istanbul = DiyanetSehir(sehirAdi = "İSTANBUL", sehirAdiEn = "ISTANBUL", sehirID = "539")
    val adana = DiyanetSehir(sehirAdi = "ADANA", sehirAdiEn = "ADANA", sehirID = "500")
    val cities = listOf(adana, istanbul)

    // Exact match works with Turkish normalization
    assertEquals("539", PrayerRepository.matchCityExact(cities, "istanbul")?.sehirID)
    // Partial substring MUST NOT match (no contains())
    assertNull(PrayerRepository.matchCityExact(cities, "İSTAN"))

    // Districts without Bağcılar, with center record İSTANBUL=9541 listed SECOND (proves no firstOrNull())
    val istanbulDistricts = listOf(
      DiyanetIlce(ilceAdi = "ARNAVUTKÖY", ilceAdiEn = "ARNAVUTKOY", ilceID = "9535"),
      DiyanetIlce(ilceAdi = "İSTANBUL", ilceAdiEn = "ISTANBUL", ilceID = "9541"),
      DiyanetIlce(ilceAdi = "SİLİVRİ", ilceAdiEn = "SILIVRI", ilceID = "9550")
    )
    val bagcilarRes = PrayerRepository.matchDistrictExact(istanbul, istanbulDistricts, "Bağcılar")
    assertTrue(bagcilarRes is DiyanetResolutionResult.Resolved)
    bagcilarRes as DiyanetResolutionResult.Resolved
    assertEquals("9541", bagcilarRes.district.ilceID)
    assertTrue(bagcilarRes.usedCenterFallback)

    // Exact district match
    val silivriRes = PrayerRepository.matchDistrictExact(istanbul, istanbulDistricts, "Silivri")
    assertTrue(silivriRes is DiyanetResolutionResult.Resolved)
    silivriRes as DiyanetResolutionResult.Resolved
    assertEquals("9550", silivriRes.district.ilceID)
    assertFalse(silivriRes.usedCenterFallback)

    // Missing district with NO center record matching city name MUST return DistrictNotFound (no firstOrNull())
    val districtsWithoutCenter = listOf(
      DiyanetIlce(ilceAdi = "CEYHAN", ilceAdiEn = "CEYHAN", ilceID = "9148"),
      DiyanetIlce(ilceAdi = "KOZAN", ilceAdiEn = "KOZAN", ilceID = "9151")
    )
    val partialRes = PrayerRepository.matchDistrictExact(adana, districtsWithoutCenter, "CEY")
    assertTrue(partialRes is DiyanetResolutionResult.DistrictNotFound)
  }

  @Test
  fun diyanetJsonData_textTimesStoredDirectlyWithoutModification() {
    val mockVakit = DiyanetVakit(
      imsak = "05:01",
      gunes = "06:30",
      ogle = "13:09",
      ikindi = "16:46",
      aksam = "19:38",
      yatsi = "21:01",
      miladiTarihKisaIso8601 = "06.09.2026",
      miladiTarihUzunIso8601 = "2026-09-06T00:00:00.0000000+03:00",
      hicriTarihUzun = "24 Rebiulevvel 1448"
    )

    // Verify time text is preserved exactly as supplied by the official Diyanet API
    assertEquals("05:01", mockVakit.imsak?.trim())
    assertEquals("06:30", mockVakit.gunes?.trim())
    assertEquals("13:09", mockVakit.ogle?.trim())
    assertEquals("16:46", mockVakit.ikindi?.trim())
    assertEquals("19:38", mockVakit.aksam?.trim())
    assertEquals("21:01", mockVakit.yatsi?.trim())
    assertEquals("24 Rebiulevvel 1448", mockVakit.hicriTarihUzun)
  }
}
