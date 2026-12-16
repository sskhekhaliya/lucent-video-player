// Copyright 2017 Archos SA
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

package com.archos.mediacenter.video.info;

import static com.archos.mediacenter.video.browser.subtitlesmanager.ISO639codes.generateTrackName;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.Color;
import android.net.Uri;
import android.text.TextUtils;
import android.util.Base64;
import android.view.View;
import androidx.core.text.HtmlCompat;

import com.archos.filecorelibrary.FileEditor;
import com.archos.filecorelibrary.FileUtils;
import com.archos.filecorelibrary.samba.NetworkCredentialsDatabase;
import com.archos.mediacenter.filecoreextension.upnp2.FileEditorFactoryWithUpnp;
import com.archos.mediacenter.filecoreextension.upnp2.StreamUriFinder;
import com.archos.mediacenter.filecoreextension.upnp2.UpnpServiceManager;
import com.archos.mediacenter.video.R;
import com.archos.mediacenter.video.browser.adapters.object.Video;
import com.archos.mediacenter.video.utils.VideoMetadata;
import com.archos.medialib.IMediaPlayer;
import com.archos.medialib.LibAvos;
import com.archos.mediaprovider.video.VideoStore;

import org.jupnp.model.meta.Device;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.charset.StandardCharsets;
import java.text.DecimalFormat;
import java.text.NumberFormat;
import java.util.HashMap;
import java.util.Map;

/**
 * Created by alexandre on 15/01/16.
 */
public class VideoInfoCommonClass {
    private static final Logger log = LoggerFactory.getLogger(VideoInfoCommonClass.class);
    final static String SEP = "  ";


    public static String getParentPath(Video video) {
        String path = video.getFriendlyPath();
        if (path != null && path.contains("/")) {
            // the stored path is a URI where delimiters like '#' have to stay percent-encoded: decode
            // it so the user sees the real folder name
            return FileUtils.decodeUri(Uri.parse(path.substring(0, path.lastIndexOf("/"))));
        }
        return "";
    }

    public static int getDarkerColor(int color) {
        float[] hsv = new float[3];
        Color.colorToHSV(color, hsv);
        hsv[2] *= 0.4f; // value component
        color = Color.HSVToColor(hsv);
        return color;
    }

    public static int getClearerColor(int color) {
        float[] hsv = new float[3];
        Color.colorToHSV(color, hsv);
        hsv[2] *= 1.4f; // value component
        color = Color.HSVToColor(hsv);
        return color;
    }

    public static int getAlphaColor(int color, int alpha) {
        float[] hsv = new float[3];
        Color.colorToHSV(color, hsv);
        color = Color.HSVToColor(alpha,hsv);
        return color;
    }

    public static VideoMetadata retrieveMetadata(Video video, Context context){
        return retrieveMetadata(video, context, null);
    }

    public static VideoMetadata retrieveMetadata(Video video, Context context, Map<String, String> headers){
        String startingPath= video.getFilePath();
        String streamingPath = startingPath;
        if (streamingPath == null) return null;
        if (log.isDebugEnabled()) log.debug("retrieveMetadata: path={} headers={}", streamingPath, headers != null ? headers.keySet() : "none");
        //first, look for upnp streaming uri
        if(streamingPath.startsWith("upnp")&&video!=null){
            StreamUriFinder streamUriFinder = new StreamUriFinder(video.getFileUri(),context);
            Uri uri= streamUriFinder.start_blocking();
            Device device = UpnpServiceManager.getSingleton(context).getDeviceByKey_blocking(Integer.parseInt(video.getFileUri().getHost()),1000);
            if(device!=null) {
                String friendlyName = UpnpServiceManager.getDeviceFriendlyName(device);
                if(friendlyName!=null){
                    video.setFriendlyPath("upnp://" + friendlyName + "/" + FileUtils.getName(video.getFileUri()));
                }
            }
            if(uri != null){
                video.setStreamingUri(uri);
                streamingPath = uri.toString();
            }
            else {
                // failed to get streaming uri
                return new VideoMetadata(); //return empty metadata
            }
        }

        // Special SMB case: Checking if the file exist.
        // We do not call fillFromRetriever() when the file does not exist because we see it block forever on Android TV
        // if called two times with unexisting files (looks like a problem in SmbProxy.java, maybe due to
        // lower layers because we do not see it on some devices)
        if (streamingPath.startsWith("smb")) {
            FileEditor editor = FileEditorFactoryWithUpnp.getFileEditorForUrl(Uri.parse(streamingPath), null);
            if (!editor.exists()) {
                return new VideoMetadata(); //return empty metadata
            }
        }
        // Get metadata from file
        String resolvedPath = resolveAuthenticatedStreamPath(context, streamingPath, headers);
        if (resolvedPath.equals(streamingPath)) {
            headers = ensureAuthHeadersForHttp(context, streamingPath, headers);
            resolvedPath = encodeHttpUrlIfNeeded(streamingPath);
        } else {
            headers = null;
        }
        VideoMetadata videoMetaData = new VideoMetadata(resolvedPath);
        videoMetaData.fillFromRetriever(context, headers);
        return videoMetaData;

    }

