package com.sakan.lead.service;

import java.util.Objects;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sakan.common.exception.ForbiddenOperationException;
import com.sakan.common.exception.ResourceNotFoundException;
import com.sakan.common.response.PageResponse;
import com.sakan.common.security.AuthenticatedUser;
import com.sakan.common.statemachine.StatusTransitionService;
import com.sakan.common.statemachine.StatusTransitions;
import com.sakan.lead.domain.Lead;
import com.sakan.lead.domain.LeadStatus;
import com.sakan.lead.dto.LeadResponse;
import com.sakan.lead.dto.RecordLeadResponse;
import com.sakan.lead.exception.LeadContactUnavailableException;
import com.sakan.lead.repository.LeadRepository;
import com.sakan.property.domain.Property;
import com.sakan.property.domain.PropertyStatus;
import com.sakan.property.repository.PropertyRepository;
import com.sakan.user.domain.User;
import com.sakan.user.service.UserService;

@Service
@Transactional(readOnly = true)
public class LeadService {

    private static final int MAX_PAGE_SIZE = 50;
    private static final StatusTransitions<LeadStatus> LEAD_TRANSITIONS =
            StatusTransitions.from(LeadStatus.class, LeadStatus::allowedTargets);

    private final LeadRepository leadRepository;
    private final PropertyRepository propertyRepository;
    private final UserService userService;
    private final WhatsAppLinkBuilder linkBuilder;
    private final StatusTransitionService statusTransitionService;

    @Autowired
    public LeadService(
            LeadRepository leadRepository,
            PropertyRepository propertyRepository,
            UserService userService,
            WhatsAppLinkBuilder linkBuilder,
            StatusTransitionService statusTransitionService) {
        this.leadRepository = leadRepository;
        this.propertyRepository = propertyRepository;
        this.userService = userService;
        this.linkBuilder = linkBuilder;
        this.statusTransitionService = statusTransitionService;
    }

    public LeadService(
            LeadRepository leadRepository,
            PropertyRepository propertyRepository,
            StatusTransitionService statusTransitionService) {
        this(leadRepository, propertyRepository, null, null, statusTransitionService);
    }

    @Transactional
    public RecordLeadResponse record(Long propertyId, Long visitorId) {
        Property property = propertyRepository.findById(propertyId)
                .filter(p -> p.getStatus() == PropertyStatus.PUBLISHED)
                .orElseThrow(() -> new ResourceNotFoundException("Published property not found: " + propertyId));
        User contact = property.getAgentId() == null || userService == null ? null
                : userService.findById(property.getAgentId()).orElse(null);
        if (contact == null || linkBuilder == null || !linkBuilder.isValidE164(contact.getPhone())) {
            contact = userService == null ? null : userService.findById(property.getOwnerId()).orElse(null);
        }
        if (contact == null || linkBuilder == null || !linkBuilder.isValidE164(contact.getPhone())) {
            throw new LeadContactUnavailableException("Listing contact does not have a valid WhatsApp phone number");
        }
        String url = linkBuilder.build(contact.getPhone(), property.getTitle());
        Lead saved = leadRepository.save(new Lead(propertyId, visitorId));
        return new RecordLeadResponse(saved.getId(), url);
    }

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

    @Transactional
    public LeadResponse updateStatus(Long leadId, LeadStatus targetStatus, AuthenticatedUser actor) {
        if (actor == null || !actor.canManageListings()) {
            throw new ForbiddenOperationException("Only owners and agents can update lead status");
        }
        Lead lead = leadRepository.findById(leadId)
                .orElseThrow(() -> new ResourceNotFoundException("Lead " + leadId + " not found"));
        Property property = propertyRepository.findById(lead.getPropertyId())
                .orElseThrow(() -> new ResourceNotFoundException("Property " + lead.getPropertyId() + " not found"));

        boolean isOwnerOrAgent = Objects.equals(actor.id(), property.getOwnerId())
                || Objects.equals(actor.id(), property.getAgentId());
        if (!isOwnerOrAgent) {
            throw new ForbiddenOperationException("You do not own or manage this listing's leads");
        }

        statusTransitionService.transition(
                "Lead",
                lead.getId(),
                lead.getStatus(),
                targetStatus,
                "user:" + actor.id(),
                LEAD_TRANSITIONS,
                lead::setStatus);
        leadRepository.save(lead);

        return leadRepository.findLeadResponseById(leadId)
                .orElseThrow(() -> new ResourceNotFoundException("Lead " + leadId + " not found"));
    }
}
