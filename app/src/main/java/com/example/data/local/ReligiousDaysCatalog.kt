package com.example.data.local

import android.icu.util.Calendar as IcuCalendar
import android.icu.util.IslamicCalendar
import android.icu.util.TimeZone as IcuTimeZone
import com.example.data.model.ReligiousCategory
import com.example.data.model.ReligiousDay
import com.example.data.model.ReligiousDay.Companion.toLocalDate
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.Date

/**
 * Diyanet İşleri Başkanlığı resmi Dini Günler ve Geceler Takvimi +
 * 2028 ve sonrası eksikler için android.icu.util.IslamicCalendar (ISLAMIC_UMALQURA) üreticisi.
 *
 * - Ramazan Bayramı daima Arife + 1, 2, 3. gün olarak ardışık üretilir.
 * - Kurban Bayramı daima Arife + 1, 2, 3, 4. gün olarak ardışık üretilir.
 * - Haftanın günleri ReligiousDay.dayOfWeek içinde tarih bilgisinden otomatik hesaplanır.
 * - Katalog dışı / tahmini kayıtlar isEstimated = true ile işaretlenir.
 */
object ReligiousDaysCatalog {

    private data class EventSpec(
        val hijriYear: Int,
        val eventKey: String,
        val day: ReligiousDay
    )

    private const val KEY_UC_AYLAR = "uc_aylar"
    private const val KEY_REGAIP = "regaip"
    private const val KEY_MIRAC = "mirac"
    private const val KEY_BERAT = "berat"
    private const val KEY_RAMAZAN_START = "ramazan_baslangic"
    private const val KEY_KADIR = "kadir_gecesi"
    private const val KEY_RAMAZAN_BAYRAMI = "ramazan_bayrami"
    private const val KEY_KURBAN_BAYRAMI = "kurban_bayrami"
    private const val KEY_HICRI_YILBASI = "hicri_yilbasi"
    private const val KEY_ASURE = "asure_gunu"
    private const val KEY_MEVLID = "mevlid_kandili"

    /**
     * Ramazan Bayramı için Arife (1. gün - 1) + 1., 2. ve 3. gün kayıtlarını ardışık üretir.
     */
    private fun ramazanBayramiEvents(
        idPrefix: String,
        hijriYear: Int,
        firstDayIso: String,
        isEstimated: Boolean = false,
        firstDayDescription: String = "Ramazan Bayramı'nın 1. günü.",
        arifeHijriDay: Int = 29,
        arifeHijriMonth: String = "Ramazan"
    ): List<EventSpec> {
        val firstDay = LocalDate.parse(firstDayIso)
        val arifeDate = firstDay.minusDays(1)
        val arifeHijri = "$arifeHijriDay $arifeHijriMonth $hijriYear"

        val arife = ReligiousDay(
            id = "${idPrefix}_ramazan_arifesi",
            name = "Ramazan Bayramı Arifesi",
            dateIso = arifeDate.toString(),
            hijriDate = arifeHijri,
            category = ReligiousCategory.BAYRAM,
            description = "Mübarek Ramazan ayının son oruç günü ve bayram öncesi hazırlık günü.",
            spiritualSignificance = "Arife günleri yapılan duaların makbul olduğu, affın bol olduğu müstesna zaman dilimleridir.",
            recommendedWorship = "Fitre (fıtır sadakası) vermek, tövbe istiğfar etmek, kabir ziyareti yapmak.",
            isEstimated = isEstimated,
            isEveningStart = false
        )

        val bayramDays = (1..3).map { dayNum ->
            val date = firstDay.plusDays((dayNum - 1).toLong())
            val description = when (dayNum) {
                1 -> firstDayDescription
                2 -> "Ramazan Bayramı'nın 2. günü."
                else -> "Ramazan Bayramı'nın 3. günü."
            }
            val significance = when (dayNum) {
                1 -> "Oruç ibadetinin tamamlanması şerefine Müslümanların neşe, şükür ve sıla-i rahim günü."
                2 -> "Sevgi, muhabbet ve yardımlaşmanın pekiştiği bayram sevinci."
                else -> "Şevval oruçları öncesinde bayramın son kutlama günü."
            }
            val worship = when (dayNum) {
                1 -> "Bayram namazına katılmak, akraba ve komşuları ziyaret etmek, küskünleri barıştırmak."
                2 -> "Ziyaretler, hayır duaları ve çocukları sevindirmek."
                else -> "Gönül almak, komşu ve dostları aramak, şükretmek."
            }
            ReligiousDay(
                id = "${idPrefix}_ramazan_bayrami_$dayNum",
                name = "Ramazan Bayramı ($dayNum. Gün)",
                dateIso = date.toString(),
                hijriDate = "$dayNum Şevval $hijriYear",
                category = ReligiousCategory.BAYRAM,
                description = description,
                spiritualSignificance = significance,
                recommendedWorship = worship,
                isEstimated = isEstimated,
                isEveningStart = false
            )
        }

        return listOf(EventSpec(hijriYear, "${KEY_RAMAZAN_BAYRAMI}_arife", arife)) +
            bayramDays.mapIndexed { idx, day ->
                EventSpec(hijriYear, "${KEY_RAMAZAN_BAYRAMI}_${idx + 1}", day)
            }
    }

