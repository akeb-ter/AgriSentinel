package com.agrisentinel.mobile.network

import android.content.Context
import android.content.SharedPreferences
import com.agrisentinel.mobile.data.OfflineAdvisorCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.*
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

class PersistentCookieJar(context: Context) : CookieJar {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("agrisentinel_cookies", Context.MODE_PRIVATE)
    private val cookieStore = mutableMapOf<String, List<Cookie>>()

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        cookieStore[url.host] = cookies
        // Backend edge/web_app.py sets cookie name "user_id" on /login
        cookies.find { it.name == "user_id" && it.value.isNotBlank() }?.let {
            prefs.edit().putString("session_cookie", "${it.name}=${it.value}").apply()
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val memCookies = cookieStore[url.host]
        if (!memCookies.isNullOrEmpty()) return memCookies

        val saved = prefs.getString("session_cookie", null) ?: return emptyList()
        val parts = saved.split("=", limit = 2)
        if (parts.size == 2) {
            val cookie = Cookie.Builder()
                .hostOnlyDomain(url.host)
                .name(parts[0])
                .value(parts[1])
                .path("/")
                .build()
            return listOf(cookie)
        }
        return emptyList()
    }

    fun getRawSessionCookie(): String? = prefs.getString("session_cookie", null)

    fun hasCachedAccount(): Boolean = prefs.getBoolean("has_logged_in_before", false)

    fun markLoggedInAccount(account: String) {
        prefs.edit()
            .putBoolean("has_logged_in_before", true)
            .putString("last_account", account)
            .apply()
    }

    fun getLastAccount(): String = prefs.getString("last_account", "") ?: ""

    fun clear() {
        cookieStore.clear()
        prefs.edit().remove("session_cookie").apply()
    }
}

sealed class AuthResult {
    data object Success : AuthResult()
    data class Error(val message: String) : AuthResult()
}

object ProbeClient {
    const val DEFAULT_MDNS_URL = "http://agrisentinel.local:8000"
    const val HOTSPOT_AP_URL = "http://10.42.0.1:8000"

    private var currentBaseUrl: String = DEFAULT_MDNS_URL
    lateinit var cookieJar: PersistentCookieJar
    lateinit var okHttpClient: OkHttpClient
    lateinit var noRedirectClient: OkHttpClient
    lateinit var api: AgriSentinelApi
    lateinit var authApi: AgriSentinelApi
    lateinit var offlineCache: OfflineAdvisorCache

    fun init(context: Context) {
        val prefs = context.getSharedPreferences("agrisentinel_prefs", Context.MODE_PRIVATE)
        currentBaseUrl = prefs.getString("base_url", DEFAULT_MDNS_URL) ?: DEFAULT_MDNS_URL
        cookieJar = PersistentCookieJar(context)
        offlineCache = OfflineAdvisorCache(context)
        rebuildClient(currentBaseUrl)
    }

    fun setBaseUrl(context: Context, newUrl: String) {
        val formatted = normalizeBaseUrl(newUrl)
        currentBaseUrl = formatted
        context.getSharedPreferences("agrisentinel_prefs", Context.MODE_PRIVATE)
            .edit().putString("base_url", formatted).apply()
        rebuildClient(formatted)
    }

    fun normalizeBaseUrl(rawUrl: String): String {
        val clean = rawUrl.trim().removeSuffix("/")
        val withScheme = if (clean.startsWith("http://") || clean.startsWith("https://")) clean else "http://$clean"
        return withScheme
    }

    fun getBaseUrl(): String = currentBaseUrl

    fun resolveMediaUrl(relativePath: String?): String {
        if (relativePath.isNullOrBlank()) return ""
        if (relativePath.startsWith("http://") || relativePath.startsWith("https://")) return relativePath
        val path = if (relativePath.startsWith("/")) relativePath else "/$relativePath"
        return "$currentBaseUrl$path"
    }

    fun rebuildClient(baseUrl: String) {
        currentBaseUrl = normalizeBaseUrl(baseUrl)
        okHttpClient = OkHttpClient.Builder()
            .cookieJar(cookieJar)
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()

        noRedirectClient = OkHttpClient.Builder()
            .cookieJar(cookieJar)
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .followRedirects(false)
            .build()

        api = Retrofit.Builder()
            .baseUrl("$currentBaseUrl/")
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(AgriSentinelApi::class.java)

        authApi = Retrofit.Builder()
            .baseUrl("$currentBaseUrl/")
            .client(noRedirectClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(AgriSentinelApi::class.java)
    }

    /**
     * Authenticates against POST /login (account + password) without following redirects,
     * verifying the 302 redirect and user_id session cookie.
     */
    suspend fun login(account: String, password: String): AuthResult = withContext(Dispatchers.IO) {
        try {
            cookieJar.clear()
            val response = authApi.login(account.trim(), password)
            val setCookies = response.headers().values("Set-Cookie")
            val hasUserCookie = setCookies.any { it.startsWith("user_id=") } ||
                cookieJar.getRawSessionCookie() != null

            if ((response.code() == 302 || response.isSuccessful) && hasUserCookie) {
                cookieJar.markLoggedInAccount(account.trim())
                AuthResult.Success
            } else {
                AuthResult.Error("Invalid account or password.")
            }
        } catch (e: Exception) {
            AuthResult.Error("Connection failed: ${e.localizedMessage ?: "Probe unreachable"}")
        }
    }

    suspend fun register(
        lastname: String,
        firstname: String,
        middlename: String,
        userType: String,
        affiliation: String,
        account: String,
        password: String
    ): AuthResult = withContext(Dispatchers.IO) {
        try {
            val response = authApi.register(
                lastname.trim(),
                firstname.trim(),
                middlename.trim(),
                userType.trim(),
                affiliation.trim(),
                account.trim(),
                password
            )
            val body = response.body()?.string() ?: ""
            when {
                body.contains("already exists", ignoreCase = true) ->
                    AuthResult.Error("Account username already exists.")
                response.isSuccessful -> AuthResult.Success
                else -> AuthResult.Error("Registration failed (HTTP ${response.code()})")
            }
        } catch (e: Exception) {
            AuthResult.Error("Registration failed: ${e.localizedMessage ?: "Probe unreachable"}")
        }
    }

    fun discoveryCandidates(savedUrl: String): List<String> = listOf(
        normalizeBaseUrl(savedUrl),
        DEFAULT_MDNS_URL,
        HOTSPOT_AP_URL
    ).distinct()

    /**
     * Scans common probe endpoints (saved host, mDNS agrisentinel.local, Hotspot AP 10.42.0.1).
     */
    suspend fun autoDiscoverProbe(context: Context): String? = withContext(Dispatchers.IO) {
        for (candidate in discoveryCandidates(currentBaseUrl)) {
            try {
                val url = URL("$candidate/api/ping")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 1800
                    readTimeout = 1800
                    requestMethod = "GET"
                }
                if (conn.responseCode == 200) {
                    setBaseUrl(context, candidate)
                    return@withContext candidate
                }
            } catch (_: Exception) {
            }
        }
        return@withContext null
    }
}
