package com.flexcodelabs.flextuma.core.helpers;

import java.net.URI;

/** Validates the customer endpoints Flextuma relays webhook events to. */
public final class HttpsUrlValidator {
    private HttpsUrlValidator() {
    }

    /** Throws when {@code url} is set but is not an absolute HTTPS URL; blank values pass. */
    public static void requireHttpsIfPresent(String url, String fieldName) {
        if (url == null || url.isBlank()) {
            return;
        }
        if (!isAbsoluteHttps(url)) {
            throw new IllegalArgumentException(fieldName + " must be an absolute HTTPS URL");
        }
    }

    private static boolean isAbsoluteHttps(String url) {
        try {
            URI uri = URI.create(url.trim());
            return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
