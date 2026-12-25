package com.example.data.local

import com.example.data.local.entity.PrayerDayEntity
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale

enum class MosquePhotoPeriod(val key: String, val label: String) {
    DAWN("dawn", "Seher"),
    DAY("day", "Gündüz"),
    SUNSET("sunset", "Akşam"),
    NIGHT("night", "Gece");

    companion object {
        fun fromKey(raw: String): MosquePhotoPeriod? =
            entries.firstOrNull { it.key.equals(raw.trim(), ignoreCase = true) }
    }
}

data class MosquePhoto(
    val period: MosquePhotoPeriod,
    val path: String,
    val author: String,
    val license: String
) {
    val displayAuthor: String
        get() = author
            .replace("&gt;", ">")
            .replace("&lt;", "<")
            .replace("&amp;", "&")
            .trim()
            .trimEnd(',')
}

data class MosqueEntry(
    val id: String,
    val name: String,
    val photos: List<MosquePhoto>
)

data class MosqueCity(
    val key: String,
    val name: String,
    val mosques: List<MosqueEntry>
)

data class MosqueCatalog(
    val version: Int,
    val baseUrl: String,
    val cities: List<MosqueCity>
) {
    fun totalPhotoCount(): Int =
        cities.sumOf { city -> city.mosques.sumOf { it.photos.size } }
}

data class ResolvedMosqueBackground(
    val mosqueId: String,
    val mosqueName: String,
    val cityName: String,
    val showCityInLabel: Boolean,
    val requestedPeriod: MosquePhotoPeriod,
    val actualPeriod: MosquePhotoPeriod,
    val usedFallbackPeriod: Boolean,
    val imageUrl: String,
    val commonsUrl: String,
    val author: String,
    val license: String
) {
    val displayAuthor: String
        get() = author
            .replace("&gt;", ">")
            .replace("&lt;", "<")
            .replace("&amp;", "&")
            .trim()
            .trimEnd(',')

    val attributionLabel: String
        get() = buildString {
            append(mosqueName)
            if (showCityInLabel) {
                append(" · ")
                append(cityName)
            }
            append(" · ")
            append(displayAuthor)
            append(" · ")
            append(license)
        }
}

private data class PoolMosque(
    val cityName: String,
    val showCityInLabel: Boolean,
    val mosque: MosqueEntry
)

object MosqueBackgroundCatalog {

    const val ASSET_FILE_NAME = "mosque_backgrounds.json"
    const val REMOTE_CATALOG_URL =
        "https://raw.githubusercontent.com/Ahmetturan8202/namaz-vakti/main/app/src/main/assets/mosque_backgrounds.json"
    const val COMMONS_FILE_PREFIX = "https://commons.wikimedia.org/wiki/File:"

    fun parseCatalog(jsonString: String): MosqueCatalog {
        val root = JSONObject(jsonString)
        val version = root.getInt("v")
        val baseUrl = root.getString("base")
        val citiesArr = root.getJSONArray("cities")
        val cities = buildList {
            for (c in 0 until citiesArr.length()) {
                val cityObj = citiesArr.getJSONObject(c)
                val key = normalizeCityKey(cityObj.getString("key"))
                val cityName = cityObj.getString("name")
                val mosquesArr = cityObj.getJSONArray("mosques")
                val mosques = buildList {
                    for (m in 0 until mosquesArr.length()) {
                        val mObj = mosquesArr.getJSONObject(m)
                        val id = mObj.getString("id")
                        val name = mObj.getString("name")
                        val pArr = mObj.getJSONArray("p")
                        val photos = buildList {
                            for (p in 0 until pArr.length()) {
                                val entry = pArr.getJSONArray(p)
                                val period = MosquePhotoPeriod.fromKey(entry.getString(0))
                                    ?: continue
                                val path = entry.getString(1)
                                val author = entry.getString(2)
                                val license = entry.getString(3)
                                add(MosquePhoto(period, path, author, license))
                            }
                        }
                        add(MosqueEntry(id = id, name = name, photos = photos))
                    }
                }
                add(MosqueCity(key = key, name = cityName, mosques = mosques))
            }
        }
        return MosqueCatalog(version = version, baseUrl = baseUrl, cities = cities)
    }

