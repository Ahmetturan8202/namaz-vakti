package com.example.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class OverpassResponse(
    @param:Json(name = "elements") val elements: List<OverpassElement> = emptyList()
)

@JsonClass(generateAdapter = true)
data class OverpassElement(
    @param:Json(name = "type") val type: String? = null,
    @param:Json(name = "id") val id: Long? = null,
    @param:Json(name = "lat") val lat: Double? = null,
    @param:Json(name = "lon") val lon: Double? = null,
    @param:Json(name = "center") val center: OverpassCenter? = null,
    @param:Json(name = "tags") val tags: Map<String, String>? = null
)

@JsonClass(generateAdapter = true)
data class OverpassCenter(
    @param:Json(name = "lat") val lat: Double? = null,
    @param:Json(name = "lon") val lon: Double? = null
)

@JsonClass(generateAdapter = true)
data class NominatimPlace(
    @param:Json(name = "place_id") val placeId: Long? = null,
    @param:Json(name = "lat") val lat: String? = null,
    @param:Json(name = "lon") val lon: String? = null,
    @param:Json(name = "name") val name: String? = null,
    @param:Json(name = "display_name") val displayName: String? = null,
    @param:Json(name = "type") val type: String? = null,
    @param:Json(name = "address") val address: Map<String, String>? = null
)

data class MosqueSearchResult(
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val distanceMeters: Float? = null,
    val displaySubtitle: String = ""
)

interface OverpassApi {
    @GET("api/interpreter")
    suspend fun getNearby(
        @Query("data", encoded = false) data: String
    ): OverpassResponse
}

interface NominatimApi {
    @GET("search")
    suspend fun searchByName(
        @Query("q") query: String,
        @Query("format") format: String = "json",
        @Query("countrycodes") countryCodes: String = "tr",
        @Query("limit") limit: Int = 10,
        @Query("addressdetails") addressDetails: Int = 1
    ): List<NominatimPlace>

    @GET("search")
    suspend fun searchNearby(
        @Query("q") query: String = "cami",
        @Query("format") format: String = "json",
        @Query("countrycodes") countryCodes: String = "tr",
        @Query("limit") limit: Int = 20,
        @Query("viewbox") viewBox: String,
        @Query("bounded") bounded: Int = 1,
        @Query("addressdetails") addressDetails: Int = 1
    ): List<NominatimPlace>
}

object MosqueApiFactory {
    private val moshi: Moshi = Moshi.Builder()
        .add(KotlinJsonAdapterFactory())
        .build()

    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val request = chain.request().newBuilder()
                .header("User-Agent", "NamazVaktiMosqueFinder/1.0 (Android; SmartMosqueMode)")
                .header("Accept", "application/json")
                .build()
            chain.proceed(request)
        }
        .build()

    val overpassApi: OverpassApi = Retrofit.Builder()
        .baseUrl("https://overpass-api.de/")
        .client(okHttpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(OverpassApi::class.java)

    val nominatimApi: NominatimApi = Retrofit.Builder()
        .baseUrl("https://nominatim.openstreetmap.org/")
        .client(okHttpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(NominatimApi::class.java)
}