    /**
     * Kurban Bayramı için Arife (1. gün - 1) + 1., 2., 3. ve 4. gün kayıtlarını ardışık üretir.
     */
    private fun kurbanBayramiEvents(
        idPrefix: String,
        hijriYear: Int,
        firstDayIso: String,
        isEstimated: Boolean = false,
        firstDayDescription: String = "Kurban Bayramı'nın 1. günü. Kurban ibadeti ve bayram namazı."
    ): List<EventSpec> {
        val firstDay = LocalDate.parse(firstDayIso)
        val arifeDate = firstDay.minusDays(1)

        val arife = ReligiousDay(
            id = "${idPrefix}_kurban_arifesi",
            name = "Kurban Bayramı Arifesi",
            dateIso = arifeDate.toString(),
            hijriDate = "9 Zilhicce $hijriYear",
            category = ReligiousCategory.BAYRAM,
            description = "Arafat vakfesinin yapıldığı ve teşrik tekbirlerinin sabah namazıyla başladığı faziletli gün.",
            spiritualSignificance = "Hacıların Arafat'ta vakfeye durduğu, günahların bağışlandığı müstesna gün.",
            recommendedWorship = "Sabah namazından itibaren teşrik tekbiri getirmek, oruç tutmak (hacı olmayanlar için).",
            isEstimated = isEstimated,
            isEveningStart = false
        )

        val bayramDays = (1..4).map { dayNum ->
            val date = firstDay.plusDays((dayNum - 1).toLong())
            val description = when (dayNum) {
                1 -> firstDayDescription
                2 -> "Kurban Bayramı'nın 2. günü. Kurban ve teşrik tekbirleri devam eder."
                3 -> "Kurban Bayramı'nın 3. günü. Kurban kesimi için son gün."
                else -> "Kurban Bayramı'nın 4. günü. Teşrik tekbirleri ikindi namazıyla tamamlanır."
            }
            val significance = when (dayNum) {
                1 -> "Hz. İbrahim'in sadakati ve Hz. İsmail'in teslimiyetinin hatırlandığı kurban ve takva bayramı."
                2 -> "İhtiyaç sahipleriyle paylaşmanın, sıla-i rahimin ve kardeşliğin sürdüğü gün."
                3 -> "Bayram muhabbetinin ve yardımlaşmanın pekiştiği üçüncü gün."
                else -> "Şükür, ikram ve teşrik tekbirleriyle bayramın tamamlandığı mübarek gün."
            }
            val worship = when (dayNum) {
                1 -> "Bayram namazı kılmak, kurban ibadetini ifa etmek, teşrik tekbirlerini getirmek."
                2 -> "Kurban etlerini paylaşmak, akraba ve büyükleri ziyaret etmek, teşrik tekbiri getirmek."
                3 -> "Misafir ağırlamak, ihtiyaç sahiplerini gözetmek, teşrik tekbiri getirmek."
                else -> "İkindi namazına kadar teşrik tekbiri getirmek, gönül almak ve şükretmek."
            }
            ReligiousDay(
                id = "${idPrefix}_kurban_bayrami_$dayNum",
                name = "Kurban Bayramı ($dayNum. Gün)",
                dateIso = date.toString(),
                hijriDate = "${9 + dayNum} Zilhicce $hijriYear",
                category = ReligiousCategory.BAYRAM,
                description = description,
                spiritualSignificance = significance,
                recommendedWorship = worship,
                isEstimated = isEstimated,
                isEveningStart = false
            )
        }

        return listOf(EventSpec(hijriYear, "${KEY_KURBAN_BAYRAMI}_arife", arife)) +
            bayramDays.mapIndexed { idx, day ->
                EventSpec(hijriYear, "${KEY_KURBAN_BAYRAMI}_${idx + 1}", day)
            }
    }

