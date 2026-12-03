# Flyway Migration Notes — SKN-58 (`SCRUM-240`)

No new Flyway migration was required for SKN-58 (`NFR-07`).

Both `location` (`name_en`, `name_ar`) and `amenity` (`name_en`, `name_ar`) in `V1__baseline_schema.sql` already store English and Arabic names. `LocalisedCatalogLookup` queries those columns directly and selects `name_ar` when `Accept-Language` resolves to Arabic (falling back to `name_en` when `name_ar` is missing or blank).
