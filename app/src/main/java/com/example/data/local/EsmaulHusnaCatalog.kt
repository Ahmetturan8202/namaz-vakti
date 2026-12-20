package com.example.data.local

import java.time.LocalDate
import java.util.Locale

data class EsmaulHusnaItem(
    val number: Int,
    val arabic: String,
    val turkish: String,
    val meaning: String
)

/**
 * Sabit Esmaül Hüsna kataloğu (Allah'ın 99 güzel ismi).
 * Diyanet ve klasik kabul görmüş Türkçe okunuş ve kısa anlamlarıyla.
 */
object EsmaulHusnaCatalog {

    private val TR_LOCALE = Locale.forLanguageTag("tr")

    val allNames: List<EsmaulHusnaItem> = listOf(
        EsmaulHusnaItem(1, "اللَّهُ", "Allah", "Eşi benzeri olmayan, bütün kemâl sıfatları kendinde toplayan Zat"),
        EsmaulHusnaItem(2, "الرَّحْمَٰنُ", "Er-Rahmân", "Dünyada bütün varlıklara merhamet eden"),
        EsmaulHusnaItem(3, "الرَّحِيمُ", "Er-Rahîm", "Ahirette yalnızca müminlere rahmet eden"),
        EsmaulHusnaItem(4, "الْمَلِكُ", "El-Melik", "Bütün kâinatın mutlak sahibi ve hükümdarı"),
        EsmaulHusnaItem(5, "الْقُدُّوسُ", "El-Kuddûs", "Her türlü eksiklik ve kusurdan münezzeh olan"),
        EsmaulHusnaItem(6, "السَّلَامُ", "Es-Selâm", "Esenlik veren, kullarını selâmete çıkaran"),
        EsmaulHusnaItem(7, "الْمُؤْمِنُ", "El-Mü'min", "Gönüllerde iman ışığı yakan, güven ve emniyet veren"),
        EsmaulHusnaItem(8, "الْمُهَيْمِنُ", "El-Müheymin", "Her şeyi gözetip koruyan, denetimi altında tutan"),
        EsmaulHusnaItem(9, "الْعَزِيزُ", "El-Azîz", "Mutlak galip, yenilmez güç ve izzet sahibi"),
        EsmaulHusnaItem(10, "الْجَبَّارُ", "El-Cebbâr", "Dilediğini yaptıran, kırılanları onaran"),
        EsmaulHusnaItem(11, "الْمُتَكَبِّرُ", "El-Mütekebbir", "Büyüklükte eşi olmayan, yüceliğini her şeyde gösteren"),
        EsmaulHusnaItem(12, "الْخَالِقُ", "El-Hâlık", "Her şeyi yoktan yaratan ve takdir eden"),
        EsmaulHusnaItem(13, "الْبَارِئُ", "El-Bâri", "Varlıkları kusursuz ve birbiriyle uyumlu yaratan"),
        EsmaulHusnaItem(14, "الْمُصَوِّرُ", "El-Musavvir", "Her varlığa en güzel şekil ve sûreti veren"),
        EsmaulHusnaItem(15, "الْغَفَّارُ", "El-Gaffâr", "Günahları tekrar tekrar bağışlayan"),
        EsmaulHusnaItem(16, "الْقَهَّارُ", "El-Kahhâr", "Her şeye mutlak surette galip ve hâkim olan"),
        EsmaulHusnaItem(17, "الْوَهَّابُ", "El-Vehhâb", "Karşılıksız olarak bol bol lütuf ve nimet veren"),
        EsmaulHusnaItem(18, "الرَّزَّاقُ", "Er-Rezzâk", "Bütün canlıların rızkını veren"),
        EsmaulHusnaItem(19, "الْفَتَّاحُ", "El-Fettâh", "Her türlü hayır ve rahmet kapısını açan"),
        EsmaulHusnaItem(20, "الْعَلِيمُ", "El-Alîm", "Gizli ve açık her şeyi eksiksiz bilen"),
        EsmaulHusnaItem(21, "الْقَابِضُ", "El-Kâbıd", "Dilediğinin rızkını ve gönlünü daraltan"),
        EsmaulHusnaItem(22, "الْبَاسِطُ", "El-Bâsıt", "Dilediğinin rızkını genişleten, kalplere ferahlık veren"),
        EsmaulHusnaItem(23, "الْخَافِضُ", "El-Hâfıd", "Hak edenleri alçaltan"),
        EsmaulHusnaItem(24, "الرَّافِعُ", "Er-Râfi", "Dilediğini yücelten ve derecesini yükselten"),
        EsmaulHusnaItem(25, "الْمُعِزُّ", "El-Muizz", "İzzet ve şeref veren, aziz kılan"),
        EsmaulHusnaItem(26, "الْمُذِلُّ", "El-Müzill", "Zillete düşüren, hak edenleri aşağılayan"),
        EsmaulHusnaItem(27, "السَّمِيعُ", "Es-Semî", "Her şeyi, her duayı eksiksiz işiten"),
        EsmaulHusnaItem(28, "الْبَصِيرُ", "El-Basîr", "Her şeyi en ince ayrıntısına kadar gören"),
        EsmaulHusnaItem(29, "الْحَكَمُ", "El-Hakem", "Mutlak hüküm veren, hakkı yerine getiren"),
        EsmaulHusnaItem(30, "الْعَدْلُ", "El-Adl", "Sonsuz adalet sahibi, zulümden münezzeh olan"),
        EsmaulHusnaItem(31, "اللَّطِيفُ", "El-Latîf", "En ince işleri bilen, kullarına lütufkâr davranan"),
        EsmaulHusnaItem(32, "الْخَبِيرُ", "El-Habîr", "Her şeyin iç yüzünden ve hakikatinden haberdar olan"),
        EsmaulHusnaItem(33, "الْحَلِيمُ", "El-Halîm", "Ceza vermede acele etmeyen, yumuşak huylu olan"),
        EsmaulHusnaItem(34, "الْعَظِيمُ", "El-Azîm", "Büyüklüğü ve yüceliği kavranamayacak kadar ulu olan"),
        EsmaulHusnaItem(35, "الْغَفُورُ", "El-Gafûr", "Affı ve bağışlaması pek bol olan"),
        EsmaulHusnaItem(36, "الشَّكُورُ", "Eş-Şekûr", "Az amele çok sevap veren, şükre karşılık veren"),
        EsmaulHusnaItem(37, "الْعَلِيُّ", "El-Aliyy", "Yücelik ve mertebe bakımından en üstün olan"),
        EsmaulHusnaItem(38, "الْكَبِيرُ", "El-Kebîr", "Büyüklükte sınırsız ve eşsiz olan"),
        EsmaulHusnaItem(39, "الْحَفِيظُ", "El-Hafîz", "Her şeyi koruyup muhafaza eden"),
        EsmaulHusnaItem(40, "الْمُقِيتُ", "El-Mukît", "Bütün varlıkların gıdasını ve gücünü veren"),
        EsmaulHusnaItem(41, "الْحَسِيبُ", "El-Hasîb", "Kullarını hesaba çeken, herkese yeten"),
        EsmaulHusnaItem(42, "الْجَلِيلُ", "El-Celîl", "Celâl, azamet ve yücelik sahibi"),
        EsmaulHusnaItem(43, "الْكَرِيمُ", "El-Kerîm", "Cömertliği ve ikramı sınırsız olan"),
        EsmaulHusnaItem(44, "الرَّقِيبُ", "Er-Rakîb", "Her an her şeyi görüp gözeten"),
        EsmaulHusnaItem(45, "الْمُجِيبُ", "El-Mucîb", "Dualara ve isteklere karşılık veren"),
        EsmaulHusnaItem(46, "الْوَاسِعُ", "El-Vâsi", "İlmi, rahmeti ve kudreti her şeyi kuşatan"),
        EsmaulHusnaItem(47, "الْحَكِيمُ", "El-Hakîm", "Her işi hikmetli ve yerli yerinde olan"),
        EsmaulHusnaItem(48, "الْوَدُودُ", "El-Vedûd", "Kullarını çok seven ve sevilmeye en lâyık olan"),
        EsmaulHusnaItem(49, "الْمَجِيدُ", "El-Mecîd", "Şanı pek yüce, iyiliği ve keremi bol olan"),
        EsmaulHusnaItem(50, "الْبَاعِثُ", "El-Bâis", "Ölüleri dirilten ve peygamberler gönderen"),
        EsmaulHusnaItem(51, "الشَّهِيدُ", "Eş-Şehîd", "Her şeye hazır ve şahit olan"),
        EsmaulHusnaItem(52, "الْحَقُّ", "El-Hakk", "Varlığı hiç değişmeden daima sabit olan gerçek"),
        EsmaulHusnaItem(53, "الْوَكِيلُ", "El-Vekîl", "Kendisine güvenip dayananların işlerini en iyi yürüten"),
        EsmaulHusnaItem(54, "الْقَوِيُّ", "El-Kaviyy", "Sonsuz ve eksilmeyen güç sahibi"),
        EsmaulHusnaItem(55, "الْمَتِينُ", "El-Metîn", "Kudreti sarsılmayan, son derece sağlam olan"),
        EsmaulHusnaItem(56, "الْوَلِيُّ", "El-Veliyy", "Müminlerin dostu ve yardımcısı"),
        EsmaulHusnaItem(57, "الْحَمِيدُ", "El-Hamîd", "Her türlü hamd ve övgüye en lâyık olan"),
        EsmaulHusnaItem(58, "الْمُحْصِي", "El-Muhsî", "Her şeyin sayısını tek tek bilen"),
        EsmaulHusnaItem(59, "الْمُبْدِئُ", "El-Mübdi", "Yaratılmışları örneksiz ve ilk kez yaratan"),
        EsmaulHusnaItem(60, "الْمُعِيدُ", "El-Muîd", "Yaratılmışları ölümden sonra tekrar dirilten"),
        EsmaulHusnaItem(61, "الْمُحْيِي", "El-Muhyî", "Can veren, dirilten ve kalpleri ihya eden"),
        EsmaulHusnaItem(62, "الْمُمِيتُ", "El-Mümît", "Canlılara ölümü takdir eden"),
        EsmaulHusnaItem(63, "الْحَيُّ", "El-Hayy", "Ezeli ve ebedi hayat sahibi, diri olan"),
        EsmaulHusnaItem(64, "الْقَيُّومُ", "El-Kayyûm", "Kendi kendine var olan, her şeyi ayakta tutan"),
        EsmaulHusnaItem(65, "الْوَاجِدُ", "El-Vâcid", "Dilediğini her an bulan, hiçbir şeye muhtaç olmayan"),
        EsmaulHusnaItem(66, "الْمَاجِدُ", "El-Mâcid", "Kadir ve şanı pek büyük, keremi sonsuz olan"),
        EsmaulHusnaItem(67, "الْوَاحِدُ", "El-Vâhid", "Zatında, sıfatlarında ve fiillerinde tek olan"),
        EsmaulHusnaItem(68, "الصَّمَدُ", "Es-Samed", "Her şeyin kendisine muhtaç olduğu, kendisinin hiçbir şeye muhtaç olmadığı"),
        EsmaulHusnaItem(69, "الْقَادِرُ", "El-Kâdir", "Her şeye gücü yeten mutlak kudret sahibi"),
        EsmaulHusnaItem(70, "الْمُقْتَدِرُ", "El-Muktedir", "Kuvvet ve kudret sahipleri üzerinde dilediği gibi tasarruf eden"),
        EsmaulHusnaItem(71, "الْمُقَدِّمُ", "El-Mukaddim", "Dilediğini öne alan, yükselten"),
        EsmaulHusnaItem(72, "الْمُؤَخِّرُ", "El-Muahhir", "Dilediğini erteleyen ve geri bırakan"),
        EsmaulHusnaItem(73, "الْأَوَّلُ", "El-Evvel", "Başlangıcı olmayan ezeli varlık"),
        EsmaulHusnaItem(74, "الْآخِرُ", "El-Âhir", "Sonu olmayan ebedi varlık"),
        EsmaulHusnaItem(75, "الظَّاهِرُ", "Ez-Zâhir", "Varlığı delil ve eserleriyle apaçık olan"),
        EsmaulHusnaItem(76, "الْبَاطِنُ", "El-Bâtın", "Zatı akıllarla kavranamayan, her şeyin iç yüzünü bilen"),
        EsmaulHusnaItem(77, "الْوَالِي", "El-Vâlî", "Kâinatı tek başına idare eden ve yöneten"),
        EsmaulHusnaItem(78, "الْمُتَعَالِي", "El-Müteâlî", "Yüceliği her türlü tasavvurun üstünde olan"),
        EsmaulHusnaItem(79, "الْبَرُّ", "El-Berr", "İyiliği ve ihsanı bol, kullarına karşı pek şefkatli olan"),
        EsmaulHusnaItem(80, "التَّوَّابُ", "Et-Tevvâb", "Tövbeleri çokça kabul eden"),
        EsmaulHusnaItem(81, "الْمُنْتَقِمُ", "El-Müntakim", "Zalimlerden hakkı alan, adaletle cezalandıran"),
        EsmaulHusnaItem(82, "الْعَفُوُّ", "El-Afüvv", "Günahları tamamen silip bağışlayan"),
        EsmaulHusnaItem(83, "الرَّؤُوفُ", "Er-Raûf", "Sonsuz şefkat ve merhamet sahibi"),
        EsmaulHusnaItem(84, "مَالِكُ الْمُلْكِ", "Mâlikü'l-Mülk", "Bütün mülkün ve saltanatın gerçek sahibi"),
        EsmaulHusnaItem(85, "ذُو الْجَلَالِ وَالْإِكْرَامِ", "Zü'l-Celâli ve'l-İkrâm", "Hem büyüklük hem de ikram ve cömertlik sahibi"),
        EsmaulHusnaItem(86, "الْمُقْسِطُ", "El-Muksit", "Bütün işlerini denk, dengeli ve adaletle yapan"),
        EsmaulHusnaItem(87, "الْجَامِعُ", "El-Câmi", "İstediğini istediği yerde ve zamanda bir araya getiren"),
        EsmaulHusnaItem(88, "الْغَنِيُّ", "El-Ganiyy", "Her şeyden müstağni, mutlak zenginlik sahibi"),
        EsmaulHusnaItem(89, "الْمُغْنِي", "El-Muğnî", "Dilediğini zengin eden ve ihtiyaçtan kurtaran"),
        EsmaulHusnaItem(90, "الْمَانِعُ", "El-Mâni", "Dilediği şeye engel olan, kötülüklerden koruyan"),
        EsmaulHusnaItem(91, "الضَّارُّ", "Ed-Dârr", "Hikmeti gereği elem ve zarar verici şeyleri yaratan"),
        EsmaulHusnaItem(92, "النَّافِعُ", "En-Nâfi", "Fayda ve hayır veren şeyleri yaratan"),
        EsmaulHusnaItem(93, "النُّورُ", "En-Nûr", "Âlemleri aydınlatan, gönüllere hidayet nuru veren"),
        EsmaulHusnaItem(94, "الْهَادِي", "El-Hâdî", "Doğru yola ileten ve hidayet veren"),
        EsmaulHusnaItem(95, "الْبَدِيعُ", "El-Bedî", "Eşi benzeri olmayan şeyleri örneksiz yaratan"),
        EsmaulHusnaItem(96, "الْبَاقِي", "El-Bâkî", "Varlığının sonu olmayan, daima kalan"),
        EsmaulHusnaItem(97, "الْوَارِثُ", "El-Vâris", "Her şeyin gerçek ve ebedi mirasçısı"),
        EsmaulHusnaItem(98, "الرَّشِيدُ", "Er-Reşîd", "Bütün işleri en doğru ve isabetli şekilde yönlendiren"),
        EsmaulHusnaItem(99, "الصَّبُورُ", "Es-Sabûr", "Çok sabırlı olan, acele etmeden mühlet veren")
    )

    fun esmaForDate(date: LocalDate = LocalDate.now()): EsmaulHusnaItem {
        val index = Math.floorMod(date.toEpochDay().toInt(), allNames.size)
        return allNames[index]
    }

    fun filter(query: String): List<EsmaulHusnaItem> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return allNames
        val q = trimmed.lowercase(TR_LOCALE)
        return allNames.filter { item ->
            item.turkish.lowercase(TR_LOCALE).contains(q) ||
                item.meaning.lowercase(TR_LOCALE).contains(q) ||
                item.arabic.contains(trimmed) ||
                item.number.toString() == trimmed
        }
    }
}
