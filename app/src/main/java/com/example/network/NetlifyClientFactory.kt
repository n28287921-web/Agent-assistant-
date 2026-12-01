package com.example.network

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.net.InetAddress
import java.util.concurrent.TimeUnit

object NetlifyClientFactory {

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    fun validateHttpsBaseUrl(rawUrl: String): Result<String> {
        val trimmed = rawUrl.trim().trimEnd('/')
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Enter your Netlify HTTPS URL (e.g. https://your-agent.netlify.app)."))
        }
        val parsed = trimmed.toHttpUrlOrNull()
            ?: return Result.failure(IllegalArgumentException("Invalid URL format."))
        if (!parsed.scheme.equals("https", ignoreCase = true)) {
            return Result.failure(IllegalArgumentException("Only secure https:// URLs are permitted."))
        }
        val host = parsed.host.lowercase()
        if (host == "localhost" || host == "127.0.0.1" || host == "::1" || host.endsWith(".local")) {
            return Result.failure(IllegalArgumentException("Localhost/private hosts are blocked for security."))
        }
        val ipCheck = runCatching { InetAddress.getByName(host) }.getOrNull()
        if (ipCheck != null && (ipCheck.isLoopbackAddress || ipCheck.isSiteLocalAddress || ipCheck.isLinkLocalAddress)) {
            return Result.failure(IllegalArgumentException("Private or link-local IP addresses are blocked."))
        }
        return Result.success("$trimmed/")
    }

    fun create(baseUrl: String, bearerToken: String, deviceId: String): NetlifyApiService {
        val safeBase = validateHttpsBaseUrl(baseUrl).getOrThrow()

        val client = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val builder = chain.request().newBuilder()
                    .header("Accept", "application/json")
                    .header("X-Agent-Device-Id", deviceId)
                if (bearerToken.isNotBlank()) {
                    builder.header("Authorization", "Bearer $bearerToken")
                }
                chain.proceed(builder.build())
            }
            .build()

        return Retrofit.Builder()
            .baseUrl(safeBase)
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(NetlifyApiService::class.java)
    }
}
