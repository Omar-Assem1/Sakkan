package com.sakan.offer.repository;

import java.util.Collection;

import org.springframework.data.jpa.repository.JpaRepository;

import com.sakan.offer.domain.Offer;
import com.sakan.offer.domain.OfferStatus;

public interface OfferRepository extends JpaRepository<Offer, Long> {

    boolean existsByBuyerIdAndPropertyIdAndStatusInAndArchivedFalse(
            Long buyerId, Long propertyId, Collection<OfferStatus> activeStatuses);
}
