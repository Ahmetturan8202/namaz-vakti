package com.example.data.local

import java.text.Normalizer
import java.util.Locale

data class DiyanetCityData(
    @Deprecated("Catalog IDs are not authoritative. Resolve IDs from Diyanet API.")
    val id: String = "",
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val districts: List<DiyanetDistrictData>
)

data class DiyanetDistrictData(
    @Deprecated("Catalog IDs are not authoritative. Resolve IDs from Diyanet API.")
    val id: String = "",
    val name: String,
    val latitude: Double,
    val longitude: Double
)

/**
 * Offline city/district name and coordinate catalog only.
 * Hardcoded IDs have been removed so fake/outdated IDs can never be used.
 * Always resolve official Diyanet IDs from `https://ezanvakti.emushaf.net/`
 * (`GET sehirler/2` -> `GET ilceler/{sehirId}`) using exact normalized matching.
 */
object DiyanetLocationCatalog {
    const val DEFAULT_FALLBACK_DIYANET_ID = "9541" // Official İSTANBUL center ID
    const val LEGACY_WRONG_ISTANBUL_ID = "9540"

    val CITIES: List<DiyanetCityData> = listOf(
        DiyanetCityData(name = "ADANA", latitude = 37.0000, longitude = 35.3213, districts = listOf(
            DiyanetDistrictData(name = "SEYHAN", latitude = 37.0000, longitude = 35.3213),
            DiyanetDistrictData(name = "ÇUKUROVA", latitude = 37.0500, longitude = 35.2900),
            DiyanetDistrictData(name = "YÜREĞİR", latitude = 36.9800, longitude = 35.3500),
            DiyanetDistrictData(name = "SARIÇAM", latitude = 37.0300, longitude = 35.3900),
            DiyanetDistrictData(name = "CEYHAN", latitude = 37.0247, longitude = 35.8175),
            DiyanetDistrictData(name = "KOZAN", latitude = 37.4553, longitude = 35.8158),
            DiyanetDistrictData(name = "ALADAĞ", latitude = 37.5486, longitude = 35.3956)
        )),
        DiyanetCityData(name = "ADIYAMAN", latitude = 37.7648, longitude = 38.2786, districts = listOf(
            DiyanetDistrictData(name = "MERKEZ", latitude = 37.7648, longitude = 38.2786),
            DiyanetDistrictData(name = "BESNİ", latitude = 37.6900, longitude = 37.8600),
            DiyanetDistrictData(name = "GÖLBAŞI", latitude = 37.7800, longitude = 37.6400),
            DiyanetDistrictData(name = "KAHTA", latitude = 37.7800, longitude = 38.6200)
        )),
        DiyanetCityData(name = "AFYONKARAHİSAR", latitude = 38.7507, longitude = 30.5567, districts = listOf(
            DiyanetDistrictData(name = "MERKEZ", latitude = 38.7507, longitude = 30.5567),
            DiyanetDistrictData(name = "DİNAR", latitude = 38.0650, longitude = 30.1656),
            DiyanetDistrictData(name = "BOLVADİN", latitude = 38.7114, longitude = 31.0486),
            DiyanetDistrictData(name = "SANDIKLI", latitude = 38.4650, longitude = 30.2700)
        )),
        DiyanetCityData(name = "AĞRI", latitude = 39.7191, longitude = 43.0503, districts = listOf(
            DiyanetDistrictData(name = "MERKEZ", latitude = 39.7191, longitude = 43.0503),
            DiyanetDistrictData(name = "DOĞUBAYAZIT", latitude = 39.5469, longitude = 44.0844),
            DiyanetDistrictData(name = "PATNOS", latitude = 39.2333, longitude = 42.8667)
        )),
        DiyanetCityData(name = "AKSARAY", latitude = 38.3687, longitude = 34.0370, districts = listOf(
            DiyanetDistrictData(name = "MERKEZ", latitude = 38.3687, longitude = 34.0370),
            DiyanetDistrictData(name = "ORTAKÖY", latitude = 38.7300, longitude = 34.0400)
        )),
        DiyanetCityData(name = "AMASYA", latitude = 40.6501, longitude = 35.8353, districts = listOf(
            DiyanetDistrictData(name = "MERKEZ", latitude = 40.6501, longitude = 35.8353),
            DiyanetDistrictData(name = "MERZİFON", latitude = 40.8736, longitude = 35.4611),
            DiyanetDistrictData(name = "SULUOVA", latitude = 40.8300, longitude = 35.6500)
        )),
        DiyanetCityData(name = "ANKARA", latitude = 39.9334, longitude = 32.8597, districts = listOf(
            DiyanetDistrictData(name = "ÇANKAYA", latitude = 39.9208, longitude = 32.8541),
            DiyanetDistrictData(name = "KEÇİÖREN", latitude = 39.9989, longitude = 32.8639),
            DiyanetDistrictData(name = "YENİMAHALLE", latitude = 39.9700, longitude = 32.7900),
            DiyanetDistrictData(name = "MAMAK", latitude = 39.9400, longitude = 32.9100),
            DiyanetDistrictData(name = "ALTINDAĞ", latitude = 39.9419, longitude = 32.8544),
            DiyanetDistrictData(name = "ETİMESGUT", latitude = 39.9500, longitude = 32.6800),
            DiyanetDistrictData(name = "SİNCAN", latitude = 39.9600, longitude = 32.5800),
            DiyanetDistrictData(name = "GÖLBAŞI", latitude = 39.7900, longitude = 32.8100),
            DiyanetDistrictData(name = "PURSAKLAR", latitude = 40.0300, longitude = 32.9000),
            DiyanetDistrictData(name = "POLATLI", latitude = 39.5800, longitude = 32.1400)
        )),
        DiyanetCityData(name = "ANTALYA", latitude = 36.8969, longitude = 30.7133, districts = listOf(
            DiyanetDistrictData(name = "MURATPAŞA", latitude = 36.8872, longitude = 30.7078),
            DiyanetDistrictData(name = "KEPEZ", latitude = 36.9300, longitude = 30.6800),
            DiyanetDistrictData(name = "KONYAALTI", latitude = 36.8700, longitude = 30.6300),
            DiyanetDistrictData(name = "ALANYA", latitude = 36.5438, longitude = 31.9998),
            DiyanetDistrictData(name = "MANAVGAT", latitude = 36.7867, longitude = 31.4428),
            DiyanetDistrictData(name = "SERİK", latitude = 36.9169, longitude = 31.0989),
            DiyanetDistrictData(name = "KAŞ", latitude = 36.2000, longitude = 29.6300),
            DiyanetDistrictData(name = "KEMER", latitude = 36.6000, longitude = 30.5600)
        )),
        DiyanetCityData(name = "BALIKESİR", latitude = 39.6484, longitude = 27.8826, districts = listOf(
            DiyanetDistrictData(name = "ALTIEYLÜL", latitude = 39.6300, longitude = 27.8800),
            DiyanetDistrictData(name = "KARESİ", latitude = 39.6600, longitude = 27.8900),
            DiyanetDistrictData(name = "BANDIRMA", latitude = 40.3522, longitude = 27.9772),
            DiyanetDistrictData(name = "EDREMİT", latitude = 39.5961, longitude = 27.0244),
            DiyanetDistrictData(name = "AYVALIK", latitude = 39.3194, longitude = 26.6953)
        )),
        DiyanetCityData(name = "BURSA", latitude = 40.1885, longitude = 29.0610, districts = listOf(
            DiyanetDistrictData(name = "OSMANGAZİ", latitude = 40.1885, longitude = 29.0610),
            DiyanetDistrictData(name = "NİLÜFER", latitude = 40.2100, longitude = 28.9800),
            DiyanetDistrictData(name = "YILDIRIM", latitude = 40.1800, longitude = 29.1100),
            DiyanetDistrictData(name = "İNEGÖL", latitude = 40.0781, longitude = 29.5133),
            DiyanetDistrictData(name = "GEMLİK", latitude = 40.4319, longitude = 29.1603),
            DiyanetDistrictData(name = "MUDANYA", latitude = 40.3756, longitude = 28.8828),
            DiyanetDistrictData(name = "GÜRSU", latitude = 40.2200, longitude = 29.1900)
        )),
        DiyanetCityData(name = "DENİZLİ", latitude = 37.7765, longitude = 29.0864, districts = listOf(
            DiyanetDistrictData(name = "PAMUKKALE", latitude = 37.7800, longitude = 29.0900),
            DiyanetDistrictData(name = "MERKEZEFENDİ", latitude = 37.7700, longitude = 29.0600),
            DiyanetDistrictData(name = "ÇİVRİL", latitude = 38.3000, longitude = 29.7400)
        )),
        DiyanetCityData(name = "DİYARBAKIR", latitude = 37.9144, longitude = 40.2306, districts = listOf(
            DiyanetDistrictData(name = "KAYAPINAR", latitude = 37.9400, longitude = 40.1700),
            DiyanetDistrictData(name = "BAĞLAR", latitude = 37.9100, longitude = 40.1900),
            DiyanetDistrictData(name = "SUR", latitude = 37.9100, longitude = 40.2400),
            DiyanetDistrictData(name = "YENİŞEHİR", latitude = 37.9300, longitude = 40.2200),
            DiyanetDistrictData(name = "ERGANİ", latitude = 38.2700, longitude = 39.7600),
            DiyanetDistrictData(name = "BİSMİL", latitude = 37.8400, longitude = 40.6700)
        )),
        DiyanetCityData(name = "EDİRNE", latitude = 41.6764, longitude = 26.5603, districts = listOf(
            DiyanetDistrictData(name = "MERKEZ", latitude = 41.6764, longitude = 26.5603),
            DiyanetDistrictData(name = "KEŞAN", latitude = 40.8500, longitude = 26.6300),
            DiyanetDistrictData(name = "UZUNKÖPRÜ", latitude = 41.2700, longitude = 26.6800)
        )),
        DiyanetCityData(name = "ESKİŞEHİR", latitude = 39.7667, longitude = 30.5256, districts = listOf(
            DiyanetDistrictData(name = "TEPEBAŞI", latitude = 39.7800, longitude = 30.5100),
            DiyanetDistrictData(name = "ODUNPAZARI", latitude = 39.7600, longitude = 30.5300),
            DiyanetDistrictData(name = "SİVRİHİSAR", latitude = 39.4500, longitude = 31.5300)
        )),
        DiyanetCityData(name = "GAZİANTEP", latitude = 37.0662, longitude = 37.3833, districts = listOf(
            DiyanetDistrictData(name = "ŞAHİNBEY", latitude = 37.0400, longitude = 37.3700),
            DiyanetDistrictData(name = "ŞEHİTKAMİL", latitude = 37.0900, longitude = 37.3900),
            DiyanetDistrictData(name = "NİZİP", latitude = 37.0100, longitude = 37.7900),
            DiyanetDistrictData(name = "İSLAHİYE", latitude = 37.0300, longitude = 36.6300)
        )),
        DiyanetCityData(name = "HATAY", latitude = 36.2023, longitude = 36.1613, districts = listOf(
            DiyanetDistrictData(name = "ANTAKYA", latitude = 36.2023, longitude = 36.1613),
            DiyanetDistrictData(name = "İSKENDERUN", latitude = 36.5872, longitude = 36.1733),
            DiyanetDistrictData(name = "DEFNE", latitude = 36.1600, longitude = 36.1300),
            DiyanetDistrictData(name = "DÖRTYOL", latitude = 36.8500, longitude = 36.2200),
            DiyanetDistrictData(name = "KIRIKHAN", latitude = 36.5000, longitude = 36.3600)
        )),
        DiyanetCityData(name = "İSTANBUL", latitude = 41.0082, longitude = 28.9784, districts = listOf(
            DiyanetDistrictData(name = "İSTANBUL", latitude = 41.0082, longitude = 28.9784),
            DiyanetDistrictData(name = "FATİH", latitude = 41.0186, longitude = 28.9497),
            DiyanetDistrictData(name = "BAĞCILAR", latitude = 41.0333, longitude = 28.8500),
            DiyanetDistrictData(name = "KADIKÖY", latitude = 40.9922, longitude = 29.0278),
            DiyanetDistrictData(name = "ÜSKÜDAR", latitude = 41.0267, longitude = 29.0156),
            DiyanetDistrictData(name = "BEŞİKTAŞ", latitude = 41.0428, longitude = 29.0075),
            DiyanetDistrictData(name = "KARTAL", latitude = 40.8900, longitude = 29.1900),
            DiyanetDistrictData(name = "KÜÇÜKÇEKMECE", latitude = 40.9900, longitude = 28.7700),
            DiyanetDistrictData(name = "MALTEPE", latitude = 40.9200, longitude = 29.1300),
            DiyanetDistrictData(name = "PENDİK", latitude = 40.8800, longitude = 29.2300),
            DiyanetDistrictData(name = "SARIYER", latitude = 41.1700, longitude = 29.0500),
            DiyanetDistrictData(name = "SİLİVRİ", latitude = 41.0700, longitude = 28.2500),
            DiyanetDistrictData(name = "ŞİŞLİ", latitude = 41.0600, longitude = 28.9900),
            DiyanetDistrictData(name = "ÜMRANİYE", latitude = 41.0300, longitude = 29.0900),
            DiyanetDistrictData(name = "ZEYTİNBURNU", latitude = 40.9900, longitude = 28.9000),
            DiyanetDistrictData(name = "AVCILAR", latitude = 40.9800, longitude = 28.7200),
            DiyanetDistrictData(name = "BAŞAKŞEHİR", latitude = 41.0900, longitude = 28.8000),
            DiyanetDistrictData(name = "BEYLİKDÜZÜ", latitude = 40.9900, longitude = 28.6400),
            DiyanetDistrictData(name = "BÜYÜKÇEKMECE", latitude = 41.0200, longitude = 28.5800),
            DiyanetDistrictData(name = "ÇEKMEKÖY", latitude = 41.0400, longitude = 29.1800),
            DiyanetDistrictData(name = "ARNAVUTKÖY", latitude = 41.1800, longitude = 28.7400),
            DiyanetDistrictData(name = "ATAŞEHİR", latitude = 40.9800, longitude = 29.1100),
            DiyanetDistrictData(name = "BAKIRKÖY", latitude = 40.9800, longitude = 28.8700),
            DiyanetDistrictData(name = "BEYOĞLU", latitude = 41.0300, longitude = 28.9800),
            DiyanetDistrictData(name = "ESENLER", latitude = 41.0400, longitude = 28.8800),
            DiyanetDistrictData(name = "ESENYURT", latitude = 41.0300, longitude = 28.6700),
            DiyanetDistrictData(name = "EYÜPSULTAN", latitude = 41.0500, longitude = 28.9300),
            DiyanetDistrictData(name = "GAZİOSMANPAŞA", latitude = 41.0600, longitude = 28.9100),
            DiyanetDistrictData(name = "GÜNGÖREN", latitude = 41.0200, longitude = 28.8700),
            DiyanetDistrictData(name = "KAĞITHANE", latitude = 41.0800, longitude = 28.9700),
            DiyanetDistrictData(name = "SANCAKTEPE", latitude = 41.0000, longitude = 29.2300),
            DiyanetDistrictData(name = "SULTANBEYLİ", latitude = 40.9600, longitude = 29.2700),
            DiyanetDistrictData(name = "SULTANGAZİ", latitude = 41.1000, longitude = 28.8700),
            DiyanetDistrictData(name = "TUZLA", latitude = 40.8200, longitude = 29.3000)
        )),
        DiyanetCityData(name = "İZMİR", latitude = 38.4192, longitude = 27.1287, districts = listOf(
            DiyanetDistrictData(name = "KONAK", latitude = 38.4192, longitude = 27.1287),
            DiyanetDistrictData(name = "BORNOVA", latitude = 38.4656, longitude = 27.2178),
            DiyanetDistrictData(name = "KARŞIYAKA", latitude = 38.4550, longitude = 27.1100),
            DiyanetDistrictData(name = "BUCA", latitude = 38.3800, longitude = 27.1700),
            DiyanetDistrictData(name = "BAYRAKLI", latitude = 38.4600, longitude = 27.1700),
            DiyanetDistrictData(name = "ÇİĞLİ", latitude = 38.5000, longitude = 27.0600),
            DiyanetDistrictData(name = "GAZİEMİR", latitude = 38.3200, longitude = 27.1300),
            DiyanetDistrictData(name = "KARABAĞLAR", latitude = 38.3800, longitude = 27.1100),
            DiyanetDistrictData(name = "ALİAĞA", latitude = 38.8000, longitude = 26.9700),
            DiyanetDistrictData(name = "TORBALI", latitude = 38.1500, longitude = 27.3600),
            DiyanetDistrictData(name = "MENEMEN", latitude = 38.6000, longitude = 27.0600),
            DiyanetDistrictData(name = "ÇEŞME", latitude = 38.3200, longitude = 26.3000)
        )),
        DiyanetCityData(name = "KAHRAMANMARAŞ", latitude = 37.5858, longitude = 36.9371, districts = listOf(
            DiyanetDistrictData(name = "ONİKİŞUBAT", latitude = 37.5900, longitude = 36.9100),
            DiyanetDistrictData(name = "DULKADİROĞLU", latitude = 37.5800, longitude = 36.9500),
            DiyanetDistrictData(name = "ELBİSTAN", latitude = 38.2000, longitude = 37.1900),
            DiyanetDistrictData(name = "AFŞİN", latitude = 38.2500, longitude = 36.9100)
        )),
        DiyanetCityData(name = "KAYSERİ", latitude = 38.7312, longitude = 35.4787, districts = listOf(
            DiyanetDistrictData(name = "MELİKGAZİ", latitude = 38.7200, longitude = 35.5000),
            DiyanetDistrictData(name = "KOCASİNAN", latitude = 38.7400, longitude = 35.4600),
            DiyanetDistrictData(name = "TALAS", latitude = 38.6900, longitude = 35.5500),
            DiyanetDistrictData(name = "DEVELİ", latitude = 38.3900, longitude = 35.4900)
        )),
        DiyanetCityData(name = "KOCAELİ", latitude = 40.8533, longitude = 29.8815, districts = listOf(
            DiyanetDistrictData(name = "İZMİT", latitude = 40.7654, longitude = 29.9408),
            DiyanetDistrictData(name = "GEBZE", latitude = 40.8028, longitude = 29.4306),
            DiyanetDistrictData(name = "DARICA", latitude = 40.7700, longitude = 29.4000),
            DiyanetDistrictData(name = "GÖLCÜK", latitude = 40.7100, longitude = 29.8300),
            DiyanetDistrictData(name = "KÖRFEZ", latitude = 40.7800, longitude = 29.7400),
            DiyanetDistrictData(name = "KARTEPE", latitude = 40.7300, longitude = 30.0200)
        )),
        DiyanetCityData(name = "KONYA", latitude = 37.8667, longitude = 32.4833, districts = listOf(
            DiyanetDistrictData(name = "SELÇUKLU", latitude = 37.8900, longitude = 32.4900),
            DiyanetDistrictData(name = "MERAM", latitude = 37.8400, longitude = 32.4500),
            DiyanetDistrictData(name = "KARATAY", latitude = 37.8700, longitude = 32.5200),
            DiyanetDistrictData(name = "EREĞLİ", latitude = 37.5100, longitude = 34.0500),
            DiyanetDistrictData(name = "AKŞEHİR", latitude = 38.3600, longitude = 31.4200),
            DiyanetDistrictData(name = "BEYŞEHİR", latitude = 37.6800, longitude = 31.7200)
        )),
        DiyanetCityData(name = "MALATYA", latitude = 38.3552, longitude = 38.3095, districts = listOf(
            DiyanetDistrictData(name = "BATTALGAZİ", latitude = 38.3600, longitude = 38.3600),
            DiyanetDistrictData(name = "YEŞİLYURT", latitude = 38.3000, longitude = 38.2500)
        )),
        DiyanetCityData(name = "MANİSA", latitude = 38.6191, longitude = 27.4289, districts = listOf(
            DiyanetDistrictData(name = "YUNUSEMRE", latitude = 38.6200, longitude = 27.4100),
            DiyanetDistrictData(name = "ŞEHZADELER", latitude = 38.6100, longitude = 27.4400),
            DiyanetDistrictData(name = "AKHİSAR", latitude = 38.9200, longitude = 27.8400),
            DiyanetDistrictData(name = "TURGUTLU", latitude = 38.5000, longitude = 27.7000),
            DiyanetDistrictData(name = "SALİHLİ", latitude = 38.4800, longitude = 28.1400)
        )),
        DiyanetCityData(name = "MARDİN", latitude = 37.3212, longitude = 40.7245, districts = listOf(
            DiyanetDistrictData(name = "ARTUKLU", latitude = 37.3212, longitude = 40.7245),
            DiyanetDistrictData(name = "KIZILTEPE", latitude = 37.1900, longitude = 40.5900),
            DiyanetDistrictData(name = "MİDYAT", latitude = 37.4200, longitude = 41.3400),
            DiyanetDistrictData(name = "NUSAYBİN", latitude = 37.0700, longitude = 41.2100)
        )),
        DiyanetCityData(name = "MERSİN", latitude = 36.8000, longitude = 34.6333, districts = listOf(
            DiyanetDistrictData(name = "AKDENİZ", latitude = 36.8100, longitude = 34.6400),
            DiyanetDistrictData(name = "YENİŞEHİR", latitude = 36.7900, longitude = 34.5800),
            DiyanetDistrictData(name = "MEZİTLİ", latitude = 36.7500, longitude = 34.5300),
            DiyanetDistrictData(name = "TOROSLAR", latitude = 36.8300, longitude = 34.6000),
            DiyanetDistrictData(name = "TARSUS", latitude = 36.9200, longitude = 34.9000),
            DiyanetDistrictData(name = "ERDEMLİ", latitude = 36.6000, longitude = 34.3100)
        )),
        DiyanetCityData(name = "MUĞLA", latitude = 37.2153, longitude = 28.3636, districts = listOf(
            DiyanetDistrictData(name = "MENTEŞE", latitude = 37.2153, longitude = 28.3636),
            DiyanetDistrictData(name = "BODRUM", latitude = 37.0383, longitude = 27.4292),
            DiyanetDistrictData(name = "FETHİYE", latitude = 36.6214, longitude = 29.1164),
            DiyanetDistrictData(name = "MARMARİS", latitude = 36.8550, longitude = 28.2742),
            DiyanetDistrictData(name = "MİLAS", latitude = 37.3167, longitude = 27.7833)
        )),
        DiyanetCityData(name = "SAKARYA", latitude = 40.7569, longitude = 30.3783, districts = listOf(
            DiyanetDistrictData(name = "ADAPAZARI", latitude = 40.7800, longitude = 30.4000),
            DiyanetDistrictData(name = "SERDİVAN", latitude = 40.7600, longitude = 30.3600),
            DiyanetDistrictData(name = "ERENLER", latitude = 40.7500, longitude = 30.4200),
            DiyanetDistrictData(name = "ARİFİYE", latitude = 40.7100, longitude = 30.3600),
            DiyanetDistrictData(name = "AKYAZI", latitude = 40.6800, longitude = 30.6200),
            DiyanetDistrictData(name = "HENDEK", latitude = 40.8000, longitude = 30.7500)
        )),
        DiyanetCityData(name = "SAMSUN", latitude = 41.2928, longitude = 36.3313, districts = listOf(
            DiyanetDistrictData(name = "İLKADIM", latitude = 41.2800, longitude = 36.3300),
            DiyanetDistrictData(name = "ATAKUM", latitude = 41.3200, longitude = 36.2700),
            DiyanetDistrictData(name = "CANİK", latitude = 41.2700, longitude = 36.3500),
            DiyanetDistrictData(name = "BAFRA", latitude = 41.5700, longitude = 35.9100),
            DiyanetDistrictData(name = "ÇARŞAMBA", latitude = 41.2000, longitude = 36.7200)
        )),
        DiyanetCityData(name = "ŞANLIURFA", latitude = 37.1591, longitude = 38.7969, districts = listOf(
            DiyanetDistrictData(name = "HALİLİYE", latitude = 37.1600, longitude = 38.8100),
            DiyanetDistrictData(name = "EYYÜBİYE", latitude = 37.1400, longitude = 38.7800),
            DiyanetDistrictData(name = "KARAKÖPRÜ", latitude = 37.2000, longitude = 38.7900),
            DiyanetDistrictData(name = "SİVEREK", latitude = 37.7500, longitude = 39.3200),
            DiyanetDistrictData(name = "VİRANŞEHİR", latitude = 37.2300, longitude = 39.7600)
        )),
        DiyanetCityData(name = "SİVAS", latitude = 39.7477, longitude = 37.0179, districts = listOf(
            DiyanetDistrictData(name = "MERKEZ", latitude = 39.7477, longitude = 37.0179),
            DiyanetDistrictData(name = "ŞARKIŞLA", latitude = 39.3500, longitude = 36.4100)
        )),
        DiyanetCityData(name = "TEKİRDAĞ", latitude = 40.9833, longitude = 27.5167, districts = listOf(
            DiyanetDistrictData(name = "SÜLEYMANPAŞA", latitude = 40.9800, longitude = 27.5100),
            DiyanetDistrictData(name = "ÇORLU", latitude = 41.1600, longitude = 27.8000),
            DiyanetDistrictData(name = "ÇERKEZKÖY", latitude = 41.2900, longitude = 28.0000)
        )),
        DiyanetCityData(name = "TRABZON", latitude = 41.0027, longitude = 39.7168, districts = listOf(
            DiyanetDistrictData(name = "ORTAHİSAR", latitude = 41.0027, longitude = 39.7168),
            DiyanetDistrictData(name = "AKÇAABAT", latitude = 41.0200, longitude = 39.5700),
            DiyanetDistrictData(name = "YOMRA", latitude = 40.9600, longitude = 39.8500),
            DiyanetDistrictData(name = "OF", latitude = 40.9400, longitude = 40.2600)
        )),
        DiyanetCityData(name = "VAN", latitude = 38.4891, longitude = 43.4089, districts = listOf(
            DiyanetDistrictData(name = "İPEKYOLU", latitude = 38.5000, longitude = 43.3900),
            DiyanetDistrictData(name = "TUŞBA", latitude = 38.5300, longitude = 43.3700),
            DiyanetDistrictData(name = "EDREMİT", latitude = 38.4200, longitude = 43.2600),
            DiyanetDistrictData(name = "ERCİŞ", latitude = 39.0300, longitude = 43.3600)
        ))
    )