    private fun ucAylarEvent(idPrefix: String, hijriYear: Int, dateIso: String, name: String = "Üç Ayların Başlangıcı", isEstimated: Boolean = false) =
        EventSpec(
            hijriYear = hijriYear,
            eventKey = KEY_UC_AYLAR,
            day = ReligiousDay(
                id = "${idPrefix}_uc_aylar",
                name = name,
                dateIso = dateIso,
                hijriDate = "1 Receb $hijriYear",
                category = ReligiousCategory.MUBARAK_MONTH,
                description = "Hicri $hijriYear senesi Receb ayının girişi ve mübarek üç ayların başlangıcı.",
                spiritualSignificance = "Peygamber Efendimiz (s.a.v.): 'Allah'ım! Receb ve Şaban'ı bize mübarek kıl ve bizi Ramazan'a ulaştır' diye dua buyurmuştur.",
                recommendedWorship = "Oruç tutmak, istiğfar etmek, Kur'an-ı Kerim tilavetini artırmak.",
                isEstimated = isEstimated,
                isEveningStart = false
            )
        )

    private fun regaipEvent(idPrefix: String, hijriYear: Int, dateIso: String, hijriDay: Int, name: String = "Regaip Kandili", isEstimated: Boolean = false) =
        EventSpec(
            hijriYear = hijriYear,
            eventKey = KEY_REGAIP,
            day = ReligiousDay(
                id = "${idPrefix}_regaip",
                name = name,
                dateIso = dateIso,
                hijriDate = "$hijriDay Receb $hijriYear",
                category = ReligiousCategory.KANDIL,
                description = "Receb ayının ilk Cuma gecesi idrak edilen, Allah'ın rahmet ve mağfiretinin bolca tecelli ettiği mübarek gece.",
                spiritualSignificance = "Kulun Rabbine yönelip samimi tövbe ettiği, duaların kabul buyurulduğu faziletli bir gecedir.",
                recommendedWorship = "Kaza ve nafile namazları kılmak, bol salavat getirmek ve dua etmek.",
                isEstimated = isEstimated,
                isEveningStart = true
            )
        )

    private fun miracEvent(idPrefix: String, hijriYear: Int, dateIso: String, name: String = "Miraç Kandili", isEstimated: Boolean = false) =
        EventSpec(
            hijriYear = hijriYear,
            eventKey = KEY_MIRAC,
            day = ReligiousDay(
                id = "${idPrefix}_mirac",
                name = name,
                dateIso = dateIso,
                hijriDate = "26 Receb $hijriYear",
                category = ReligiousCategory.KANDIL,
                description = "Peygamber Efendimiz'in (s.a.v.) Mescid-i Haram'dan Mescid-i Aksa'ya, oradan da semaya yükseltildiği mucizevi gece.",
                spiritualSignificance = "Beş vakit namaz bu gecede farz kılınmış, Bakara Suresi'nin son ayetleri (Âmene'r-Resulü) indirilmiştir.",
                recommendedWorship = "Namaz kılmak, Kur'an okumak, tefekkür etmek ve af dilemek.",
                isEstimated = isEstimated,
                isEveningStart = true
            )
        )

