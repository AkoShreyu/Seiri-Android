/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.bridge

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.nsd.DiscoveryRequest
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.Inet4Address
import java.net.InetAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

data class DiscoveredPc(
    val serviceName: String,
    val bridgeId: String,
    val name: String,
    val host: String,
    val port: Int,
    val spkiFingerprintPrefix: String?,
    val protocolMax: Int,
    val lastDiscoveredAt: Long,
)

interface PcDiscovery {
    val discovered: StateFlow<List<DiscoveredPc>>
    val active: StateFlow<Boolean>
    fun start(usePickerFallback: Boolean = false)
    fun stop()
}

object NsdTxtParser {
    const val SERVICE_TYPE = "_seiribridge._tcp"

    fun parse(
        serviceName: String,
        port: Int,
        attributes: Map<String, ByteArray?>,
        addresses: List<InetAddress>,
        nowMillis: Long,
    ): DiscoveredPc? {
        if (port !in 1..65535) return null
        val host = pickBestHostAddress(addresses) ?: return null
        val bridgeId = attributes["id"]?.toString(Charsets.UTF_8)?.trim().orEmpty()
        if (bridgeId.isEmpty()) return null
        val displayName = attributes["name"]?.toString(Charsets.UTF_8)?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: serviceName.ifBlank { host }
        val fp = attributes["fp"]?.toString(Charsets.UTF_8)?.trim()?.lowercase()
            ?.takeIf { it.isNotEmpty() }
        val version = attributes["v"]?.toString(Charsets.UTF_8)?.trim()?.toIntOrNull() ?: 1
        return DiscoveredPc(
            serviceName = serviceName,
            bridgeId = bridgeId,
            name = displayName,
            host = host,
            port = port,
            spkiFingerprintPrefix = fp,
            protocolMax = version,
            lastDiscoveredAt = nowMillis,
        )
    }

    fun pickBestHostAddress(addresses: List<InetAddress>): String? {
        if (addresses.isEmpty()) return null
        val v4SiteLocal = addresses.firstOrNull {
            it is Inet4Address && !it.isLoopbackAddress && !it.isLinkLocalAddress && it.isSiteLocalAddress
        }
        val v4Any = addresses.firstOrNull { it is Inet4Address && !it.isLoopbackAddress }
        val anyNonLoopback = addresses.firstOrNull { !it.isLoopbackAddress }
        val chosen = v4SiteLocal ?: v4Any ?: anyNonLoopback ?: addresses.first()
        return chosen.hostAddress?.substringBefore('%')
    }

    /**
     * TXT `fp` is the leading hex of the SPKI SHA-256 (8 chars in the contract).
     * A missing or shorter prefix does not match.
     */
    fun spkiPrefixMatches(prefix: String?, spkiSha256Hex: String): Boolean {
        val fp = prefix?.trim()?.lowercase().orEmpty()
        if (fp.length < 8 || fp.length > 64) return false
        if (!fp.all { it in '0'..'9' || it in 'a'..'f' }) return false
        val spki = spkiSha256Hex.trim().lowercase()
        return spki.length >= fp.length && spki.startsWith(fp)
    }
}