    fun findCityByName(name: String): DiyanetCityData? {
        val normalized = normalizeName(name)
        if (normalized.isEmpty()) return null
        return CITIES.firstOrNull { normalizeName(it.name) == normalized }
    }

    /**
     * Exact normalized match for offline coordinates only (never returns an authoritative ID
     * and never falls back to districts.firstOrNull()).
     * If the district is absent, falls back only to the center entry whose name equals the city name.
     */
    fun findDistrictByName(cityName: String, districtName: String): DiyanetDistrictData? {
        val city = findCityByName(cityName) ?: return null
        val normalizedCity = normalizeName(city.name)
        val normalizedDistrict = normalizeName(districtName)
        if (normalizedDistrict.isNotEmpty()) {
            val exact = city.districts.firstOrNull { normalizeName(it.name) == normalizedDistrict }
            if (exact != null) return exact
        }
        return city.districts.firstOrNull { normalizeName(it.name) == normalizedCity }
    }

    /**
     * Normalizes Turkish characters, diacritics, casing, spaces, dots, and punctuation
     * so city/district comparisons can use strict equality (==) across any device locale.
     */
    fun normalizeName(s: String): String {
        if (s.isBlank()) return ""
        val mapped = s
            .replace('İ', 'I')
            .replace('ı', 'I')
            .replace('i', 'I')
            .replace('Ş', 'S')
            .replace('ş', 'S')
            .replace('Ğ', 'G')
            .replace('ğ', 'G')
            .replace('Ü', 'U')
            .replace('ü', 'U')
            .replace('Ö', 'O')
            .replace('ö', 'O')
            .replace('Ç', 'C')
            .replace('ç', 'C')
        val ascii = Normalizer.normalize(mapped, Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        return ascii
            .uppercase(Locale.US)
            .replace(Regex("[\\s.\\-_/]+"), "")
            .replace(Regex("[^A-Z0-9]"), "")
    }
}
