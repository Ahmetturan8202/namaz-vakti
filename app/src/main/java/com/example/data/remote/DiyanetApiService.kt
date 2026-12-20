package com.example.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class DiyanetSehir(
    @param:Json(name = "SehirAdi") val sehirAdi: String,
    @param:Json(name = "SehirAdiEn") val sehirAdiEn: String? = null,
    @param:Json(name = "SehirID") val sehirID: String
)

@JsonClass(generateAdapter = true)
data class DiyanetIlce(
    @param:Json(name = "IlceAdi") val ilceAdi: String,
    @param:Json(name = "IlceAdiEn") val ilceAdiEn: String? = null,
    @param:Json(name = "IlceID") val ilceID: String
)

@JsonClass(generateAdapter = true)
data class DiyanetVakit(
    @param:Json(name = "Aksam") val aksam: String? = null,
    @param:Json(name = "Gunes") val gunes: String? = null,
    @param:Json(name = "Ikindi") val ikindi: String? = null,
    @param:Json(name = "Imsak") val imsak: String? = null,
    @param:Json(name = "Ogle") val ogle: String? = null,
    @param:Json(name = "Yatsi") val yatsi: String? = null,
    @param:Json(name = "MiladiTarihKisa") val miladiTarihKisa: String? = null,
    @param:Json(name = "MiladiTarihKisaIso8601") val miladiTarihKisaIso8601: String? = null,
    @param:Json(name = "MiladiTarihUzun") val miladiTarihUzun: String? = null,
    @param:Json(name = "MiladiTarihUzunIso8601") val miladiTarihUzunIso8601: String? = null,
    @param:Json(name = "HicriTarihKisa") val hicriTarihKisa: String? = null,
    @param:Json(name = "HicriTarihUzun") val hicriTarihUzun: String? = null,
    @param:Json(name = "KibleSaati") val kibleSaati: String? = null,
    @param:Json(name = "GunesDogus") val gunesDogus: String? = null,
    @param:Json(name = "GunesBatis") val gunesBatis: String? = null
)

interface DiyanetApiService {
    @GET("sehirler/2")
    suspend fun getCities(): List<DiyanetSehir>

    @GET("ilceler/{sehirId}")
    suspend fun getDistricts(@Path("sehirId") sehirId: String): List<DiyanetIlce>

    @GET("vakitler/{ilceId}")
    suspend fun getPrayerTimesByDistrictId(@Path("ilceId") ilceId: String): List<DiyanetVakit>

    companion object {
        // Open-source Diyanet API endpoint (Successor to ezanvakti.herokuapp.com)
        const val BASE_URL = "https://ezanvakti.emushaf.net/"

        fun create(): DiyanetApiService {
            val moshi = Moshi.Builder()
                .add(KotlinJsonAdapterFactory())
                .build()

            val client = OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .addInterceptor { chain ->
                    val request = chain.request().newBuilder()
                        .header("User-Agent", "NamazVaktiApp/1.0 (Android; DiyanetSync)")
                        .header("Accept", "application/json")
                        .build()
                    chain.proceed(request)
                }
                .build()

            return Retrofit.Builder()
                .baseUrl(BASE_URL)
                .client(client)
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build()
                .create(DiyanetApiService::class.java)
        }
    }
}
