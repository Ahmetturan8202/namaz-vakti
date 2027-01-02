package com.example.data.local

/**
 * Yeni bir özellik tanıtımı / "Yenilikler" kartı için hedef ekran.
 */
enum class FeatureTourTargetScreen {
    HOME,
    QIBLA,
    ZIKIR,
    TESBIHAT,
    MOSQUE,
    RELIGIOUS_DAYS,
    IMSAKIYE,
    KAZA_NAMAZI,
    ESMAUL_HUSNA,
    PRAYER_STATS,
    WIDGET_GUIDE,
    SETTINGS,
    DISCOVER,
    QURAN_AUDIO,
    QURAN_MEAL,
    HATIM_PLAN,
    QURAN_DUAS,
    DAY_TIMELINE,
    EXTRA_CITIES,
    BADGES,
    WEEKLY_SUMMARY,
    QURAN_HIFZ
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
    const val ANCHOR_FRIDAY_REMINDER = "friday_reminder_section"
    const val ANCHOR_TESBIHAT_TAB = "tesbihat_mode_tab"
    const val ANCHOR_HERO_COUNTDOWN_CARD = "hero_countdown_card"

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
        ),
        // v107 — Ramazan Modu, Cuma Hatırlatması ve Tesbihat Rehberi
        FeatureTourEntry(
            id = "ramadan_mode_imsakiye_v107",
            versionCode = 107,
            title = "Ramazan Modu ve İmsakiye",
            description = "Ramazan boyunca ana ekranda iftar/sahur geri sayımı, tam aylık imsakiye tablosu ve sahur/iftar bildirimleri otomatik açılır.",
            targetScreen = FeatureTourTargetScreen.IMSAKIYE,
            targetKey = ANCHOR_RELIGIOUS_DAYS_CARD,
            coachMarkTitle = "Ramazan İmsakiyesi",
            coachMarkMessage = "Ramazan günleri için imsak ve iftar saatlerini görüntüleyin ve metin olarak paylaşın."
        ),
        FeatureTourEntry(
            id = "friday_reminder_v107",
            versionCode = 107,
            title = "Cuma ve Kehf Hatırlatması",
            description = "Cuma öğleden önce namaz hatırlatması ve isteğe bağlı Perşembe akşamı Kehf suresi bildirimi.",
            targetScreen = FeatureTourTargetScreen.SETTINGS,
            targetKey = ANCHOR_FRIDAY_REMINDER,
            coachMarkTitle = "Cuma Hatırlatması",
            coachMarkMessage = "Cuma hatırlatma süresini ve Perşembe akşamı Kehf suresi bildirimini buradan ayarlayabilirsiniz."
        ),
        FeatureTourEntry(
            id = "tesbihat_guide_v107",
            versionCode = 107,
            title = "Namaz Sonrası Tesbihat Rehberi",
            description = "Arapça metin, okunuş, anlam ve otomatik ilerleyen sayaçla adım adım namaz tesbihatı.",
            targetScreen = FeatureTourTargetScreen.TESBIHAT,
            targetKey = ANCHOR_TESBIHAT_TAB,
            coachMarkTitle = "Tesbihat Rehberi",
            coachMarkMessage = "Farz namaz sonrasında üst sekmeden Tesbihat rehberine geçerek adımları takip edebilirsiniz."
        ),
        FeatureTourEntry(
            id = "kaza_prayer_tracking_v107",
            versionCode = 107,
            title = "Kaza Namazı Takibi",
            description = "Sabah, Öğle, İkindi, Akşam, Yatsı ve Vitir borçlarınızı takip edin, tarih aralığından otomatik hesaplayın ve günlük ilerlemenizi görün.",
            targetScreen = FeatureTourTargetScreen.KAZA_NAMAZI,
            targetKey = ANCHOR_PRAYER_TRACKING,
            coachMarkTitle = "Kaza Namazlarım",
            coachMarkMessage = "Her vakit için büyük +/- düğmeleriyle borcunuzu güncelleyin veya sihirbazla hesaplayın."
        ),
        FeatureTourEntry(
            id = "esmaul_husna_v107",
            versionCode = 107,
            title = "Esmaül Hüsna (99 İsim)",
            description = "Allah'ın 99 güzel ismini Arapça metin, okunuş ve anlamlarıyla inceleyin; seçtiğiniz isimle doğrudan zikir başlatın.",
            targetScreen = FeatureTourTargetScreen.ESMAUL_HUSNA,
            targetKey = ANCHOR_ZIKIR_CARD,
            coachMarkTitle = "Esmaül Hüsna",
            coachMarkMessage = "Arama ve ızgara/liste görünümüyle isimleri keşfedin, 'Bu isimle zikret' ile Zikirmatik'te açın."
        ),
        FeatureTourEntry(
            id = "prayer_statistics_v107",
            versionCode = 107,
            title = "Namaz İstatistikleri",
            description = "Haftalık ve aylık grafikler, mevcut/en uzun seri, vakit bazlı yüzdeler ve son 3 aylık ısı haritasıyla takibinizi analiz edin.",
            targetScreen = FeatureTourTargetScreen.PRAYER_STATS,
            targetKey = ANCHOR_PRAYER_TRACKING,
            coachMarkTitle = "İstatistikler",
            coachMarkMessage = "Namaz Takibi kartındaki grafik simgesine dokunarak detaylı istatistikleri görüntüleyin."
        ),
        // v108 — Geri Sayım Kartında Cami Fotoğrafları & Yeni Logo/Tasarım
        FeatureTourEntry(
            id = "mosque_hero_background_v108",
            versionCode = 108,
            title = "Şehrinizin Camileri",
            description = "Geri sayım kartında şehrinizin camileri, vakte göre değişen fotoğraflarla",
            targetScreen = FeatureTourTargetScreen.HOME,
            targetKey = ANCHOR_HERO_COUNTDOWN_CARD,
            coachMarkTitle = "Şehrinizin Camileri",
            coachMarkMessage = "Geri sayım kartında şehrinizin camileri, vakte göre değişen fotoğraflarla görünür. Sol alttaki etikete dokunarak fotoğraf bilgilerini görebilirsiniz."
        ),
        FeatureTourEntry(
            id = "new_logo_redesign_v108",
            versionCode = 108,
            title = "Yeni Logo ve Tasarım",
            description = "Yeni logo ve tüm ekranlarda yenilenmiş tasarım",
            targetScreen = FeatureTourTargetScreen.HOME,
            targetKey = ANCHOR_HERO_COUNTDOWN_CARD,
            coachMarkTitle = "Yeni Logo ve Tasarım",
            coachMarkMessage = "Yeni vektör logo, açık/koyu tema uyumlu renkler ve tüm ekranlarda yenilenmiş Material 3 tasarımı hazır."
        ),
        // v110 — Ana Ekran Widget'larında Cami Fotoğrafları
        FeatureTourEntry(
            id = "mosque_widget_background_v110",
            versionCode = 110,
            title = "Ana ekran kartlarında da şehrinizin camileri",
            description = "Ana ekran widget'larınızda da vakte göre değişen şehrinizin cami fotoğrafları arka plan olarak gösterilir.",
            targetScreen = FeatureTourTargetScreen.WIDGET_GUIDE,
            targetKey = ANCHOR_HERO_COUNTDOWN_CARD,
            coachMarkTitle = "Ana ekran kartlarında da şehrinizin camileri",
            coachMarkMessage = "Ayarlar > Görünüm bölümünden ana ekran widget'ları için cami fotoğrafı arka planını yönetebilirsiniz."
        ),
        // v114 — Yeni Özellik Paketi 1/3
        FeatureTourEntry(
            id = "discover_tab_v114",
            versionCode = 114,
            title = "Keşfet Sekmesi",
            description = "Kur'an, namaz, zaman ve diğer tüm araçlara tek yerden arama yaparak ulaşın. Ayarlar artık sağ üstteki dişli simgesinde.",
            targetScreen = FeatureTourTargetScreen.DISCOVER,
            targetKey = "nav_tab_kesfet",
            coachMarkTitle = "Keşfet",
            coachMarkMessage = "Tüm araçlara düzenli kartlarla ve arama kutusuyla buradan ulaşabilirsiniz."
        ),
        FeatureTourEntry(
            id = "quran_audio_v114",
            versionCode = 114,
            title = "Kur'an Dinle",
            description = "Dört farklı hafızla ayet ayet tilavet dinleyin, sureleri çevrimdışı indirin ve uyku zamanlayıcısını kullanın.",
            targetScreen = FeatureTourTargetScreen.QURAN_AUDIO,
            targetKey = "discover_card_quran_audio",
            coachMarkTitle = "Kur'an Dinle",
            coachMarkMessage = "Ayet ayet sesli tilavet, hız ve tekrar ayarlarıyla arka planda kesintisiz dinleyebilirsiniz."
        ),
        FeatureTourEntry(
            id = "quran_meal_search_v114",
            versionCode = 114,
            title = "Meal ve Arama",
            description = "Diyanet mealini tek seferde indirip çevrimdışı okuyun ve Türkçe duyarlı arama ile istediğiniz ayete atlayın.",
            targetScreen = FeatureTourTargetScreen.QURAN_MEAL,
            targetKey = "discover_card_quran_meal",
            coachMarkTitle = "Meal ve Arama",
            coachMarkMessage = "Diyanet mealini cihazınıza indirerek ayetler içinde hızlı arama yapabilirsiniz."
        ),
        FeatureTourEntry(
            id = "hatim_plan_v114",
            versionCode = 114,
            title = "Hatim Planı",
            description = "604 sayfalık hatim hedefinizi belirleyin, günlük ilerlemenizi ve tahmini bitiş tarihini takip edin.",
            targetScreen = FeatureTourTargetScreen.HATIM_PLAN,
            targetKey = "discover_card_hatim_plan",
            coachMarkTitle = "Hatim Planı",
            coachMarkMessage = "Okuyucuda 20 saniye kaldığınız sayfalar hatim planınıza otomatik olarak eklenir."
        ),
        FeatureTourEntry(
            id = "quran_duas_v114",
            versionCode = 114,
            title = "Kur'an'dan Dualar",
            description = "Konularına göre ayrılmış Kur'an ayetlerinden duaları okuyun, favorileyin, paylaşın ve dinleyin.",
            targetScreen = FeatureTourTargetScreen.QURAN_DUAS,
            targetKey = "discover_card_quran_duas",
            coachMarkTitle = "Kur'an'dan Dualar",
            coachMarkMessage = "Ayet duaları Arapça metni ve Diyanet mealiyle konularına göre listelenir."
        ),
        // v114 — Yeni Özellik Paketi 2/3
        FeatureTourEntry(
            id = "day_timeline_v114",
            versionCode = 114,
            title = "Günün Zaman Çizelgesi",
            description = "Güneşin gün içindeki yayı, işrak/kuşluk, kerahat, evvabin, gece yarısı ve teheccüd vakitleri ile isteğe bağlı hatırlatıcılar.",
            targetScreen = FeatureTourTargetScreen.DAY_TIMELINE,
            targetKey = "discover_card_day_timeline",
            coachMarkTitle = "Günün Zaman Çizelgesi",
            coachMarkMessage = "Günün tüm ara vakitlerini güneş yayı üzerinde inceleyin ve açıklamalarına dokunun."
        ),
        FeatureTourEntry(
            id = "wake_task_snooze_v114",
            versionCode = 114,
            title = "Uyandırma Görevi ve Erteleme",
            description = "Sabah alarmını kapatmadan önce isteğe bağlı matematik, sallama veya sıralama görevi, erteleme ve kademeli ses artışı.",
            targetScreen = FeatureTourTargetScreen.SETTINGS,
            targetKey = "settings_wake_task_section",
            coachMarkTitle = "Uyandırma Görevi",
            coachMarkMessage = "Ayarlar bölümünden sabah alarmı için görev ve erteleme tercihlerinizi belirleyebilirsiniz."
        ),
        FeatureTourEntry(
            id = "extra_cities_v114",
            versionCode = 114,
            title = "Başka Şehirler",
            description = "Ana şehrinizi bozmadan en fazla 5 ek şehrin 30 günlük Diyanet vakitlerini çevrimdışı takip edin.",
            targetScreen = FeatureTourTargetScreen.EXTRA_CITIES,
            targetKey = "discover_card_extra_cities",
            coachMarkTitle = "Başka Şehirler",
            coachMarkMessage = "Eklediğiniz şehirleri tek dokunuşla görüntüleyin veya onay vererek ana şehriniz yapın."
        ),
        FeatureTourEntry(
            id = "backup_restore_v114",
            versionCode = 114,
            title = "Yedekle ve Geri Yükle",
            description = "Namaz takibi, kaza, zikir, yer imleri, hatim planı, camiler ve ayarlarınızı tek bir JSON dosyasına yedekleyin.",
            targetScreen = FeatureTourTargetScreen.SETTINGS,
            targetKey = "settings_backup_section",
            coachMarkTitle = "Yedekleme",
            coachMarkMessage = "Ayarlar > Yedekleme üzerinden verilerinizi güvenle dışa aktarabilir veya geri yükleyebilirsiniz."
        ),
        // v114 — Yeni Özellik Paketi 3A
        FeatureTourEntry(
            id = "color_themes_v114",
            versionCode = 114,
            title = "Yeni Renk Temaları ve Tam Siyah (AMOLED)",
            description = "Altı özenle seçilmiş renk paleti ve OLED ekranlar için tam siyah koyu mod seçeneği eklendi.",
            targetScreen = FeatureTourTargetScreen.SETTINGS,
            targetKey = "settings_theme_colors_section",
            coachMarkTitle = "Renk Temaları",
            coachMarkMessage = "Ayarlar > Görünüm altından renk paletinizi ve AMOLED tam siyah modunu seçebilirsiniz."
        ),
        FeatureTourEntry(
            id = "today_summary_card_v114",
            versionCode = 114,
            title = "Bugün Özet Kartı ve Selamlama",
            description = "Ana ekranda günün saatine göre selamlama, hicri tarih ve isteğe bağlı 'Bugün' üç halkalı özet kartı.",
            targetScreen = FeatureTourTargetScreen.HOME,
            targetKey = ANCHOR_MORE_MENU,
            coachMarkTitle = "Bugün Özet Kartı",
            coachMarkMessage = "Sağ üstteki '...' > Kartları düzenle menüsünden isteğe bağlı 'Bugün' kartını açabilirsiniz."
        ),
        FeatureTourEntry(
            id = "badges_v114",
            versionCode = 114,
            title = "Rozetler",
            description = "Namaz serisi, hatim, Kur'an okuma, zikir, kaza ve Esmaül Hüsna kilometre taşlarını takip edin.",
            targetScreen = FeatureTourTargetScreen.BADGES,
            targetKey = "discover_card_badges",
            coachMarkTitle = "Rozetler",
            coachMarkMessage = "Mevcut verilerinizden kazandığınız rozetler otomatik değerlendirilir ve ilerlemeniz gösterilir."
        ),
        FeatureTourEntry(
            id = "weekly_summary_v114",
            versionCode = 114,
            title = "Haftalık Özet",
            description = "Son 7 günlük namaz, Kur'an ve zikir verilerinizi önceki haftayla karşılaştırın; dilerseniz Pazar akşamı özet alın.",
            targetScreen = FeatureTourTargetScreen.WEEKLY_SUMMARY,
            targetKey = "discover_card_weekly_summary",
            coachMarkTitle = "Haftalık Özet",
            coachMarkMessage = "Keşfet sekmesinden haftalık gelişiminizi görebilir ve Pazar akşamı bildirimini yönetebilirsiniz."
        ),
        // v115 — Hafızlık Kur'an'ı
        FeatureTourEntry(
            id = "hifz_colors_v115",
            versionCode = 115,
            title = "Hafızlık Kur'an'ı",
            description = "Mushaf sayfasında birbirine benzeyen (müşabih) ayetler renkli. Renkli yere dokunun, benzerlerini mushaftaki yeriyle görün.",
            targetScreen = FeatureTourTargetScreen.QURAN_HIFZ,
            targetKey = "quran_mode_hifz",
            coachMarkTitle = "Hafızlık Kur'an'ı",
            coachMarkMessage = "Kur'an ekranının üstünden Mushaf, Hafızlık ve Metin arasında geçebilirsiniz."
        ),
        // v116 — Hafızlık baskı düzeni
        FeatureTourEntry(
            id = "hifz_print_v116",
            versionCode = 116,
            title = "Hafızlık Sayfaları Yenilendi",
            description = "Aynı cüzdeki benzer ayetlerin yazısı artık renkli. Kenardaki sayılar benzerinin cüzün kaçıncı sayfasında olduğunu, alttaki satır sonraki sayfanın başını gösterir.",
            targetScreen = FeatureTourTargetScreen.QURAN_HIFZ,
            targetKey = "quran_mode_hifz",
            coachMarkTitle = "Hafızlık Sayfaları",
            coachMarkMessage = "22/7 gibi kırmızı sayılar cüzü ve cüzün sondan kaçıncı sayfası olduğunu gösterir."
        ),
        // v117 — Hafızlık sayfalarının kendi tasarımı
        FeatureTourEntry(
            id = "hifz_design_v117",
            versionCode = 117,
            title = "Hafızlık Sayfalarına Yeni Tasarım",
            description = "Yazı daha dolgun ve okunaklı. Lacivert-altın çerçeve, yıldız ayet gülleri, kenarda hizip ve secde işaretleri eklendi; benzer ayetlerde ayırt eden kelime de renklendi.",
            targetScreen = FeatureTourTargetScreen.QURAN_HIFZ,
            targetKey = "quran_mode_hifz",
            coachMarkTitle = "Hafızlık Sayfaları",
            coachMarkMessage = "Hizip ve secde yerlerini sayfanın dış kenarındaki etiketlerden görebilirsiniz."
        ),
        // v118 — Cami Modu evde sessize almasın
        FeatureTourEntry(
            id = "mosque_no_silence_v118",
            versionCode = 118,
            title = "Cami Modu Düzeltildi",
            description = "Camiye yakın evlerde telefon artık yanlışlıkla sessize alınmıyor. Sesi açtığınızda da yeniden kısılmıyor. İsterseniz evinizi tamamen hariç tutabilirsiniz.",
            targetScreen = FeatureTourTargetScreen.MOSQUE,
            targetKey = ANCHOR_MOSQUE_CARD,
            coachMarkTitle = "Cami Modu",
            coachMarkMessage = "Evdeyken Cami Modu ekranında \"Bulunduğum Yerde Sessize Alma\" düğmesine bir kez dokunun."
        ),
        // v119 — Sayfa tutulan yerden çevrilir
        FeatureTourEntry(
            id = "quran_corner_turn_v119",
            versionCode = 119,
            title = "Sayfa Tuttuğunuz Yerden Çevriliyor",
            description = "Alttan tutarsanız sayfa alt köşesinden, üstten tutarsanız üst köşesinden, ortadan tutarsanız düz çevrilir.",
            targetScreen = FeatureTourTargetScreen.QURAN_HIFZ,
            targetKey = "quran_mode_hifz",
            coachMarkTitle = "Sayfa Çevirme",
            coachMarkMessage = "Sayfanın alt veya üst köşesinden tutup sürükleyin; kâğıt parmağınızı izler."
        ),
        FeatureTourEntry(
            id = "widget_fit_v119",
            versionCode = 119,
            title = "Ana Ekran Kartları Sığıyor",
            description = "Kartlar artık verdiğiniz alana göre kendini ayarlıyor, hiçbir yazı kesilmiyor; kaybolan Yatsı vakti de geri geldi. Kart seçerken de gerçek görünümünü görüyorsunuz. Aşağıdan tek dokunuşla ekleyebilirsiniz.",
            targetScreen = FeatureTourTargetScreen.WIDGET_GUIDE,
            targetKey = "",
            coachMarkTitle = "Ana Ekran Kartları",
            coachMarkMessage = "Kartı büyütmek veya küçültmek için üzerine uzun basıp kenarından çekin."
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
