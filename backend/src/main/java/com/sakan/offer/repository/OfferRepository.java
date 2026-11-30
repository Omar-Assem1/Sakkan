package com.sakan.offer.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.sakan.offer.domain.Offer;
import com.sakan.offer.domain.OfferStatus;

public interface OfferRepository extends JpaRepository<Offer, Long> {

    boolean existsByBuyerIdAndPropertyIdAndStatusInAndArchivedFalse(
            Long buyerId, Long propertyId, Collection<OfferStatus> activeStatuses);

    List<Offer> findByBuyerIdAndArchivedFalseOrderByCreatedAtDesc(Long buyerId);

    List<Offer> findByPropertyIdInAndArchivedFalseOrderByCreatedAtDesc(Collection<Long> propertyIds);

    @Modifying
    @Query("update Offer o set o.status = com.sakan.offer.domain.OfferStatus.EXPIRED "
            + "where o.archived = false and o.status in (com.sakan.offer.domain.OfferStatus.PENDING, "
            + "com.sakan.offer.domain.OfferStatus.COUNTERED) and o.expiresAt <= :now")
    int expireOffers(@Param("now") java.time.Instant now);
}