    private fun beratEvent(idPrefix: String, hijriYear: Int, dateIso: String, isEstimated: Boolean = false) =
        EventSpec(
            hijriYear = hijriYear,
            eventKey = KEY_BERAT,
            day = ReligiousDay(
                id = "${idPrefix}_berat",
                name = "Berat Kandili",
                dateIso = dateIso,
                hijriDate = "14 Şaban $hijriYear",
                category = ReligiousCategory.KANDIL,
                description = "Şaban ayının 15. gecesi. Günahlardan arınma, beraat etme ve kurtuluş gecesi.",
                spiritualSignificance = "Kulların bir yıllık amellerinin ve rahmet tecellilerinin vesile olduğu mukaddes gece.",
                recommendedWorship = "Gündüzünü oruçlu geçirmek, geceyi ihya etmek, istiğfar ve tesbihat yapmak.",
                isEstimated = isEstimated,
                isEveningStart = true
            )
        )

    private fun ramazanStartEvent(idPrefix: String, hijriYear: Int, dateIso: String, isEstimated: Boolean = false) =
        EventSpec(
            hijriYear = hijriYear,
            eventKey = KEY_RAMAZAN_START,
            day = ReligiousDay(
                id = "${idPrefix}_ramazan_baslangic",
                name = "Ramazan Başlangıcı",
                dateIso = dateIso,
                hijriDate = "1 Ramazan $hijriYear",
                category = ReligiousCategory.MUBARAK_MONTH,
                description = "On bir ayın sultanı mübarek Ramazan-ı Şerif'in ilk günü ve ilk oruç.",
                spiritualSignificance = "Kur'an-ı Kerim'in indirildiği, cennet kapılarının açıldığı rahmet ve bereket ayı.",
                recommendedWorship = "Oruç tutmak, mukabele takip etmek, teravih namazı kılmak, zekat ve sadaka vermek.",
                isEstimated = isEstimated,
                isEveningStart = false
            )
        )

    private fun kadirEvent(idPrefix: String, hijriYear: Int, dateIso: String, isEstimated: Boolean = false) =
        EventSpec(
            hijriYear = hijriYear,
            eventKey = KEY_KADIR,
            day = ReligiousDay(
                id = "${idPrefix}_kadir_gecesi",
                name = "Kadir Gecesi",
                dateIso = dateIso,
                hijriDate = "26 Ramazan $hijriYear",
                category = ReligiousCategory.KANDIL,
                description = "Bin aydan daha hayırlı olan, Kur'an-ı Kerim'in dünya semasına indirildiği en faziletli gece.",
                spiritualSignificance = "Kadir Suresi'nde müjdelenen, meleklerin ve Cebrail'in (a.s.) yeryüzüne indiği esenlik gecesi.",
                recommendedWorship = "'Allahümme inneke afüvvün tühıbbü'l-afve fa'fü annî' duasını çokça okumak, geceyi ibadetle ihya etmek.",
                isEstimated = isEstimated,
                isEveningStart = true
            )
        )

    private fun hicriYilbasiEvent(idPrefix: String, hijriYear: Int, dateIso: String, isEstimated: Boolean = false) =
        EventSpec(
            hijriYear = hijriYear,
            eventKey = KEY_HICRI_YILBASI,
            day = ReligiousDay(
                id = "${idPrefix}_hicri_yilbasi",
                name = "Hicri Yılbaşı",
                dateIso = dateIso,
                hijriDate = "1 Muharrem $hijriYear",
                category = ReligiousCategory.SPECIAL_DAY,
                description = "Hicri $hijriYear yılının ilk günü. Kutlu hicretin yıl dönümü.",
                spiritualSignificance = "İslam tarihinin miladı sayılan kutlu hicretin başlangıcı ve yeni yıl muhasebesi.",
                recommendedWorship = "Geçmiş yılın muhasebesini yapmak, yeni yıla hayırlı niyetlerle ve dualarla girmek.",
                isEstimated = isEstimated,
                isEveningStart = false
            )
        )

    private fun asureEvent(idPrefix: String, hijriYear: Int, dateIso: String, isEstimated: Boolean = false) =
        EventSpec(
            hijriYear = hijriYear,
            eventKey = KEY_ASURE,
            day = ReligiousDay(
                id = "${idPrefix}_asure_gunu",
                name = "Aşure Günü",
                dateIso = dateIso,
                hijriDate = "10 Muharrem $hijriYear",
                category = ReligiousCategory.SPECIAL_DAY,
                description = "Muharrem ayının 10. günü. Birçok peygamberin kurtuluşa erdiği mübarek gün.",
                spiritualSignificance = "Hz. Hüseyin ve Kerbela şehitlerinin anıldığı, peygamberlerin feraha erdiği kutlu gün.",
                recommendedWorship = "Muharrem ayının 9-10 veya 10-11. günlerinde oruç tutmak, ikramda bulunmak.",
                isEstimated = isEstimated,
                isEveningStart = false
            )
        )

