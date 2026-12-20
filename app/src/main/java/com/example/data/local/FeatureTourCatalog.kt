package com.example.data.local

/**
 * Yeni bir özellik tanıtımı / "Yenilikler" kartı için hedef ekran.
 */
enum class FeatureTourTargetScreen {
    HOME,
    QIBLA,
    ZIKIR,
    MOSQUE,
    RELIGIOUS_DAYS,
    WIDGET_GUIDE,
    SETTINGS
}

data class FeatureTourEntry(
    val id: String,
    val versionCode: Int,
    val title: String,
    val description: String,
    val targetScreen: FeatureTourTargetScreen,
    val targetKey: String,
    val coachMarkTitle: String = title,
    val coachMarkMessage: String = description
)

data class CoachMarkStep(
    val id: String,
    val targetKey: String,
    val title: String,
    val message: String,
    val targetScreen: FeatureTourTargetScreen = FeatureTourTargetScreen.HOME
)

/**
 * Uygulama içi özellik rehberi ("Yenilikler") ve ilk kullanım ipuçları kayıt defteri.
 *
 * Yeni bir özellik eklediğinizde sadece aşağıdaki [entries] listesine ilgili sürümün
 * `versionCode` değeriyle yeni bir [FeatureTourEntry] eklemeniz yeterlidir.
 * Uygulama güncellendiğinde `lastSeenVersionCode < entry.versionCode <= currentVersionCode`
 * koşulunu sağlayan kayıtlar "Yenilikler" sayfasında otomatik olarak gösterilir.
 */
object FeatureTourCatalog {

    const val ANCHOR_PRAYER_TRACKING = "prayer_tracking"
    const val ANCHOR_ZIKIR_CARD = "zikir_card"
    const val ANCHOR_MORE_MENU = "more_menu_button"
    const val ANCHOR_NAV_KIBLE = "nav_tab_kible"
    const val ANCHOR_DAILY_VERSE = "daily_verse"
    const val ANCHOR_QIBLA_CARD = "qibla_card"
    const val ANCHOR_MOSQUE_CARD = "mosque_card"
    const val ANCHOR_RELIGIOUS_DAYS_CARD = "religious_days_card"
    const val ANCHOR_TEST_ALARM_BUTTON = "test_alarm_button"

    val entries: List<FeatureTourEntry> = listOf(
        // v103 — Etkileşimli Ana Ekran Kartları
        FeatureTourEntry(
            id = "prayer_tracking_card",
            versionCode = 103,
            title = "Namaz Takibi Kartı",
            description = "Beş vakit namazınızı doğrudan ana ekrandan tek dokunuşla işaretleyin ve günlük serinizi takip edin.",
            targetScreen = FeatureTourTargetScreen.HOME,
            targetKey = ANCHOR_PRAYER_TRACKING,
            coachMarkTitle = "Namaz Takibi",
            coachMarkMessage = "Kıldığınız vakitlerin işaretine dokunarak günlük takibinizi güncelleyin."
        ),
        FeatureTourEntry(
            id = "daily_verse_card",
            versionCode = 103,
            title = "Günün Ayeti",
            description = "Her gün yenilenen ayet ve mealini ana ekranda okuyun, dokunarak ilgili Kur'an sayfasına geçin.",
            targetScreen = FeatureTourTargetScreen.HOME,
            targetKey = ANCHOR_DAILY_VERSE,
            coachMarkTitle = "Günün Ayeti",
            coachMarkMessage = "Bu karta dokunarak ayetin yer aldığı sure/sayfaya doğrudan geçebilirsiniz."
        ),
        FeatureTourEntry(
            id = "live_qibla_card",
            versionCode = 103,
            title = "Canlı Kıble Kartı",
            description = "Ana ekrandaki mini pusula cihaz yönünüze göre döner; kıbleye hizalandığınızda yeşile dönerek titreşir.",
            targetScreen = FeatureTourTargetScreen.HOME,
            targetKey = ANCHOR_QIBLA_CARD,
            coachMarkTitle = "Canlı Kıble Kartı",
            coachMarkMessage = "Küçük pusula anlık çalışır. Büyük pusula için karta veya alt menüdeki Kıble sekmesine dokunun."
        ),
        FeatureTourEntry(
            id = "tap_zikir_card",
            versionCode = 103,
            title = "Karttan Zikir Sayma",
            description = "Ekran değiştirmeden doğrudan zikir kartına dokunarak +1 sayın; uzun basarak sıfırlayın veya zikri değiştirin.",
            targetScreen = FeatureTourTargetScreen.HOME,
            targetKey = ANCHOR_ZIKIR_CARD,
            coachMarkTitle = "Karttan Zikir Sayın",
            coachMarkMessage = "Kart üzerine dokundukça sayaç ilerler. Uzun basarak hızlı menüyü açabilirsiniz."
        ),
        FeatureTourEntry(
            id = "edit_home_cards",
            versionCode = 103,
            title = "Kart Düzenleme",
            description = "Ana ekrandaki kartların sırasını değiştirin veya istemediğiniz kartları gizleyin.",
            targetScreen = FeatureTourTargetScreen.HOME,
            targetKey = ANCHOR_MORE_MENU,
            coachMarkTitle = "Kartları Düzenleyin",
            coachMarkMessage = "Sağ üstteki '...' menüsünden 'Kartları düzenle' seçeneğiyle ana ekranınızı kişiselleştirin."
        ),
        // v104 — Ana Ekran Widget'ları
        FeatureTourEntry(
            id = "widget_quick_silence",
            versionCode = 104,
            title = "Widget'tan Tek Dokunuşla Sessize Alma",
            description = "Ana ekran widget'ındaki sessize alma düğmesine basarak uygulamayı açmadan telefonunuzu anında sessize alın.",
            targetScreen = FeatureTourTargetScreen.WIDGET_GUIDE,
            targetKey = ANCHOR_MOSQUE_CARD,
            coachMarkTitle = "Hızlı Sessize Alma",
            coachMarkMessage = "Cami modu ve ana ekran widget'ıyla tek dokunuşta sessize alıp çıkınca otomatik açabilirsiniz."
        ),
        // v105 — Yenilenen Dini Günler Ekranı
        FeatureTourEntry(
            id = "religious_days_redesign",
            versionCode = 105,
            title = "Yeni Dini Günler Ekranı",
            description = "Canlı geri sayım, hicri ay şeridi, takvime ekleme ve hatırlatıcı seçenekleriyle tamamen yenilenen tasarım.",
            targetScreen = FeatureTourTargetScreen.RELIGIOUS_DAYS,
            targetKey = ANCHOR_RELIGIOUS_DAYS_CARD,
            coachMarkTitle = "Yeni Dini Günler",
            coachMarkMessage = "Yaklaşan kandil ve bayram için canlı geri sayımı görün, tek dokunuşla takvime veya hatırlatıcıya ekleyin."
        ),
        // v106 — Otomatik Alarm Ekranı Açma
        FeatureTourEntry(
            id = "alarm_fullscreen_wake_v106",
            versionCode = 106,
            title = "Otomatik Alarm Ekranı",
            description = "Alarm çaldığında ekran artık otomatik açılıyor; Ayarlar'dan alarmı test edebilirsiniz.",
            targetScreen = FeatureTourTargetScreen.SETTINGS,
            targetKey = ANCHOR_TEST_ALARM_BUTTON,
            coachMarkTitle = "Alarmı Test Et",
            coachMarkMessage = "Bu düğmeyle 10 saniye sonrasına test alarmı kurup ekranı kilitleyerek uyanma davranışını deneyebilirsiniz."
        )
    )

