package com.example.core.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemeStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.userPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "prachurjo_vpn_preferences"
)

enum class AnimationIntensity(val id: String, val label: String) {
    FULL("full", "Full Liquid Motion"),
    BALANCED("balanced", "Balanced"),
    MINIMAL("minimal", "Minimal");

    companion object {
        fun fromId(id: String): AnimationIntensity =
            entries.firstOrNull { it.id == id } ?: FULL
    }
}

enum class DashboardCardId(val id: String) {
    VPN_CONTROL("vpn_control"),
    TRAFFIC_STATS("traffic_stats"),
    CONNECTION_META("connection_meta");

    companion object {
        val defaultOrder: List<DashboardCardId> = listOf(
            VPN_CONTROL,
            TRAFFIC_STATS,
            CONNECTION_META
        )

        fun decodeOrder(raw: String?): List<DashboardCardId> {
            if (raw.isNullOrBlank()) return defaultOrder
            val parsed = raw.split(",")
                .mapNotNull { token -> entries.firstOrNull { it.id == token.trim() } }
                .distinct()
            val missing = defaultOrder.filterNot { it in parsed }
            return parsed + missing
        }

        fun encodeOrder(order: List<DashboardCardId>): String =
            order.joinToString(",") { it.id }
    }
}

data class UserPreferences(
    val autoConnect: Boolean = false,
    val autoReconnect: Boolean = true,
    val dnsProtection: Boolean = true,
    val customDns: String = "1.1.1.1, 1.0.0.1",
    val hapticFeedback: Boolean = true,
    val reduceMotion: Boolean = false,
    val animationIntensity: AnimationIntensity = AnimationIntensity.FULL,
    val themeStyle: ThemeStyle = ThemeStyle.PURE_BLACK,
    val selectedServerId: String = "cf-warp-global",
    val provisioningBaseUrl: String = "",
    val dashboardCardOrder: List<DashboardCardId> = DashboardCardId.defaultOrder
)

class UserPreferencesRepository(private val context: Context) {

    val preferencesFlow: Flow<UserPreferences> = context.userPrefsDataStore.data.map { prefs ->
        UserPreferences(
            autoConnect = prefs[AUTO_CONNECT] ?: false,
            autoReconnect = prefs[AUTO_RECONNECT] ?: true,
            dnsProtection = prefs[DNS_PROTECTION] ?: true,
            customDns = prefs[CUSTOM_DNS] ?: "1.1.1.1, 1.0.0.1",
            hapticFeedback = prefs[HAPTIC_FEEDBACK] ?: true,
            reduceMotion = prefs[REDUCE_MOTION] ?: false,
            animationIntensity = AnimationIntensity.fromId(prefs[ANIMATION_INTENSITY] ?: "full"),
            themeStyle = ThemeStyle.fromId(prefs[THEME_STYLE] ?: ThemeStyle.PURE_BLACK.id),
            selectedServerId = prefs[SELECTED_SERVER_ID] ?: "cf-warp-global",
            provisioningBaseUrl = prefs[PROVISIONING_BASE_URL] ?: "",
            dashboardCardOrder = DashboardCardId.decodeOrder(prefs[DASHBOARD_CARD_ORDER])
        )
    }

    suspend fun setAutoConnect(enabled: Boolean) {
        context.userPrefsDataStore.edit { it[AUTO_CONNECT] = enabled }
    }

    suspend fun setAutoReconnect(enabled: Boolean) {
        context.userPrefsDataStore.edit { it[AUTO_RECONNECT] = enabled }
    }

    suspend fun setDnsProtection(enabled: Boolean) {
        context.userPrefsDataStore.edit { it[DNS_PROTECTION] = enabled }
    }

    suspend fun setCustomDns(dns: String) {
        context.userPrefsDataStore.edit { it[CUSTOM_DNS] = dns.trim() }
    }

    suspend fun setHapticFeedback(enabled: Boolean) {
        context.userPrefsDataStore.edit { it[HAPTIC_FEEDBACK] = enabled }
    }

    suspend fun setReduceMotion(enabled: Boolean) {
        context.userPrefsDataStore.edit { it[REDUCE_MOTION] = enabled }
    }

    suspend fun setAnimationIntensity(intensity: AnimationIntensity) {
        context.userPrefsDataStore.edit { it[ANIMATION_INTENSITY] = intensity.id }
    }

    suspend fun setThemeStyle(style: ThemeStyle) {
        context.userPrefsDataStore.edit { it[THEME_STYLE] = style.id }
    }

    suspend fun setSelectedServerId(serverId: String) {
        context.userPrefsDataStore.edit { it[SELECTED_SERVER_ID] = serverId }
    }

    suspend fun setProvisioningBaseUrl(url: String) {
        context.userPrefsDataStore.edit { it[PROVISIONING_BASE_URL] = url.trim() }
    }

    suspend fun setDashboardCardOrder(order: List<DashboardCardId>) {
        context.userPrefsDataStore.edit {
            it[DASHBOARD_CARD_ORDER] = DashboardCardId.encodeOrder(order)
        }
    }

    companion object {
        private val AUTO_CONNECT = booleanPreferencesKey("auto_connect")
        private val AUTO_RECONNECT = booleanPreferencesKey("auto_reconnect")
        private val DNS_PROTECTION = booleanPreferencesKey("dns_protection")
        private val CUSTOM_DNS = stringPreferencesKey("custom_dns")
        private val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")
        private val REDUCE_MOTION = booleanPreferencesKey("reduce_motion")
        private val ANIMATION_INTENSITY = stringPreferencesKey("animation_intensity")
        private val THEME_STYLE = stringPreferencesKey("theme_style")
        private val SELECTED_SERVER_ID = stringPreferencesKey("selected_server_id")
        private val PROVISIONING_BASE_URL = stringPreferencesKey("provisioning_base_url")
        private val DASHBOARD_CARD_ORDER = stringPreferencesKey("dashboard_card_order")
    }
}
