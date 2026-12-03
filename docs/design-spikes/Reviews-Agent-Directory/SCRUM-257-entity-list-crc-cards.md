# SCRUM-257 — Reviews and Agent Directory Entity List / CRC Cards

**Status:** design proposal for Milestone 3; not a production schema decision.

## Requirements in scope

- **FR-45:** After a completed viewing or contract, a tenant may review the agent with a 1–5 star rating and comment.
- **FR-46:** Agents have public profiles with average rating and review history.
- **FR-47:** Buyers and tenants can browse agents sorted by rating.

## Current code anchors

- Agents are users with the `AGENT` role (`User` / `RoleName`); there is no separate agent domain entity yet.
- Listings carry a nullable `agentId` (`Property`).
- A viewing can establish a completed viewing context.
- Contracts currently store `propertyId`, `ownerId`, and `tenantId`, but no agent snapshot. A review after a contract therefore needs an agreed way to identify the agent who represented the transaction.
- The `review` module is currently a package placeholder; this spike proposes the first domain model.

## Candidate entity list

### AgentReview

| Field | Type | Purpose |
|---|---|---|
| `id` | `Long` | Review identifier |
| `reviewerUserId` | `Long` | Tenant/reviewer identity |
| `agentUserId` | `Long` | Reviewed agent identity |
| `contextType` | enum: `VIEWING`, `CONTRACT` | Source that proves eligibility |
| `contextId` | `Long` | Completed viewing or contract identifier |
| `rating` | integer 1–5 | Rating value |
| `comment` | nullable string | Optional review text |
| `createdAt`, `updatedAt` | `Instant` | Audit timestamps |
| `archived` | boolean | Preserve review history when hiding/removing it |

Candidate database rule: unique `(reviewerUserId, contextType, contextId)` so one completed interaction cannot generate duplicate reviews. Validate that the context belongs to the reviewer and resolves to the specified agent; keep the source check in a service using narrow viewing/contract lookup interfaces.

### AgentProfile (optional)

Use only if Milestone 3 requires agent-authored public profile data such as bio or photo. Key it by `userId`. If the profile contains only existing user fields and derived review statistics, avoid a second table and build the directory as a projection over `User` with the `AGENT` role.

### AgentDirectoryEntry (read model, not necessarily a table)

Candidate projection: `agentUserId`, `username/displayName`, optional public profile fields, `averageRating`, `reviewCount`, and recent visible reviews. Average rating should be derived from non-archived reviews, with deterministic rating sort and a stable secondary sort.

## CRC cards

### AgentReview

- **Responsibilities:** retain rating/comment and reviewer/agent/context identity; represent one review per eligible completed interaction; preserve timestamps and archive state.
- **Collaborators:** `User` (reviewer and agent), completed `Viewing`, `Contract`, `AgentReviewRepository`.

### AgentReviewService

- **Responsibilities:** authorize the tenant; verify completed context and represented agent; enforce 1–5 score and duplicate rules; create/archive review; produce localized review response.
- **Collaborators:** `CurrentUserProvider`, `ViewingEligibilityLookup`, `ContractEligibilityLookup`, `AgentReviewRepository`, `Status/ProblemDetail` error mapping.

### AgentDirectoryService

- **Responsibilities:** return enabled agents with public summary and derived rating; filter/sort/page directory; return profile and review history.
- **Collaborators:** `UserRepository`, `AgentReviewRepository`, `AgentProfileRepository` only if an `AgentProfile` is approved.

## Decisions still needed before implementation

1. Can a tenant review once per completed viewing and once per contract, or only once per agent?
2. Does contract review target the agent at signing time? If yes, add an immutable `agentId` snapshot to Contract or another durable association; reading the current property agent may misattribute a historical review.
3. Are reviews editable, archivable, or subject to moderation? Who can hide one?
4. Is `username` public, or should a separate display name be collected for agents?
5. How should unrated agents sort relative to rated agents, and how many decimal places should the average display?

These questions should be decided with the M3 product/design owner before migrations are written.
