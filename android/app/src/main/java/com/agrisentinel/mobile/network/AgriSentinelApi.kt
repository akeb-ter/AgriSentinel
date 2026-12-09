package com.agrisentinel.mobile.network

import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.*

// ─── Data Models matching edge/web_app.py & edge/database.py ────

data class PingResponse(
    val status: String = "ok",
    val device: String? = null,
    val active_crop: String? = null,
    val live_ai_enabled: Boolean? = null,
    val timestamp: Double? = null
)

data class StatusResponse(
    val status: String = "success",
    val telemetry: TelemetryData = TelemetryData()
)

data class TelemetryData(
    val probe_id: String = "PROBE-01",
    val crop_mode: String = "auto",
    val active_crop: String = "auto",
    val crop_name: String = "Auto-Detect",
    val farm_area: String = "Plot 1",
    val camera_active: Boolean = true,
    val camera_model: String = "FEELWORLD 4K10X 4K PTZ",
    val live_ai_enabled: Boolean = false,
    val latest_pest: String = "None",
    val latest_pest_count: Int = 0,
    val infestation_level: String = "None",
    val plant_health_status: String = "Healthy",
    val conf_threshold: Float = 0.25f,
    val box_thickness: Int = 2,
    val ptz: PtzStatus? = null,
    val recommendations: List<RecommendationItem>? = emptyList()
)

data class PtzStatus(
    val model_name: String = "FEELWORLD 4K10X 4K PTZ",
    val pan: Float = 0f,
    val tilt: Float = 0f,
    val zoom: Float = 1.0f,
    val zoom_display: String = "1.0x",
    val active_preset_id: Int? = 1,
    val patrol_mode: String = "off",
    val auto_zoom_on_detect: Boolean = true
)

data class PtzActionResponse(
    val status: String = "success",
    val ptz: PtzStatus? = null
)

data class LiveAiToggleResponse(
    val status: String = "success",
    val live_ai_enabled: Boolean = false
)

data class PlantHealthDetails(
    val affected_part: String? = null,
    val primary_symptom: String? = null,
    val severity_level: String? = null,
    val visual_cues: String? = null
)

data class RecommendationItem(
    val status: String = "CONFIRMED",
    val is_beneficial: Boolean = false,
    val confidence: Float = 0.85f,
    val crop_type: String = "rice",
    val crop_name: String = "Rice / Paddy",
    val detected_pest: String = "None",
    val scientific_name: String? = "",
    val pest_count: Int = 0,
    val pest_count_for_species: Int? = 1,
    val max_confidence: Float? = null,
    val infestation_level: String = "None",
    val plant_health_status: String = "Healthy",
    val recommended_pesticide: String = "",
    val organic_alternative: String = "",
    val dosage_instruction: String = "",
    val safety_precautions: String = "",
    val pest_category: String? = null,
    val citation: String? = null,
    val plant_health_details: PlantHealthDetails? = null
)

data class PestImageryAssets(
    val reference_url: String = "",
    val svg_fallback_url: String = "",
    val has_photo: Boolean = false,
    val source: String = "",
    val latest_field_capture: FieldCaptureAsset? = null
)

data class FieldCaptureAsset(
    val url: String = "",
    val timestamp: String = "",
    val crop_type: String = "",
    val detected_pest: String = ""
)

data class AdvisorResponse(
    val status: String = "success",
    val recommendation: RecommendationItem = RecommendationItem(),
    val images: PestImageryAssets? = null
)

data class DetectionFinding(
    val name: String = "",
    val pest_key: String? = null,
    val confidence: Float = 0f,
    val is_beneficial: Boolean = false
)

data class UploadDetectionResponse(
    val status: String = "success",
    val source: String? = null,
    val crop_type: String? = null,
    val crop_name: String? = null,
    val pest_count: Int = 0,
    val findings: List<DetectionFinding>? = emptyList(),
    val recommendation: RecommendationItem? = null,
    val recommendations: List<RecommendationItem>? = null,
    val plant_health: String? = null,
    val record: DetectionRecord? = null,
    val image_url: String? = null,
    val crop_image_url: String? = null,
    val message: String? = null
)

data class DetectionRecord(
    val id: Int = 0,
    val timestamp: String = "",
    val crop_type: String = "",
    val farm_area: String = "",
    val detected_pest: String = "",
    val pest_count: Int = 0,
    val infestation_level: String = "None",
    val plant_health_status: String = "",
    val confidence: Float = 0f,
    val recommended_pesticide: String = "",
    val organic_alternative: String = "",
    val dosage_instruction: String = "",
    val safety_precautions: String = "",
    val image_path: String = "",
    val crop_image_path: String? = "",
    val status: String? = null,
    val recommendations: List<RecommendationItem>? = null
)

data class PaginationInfo(
    val page: Int = 1,
    val page_size: Int = 25,
    val total: Int = 0,
    val total_pages: Int = 1
)

data class DetectionsListResponse(
    val status: String = "success",
    val count: Int = 0,
    val detections: List<DetectionRecord> = emptyList(),
    val pagination: PaginationInfo = PaginationInfo()
)

data class CropSpeciesItem(
    val key: String = "",
    val common_name: String = "",
    val scientific_name: String = ""
)

data class CropCatalogEntry(
    val key: String = "",
    val name: String = "",
    val pests: List<CropSpeciesItem> = emptyList()
)

data class CropsCatalogResponse(
    val status: String = "success",
    val active_crop: String = "auto",
    val crops: List<CropCatalogEntry> = emptyList()
)

data class FarmStatsResponse(
    val status: String = "success",
    val stats: FarmStatsData = FarmStatsData()
)