    private fun mevlidEvent(idPrefix: String, hijriYear: Int, dateIso: String, isEstimated: Boolean = false) =
        EventSpec(
            hijriYear = hijriYear,
            eventKey = KEY_MEVLID,
            day = ReligiousDay(
                id = "${idPrefix}_mevlid_kandili",
                name = "Mevlid Kandili",
                dateIso = dateIso,
                hijriDate = "Rebiülevvel $hijriYear - 12. gece",
                category = ReligiousCategory.KANDIL,
                description = "Âlemlere rahmet olarak gönderilen Hz. Muhammed Mustafa'nın (s.a.v.) dünyayı teşrif ettiği kutlu gece.",
                spiritualSignificance = "Peygamber sevgisinin tazelendiği, sünnet-i seniyyeye bağlılığın hatırlandığı gece.",
                recommendedWorship = "Salavat-ı şerife getirmek, siyer okumak, nafile namaz kılmak ve dua etmek.",
                isEstimated = isEstimated,
                isEveningStart = true
            )
        )

    /** Diyanet ile doğrulanmış resmi kayıtlar (2025 - 2028 kısmi). */
    private val OFFICIAL_SPECS: List<EventSpec> = buildList {
        // ======================= 2025 (Hicri 1446-1447) =======================
        add(ucAylarEvent("2025", 1446, "2025-01-01"))
        add(regaipEvent("2025", 1446, "2025-01-02", hijriDay = 2))
        add(miracEvent("2025", 1446, "2025-01-26"))
        add(beratEvent("2025", 1446, "2025-02-13"))
        add(ramazanStartEvent("2025", 1446, "2025-03-01"))
        add(kadirEvent("2025", 1446, "2025-03-26"))
        addAll(ramazanBayramiEvents("2025", 1446, "2025-03-30"))
        addAll(kurbanBayramiEvents("2025", 1446, "2025-06-06"))
        add(hicriYilbasiEvent("2025", 1447, "2025-06-26"))
        add(asureEvent("2025", 1447, "2025-07-05"))
        add(mevlidEvent("2025", 1447, "2025-09-03"))
        add(ucAylarEvent("2025_h1447", 1447, "2025-12-21", name = "Üç Ayların Başlangıcı (1447 H.)"))
        add(regaipEvent("2025_h1447", 1447, "2025-12-25", hijriDay = 5, name = "Regaip Kandili (1447 H.)"))

        // ======================= 2026 (Hicri 1447-1448) =======================
        // Diyanet ile doğrulanmış tarihler (KORUNUR)
        add(miracEvent("2026", 1447, "2026-01-15"))
        add(beratEvent("2026", 1447, "2026-02-02"))
        add(ramazanStartEvent("2026", 1447, "2026-02-19"))
        add(kadirEvent("2026", 1447, "2026-03-16"))
        addAll(
            ramazanBayramiEvents(
                idPrefix = "2026",
                hijriYear = 1447,
                firstDayIso = "2026-03-20",
                firstDayDescription = "Ramazan Bayramı'nın 1. günü. Cuma feyzi ve bayram coşkusu bir arada."
            )
        )
        addAll(kurbanBayramiEvents("2026", 1447, "2026-05-27"))
        add(hicriYilbasiEvent("2026", 1448, "2026-06-16"))
        add(asureEvent("2026", 1448, "2026-06-25"))
        add(mevlidEvent("2026", 1448, "2026-08-24"))
        // 2026-12-10: İki ayrı kayıt olarak tutulur (Üç Aylar Başlangıcı + Regaip Kandili)
        add(ucAylarEvent("2026", 1448, "2026-12-10"))
        add(regaipEvent("2026", 1448, "2026-12-10", hijriDay = 1))

        // ======================= 2027 (Hicri 1448-1449) =======================
        // Diyanet ile doğrulanmış tarihler (KORUNUR)
        add(miracEvent("2027", 1448, "2027-01-04"))
        add(beratEvent("2027", 1448, "2027-01-22"))
        add(ramazanStartEvent("2027", 1448, "2027-02-08"))
        add(kadirEvent("2027", 1448, "2027-03-05"))
        addAll(ramazanBayramiEvents("2027", 1448, "2027-03-09"))
        addAll(kurbanBayramiEvents("2027", 1448, "2027-05-16"))
        add(hicriYilbasiEvent("2027", 1449, "2027-06-06"))
        add(asureEvent("2027", 1449, "2027-06-15"))
        add(mevlidEvent("2027", 1449, "2027-08-13"))
        add(ucAylarEvent("2027", 1449, "2027-11-29"))
        add(regaipEvent("2027", 1449, "2027-12-02", hijriDay = 4))
        add(miracEvent("2027_h1449", 1449, "2027-12-24", name = "Miraç Kandili (1449 H.)"))

        // ======================= 2028 (Hicri 1449 - resmi bilinenler) =======================
        add(beratEvent("2028", 1449, "2028-01-11"))
        add(ramazanStartEvent("2028", 1449, "2028-01-28"))
        add(kadirEvent("2028", 1449, "2028-02-23"))
        addAll(ramazanBayramiEvents("2028", 1449, "2028-02-27"))
        addAll(
            kurbanBayramiEvents(
                idPrefix = "2028",
                hijriYear = 1449,
                firstDayIso = "2028-05-05",
                firstDayDescription = "Kurban Bayramı'nın 1. günü. Cuma bereketiyle bayram coşkusu."
            )
        )
    }

