// Copyright 2026 Lucent
//
// Licensed under the Apache License, Version 2.0 (the "License");
// you may not use this file except in compliance with the License.
// You may obtain a copy of the License at
//
//      http://www.apache.org/licenses/LICENSE-2.0
//
// Unless required by applicable law or agreed to in writing, software
// distributed under the License is distributed on an "AS IS" BASIS,
// WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
// See the License for the specific language governing permissions and
// limitations under the License.

package com.archos.mediascraper;

import androidx.annotation.NonNull;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

import okhttp3.Dns;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.dnsoverhttps.DnsOverHttps;

/**
 * Custom DNS resolver supporting DNS-over-HTTPS (DoH) via Cloudflare (1.1.1.1) and Google (8.8.8.8).
 * Bypasses DNS blocks imposed by ISPs (e.g. Jio, Airtel in India) on TMDb domains
 * (api.themoviedb.org, image.tmdb.org).
 */
public class LucentDns implements Dns {

    private static final Logger log = LoggerFactory.getLogger(LucentDns.class);
    private static volatile LucentDns sInstance;

    public enum DnsProvider {
        GOOGLE,
        CLOUDFLARE,
        SYSTEM
    }

    private volatile DnsProvider mCurrentProvider = DnsProvider.GOOGLE;
    private volatile boolean mEnabled = true;
    private volatile boolean mRouteAllTraffic = false;

    private DnsOverHttps mCloudflareDns;
    private DnsOverHttps mGoogleDns;
    private final ConcurrentHashMap<String, CacheEntry> mCache = new ConcurrentHashMap<>();

    private static class CacheEntry {
        final List<InetAddress> addresses;
        final long expiresAt;

        CacheEntry(List<InetAddress> addresses, long ttlMillis) {
            this.addresses = addresses;
            this.expiresAt = System.currentTimeMillis() + ttlMillis;
        }

        boolean isExpired() {
            return System.currentTimeMillis() > expiresAt;
        }
    }

    public static LucentDns getInstance() {
        if (sInstance == null) {
            synchronized (LucentDns.class) {
                if (sInstance == null) {
                    sInstance = new LucentDns();
                }
            }
        }
        return sInstance;
    }

    private LucentDns() {
        initDohClients();
    }

    private void initDohClients() {
        try {
            OkHttpClient bootstrapClient = new OkHttpClient.Builder()
                    .connectTimeout(5, TimeUnit.SECONDS)
                    .readTimeout(5, TimeUnit.SECONDS)
                    .build();

            // Cloudflare 1.1.1.1 bootstrap IPs (direct IP addresses, no DNS required)
            List<InetAddress> cloudflareBootstrap = Arrays.asList(
                    InetAddress.getByAddress(new byte[]{1, 1, 1, 1}),
                    InetAddress.getByAddress(new byte[]{1, 0, 0, 1})
            );

            HttpUrl cloudflareUrl = HttpUrl.get("https://cloudflare-dns.com/dns-query");
            mCloudflareDns = new DnsOverHttps.Builder()
                    .client(bootstrapClient)
                    .url(cloudflareUrl)
                    .bootstrapDnsHosts(cloudflareBootstrap)
                    .includeIPv6(false)
                    .build();

            // Google 8.8.8.8 bootstrap IPs
            List<InetAddress> googleBootstrap = Arrays.asList(
                    InetAddress.getByAddress(new byte[]{8, 8, 8, 8}),
                    InetAddress.getByAddress(new byte[]{8, 8, 4, 4})
            );

            HttpUrl googleUrl = HttpUrl.get("https://dns.google/dns-query");
            mGoogleDns = new DnsOverHttps.Builder()
                    .client(bootstrapClient)
                    .url(googleUrl)
                    .bootstrapDnsHosts(googleBootstrap)
                    .includeIPv6(false)
                    .build();

            log.info("LucentDns: Cloudflare and Google DoH initialized successfully");
        } catch (Exception e) {
            log.error("LucentDns: Failed to initialize DoH resolvers", e);
        }
    }

    public void setProvider(DnsProvider provider) {
        log.info("LucentDns: setProvider -> {}", provider);
        this.mCurrentProvider = provider != null ? provider : DnsProvider.CLOUDFLARE;
        mCache.clear();
    }

    public DnsProvider getProvider() {
        return mCurrentProvider;
    }

    public void setEnabled(boolean enabled) {
        log.info("LucentDns: setEnabled -> {}", enabled);
        this.mEnabled = enabled;
        mCache.clear();
    }

    public boolean isEnabled() {
        return mEnabled;
    }

    public void setRouteAllTraffic(boolean routeAll) {
        this.mRouteAllTraffic = routeAll;
        mCache.clear();
    }