data class FarmStatsData(
    val total_inspections: Int = 0,
    val severe_alerts: Int = 0,
    val pest_free_count: Int = 0,
    val beneficial_count: Int = 0,
    val harmful_pest_count: Int = 0,
    val avg_confidence: Float = 0f,
    val top_pests: List<TopPestStat> = emptyList(),
    val crop_distribution: List<CropDistStat> = emptyList(),
    val severity_breakdown: List<SeverityStat> = emptyList()
)

data class TopPestStat(
    val detected_pest: String = "",
    val count: Int = 0,
    val percentage: Float = 0f
)

data class CropDistStat(
    val crop_type: String = "",
    val count: Int = 0,
    val percentage: Float = 0f
)

data class SeverityStat(
    val level: String = "",
    val count: Int = 0,
    val percentage: Float = 0f
)

data class NetworkDetail(
    val connection: String = "wlan0",
    val ip_address: String = "127.0.0.1",
    val mode: String = "Wi-Fi"
)

data class DevStatusResponse(
    val status: String = "success",
    val ip_address: String = "127.0.0.1",
    val network_mode: String = "Wi-Fi",
    val active_connection: String = "wlan0",
    val network: NetworkDetail = NetworkDetail(),
    val server_time: String = "",
    val platform: String = ""
)

data class GenericActionResponse(
    val status: String = "success",
    val message: String? = null,
    val deleted_count: Int? = null
)

// Request Payloads
data class CropSelectRequest(val crop: String)
data class LiveAiToggleRequest(val enabled: Boolean)
data class PtzMoveRequest(val action: String, val step: Float? = null, val zoom: Float? = null)
data class PtzPresetRequest(val action: String, val preset_id: Int, val name: String? = null)
data class PtzPatrolRequest(val patrol_mode: String? = null, val auto_zoom_on_detect: Boolean? = null)
data class BatchDeleteRequest(val ids: List<Int>)
data class ClearHistoryRequest(
    val clear_all: Boolean = true,
    val filters: Map<String, Any>? = null,
    val password: String
)
data class WifiConnectRequest(val ssid: String, val password: String? = null)
data class HotspotActionRequest(val action: String, val channel: Int? = 6)

// ─── Retrofit Interface ─────────────────────────────────────────

interface AgriSentinelApi {

    @GET("/api/ping")
    suspend fun ping(): Response<PingResponse>

    @FormUrlEncoded
    @POST("/login")
    suspend fun login(
        @Field("account") account: String,
        @Field("password") password: String
    ): Response<ResponseBody>

    @FormUrlEncoded
    @POST("/register")
    suspend fun register(
        @Field("lastname") lastname: String,
        @Field("firstname") firstname: String,
        @Field("middlename") middlename: String,
        @Field("user_type") userType: String,
        @Field("affiliation") affiliation: String,
        @Field("account") account: String,
        @Field("password") password: String
    ): Response<ResponseBody>

    @GET("/logout")
    suspend fun logout(): Response<ResponseBody>

    @GET("/api/status")
    suspend fun getStatus(): StatusResponse

    @GET("/api/crops")
    suspend fun getCropsCatalog(): CropsCatalogResponse

    @POST("/api/crop/select")
    suspend fun selectCrop(@Body req: CropSelectRequest): ResponseBody

    @POST("/api/vision/live_toggle")
    suspend fun toggleLiveAi(@Body req: LiveAiToggleRequest): LiveAiToggleResponse

    @POST("/api/analyze")
    suspend fun triggerProbeAnalyze(@Body body: Map<String, String> = emptyMap()): UploadDetectionResponse

    @POST("/api/ptz/move")
    suspend fun movePtz(@Body req: PtzMoveRequest): PtzActionResponse

    @POST("/api/ptz/preset")
    suspend fun presetPtz(@Body req: PtzPresetRequest): PtzActionResponse

    @POST("/api/ptz/patrol")
    suspend fun patrolPtz(@Body req: PtzPatrolRequest): PtzActionResponse

    @Multipart
    @POST("/api/detect/upload")
    suspend fun uploadImageForDetection(
        @Part file: MultipartBody.Part,
        @Part("crop_type") cropType: RequestBody,
        @Part("conf_threshold") confThreshold: RequestBody,
        @Part("model_profile") modelProfile: RequestBody,
        @Part("source") source: RequestBody
    ): UploadDetectionResponse

    @GET("/api/recommendations/{crop}/{pest}")
    suspend fun getRecommendation(
        @Path("crop") crop: String,
        @Path("pest") pest: String,
        @Query("confidence") confidence: Float = 0.90f
    ): AdvisorResponse

    @GET("/api/detections")
    suspend fun getDetections(
        @Query("page") page: Int = 1,
        @Query("page_size") pageSize: Int = 25,
        @Query("crop_type") cropType: String? = null,
        @Query("infestation_level") infestationLevel: String? = null,
        @Query("search") search: String? = null
    ): DetectionsListResponse

    @POST("/api/detections/batch-delete")
    suspend fun batchDeleteDetections(@Body req: BatchDeleteRequest): GenericActionResponse

    @POST("/api/detections/clear")
    suspend fun clearDetections(@Body req: ClearHistoryRequest): Response<GenericActionResponse>

    @GET("/api/stats")
    suspend fun getStats(): FarmStatsResponse

    @GET("/api/dev/status")
    suspend fun getDevStatus(): DevStatusResponse

    @POST("/api/dev/wifi/connect")
    suspend fun connectWifi(@Body req: WifiConnectRequest): GenericActionResponse

    @POST("/api/dev/wifi/hotspot")
    suspend fun manageHotspot(@Body req: HotspotActionRequest): GenericActionResponse
}
