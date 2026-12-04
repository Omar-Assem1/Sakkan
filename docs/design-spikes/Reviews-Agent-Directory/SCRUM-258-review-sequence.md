# SCRUM-258 — Draft Review Submission Sequence

**Status:** draft for M3 design review; validates against the current product requirements, not an implemented API.

## Successful submission

1. Tenant opens a completed viewing or contract and selects **Review agent**.
2. Frontend submits context type, context ID, rating (1–5), and optional comment. It does not submit `reviewerUserId` or a trusted agent ID.
3. API requires authentication and resolves the reviewer from the current principal.
4. `AgentReviewService` validates the score and comment length, then checks that the context is completed, belongs to the reviewer, and identifies the agent who represented the interaction.
5. Service rejects a duplicate review for the agreed uniqueness scope.
6. `AgentReviewRepository` saves the review with timestamps.
7. API returns the created review; the client refreshes its profile/directory view.
8. Directory queries derive average rating and review count from eligible, non-archived reviews. No denormalized average is required for the first implementation.

## Failure paths

- Anonymous request → `401`.
- Context missing, not completed, or belongs to another tenant → `404` or `403` per the agreed API convention.
- Context cannot be tied to the specified agent → reject; do not trust a client-supplied agent ID.
- Rating outside 1–5 or comment too long → `400` validation response.
- Duplicate review → conflict response.
- Agent/profile not public or disabled → omit from public directory or return not found, according to the directory policy.

## Design questions for review

- Decide review uniqueness (per context versus per agent).
- Decide how contract context preserves the historical agent assignment.
- Decide moderation, editing, archiving, and author display privacy.
- Define deterministic sort behavior for ties and unrated agents.

## Draft sequence

```mermaid
sequenceDiagram
    actor Tenant
    participant UI as Sakan UI
    participant API as Review API
    participant Service as AgentReviewService
    participant Context as Viewing/Contract lookup
    participant Repo as AgentReviewRepository
    Tenant->>UI: Submit rating and optional comment
    UI->>API: POST review with context type and ID
    API->>Service: reviewer from authenticated principal + request
    Service->>Context: Verify completed context and reviewer
    Context-->>Service: Eligible interaction and represented agent
    Service->>Repo: Check duplicate and save review
    Repo-->>Service: Persisted review
    Service-->>API: Review response
    API-->>UI: 201 Created
    UI-->>Tenant: Show confirmation
```