    private static final java.util.concurrent.ConcurrentHashMap<String, String> sWebdavMountPrefixCache =
            new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.concurrent.ConcurrentHashMap<String, String> sResolvedStreamPathCache =
            new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.concurrent.ConcurrentHashMap<String, Map<String, String>> sAuthHeadersCache =
            new java.util.concurrent.ConcurrentHashMap<>();
    private static volatile boolean sPrefixPrefsLoaded = false;
    private static volatile boolean sCredentialsLoaded = false;

    public static void invalidateStreamAuthCache() {
        sResolvedStreamPathCache.clear();
        sAuthHeadersCache.clear();
        sWebdavMountPrefixCache.clear();
        sCredentialsLoaded = false;
    }

    private static void ensurePrefixPrefsLoaded(Context context) {
        if (sPrefixPrefsLoaded || context == null) return;
        sPrefixPrefsLoaded = true;
        try {
            android.content.SharedPreferences sp = context.getApplicationContext()
                    .getSharedPreferences("lucent_webdav_prefix_cache", Context.MODE_PRIVATE);
            for (Map.Entry<String, ?> e : sp.getAll().entrySet()) {
                if (e.getValue() instanceof String) {
                    sWebdavMountPrefixCache.putIfAbsent(e.getKey(), (String) e.getValue());
                }
            }
        } catch (Throwable ignored) {}
    }

    private static void ensureCredentialsLoaded(Context context, NetworkCredentialsDatabase ncd) {
        if (!sCredentialsLoaded) {
            ncd.loadCredentials(context);
            sCredentialsLoaded = true;
        }
    }

    /**
     * When an http(s):// library URI has stored server credentials in NetworkCredentialsDatabase
     * and no explicit custom HTTP headers, route it via webdav(s):// so Archos's SmbProxy /
     * WebdavFileEditor handles Basic Auth, range-seeking, and unencoded characters natively.
     * Also discovers any WebDAV mount prefix (e.g. /webdav/family_ott) if the server returns 404
     * at the root path.
     */
    public static String resolveAuthenticatedStreamPath(Context context, String uriString, Map<String, String> existingHeaders) {
        if (context == null || TextUtils.isEmpty(uriString)) {
            return uriString;
        }
        if (existingHeaders != null && !existingHeaders.isEmpty()) {
            return uriString;
        }
        String cachedResolved = sResolvedStreamPathCache.get(uriString);
        if (cachedResolved != null) {
            return cachedResolved;
        }
        String lower = uriString.toLowerCase(java.util.Locale.ROOT);
        boolean isHttps = lower.startsWith("https://") || lower.startsWith("webdavs://");
        boolean isHttp = lower.startsWith("http://") || lower.startsWith("webdav://");
        if (!isHttp && !isHttps) {
            return uriString;
        }
        try {
            ensurePrefixPrefsLoaded(context);
            NetworkCredentialsDatabase ncd = NetworkCredentialsDatabase.getInstance();
            ensureCredentialsLoaded(context, ncd);
            NetworkCredentialsDatabase.Credential cred = ncd.getCredential(uriString);
            if (cred != null && !TextUtils.isEmpty(cred.getUsername())) {
                String httpEquivalent = isHttps
                        ? "https://" + uriString.substring(lower.startsWith("webdavs://") ? 10 : 8)
                        : "http://" + uriString.substring(lower.startsWith("webdav://") ? 9 : 7);
                Uri parsed = Uri.parse(httpEquivalent);
                String authority = parsed.getEncodedAuthority();
                String rawPath = parsed.getPath();
                if (rawPath == null) rawPath = "";
                String prefix = "";
                if (!TextUtils.isEmpty(authority) && !rawPath.startsWith("/webdav/")) {
                    String origin = (isHttps ? "https://" : "http://") + authority;
                    prefix = resolveWebdavMountPrefix(context, origin, httpEquivalent, rawPath,
                            cred.getUsername(), cred.getPassword());
                }
                String rest = uriString.substring(
                        lower.startsWith("webdavs://") ? 10 :
                        (lower.startsWith("webdav://") ? 9 :
                        (lower.startsWith("https://") ? 8 : 7)));
                if (!TextUtils.isEmpty(prefix) && !TextUtils.isEmpty(authority)) {
                    int slashIdx = rest.indexOf('/');
                    if (slashIdx >= 0) {
                        rest = rest.substring(0, slashIdx) + prefix + rest.substring(slashIdx);
                    }
                }
                String schemeReplaced = (isHttps ? "webdavs://" : "webdav://") + rest;
                sResolvedStreamPathCache.put(uriString, schemeReplaced);
                android.util.Log.i("LucentAuthHttp", "Routing authenticated HTTP via WebDAV proxy: " + schemeReplaced);
                return schemeReplaced;
            }
        } catch (Throwable t) {
            log.warn("resolveAuthenticatedStreamPath failed for {}", uriString, t);
        }
        return uriString;
    }

