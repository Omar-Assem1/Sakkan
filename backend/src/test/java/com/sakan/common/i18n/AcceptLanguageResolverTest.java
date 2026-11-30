package com.sakan.common.i18n;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.sakan.support.tags.RegressionTest;
import com.sakan.support.tags.UnitTest;

@UnitTest
@RegressionTest
class AcceptLanguageResolverTest {

    @Test
    void prefersArabic_returnsFalseWhenHeaderMissingOrBlank() {
        assertFalse(AcceptLanguageResolver.prefersArabic(null));
        assertFalse(AcceptLanguageResolver.prefersArabic(""));
        assertFalse(AcceptLanguageResolver.prefersArabic("   "));
    }

    @Test
    void prefersArabic_returnsFalseForUnsupportedLanguage() {
        assertFalse(AcceptLanguageResolver.prefersArabic("fr"));
        assertFalse(AcceptLanguageResolver.prefersArabic("de-DE,fr;q=0.8"));
    }

    @Test
    void prefersArabic_respectsQualityValues() {
        assertTrue(AcceptLanguageResolver.prefersArabic("ar;q=0.9,en;q=0.8"));
        assertFalse(AcceptLanguageResolver.prefersArabic("en;q=0.9,ar;q=0.8"));
        assertTrue(AcceptLanguageResolver.prefersArabic("fr-FR;q=0.9,ar-EG;q=0.7,en;q=0.5"));
    }

    @Test
    void pickLocalized_fallsBackToEnglishWhenArabicMissingOrBlank() {
        assertEquals("Zamalek", AcceptLanguageResolver.pick("Zamalek", null, true));
        assertEquals("Zamalek", AcceptLanguageResolver.pick("Zamalek", "   ", true));
        assertEquals("الزمالك", AcceptLanguageResolver.pick("Zamalek", "الزمالك", true));
        assertEquals("Zamalek", AcceptLanguageResolver.pick("Zamalek", "الزمالك", false));
    }
}
