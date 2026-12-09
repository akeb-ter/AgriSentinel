package com.agrisentinel.mobile

import com.agrisentinel.mobile.network.AgriSentinelApi
import com.agrisentinel.mobile.network.BatchDeleteRequest
import com.agrisentinel.mobile.network.ProbeClient
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

class ProbeClientAndApiTest {

    private lateinit var server: MockWebServer
    private lateinit var api: AgriSentinelApi

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .client(OkHttpClient.Builder().followRedirects(false).build())
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(AgriSentinelApi::class.java)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `discoveryCandidates prioritizes saved host, mDNS, and 10_42_0_1 AP`() {
        val list = ProbeClient.discoveryCandidates("192.168.8.173:8000/")
        assertEquals(
            listOf(
                "http://192.168.8.173:8000",
                "http://agrisentinel.local:8000",
                "http://10.42.0.1:8000"
            ),
            list
        )
    }

    @Test
    fun `login posts account field and does not treat 200 without user_id cookie as redirect`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(302)
                .addHeader("Location", "/dashboard")
                .addHeader("Set-Cookie", "user_id=1; Path=/")
        )
        val res = api.login("farmer@agri.local", "secret123")
        val recorded = server.takeRequest()
        assertEquals("/login", recorded.path)
        val body = recorded.body.readUtf8()
        assertTrue(body.contains("account=farmer%40agri.local"))
        assertTrue(body.contains("password=secret123"))
        assertEquals(302, res.code())
        assertTrue(res.headers().values("Set-Cookie").any { it.startsWith("user_id=1") })
    }

    @Test
    fun `detections endpoint parses nested pagination and batch-delete uses hyphenated path`() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "status": "success",
                  "count": 1,
                  "detections": [
                    {
                      "id": 42,
                      "timestamp": "2026-12-09T10:00:00",
                      "crop_type": "rice",
                      "farm_area": "Plot A",
                      "detected_pest": "Brown plant hopper",
                      "pest_count": 3,
                      "infestation_level": "Moderate",
                      "plant_health_status": "Moderate Leaf Damage",
                      "confidence": 0.91,
                      "recommended_pesticide": "Pymetrozine",
                      "organic_alternative": "Neem",
                      "dosage_instruction": "300 g/ha",
                      "safety_precautions": "Gloves",
                      "image_path": "/static/detections/a.jpg",
                      "crop_image_path": "/static/detections/a_crop.jpg"
                    }
                  ],
                  "pagination": {"page": 2, "page_size": 20, "total": 25, "total_pages": 2}
                }
                """.trimIndent()
            )
        )
        val listRes = api.getDetections(page = 2, pageSize = 20, cropType = "rice")
        val listReq = server.takeRequest()
        assertTrue(listReq.path!!.contains("crop_type=rice"))
        assertEquals(2, listRes.pagination.total_pages)
        assertEquals(42, listRes.detections.first().id)

        server.enqueue(MockResponse().setBody("""{"status":"success","deleted_count":1}"""))
        val delRes = api.batchDeleteDetections(BatchDeleteRequest(listOf(42)))
        val delReq = server.takeRequest()
        assertEquals("/api/detections/batch-delete", delReq.path)
        assertEquals(1, delRes.deleted_count)
    }

    @Test
    fun `stats endpoint parses list-based severity_breakdown`() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "status": "success",
                  "stats": {
                    "total_inspections": 10,
                    "severe_alerts": 2,
                    "pest_free_count": 4,
                    "beneficial_count": 1,
                    "harmful_pest_count": 5,
                    "avg_confidence": 87.5,
                    "top_pests": [{"detected_pest": "Fall armyworm", "count": 3, "percentage": 30.0}],
                    "crop_distribution": [{"crop_type": "corn", "count": 6, "percentage": 60.0}],
                    "severity_breakdown": [{"level": "Severe", "count": 2, "percentage": 20.0}]
                  }
                }
                """.trimIndent()
            )
        )
        val statsRes = api.getStats()
        assertEquals(10, statsRes.stats.total_inspections)
        assertEquals("Severe", statsRes.stats.severity_breakdown.first().level)
        assertEquals(20.0f, statsRes.stats.severity_breakdown.first().percentage)
    }
}