    private val OFFICIAL_KEYS: Set<Pair<Int, String>> =
        OFFICIAL_SPECS.map { it.hijriYear to it.eventKey }.toSet()

    /** En az 2032 yılına (veya bulunulan yıldan 3 yıl sonrasına) kadar eksiksiz kapsama sağlar. */
    private fun defaultMaxYear(): Int = maxOf(2032, LocalDate.now().year + 3)

    /** Varsayılan katalog (resmi 2025-2028 + dinamik Umm al-Qura 2028 ve sonrası). */
    val DAYS: List<ReligiousDay> by lazy {
        getDaysThroughYear(defaultMaxYear())
    }

    /**
     * Belirtilen miladi yıla kadar tüm dini günleri döner.
     * Resmi kayıtlar korunur; eksik olan 2028+ kayıtları IslamicCalendar (ISLAMIC_UMALQURA)
     * ile hesaplanıp isEstimated = true olarak eklenir.
     */
    fun getDaysThroughYear(maxYear: Int): List<ReligiousDay> {
        val targetMaxYear = maxOf(2028, maxYear)
        val combined = mutableListOf<ReligiousDay>()
        combined.addAll(OFFICIAL_SPECS.map { it.day })

        val existingIds = combined.map { it.id }.toMutableSet()
        // Hicri 1450 (~Mayıs 2028) başından targetMaxYear + 1'e karşılık gelen hicri yıla kadar üret.
        val endHijriYear = gregorianToHijriYear(LocalDate.of(targetMaxYear + 1, 1, 1)) + 1
        for (hijriYear in 1450..endHijriYear) {
            val generatedSpecs = generateEstimatedSpecsForHijriYear(hijriYear)
            for (spec in generatedSpecs) {
                val key = spec.hijriYear to spec.eventKey
                if (key in OFFICIAL_KEYS) continue
                val day = spec.day
                if (day.year in 2028..targetMaxYear && existingIds.add(day.id)) {
                    combined.add(day)
                }
            }
        }

        // Aynı yılda iki kez aynı isimde kayıt oluşursa (örn. Üç Aylar / Miraç) ayırt edici sonek kalsın.
        return combined.sortedWith(compareBy<ReligiousDay> { it.dateIso }.thenBy { it.category.ordinal }.thenBy { it.name })
    }

