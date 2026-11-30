package com.sakan.common.i18n;

import java.util.Locale;

import org.springframework.http.HttpHeaders;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

public final class AcceptLanguageResolver {

    private AcceptLanguageResolver() {
    }

    public static boolean prefersArabic(String acceptLanguage) {
        if (acceptLanguage == null || acceptLanguage.isBlank()) {
            return false;
        }
        try {
            for (Locale.LanguageRange range : Locale.LanguageRange.parse(acceptLanguage)) {
                if (range.getWeight() <= 0) {
                    continue;
                }
                String language = Locale.forLanguageTag(range.getRange()).getLanguage();
                if ("ar".equals(language)) {
                    return true;
                }
                if ("en".equals(language)) {
                    return false;
                }
            }
            return false;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    public static boolean prefersArabicFromCurrentRequest() {
        var attributes = RequestContextHolder.getRequestAttributes();
        if (attributes instanceof ServletRequestAttributes servletAttributes) {
            return prefersArabic(servletAttributes.getRequest().getHeader(HttpHeaders.ACCEPT_LANGUAGE));
        }
        return false;
    }

    public static String pick(String en, String ar, boolean arabic) {
        if (arabic && ar != null && !ar.isBlank()) {
            return ar;
        }
        return en;
    }
}
