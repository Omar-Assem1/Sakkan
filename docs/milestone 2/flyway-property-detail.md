# Flyway Migration Notes — SKN-59 (`SCRUM-244`)

No new Flyway migration was required for SKN-59.

The property detail endpoint (`GET /api/properties/{id}`) reads:
- Listing fields and status from `property` (`V1__baseline_schema.sql`)
- Ordered gallery images from `property_image` (`V22__create_property_images.sql`)
- Contact phone from `users.phone` (`V1__baseline_schema.sql`), preferring the assigned agent when present and falling back to the listing owner.
