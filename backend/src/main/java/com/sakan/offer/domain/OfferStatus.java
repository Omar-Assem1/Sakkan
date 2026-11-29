package com.sakan.offer.domain;

/** Lifecycle states shared by offer submission and the follow-up negotiation stories. */
public enum OfferStatus {
    PENDING,
    COUNTERED,
    ACCEPTED,
    REJECTED,
    EXPIRED
}
