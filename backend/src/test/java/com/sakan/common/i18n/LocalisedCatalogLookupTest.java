package com.sakan.common.i18n;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import com.sakan.support.tags.RegressionTest;
import com.sakan.support.tags.UnitTest;

@UnitTest
@RegressionTest
@ExtendWith(MockitoExtension.class)
class LocalisedCatalogLookupTest {

    @Mock
    private JdbcTemplate jdbc;

    private LocalisedCatalogLookup lookup;

    @BeforeEach
    void setUp() {
        lookup = new LocalisedCatalogLookup(jdbc);
    }

    @Test
    void emptyOrNullInputs_skipDatabaseQueries() {
        assertNull(lookup.findLocationName(null, true));
        assertTrue(lookup.findLocationNames(null, true).isEmpty());
        assertTrue(lookup.findLocationNames(List.of(), false).isEmpty());
        assertTrue(lookup.findAmenityNames(null, true).isEmpty());
        assertTrue(lookup.findAmenityNames(List.of(), false).isEmpty());
        assertTrue(lookup.findAmenityNamesByPropertyIds(null, true).isEmpty());
        assertEquals(LocalisedCatalogLookup.LocalisedNames.EMPTY, lookup.findNamesForProperty(null, true));
        verifyNoInteractions(jdbc);
    }

    @Test
    @SuppressWarnings("unchecked")
    void findAmenityNames_returnsMappedNames() {
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class)))
                .thenReturn(List.of("مسبح", "أمن"));

        List<String> result = lookup.findAmenityNames(List.of(1L, 2L), true);

        assertEquals(List.of("مسبح", "أمن"), result);
    }
}