    /**
     * İlk kurulum (onboarding) sonrası ana ekranda bir kez gösterilecek sıralı ipuçları.
     */
    val defaultHomeCoachMarks: List<CoachMarkStep> = listOf(
        CoachMarkStep(
            id = "home_tip_prayer_tracking",
            targetKey = ANCHOR_PRAYER_TRACKING,
            title = "Namaz Takibi",
            message = "Kıldığınız vakitleri buradan tek dokunuşla işaretleyerek günlük serinizi takip edebilirsiniz."
        ),
        CoachMarkStep(
            id = "home_tip_zikir",
            targetKey = ANCHOR_ZIKIR_CARD,
            title = "Karttan Zikir Sayma",
            message = "Ekran değiştirmeden bu karta dokunarak +1 sayabilirsiniz. Uzun basarak sıfırlayabilir veya zikri değiştirebilirsiniz."
        ),
        CoachMarkStep(
            id = "home_tip_edit_cards",
            targetKey = ANCHOR_MORE_MENU,
            title = "Kartları Düzenle",
            message = "'...' menüsünden 'Kartları düzenle' seçeneğiyle kartların sırasını değiştirebilir veya gizleyebilirsiniz."
        ),
        CoachMarkStep(
            id = "home_tip_qibla_tab",
            targetKey = ANCHOR_NAV_KIBLE,
            title = "Kıble Pusulası",
            message = "Detaylı kıble pusulası ve hizalama rehberi için alt menüdeki Kıble sekmesine dokunun."
        )
    )

    /**
     * Sürüm yükseltmesinde gösterilecek "Yenilikler" kayıtlarını filtreler.
     *
     * - İlk kurulumda ([isFreshInstall] == true) her zaman boş döner.
     * - [lastSeenVersionCode] >= [currentVersionCode] ise boş döner.
     * - [lastSeenVersionCode] < entry.versionCode <= [currentVersionCode] olanlar en yeni sürümden eskiye sıralanır.
     */
    fun entriesForUpgrade(
        lastSeenVersionCode: Int,
        currentVersionCode: Int,
        isFreshInstall: Boolean
    ): List<FeatureTourEntry> {
        if (isFreshInstall) return emptyList()
        if (lastSeenVersionCode <= 0 || lastSeenVersionCode >= currentVersionCode) return emptyList()
        return entries
            .filter { it.versionCode in (lastSeenVersionCode + 1)..currentVersionCode }
            .sortedByDescending { it.versionCode }
    }

    /**
     * Ayarlar > Hakkında > "Yenilikler" için tüm kayıtları en yeniden eskiye döndürür.
     */
    fun allEntriesNewestFirst(): List<FeatureTourEntry> =
        entries.sortedByDescending { it.versionCode }

    /**
     * Henüz gösterilmemiş ana ekran ipuçlarını sırasını koruyarak döndürür.
     */
    fun unseenHomeCoachMarks(seenIds: Set<String>): List<CoachMarkStep> =
        defaultHomeCoachMarks.filter { it.id !in seenIds }
}