    private fun gregorianToHijriYear(date: LocalDate): Int {
        return try {
            val cal = IslamicCalendar(IcuTimeZone.getTimeZone("GMT"))
            cal.calculationType = IslamicCalendar.CalculationType.ISLAMIC_UMALQURA
            cal.set(IcuCalendar.YEAR, date.year)
            // Gregorian dönüştürmek için önce millis hesaplanır
            val gCal = java.util.GregorianCalendar(java.util.TimeZone.getTimeZone("GMT")).apply {
                clear()
                set(date.year, date.monthValue - 1, date.dayOfMonth, 12, 0, 0)
            }
            cal.timeInMillis = gCal.timeInMillis
            cal.get(IcuCalendar.YEAR)
        } catch (_: Throwable) {
            // Güvenli yaklaşık dönüşüm (yalnızca ICU erişilemezse)
            ((date.year - 622) * 1.030684).toInt()
        }
    }

    /** Hicri (yıl, 0-indeksli ay, gün) -> Miladi LocalDate (ISLAMIC_UMALQURA). */
    private fun hijriToLocalDate(hijriYear: Int, zeroBasedMonth: Int, dayOfMonth: Int): LocalDate? {
        return try {
            val cal = IslamicCalendar(IcuTimeZone.getTimeZone("GMT"))
            cal.calculationType = IslamicCalendar.CalculationType.ISLAMIC_UMALQURA
            cal.clear()
            cal.set(IcuCalendar.YEAR, hijriYear)
            cal.set(IcuCalendar.MONTH, zeroBasedMonth)
            cal.set(IcuCalendar.DAY_OF_MONTH, dayOfMonth)
            cal.set(IcuCalendar.HOUR_OF_DAY, 12)
            cal.set(IcuCalendar.MINUTE, 0)
            cal.set(IcuCalendar.SECOND, 0)
            cal.set(IcuCalendar.MILLISECOND, 0)
            val gCal = java.util.GregorianCalendar(java.util.TimeZone.getTimeZone("GMT")).apply {
                timeInMillis = cal.timeInMillis
            }
            LocalDate.of(
                gCal.get(java.util.Calendar.YEAR),
                gCal.get(java.util.Calendar.MONTH) + 1,
                gCal.get(java.util.Calendar.DAY_OF_MONTH)
            )
        } catch (_: Throwable) {
            null
        }
    }

    private fun generateEstimatedSpecsForHijriYear(hijriYear: Int): List<EventSpec> {
        val specs = mutableListOf<EventSpec>()
        val idTag = "est_h$hijriYear"

        // 1 Muharrem: Hicri Yılbaşı
        hijriToLocalDate(hijriYear, 0, 1)?.let { date ->
            specs.add(hicriYilbasiEvent(idTag, hijriYear, date.toString(), isEstimated = true))
        }
        // 10 Muharrem: Aşure Günü
        hijriToLocalDate(hijriYear, 0, 10)?.let { date ->
            specs.add(asureEvent(idTag, hijriYear, date.toString(), isEstimated = true))
        }
        // 11 Rebiülevvel akşamı (12. gece): Mevlid Kandili
        hijriToLocalDate(hijriYear, 2, 11)?.let { date ->
            specs.add(mevlidEvent(idTag, hijriYear, date.toString(), isEstimated = true))
        }
        // 1 Receb: Üç Ayların Başlangıcı + İlk Cuma gecesi (Perşembe): Regaip Kandili
        hijriToLocalDate(hijriYear, 6, 1)?.let { receb1 ->
            specs.add(ucAylarEvent(idTag, hijriYear, receb1.toString(), isEstimated = true))

            var regaipDate = receb1
            var offset = 0
            while (regaipDate.dayOfWeek != DayOfWeek.THURSDAY && offset < 7) {
                regaipDate = regaipDate.plusDays(1)
                offset++
            }
            specs.add(
                regaipEvent(
                    idPrefix = idTag,
                    hijriYear = hijriYear,
                    dateIso = regaipDate.toString(),
                    hijriDay = 1 + offset,
                    isEstimated = true
                )
            )
        }
        // 26 Receb: Miraç Kandili
        hijriToLocalDate(hijriYear, 6, 26)?.let { date ->
            specs.add(miracEvent(idTag, hijriYear, date.toString(), isEstimated = true))
        }
        // 14 Şaban: Berat Kandili
        hijriToLocalDate(hijriYear, 7, 14)?.let { date ->
            specs.add(beratEvent(idTag, hijriYear, date.toString(), isEstimated = true))
        }
        // 1 Ramazan: Ramazan Başlangıcı
        hijriToLocalDate(hijriYear, 8, 1)?.let { date ->
            specs.add(ramazanStartEvent(idTag, hijriYear, date.toString(), isEstimated = true))
        }
        // 26 Ramazan: Kadir Gecesi
        hijriToLocalDate(hijriYear, 8, 26)?.let { date ->
            specs.add(kadirEvent(idTag, hijriYear, date.toString(), isEstimated = true))
        }
        // 1 Şevval: Ramazan Bayramı (Arife + 1..3. gün)
        hijriToLocalDate(hijriYear, 9, 1)?.let { date ->
            specs.addAll(ramazanBayramiEvents(idTag, hijriYear, date.toString(), isEstimated = true))
        }
        // 10 Zilhicce: Kurban Bayramı (Arife + 1..4. gün)
        hijriToLocalDate(hijriYear, 11, 10)?.let { date ->
            specs.addAll(kurbanBayramiEvents(idTag, hijriYear, date.toString(), isEstimated = true))
        }

        return specs
    }

