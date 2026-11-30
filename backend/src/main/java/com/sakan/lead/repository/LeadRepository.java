package com.sakan.lead.repository;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.sakan.lead.domain.Lead;
import com.sakan.lead.domain.LeadStatus;
import com.sakan.lead.dto.LeadResponse;

public interface LeadRepository extends JpaRepository<Lead, Long> {

    /**
     * Lists leads for properties owned or managed by {@code actorId}, optionally filtered by status.
     */
    @Query("""
            select new com.sakan.lead.dto.LeadResponse(
                l.id,
                l.propertyId,
                p.title,
                l.userId,
                u.username,
                u.email,
                u.phone,
                l.status,
                l.createdAt,
                l.updatedAt
            )
            from Lead l
            join Property p on p.id = l.propertyId
            left join User u on u.id = l.userId
            where (p.ownerId = :actorId or p.agentId = :actorId)
              and (:status is null or l.status = :status)
            """)
    Page<LeadResponse> findInboxForOwnerOrAgent(
            @Param("actorId") Long actorId,
            @Param("status") LeadStatus status,
            Pageable pageable);

    /** Returns the full inbox projection for a single lead by id. */
    @Query("""
            select new com.sakan.lead.dto.LeadResponse(
                l.id,
                l.propertyId,
                p.title,
                l.userId,
                u.username,
                u.email,
                u.phone,
                l.status,
                l.createdAt,
                l.updatedAt
            )
            from Lead l
            join Property p on p.id = l.propertyId
            left join User u on u.id = l.userId
            where l.id = :id
            """)
    Optional<LeadResponse> findLeadResponseById(@Param("id") Long id);
}