    public boolean isTmdbHost(String hostname) {
        if (hostname == null) return false;
        String lower = hostname.toLowerCase(Locale.ROOT);
        return lower.contains("themoviedb.org") || lower.contains("tmdb.org");
    }

    public boolean shouldUseDoh(String hostname) {
        if (hostname == null) return false;
        if (mCurrentProvider == DnsProvider.SYSTEM) return false;

        String lower = hostname.toLowerCase(Locale.ROOT);
        // Always route TMDb traffic through DoH to bypass ISP restrictions
        if (isTmdbHost(lower)) {
            return true;
        }

        // If enabled for all traffic, exclude LAN, SMB, and local addresses
        if (mRouteAllTraffic) {
            if (lower.equals("localhost")
                    || lower.endsWith(".local")
                    || lower.endsWith(".lan")
                    || lower.endsWith(".home")
                    || lower.startsWith("192.168.")
                    || lower.startsWith("10.")
                    || lower.startsWith("172.")) {
                return false;
            }
            return true;
        }

        return false;
    }

    @NonNull
    @Override
    public List<InetAddress> lookup(@NonNull String hostname) throws UnknownHostException {
        // If custom DNS is disabled or host should not use DoH, use standard system DNS
        if (!mEnabled || !shouldUseDoh(hostname)) {
            return Dns.SYSTEM.lookup(hostname);
        }

        // Check in-memory cache
        CacheEntry cached = mCache.get(hostname);
        if (cached != null && !cached.isExpired()) {
            return cached.addresses;
        }

        List<InetAddress> result = null;

        // Choose primary and secondary based on current provider preference
        DnsOverHttps primary = (mCurrentProvider == DnsProvider.CLOUDFLARE) ? mCloudflareDns : mGoogleDns;
        DnsOverHttps secondary = (mCurrentProvider == DnsProvider.CLOUDFLARE) ? mGoogleDns : mCloudflareDns;

        // 1. Try Primary DoH
        if (primary != null) {
            try {
                result = primary.lookup(hostname);
                android.util.Log.d("LucentDns", "Primary DoH resolved " + hostname + " -> " + result);
            } catch (Exception e) {
                android.util.Log.w("LucentDns", "Primary DoH failed for " + hostname + ": " + e.getMessage());
            }
        }

        // 2. Try Secondary DoH if primary failed
        if ((result == null || result.isEmpty()) && secondary != null) {
            try {
                result = secondary.lookup(hostname);
                android.util.Log.d("LucentDns", "Secondary DoH resolved " + hostname + " -> " + result);
            } catch (Exception e) {
                android.util.Log.w("LucentDns", "Secondary DoH failed for " + hostname + ": " + e.getMessage());
            }
        }

        // 3. If DoH succeeded, cache for 5 minutes and return
        if (result != null && !result.isEmpty()) {
            mCache.put(hostname, new CacheEntry(result, 5 * 60 * 1000L));
            return result;
        }

        // 4. If TMDb host, fallback to CloudFront / BunnyCDN edge IPs before giving up
        if (isTmdbHost(hostname)) {
            try {
                if (hostname.equalsIgnoreCase("api.themoviedb.org")) {
                    List<InetAddress> tmdbIps = Arrays.asList(
                            InetAddress.getByAddress(hostname, new byte[]{(byte) 3, (byte) 175, (byte) 86, (byte) 37}),
                            InetAddress.getByAddress(hostname, new byte[]{(byte) 3, (byte) 175, (byte) 86, (byte) 50}),
                            InetAddress.getByAddress(hostname, new byte[]{(byte) 13, (byte) 224, (byte) 245, (byte) 44}),
                            InetAddress.getByAddress(hostname, new byte[]{(byte) 13, (byte) 224, (byte) 245, (byte) 63})
                    );
                    android.util.Log.i("LucentDns", "Using emergency fallback IPs for " + hostname);
                    mCache.put(hostname, new CacheEntry(tmdbIps, 5 * 60 * 1000L));
                    return tmdbIps;
                } else if (hostname.equalsIgnoreCase("image.tmdb.org")) {
                    List<InetAddress> imageIps = Arrays.asList(
                            InetAddress.getByAddress(hostname, new byte[]{(byte) 169, (byte) 150, (byte) 207, (byte) 216})
                    );
                    android.util.Log.i("LucentDns", "Using emergency fallback IPs for " + hostname);
                    mCache.put(hostname, new CacheEntry(imageIps, 5 * 60 * 1000L));
                    return imageIps;
                }
            } catch (Exception ignored) {}
        }

        // 5. Fallback to System DNS if DoH failed completely
        android.util.Log.w("LucentDns", "DoH resolution failed for " + hostname + ", falling back to SYSTEM DNS");
        return Dns.SYSTEM.lookup(hostname);
    }
}