class NsdPcDiscovery(
    private val context: Context,
    private val clock: () -> Long = System::currentTimeMillis,
) : PcDiscovery {
    private val appContext = context.applicationContext
    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "SeiriBridgeNsd").apply { isDaemon = true }
    }
    private val lock = Any()
    private val byBridgeId = LinkedHashMap<String, DiscoveredPc>()
    private val callbacksByService = ConcurrentHashMap<String, NsdManager.ServiceInfoCallback>()

    private var discoveryListener: NsdManager.DiscoveryListener? = null

    private val _discovered = MutableStateFlow<List<DiscoveredPc>>(emptyList())
    override val discovered: StateFlow<List<DiscoveredPc>> = _discovered.asStateFlow()

    private val _active = MutableStateFlow(false)
    override val active: StateFlow<Boolean> = _active.asStateFlow()

    @SuppressLint("NewApi")
    override fun start(usePickerFallback: Boolean) {
        val manager = appContext.getSystemService(NsdManager::class.java) ?: return
        val hasLocalNet = LocalNetworkPermission.isGranted(appContext)
        if (!hasLocalNet && !(usePickerFallback && Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN)) {
            return
        }

        synchronized(lock) {
            if (discoveryListener != null) return
            val listener = object : NsdManager.DiscoveryListener {
                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                    Log.w(TAG, "Discovery start failed: code=$errorCode")
                    synchronized(lock) {
                        if (discoveryListener === this) discoveryListener = null
                    }
                    _active.value = false
                }

                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                    Log.w(TAG, "Discovery stop failed: code=$errorCode")
                    _active.value = false
                }

                override fun onDiscoveryStarted(serviceType: String) {
                    _active.value = true
                }

                override fun onDiscoveryStopped(serviceType: String) {
                    _active.value = false
                }

                override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                    registerInfoCallback(manager, serviceInfo)
                }

                override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                    val key = serviceKey(serviceInfo)
                    callbacksByService.remove(key)?.let { cb ->
                        runCatching { manager.unregisterServiceInfoCallback(cb) }
                    }
                    removeByServiceName(serviceInfo.serviceName)
                }
            }
            discoveryListener = listener
            runCatching {
                if (hasLocalNet) {
                    val wifiNet = resolveWifiNetwork()
                    manager.discoverServices(NsdTxtParser.SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, wifiNet, executor, listener)
                } else {
                    val request = DiscoveryRequest.Builder(NsdTxtParser.SERVICE_TYPE)
                        .setFlags(DiscoveryRequest.FLAG_SHOW_PICKER)
                        .build()
                    manager.discoverServices(request, executor, listener)
                }
            }.onFailure { err ->
                Log.w(TAG, "Failed to start NSD discovery", err)
                synchronized(lock) {
                    if (discoveryListener === listener) discoveryListener = null
                }
                _active.value = false
            }
        }
    }

    override fun stop() {
        val manager = appContext.getSystemService(NsdManager::class.java)
        val listenerToStop: NsdManager.DiscoveryListener?
        synchronized(lock) {
            listenerToStop = discoveryListener
            discoveryListener = null
        }
        if (manager != null) {
            for (cb in callbacksByService.values.toList()) {
                runCatching { manager.unregisterServiceInfoCallback(cb) }
            }
            callbacksByService.clear()
            if (listenerToStop != null) {
                runCatching { manager.stopServiceDiscovery(listenerToStop) }
            }
        } else {
            callbacksByService.clear()
        }
        _active.value = false
    }

    private fun registerInfoCallback(manager: NsdManager, serviceInfo: NsdServiceInfo) {
        val key = serviceKey(serviceInfo)
        val callback = object : NsdManager.ServiceInfoCallback {
            override fun onServiceInfoCallbackRegistrationFailed(errorCode: Int) {
                callbacksByService.remove(key, this)
            }

            override fun onServiceUpdated(updated: NsdServiceInfo) {
                val parsed = NsdTxtParser.parse(
                    serviceName = updated.serviceName,
                    port = updated.port,
                    attributes = updated.attributes,
                    addresses = updated.hostAddresses,
                    nowMillis = clock(),
                ) ?: return
                synchronized(lock) {
                    byBridgeId[parsed.bridgeId] = parsed
                    publishLocked()
                }
            }

            override fun onServiceLost() {
                removeByServiceName(serviceInfo.serviceName)
            }

            override fun onServiceLost(lost: NsdServiceInfo) {
                removeByServiceName(lost.serviceName)
            }

            override fun onServiceInfoCallbackUnregistered() {
                callbacksByService.remove(key, this)
            }
        }
        callbacksByService.put(key, callback)?.let { old ->
            runCatching { manager.unregisterServiceInfoCallback(old) }
        }
        runCatching {
            manager.registerServiceInfoCallback(serviceInfo, executor, callback)
        }.onFailure {
            callbacksByService.remove(key, callback)
        }
    }

    private fun removeByServiceName(serviceName: String) {
        synchronized(lock) {
            val iter = byBridgeId.entries.iterator()
            var removed = false
            while (iter.hasNext()) {
                if (iter.next().value.serviceName == serviceName) {
                    iter.remove()
                    removed = true
                }
            }
            if (removed) publishLocked()
        }
    }

    private fun publishLocked() {
        _discovered.value = byBridgeId.values.sortedBy { it.name.lowercase() }
    }

    private fun resolveWifiNetwork(): Network? {
        val cm = appContext.getSystemService(ConnectivityManager::class.java) ?: return null
        val activeNet = cm.activeNetwork
        if (activeNet != null && cm.getNetworkCapabilities(activeNet)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true) {
            return activeNet
        }
        @Suppress("DEPRECATION")
        return cm.allNetworks.firstOrNull { net ->
            cm.getNetworkCapabilities(net)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        }
    }

    private fun serviceKey(info: NsdServiceInfo): String = "${info.serviceName}|${info.serviceType}"

    private companion object {
        const val TAG = "SeiriBridgeNsd"
    }
}
