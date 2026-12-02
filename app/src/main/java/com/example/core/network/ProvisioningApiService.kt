package com.example.core.network

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST

@JsonClass(generateAdapter = true)
data class HealthResponseDto(
    val status: String,
    val timestamp: String,
    @Json(name = "api_version") val apiVersion: String? = null
)

@JsonClass(generateAdapter = true)
data class ServerNodeDto(
    val id: String,
    @Json(name = "country_name") val countryName: String,
    @Json(name = "country_code") val countryCode: String,
    val city: String,
    @Json(name = "endpoint_host") val endpointHost: String,
    @Json(name = "endpoint_port") val endpointPort: Int,
    @Json(name = "public_key") val publicKey: String,
    @Json(name = "supports_secure_core") val supportsSecureCore: Boolean = false,
    @Json(name = "supports_p2p") val supportsP2p: Boolean = false,
    @Json(name = "load_percent") val loadPercent: Int? = null,
    val status: String, // "ONLINE", "MAINTENANCE", "OFFLINE"
    @Json(name = "dns_servers") val dnsServers: String? = null
)

@JsonClass(generateAdapter = true)
data class ServerListResponseDto(
    val servers: List<ServerNodeDto>
)

@JsonClass(generateAdapter = true)
data class ProvisionPeerRequestDto(
    @Json(name = "device_id") val deviceId: String,
    @Json(name = "client_public_key") val clientPublicKey: String,
    @Json(name = "server_id") val serverId: String
)

@JsonClass(generateAdapter = true)
data class ProvisionPeerResponseDto(
    @Json(name = "server_id") val serverId: String,
    @Json(name = "endpoint_host") val endpointHost: String,
    @Json(name = "endpoint_port") val endpointPort: Int,
    @Json(name = "server_public_key") val serverPublicKey: String,
    @Json(name = "assigned_address") val assignedAddress: String,
    @Json(name = "dns_servers") val dnsServers: List<String>,
    @Json(name = "allowed_ips") val allowedIps: List<String>,
    @Json(name = "persistent_keepalive") val persistentKeepalive: Int = 25
)

@JsonClass(generateAdapter = true)
data class RevokePeerRequestDto(
    @Json(name = "device_id") val deviceId: String,
    @Json(name = "client_public_key") val clientPublicKey: String,
    @Json(name = "server_id") val serverId: String
)

@JsonClass(generateAdapter = true)
data class RevokePeerResponseDto(
    val revoked: Boolean
)

/**
 * Retrofit contract for the Prachurjo VPN provisioning backend.
 * Zero user login required — uses anonymous per-install device ID + client Curve25519 public key.
 * Client private keys and server private keys NEVER cross this interface.
 */
interface ProvisioningApiService {
    @GET("api/v1/health")
    suspend fun getHealth(): HealthResponseDto

    @GET("api/v1/servers")
    suspend fun getServers(): ServerListResponseDto

    @POST("api/v1/provision")
    suspend fun provisionPeer(@Body request: ProvisionPeerRequestDto): ProvisionPeerResponseDto

    @POST("api/v1/revoke")
    suspend fun revokePeer(@Body request: RevokePeerRequestDto): RevokePeerResponseDto
}