    /**
     * Türkçe karakterleri ASCII'ye çevirir ve büyük harf anahtar döndürür (örn. "İSTANBUL" -> "ISTANBUL", "İzmir" -> "IZMIR").
     */
    fun normalizeCityKey(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw.trim()) {
            when (ch) {
                'İ', 'ı', 'I', 'i' -> sb.append('I')
                'Ğ', 'ğ' -> sb.append('G')
                'Ü', 'ü' -> sb.append('U')
                'Ş', 'ş' -> sb.append('S')
                'Ö', 'ö' -> sb.append('O')
                'Ç', 'ç' -> sb.append('C')
                else -> sb.append(ch.uppercaseChar())
            }
        }
        return sb.toString().replace(Regex("\\s+"), " ").trim()
    }

    /**
     * Yolun 3. parçasından Wikimedia Commons dosya sayfası URL'si üretir:
     * "1/12/DOSYA.jpg/1280px-..." -> "https://commons.wikimedia.org/wiki/File:DOSYA.jpg"
     */
    fun deriveCommonsUrl(path: String): String {
        val clean = path.trimStart('/')
        val parts = clean.split('/')
        val fileName = parts.getOrNull(2).takeUnless { it.isNullOrBlank() }
            ?: parts.lastOrNull().orEmpty()
        return "$COMMONS_FILE_PREFIX$fileName"
    }

    /**
     * O anki saat ve bugünün Diyanet vakitlerine göre fotoğraf dönemini belirler (sıradaki vakte göre değil).
     * - imsak..gunes: DAWN
     * - gunes..ogle ve ogle..ikindi: DAY
     * - ikindi..(aksam-45dk): DAY
     * - (aksam-45dk)..aksam: SUNSET
     * - aksam..(aksam+40dk, yatsi ile sınırlı): SUNSET
     * - sonra..yatsi ve yatsi..imsak: NIGHT
     */
    fun resolvePeriod(now: LocalTime, today: PrayerDayEntity?): MosquePhotoPeriod {
        val imsak = parsePrayerTime(today?.fajr)
        val gunes = parsePrayerTime(today?.sunrise)
        val ogle = parsePrayerTime(today?.dhuhr)
        val ikindi = parsePrayerTime(today?.asr)
        val aksam = parsePrayerTime(today?.maghrib)
        val yatsi = parsePrayerTime(today?.isha)

        if (imsak == null || gunes == null || ogle == null || ikindi == null || aksam == null || yatsi == null) {
            return fallbackPeriodByClock(now)
        }

        val sunsetBeforeAksam = aksam.minusMinutes(45).let { candidate ->
            if (candidate.isBefore(ikindi)) ikindi else candidate
        }
        val sunsetAfterAksam = aksam.plusMinutes(40).let { candidate ->
            if (candidate.isBefore(aksam) || candidate.isAfter(yatsi)) yatsi else candidate
        }

        return when {
            !now.isBefore(imsak) && now.isBefore(gunes) -> MosquePhotoPeriod.DAWN
            !now.isBefore(gunes) && now.isBefore(sunsetBeforeAksam) -> MosquePhotoPeriod.DAY
            !now.isBefore(sunsetBeforeAksam) && now.isBefore(sunsetAfterAksam) -> MosquePhotoPeriod.SUNSET
            else -> MosquePhotoPeriod.NIGHT
        }
    }

    private fun fallbackPeriodByClock(now: LocalTime): MosquePhotoPeriod {
        val minutes = now.hour * 60 + now.minute
        return when {
            minutes in (5 * 60)..(6 * 60 + 59) -> MosquePhotoPeriod.DAWN
            minutes in (7 * 60)..(17 * 60 + 44) -> MosquePhotoPeriod.DAY
            minutes in (17 * 60 + 45)..(19 * 60 + 9) -> MosquePhotoPeriod.SUNSET
            else -> MosquePhotoPeriod.NIGHT
        }
    }

    fun fallbackChain(requested: MosquePhotoPeriod): List<MosquePhotoPeriod> = when (requested) {
        MosquePhotoPeriod.DAWN -> listOf(
            MosquePhotoPeriod.DAWN,
            MosquePhotoPeriod.NIGHT,
            MosquePhotoPeriod.SUNSET,
            MosquePhotoPeriod.DAY
        )
        MosquePhotoPeriod.SUNSET -> listOf(
            MosquePhotoPeriod.SUNSET,
            MosquePhotoPeriod.NIGHT,
            MosquePhotoPeriod.DAY
        )
        MosquePhotoPeriod.NIGHT -> listOf(
            MosquePhotoPeriod.NIGHT,
            MosquePhotoPeriod.SUNSET,
            MosquePhotoPeriod.DAY
        )
        MosquePhotoPeriod.DAY -> listOf(
            MosquePhotoPeriod.DAY,
            MosquePhotoPeriod.SUNSET
        )
    }

    /**
     * Şehir havuzundan deterministik günlük rotasyonla uygun fotoğrafı seçer.
     * Şehir eşleşmezse Türkiye havuzu (tüm şehirlerin camileri) kullanılır ve şehir adı etikete eklenir.
     */
    fun resolveBackground(
        catalog: MosqueCatalog,
        selectedCityName: String,
        requestedPeriod: MosquePhotoPeriod,
        date: LocalDate = LocalDate.now()
    ): ResolvedMosqueBackground? = resolveBackgroundForEpochDay(
        catalog = catalog,
        selectedCityName = selectedCityName,
        requestedPeriod = requestedPeriod,
        epochDay = date.toEpochDay()
    )

    fun resolveBackgroundForEpochDay(
        catalog: MosqueCatalog,
        selectedCityName: String,
        requestedPeriod: MosquePhotoPeriod,
        epochDay: Long
    ): ResolvedMosqueBackground? {
        val pool = buildPool(catalog, selectedCityName)
        if (pool.isEmpty()) return null

        val n = pool.size
        val startIndex = Math.floorMod(epochDay, n.toLong()).toInt()
        val photoCycle = Math.floorDiv(epochDay, n.toLong())

        for (candidatePeriod in fallbackChain(requestedPeriod)) {
            for (offset in 0 until n) {
                val item = pool[(startIndex + offset) % n]
                val matches = item.mosque.photos.filter { it.period == candidatePeriod }
                if (matches.isNotEmpty()) {
                    val photoIndex = Math.floorMod(photoCycle, matches.size.toLong()).toInt()
                    val photo = matches[photoIndex]
                    return ResolvedMosqueBackground(
                        mosqueId = item.mosque.id,
                        mosqueName = item.mosque.name,
                        cityName = item.cityName,
                        showCityInLabel = item.showCityInLabel,
                        requestedPeriod = requestedPeriod,
                        actualPeriod = candidatePeriod,
                        usedFallbackPeriod = candidatePeriod != requestedPeriod,
                        imageUrl = catalog.baseUrl + photo.path,
                        commonsUrl = deriveCommonsUrl(photo.path),
                        author = photo.author,
                        license = photo.license
                    )
                }
            }
        }
        return null
    }

    /**
     * Belirli günün 4 dönemi (dawn, day, sunset, night) için gerekli fotoğrafları URL bazında tekilleştirerek döndürür.
     */
    fun resolveDailyPrefetchItems(
        catalog: MosqueCatalog,
        selectedCityName: String,
        date: LocalDate = LocalDate.now()
    ): List<ResolvedMosqueBackground> {
        val epochDay = date.toEpochDay()
        return MosquePhotoPeriod.entries
            .mapNotNull { period ->
                resolveBackgroundForEpochDay(catalog, selectedCityName, period, epochDay)
            }
            .distinctBy { it.imageUrl }
    }

    private fun buildPool(catalog: MosqueCatalog, selectedCityName: String): List<PoolMosque> {
        val normalized = normalizeCityKey(selectedCityName)
        val matchedCity = catalog.cities.firstOrNull { city ->
            normalizeCityKey(city.key) == normalized || normalizeCityKey(city.name) == normalized
        }
        return if (matchedCity != null && matchedCity.mosques.isNotEmpty()) {
            matchedCity.mosques.map { mosque ->
                PoolMosque(
                    cityName = matchedCity.name,
                    showCityInLabel = false,
                    mosque = mosque
                )
            }
        } else {
            catalog.cities.flatMap { city ->
                city.mosques.map { mosque ->
                    PoolMosque(
                        cityName = city.name,
                        showCityInLabel = true,
                        mosque = mosque
                    )
                }
            }
        }
    }

    private fun parsePrayerTime(raw: String?): LocalTime? {
        if (raw.isNullOrBlank()) return null
        val match = Regex("""(\d{1,2}):(\d{2})""").find(raw) ?: return null
        val h = match.groupValues[1].toIntOrNull() ?: return null
        val m = match.groupValues[2].toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return LocalTime.of(h, m)
    }

    @Suppress("unused")
    private val TR_LOCALE = Locale.forLanguageTag("tr-TR")
}
