package com.sakan.lead.service;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sakan.common.exception.ForbiddenOperationException;
import com.sakan.common.response.PageResponse;
import com.sakan.common.security.AuthenticatedUser;
import com.sakan.lead.domain.LeadStatus;
import com.sakan.lead.dto.LeadResponse;
import com.sakan.lead.repository.LeadRepository;

/** Business logic for the owner/agent leads inbox (FR-40). */
@Service
@Transactional(readOnly = true)
public class LeadService {

    private static final int MAX_PAGE_SIZE = 50;

    private final LeadRepository leadRepository;

    public LeadService(LeadRepository leadRepository) {
        this.leadRepository = leadRepository;
    }

    /** Returns paginated leads for properties owned or managed by the authenticated owner/agent. */
    public PageResponse<LeadResponse> listInbox(
            AuthenticatedUser actor, LeadStatus status, int page, int size) {
        if (actor == null || !actor.canManageListings()) {
            throw new ForbiddenOperationException("Only owners and agents can view the leads inbox");
        }
        int safePage = Math.max(0, page);
        int safeSize = Math.clamp(size, 1, MAX_PAGE_SIZE);
        Pageable pageable = PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "createdAt"));
        return PageResponse.from(leadRepository.findInboxForOwnerOrAgent(actor.id(), status, pageable));
    }
}
