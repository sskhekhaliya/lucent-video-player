package com.archos.mediacenter.video.sync;

import java.security.SecureRandom;
import java.util.UUID;

/**
 * Generates unique Server IDs (e.g. srv_3a9f8b1c...) for Lucent shared servers.
 */
public final class ServerIdGenerator {

    private static final String PREFIX = "srv_";
    private static final String ALPHABET = "0123456789abcdefghijklmnopqrstuvwxyz";
    private static final SecureRandom RANDOM = new SecureRandom();

    private ServerIdGenerator() {}

    /**
     * Generates a random CUID-style server identifier (e.g. srv_9f8a2b3c4d5e).
     */
    public static String generateServerId() {
        StringBuilder sb = new StringBuilder(PREFIX);
        // 16 random alphanumeric characters
        for (int i = 0; i < 16; i++) {
            sb.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return sb.toString();
    }

    /**
     * Generates a deterministic server ID based on the server host and root path.
     * Normalizes protocol (http -> webdav) and strips trailing slashes to guarantee
     * an identical Server ID across all family devices regardless of trailing slashes or scheme variations.
     */
    public static String generateDeterministicId(String protocol, String host, int port, String path) {
        String normProto = (protocol != null) ? protocol.toLowerCase() : "webdav";
        if ("http".equals(normProto)) normProto = "webdav";
        else if ("https".equals(normProto)) normProto = "webdavs";

        String normHost = (host != null) ? host.toLowerCase() : "localhost";

        String normPath = (path != null) ? path : "";
        while (normPath.endsWith("/") && normPath.length() > 0) {
            normPath = normPath.substring(0, normPath.length() - 1);
        }
        if (!normPath.isEmpty() && !normPath.startsWith("/")) {
            normPath = "/" + normPath;
        }

        String input = (normProto + "://" + normHost + ":" + port + "/" + normPath).toLowerCase();
        return PREFIX + UUID.nameUUIDFromBytes(input.getBytes()).toString().replace("-", "").substring(0, 16);
    }
}
