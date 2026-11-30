package com.sakan.lead.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.sakan.common.exception.ResourceNotFoundException;
import com.sakan.lead.exception.LeadContactUnavailableException;
import com.sakan.lead.domain.Lead;
import com.sakan.lead.dto.RecordLeadResponse;
import com.sakan.lead.repository.LeadRepository;
import com.sakan.property.domain.Property;
import com.sakan.property.domain.PropertyStatus;
import com.sakan.property.repository.PropertyRepository;
import com.sakan.user.domain.User;
import com.sakan.user.service.UserService;

@Service
public class LeadService {
    private final LeadRepository leadRepository;
    private final PropertyRepository propertyRepository;
    private final UserService userService;
    private final WhatsAppLinkBuilder linkBuilder;

    public LeadService(LeadRepository leadRepository, PropertyRepository propertyRepository,
            UserService userService, WhatsAppLinkBuilder linkBuilder) {
        this.leadRepository = leadRepository;
        this.propertyRepository = propertyRepository;
        this.userService = userService;
        this.linkBuilder = linkBuilder;
    }

    @Transactional
    public RecordLeadResponse record(Long propertyId, Long visitorId) {
        Property property = propertyRepository.findById(propertyId)
                .filter(p -> p.getStatus() == PropertyStatus.PUBLISHED)
                .orElseThrow(() -> new ResourceNotFoundException("Published property not found: " + propertyId));
        User contact = property.getAgentId() == null ? null
                : userService.findById(property.getAgentId()).orElse(null);
        if (contact == null || !linkBuilder.isValidE164(contact.getPhone())) {
            contact = userService.findById(property.getOwnerId()).orElse(null);
        }
        if (contact == null || !linkBuilder.isValidE164(contact.getPhone())) {
            throw new LeadContactUnavailableException("Listing contact does not have a valid WhatsApp phone number");
        }
        String url = linkBuilder.build(contact.getPhone(), property.getTitle());
        Lead saved = leadRepository.save(new Lead(propertyId, visitorId));
        return new RecordLeadResponse(saved.getId(), url);
    }
}