    private static String resolveWebdavMountPrefix(Context context, String origin, String httpUrl,
                                                   String rawPath, String username, String password) {
        String cached = sWebdavMountPrefixCache.get(origin);
        if (cached != null) {
            return cached;
        }
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            return "";
        }
        String creds = username + ":" + (password != null ? password : "");
        String authHeader = "Basic " + Base64.encodeToString(
                creds.getBytes(java.nio.charset.StandardCharsets.UTF_8), Base64.NO_WRAP);
        int directCode = probeRangeStatus(encodeHttpUrlIfNeeded(httpUrl), authHeader);
        if (directCode == 200 || directCode == 206) {
            sWebdavMountPrefixCache.put(origin, "");
            try {
                context.getApplicationContext().getSharedPreferences("lucent_webdav_prefix_cache", Context.MODE_PRIVATE)
                        .edit().putString(origin, "").apply();
            } catch (Throwable ignored) {}
            return "";
        }
        if (directCode == 404 && !TextUtils.isEmpty(rawPath)) {
            java.util.List<String> candidates = new java.util.ArrayList<>();
            try {
                String savedPath = androidx.preference.PreferenceManager.getDefaultSharedPreferences(context)
                        .getString("NET_LATEST_PATH", null);
                if (!TextUtils.isEmpty(savedPath) && !"/".equals(savedPath)) {
                    candidates.add(savedPath.endsWith("/") ? savedPath.substring(0, savedPath.length() - 1) : savedPath);
                }
            } catch (Throwable ignored) {}
            if (!candidates.contains("/webdav/family_ott")) {
                candidates.add("/webdav/family_ott");
            }
            String normalizedRelPath = rawPath.startsWith("/") ? rawPath : ("/" + rawPath);
            for (String candidate : candidates) {
                String probeUrl = encodeHttpUrlIfNeeded(origin + candidate + normalizedRelPath);
                int code = probeRangeStatus(probeUrl, authHeader);
                if (code == 200 || code == 206) {
                    android.util.Log.i("LucentAuthHttp", "Discovered WebDAV mount prefix for " + origin + " -> " + candidate);
                    sWebdavMountPrefixCache.put(origin, candidate);
                    try {
                        context.getApplicationContext().getSharedPreferences("lucent_webdav_prefix_cache", Context.MODE_PRIVATE)
                                .edit().putString(origin, candidate).apply();
                    } catch (Throwable ignored) {}
                    return candidate;
                }
            }
        }
        return "";
    }

    private static int probeRangeStatus(String urlString, String authHeader) {
        java.net.HttpURLConnection conn = null;
        try {
            java.net.URL url = new java.net.URL(urlString);
            conn = (java.net.HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(3000);
            conn.setReadTimeout(3000);
            conn.setRequestProperty("Authorization", authHeader);
            conn.setRequestProperty("Range", "bytes=0-0");
            return conn.getResponseCode();
        } catch (Throwable t) {
            return -1;
        } finally {
            if (conn != null) {
                try { conn.disconnect(); } catch (Throwable ignored) {}
            }
        }
    }

    /**
     * Percent-encodes spaces and brackets in raw HTTP/HTTPS URLs (without double-encoding %XX)
     * so native FFmpeg/libavformat HTTP requests never send malformed spaces in the request line.
     */
    public static String encodeHttpUrlIfNeeded(String url) {
        if (TextUtils.isEmpty(url)) {
            return url;
        }
        String lower = url.toLowerCase(java.util.Locale.ROOT);
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
            return url;
        }
        return url.replace(" ", "%20").replace("[", "%5B").replace("]", "%5D");
    }

    /**
     * Attaches Basic Authorization headers from NetworkCredentialsDatabase when accessing
     * authenticated HTTP/HTTPS library streams that have no explicit Authorization header.
     */
    public static Map<String, String> ensureAuthHeadersForHttp(Context context, String uriString, Map<String, String> existing) {
        if (context == null || TextUtils.isEmpty(uriString)) {
            return existing;
        }
        String lower = uriString.toLowerCase(java.util.Locale.ROOT);
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
            return existing;
        }
        if (existing != null && existing.containsKey("Authorization")) {
            return existing;
        }
        Map<String, String> cachedAuth = sAuthHeadersCache.get(uriString);
        if (cachedAuth != null) {
            if (existing == null || existing.isEmpty()) {
                return cachedAuth;
            }
            Map<String, String> merged = new HashMap<>(existing);
            merged.putAll(cachedAuth);
            return merged;
        }
        try {
            NetworkCredentialsDatabase ncd = NetworkCredentialsDatabase.getInstance();
            ensureCredentialsLoaded(context, ncd);
            NetworkCredentialsDatabase.Credential cred = ncd.getCredential(uriString);
            if (cred != null && !TextUtils.isEmpty(cred.getUsername())) {
                String pass = cred.getPassword() != null ? cred.getPassword() : "";
                String token = cred.getUsername() + ":" + pass;
                String encoded = Base64.encodeToString(token.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
                Map<String, String> authOnly = new HashMap<>();
                authOnly.put("Authorization", "Basic " + encoded);
                sAuthHeadersCache.put(uriString, authOnly);
                Map<String, String> out = existing != null ? new HashMap<>(existing) : new HashMap<>();
                out.putAll(authOnly);
                android.util.Log.i("LucentAuthHttp", "Attached Basic Auth for " + uriString + " user=" + cred.getUsername());
                return out;
            }
            android.util.Log.w("LucentAuthHttp", "No credential found in NetworkCredentialsDatabase for " + uriString);
        } catch (Throwable t) {
            log.warn("ensureAuthHeadersForHttp failed for {}", uriString, t);
        }
        return existing;
    }
    
    public static String getShortDecoder(VideoMetadata videoMetadata, Resources resources, int playerType){
        VideoMetadata.VideoTrack video = videoMetadata.getVideoTrack();
        int videoDecoderStringResId = -1;
        if (playerType == IMediaPlayer.TYPE_AVOS  && video != null) {
            switch (video.decoder) {
                case LibAvos.MP_DECODER_SW:            videoDecoderStringResId = R.string.dec_sw; break;
                case LibAvos.MP_DECODER_HW_OMX:
                case LibAvos.MP_DECODER_HW_OMXPLUS:
                case LibAvos.MP_DECODER_HW_OMXCODEC:
                case LibAvos.MP_DECODER_HW_MEDIACODEC: videoDecoderStringResId = R.string.dec_hw; break;
                default: break;
            }
        }
        else if (playerType == IMediaPlayer.TYPE_ANDROID) {
            videoDecoderStringResId = R.string.dec_unknown;
        }
        if(videoDecoderStringResId==-1)
            return null;
        return resources.getString(videoDecoderStringResId);
    }

    public static String getDecoder(VideoMetadata videoMetadata, Resources resources, int playerType){
        // Video Decoder (only when launched from player)
        VideoMetadata.VideoTrack video = videoMetadata.getVideoTrack();
        int videoDecoderStringResId = -1;
        if (playerType == IMediaPlayer.TYPE_AVOS  && video != null) {
            switch (video.decoder) {
                case LibAvos.MP_DECODER_SW:            videoDecoderStringResId = R.string.dec_sw; break;
                case LibAvos.MP_DECODER_HW_OMX:        videoDecoderStringResId = R.string.dec_hw_omx; break;
                case LibAvos.MP_DECODER_HW_OMXPLUS:    videoDecoderStringResId = R.string.dec_hw_omxplus; break;
                case LibAvos.MP_DECODER_HW_OMXCODEC:   videoDecoderStringResId = R.string.dec_hw_omxcodec; break;
                case LibAvos.MP_DECODER_HW_MEDIACODEC: videoDecoderStringResId = R.string.dec_hw_mediacodec; break;
                default: break;
            }
        }
        else if (playerType == IMediaPlayer.TYPE_ANDROID) {
            videoDecoderStringResId = R.string.dec_android;
        }
        if(videoDecoderStringResId==-1)
            return null;
        return resources.getString(videoDecoderStringResId);
    }
    public static CharSequence getAudioTrackString(VideoMetadata videoMetadata, Resources resources, Context c ) {
        // Audio track(s)
        int audioTrackNb = videoMetadata.getAudioTrackNb();
        if (audioTrackNb > 0) {
            StringBuilder sb = new StringBuilder();
            boolean isRtl = c.getResources().getConfiguration().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
            String dirMarker = isRtl ? "\u200F" : "\u200E";

            for (int i = 0; i < audioTrackNb; i++) {
                if (i > 0) {
                    sb.append("<br>");
                }
                sb.append(dirMarker);
                VideoMetadata.AudioTrack audio = videoMetadata.getAudioTrack(i);
                if (audioTrackNb == 1) {  // name of the track only if there is only one
                    String language = generateTrackName(c, audio.name, audio.language, null, audio.disposition, true);
                    if (!language.isEmpty()) sb.append(language).append(SEP); // avoid adding space if language is unknown
                }
                if (audioTrackNb > 1) {  // number and name of the track only if there are more than one track
                    sb.append(Integer.toString(i + 1)).append('.').append(SEP);
                    String language = generateTrackName(c, audio.name, audio.language, null, audio.disposition, true);
                    if (!language.isEmpty()) sb.append(language).append(SEP); // avoid adding space if language is unknown
                }
                sb.append(audio.format).append(SEP);
                sb.append(audio.channels).append(SEP);
                if (audio.bitRate > 0) {
                    sb.append(audio.bitRate).append("kb/s").append(SEP);
                }
                sb.append(audio.sampleRate).append("Hz").append(SEP);
                if (audio.vbr) {
                    sb.append(resources.getText(R.string.info_audio_vbr)).append(SEP);
                }
            }
            return HtmlCompat.fromHtml(sb.toString(), HtmlCompat.FROM_HTML_MODE_LEGACY);
        } else {
            return null;
        }

    }
    public static String getVideoTrackString(VideoMetadata videoMetadata, Resources resources ){

        VideoMetadata.VideoTrack video = videoMetadata.getVideoTrack();
        StringBuilder sb = new StringBuilder();
        sb.append(video.format).append(SEP);

        String profileName = VideoMetadata.getH264ProfileName(video.profile);
        if (profileName != null) {
            if (video.level != 0) {
                sb.append('(').append(profileName).append(' ').append(video.level/(double)10).append(')').append(SEP);
            } else {
                sb.append('(').append(profileName).append(')').append(SEP);
            }
        }
        sb.append(videoMetadata.getVideoWidth()).append('x').append(videoMetadata.getVideoHeight()).append(SEP);

        if (video.bitRate != 0)
            sb.append(video.bitRate).append("kb/s").append(SEP);
        if (video.fpsRate > 0 && video.fpsScale >0) {
            NumberFormat format = new DecimalFormat("#0.###");
            double dFps = (double) video.fpsRate / (double) video.fpsScale;
            String sFps = format.format(dFps);
            sb.append(sFps).append("fps").append(SEP);
        } else if (video.fps > 0)
            sb.append(video.fps).append("fps").append(SEP);

        switch (video.s3dMode) {
            case VideoStore.Video.VideoColumns.ARCHOS_STEREO_3D_TB:       sb.append("3D-TB"); break;
            case VideoStore.Video.VideoColumns.ARCHOS_STEREO_3D_SBS:      sb.append("3D-SBS"); break;
            case VideoStore.Video.VideoColumns.ARCHOS_STEREO_3D_ANAGLYPH: sb.append("3D-Anaglyph"); break;
            case VideoStore.Video.VideoColumns.ARCHOS_STEREO_3D_UNKNOWN:  sb.append("3D"); break;
            default: break;
        }

        return sb.toString();

    }
}