    fun getAllDays(referenceDate: LocalDate = LocalDate.now()): List<ReligiousDay> {
        val neededMax = maxOf(defaultMaxYear(), referenceDate.year + 2)
        return if (neededMax <= defaultMaxYear()) DAYS else getDaysThroughYear(neededMax)
    }

    fun getDaysForYear(year: Int): List<ReligiousDay> {
        return getAllDays(LocalDate.of(year, 1, 1)).filter { it.year == year }
    }

    fun getUpcomingDays(referenceDate: LocalDate = LocalDate.now(), limit: Int = 100): List<ReligiousDay> {
        return getAllDays(referenceDate)
            .filter { it.isUpcoming(referenceDate) }
            .sortedWith(compareBy<ReligiousDay> { it.localDate }.thenBy { it.category.ordinal }.thenBy { it.name })
            .take(limit)
    }

    fun getUpcomingDays(referenceDate: Date, limit: Int = 100): List<ReligiousDay> {
        return getUpcomingDays(referenceDate.toLocalDate(), limit)
    }

    fun getNextReligiousDay(referenceDate: LocalDate = LocalDate.now()): ReligiousDay? {
        return getUpcomingDays(referenceDate, limit = 1).firstOrNull()
    }

    fun getNextReligiousDay(referenceDate: Date): ReligiousDay? {
        return getNextReligiousDay(referenceDate.toLocalDate())
    }

    fun getAvailableYears(referenceDate: LocalDate = LocalDate.now()): List<Int> {
        return getAllDays(referenceDate).map { it.year }.distinct().sorted()
    }

    fun searchAndFilter(
        query: String = "",
        category: ReligiousCategory = ReligiousCategory.ALL,
        year: Int? = null,
        onlyUpcoming: Boolean = false,
        referenceDate: LocalDate = LocalDate.now()
    ): List<ReligiousDay> {
        val q = query.trim()
        return getAllDays(referenceDate).filter { item ->
            val matchesYear = (year == null || item.year == year)
            val matchesCategory = (category == ReligiousCategory.ALL || item.category == category)
            val matchesUpcoming = (!onlyUpcoming || item.isUpcoming(referenceDate))
            val matchesQuery = if (q.isEmpty()) {
                true
            } else {
                item.name.contains(q, ignoreCase = true) ||
                    item.hijriDate.contains(q, ignoreCase = true) ||
                    item.description.contains(q, ignoreCase = true) ||
                    item.spiritualSignificance.contains(q, ignoreCase = true) ||
                    item.dateIso.contains(q, ignoreCase = true)
            }
            matchesYear && matchesCategory && matchesUpcoming && matchesQuery
        }.sortedWith(compareBy<ReligiousDay> { it.dateIso }.thenBy { it.category.ordinal }.thenBy { it.name })
    }

    fun searchAndFilter(
        query: String = "",
        category: ReligiousCategory = ReligiousCategory.ALL,
        year: Int? = null,
        onlyUpcoming: Boolean = false,
        referenceDate: Date
    ): List<ReligiousDay> {
        return searchAndFilter(query, category, year, onlyUpcoming, referenceDate.toLocalDate())
    }
}
