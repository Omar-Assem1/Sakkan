package com.sakan.common.i18n;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class LocalisedCatalogLookup {

    private final JdbcTemplate jdbc;

    public LocalisedCatalogLookup(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Map<Long, String> findLocationNames(Collection<Long> locationIds, boolean arabic) {
        if (locationIds == null || locationIds.isEmpty()) {
            return Map.of();
        }
        List<Long> ids = locationIds.stream().filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        String placeholders = String.join(",", Collections.nCopies(ids.size(), "?"));
        String sql = "SELECT id, name_en, name_ar FROM location WHERE id IN (" + placeholders + ")";
        Map<Long, String> result = new HashMap<>();
        jdbc.query(sql, rs -> {
            long id = rs.getLong("id");
            String name = AcceptLanguageResolver.pick(rs.getString("name_en"), rs.getString("name_ar"), arabic);
            result.put(id, name);
        }, ids.toArray());
        return result;
    }

    public String findLocationName(Long locationId, boolean arabic) {
        if (locationId == null) {
            return null;
        }
        return findLocationNames(List.of(locationId), arabic).get(locationId);
    }

    public Map<Long, List<String>> findAmenityNamesByPropertyIds(Collection<Long> propertyIds, boolean arabic) {
        if (propertyIds == null || propertyIds.isEmpty()) {
            return Map.of();
        }
        List<Long> ids = propertyIds.stream().filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        String placeholders = String.join(",", Collections.nCopies(ids.size(), "?"));
        String sql = "SELECT pa.property_id, a.name_en, a.name_ar "
                + "FROM property_amenity pa "
                + "JOIN amenity a ON a.id = pa.amenity_id "
                + "WHERE pa.property_id IN (" + placeholders + ") "
                + "ORDER BY a.id";
        Map<Long, List<String>> result = new HashMap<>();
        jdbc.query(sql, rs -> {
            long propertyId = rs.getLong("property_id");
            String name = AcceptLanguageResolver.pick(rs.getString("name_en"), rs.getString("name_ar"), arabic);
            if (name != null) {
                result.computeIfAbsent(propertyId, ignored -> new ArrayList<>()).add(name);
            }
        }, ids.toArray());
        return result;
    }

    public List<String> findAmenityNames(Collection<Long> amenityIds, boolean arabic) {
        if (amenityIds == null || amenityIds.isEmpty()) {
            return List.of();
        }
        List<Long> ids = amenityIds.stream().filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            return List.of();
        }
        String placeholders = String.join(",", Collections.nCopies(ids.size(), "?"));
        String sql = "SELECT name_en, name_ar FROM amenity WHERE id IN (" + placeholders + ") ORDER BY id";
        return jdbc.query(sql, (rs, rowNum) ->
                AcceptLanguageResolver.pick(rs.getString("name_en"), rs.getString("name_ar"), arabic),
                ids.toArray());
    }

    public LocalisedNames findNamesForProperty(Long propertyId, boolean arabic) {
        if (propertyId == null) {
            return LocalisedNames.EMPTY;
        }
        List<String> locations = jdbc.query(
                "SELECT l.name_en, l.name_ar FROM property p JOIN location l ON l.id = p.location_id WHERE p.id = ?",
                (rs, rowNum) -> AcceptLanguageResolver.pick(rs.getString("name_en"), rs.getString("name_ar"), arabic),
                propertyId);
        String locationName = locations.isEmpty() ? null : locations.getFirst();
        List<String> amenities = findAmenityNamesByPropertyIds(List.of(propertyId), arabic)
                .getOrDefault(propertyId, List.of());
        return new LocalisedNames(locationName, amenities);
    }

    public record LocalisedNames(String locationName, List<String> amenityNames) {
        public static final LocalisedNames EMPTY = new LocalisedNames(null, List.of());
    }
}
