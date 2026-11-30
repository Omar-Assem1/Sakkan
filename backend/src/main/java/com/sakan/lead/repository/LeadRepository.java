package com.sakan.lead.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import com.sakan.lead.domain.Lead;

public interface LeadRepository extends JpaRepository<Lead, Long> {}
