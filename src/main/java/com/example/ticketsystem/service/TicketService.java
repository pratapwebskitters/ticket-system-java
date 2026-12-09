package com.example.ticketsystem.service;

import com.example.ticketsystem.dto.CreateTicketRequest;
import com.example.ticketsystem.dto.PageResponse;
import com.example.ticketsystem.dto.TicketResponse;
import com.example.ticketsystem.dto.TicketSearchCriteria;
import com.example.ticketsystem.exception.TicketNotFoundException;
import com.example.ticketsystem.model.Ticket;
import com.example.ticketsystem.model.TicketCategory;
import com.example.ticketsystem.model.TicketPriority;
import com.example.ticketsystem.model.TicketStatus;
import com.example.ticketsystem.repository.TicketRepository;
import com.example.ticketsystem.repository.TicketSpecifications;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TicketService {

    private static final Logger log = LoggerFactory.getLogger(TicketService.class);

    private final TicketRepository repository;

    public TicketService(TicketRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public TicketResponse create(CreateTicketRequest request) {
        TicketPriority priority = request.priority() == null ? TicketPriority.MEDIUM : request.priority();
        TicketCategory category = request.category() == null ? TicketCategory.OTHER : request.category();
        Ticket ticket = new Ticket(request.title().strip(), request.description().strip(), TicketStatus.OPEN,
                priority, category, request.requesterEmail(), request.assignee());

        Ticket saved = repository.save(ticket);
        log.info("Created ticket {}", saved.getId());
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public TicketResponse getById(long id) {
        Ticket ticket = repository.findById(id).orElseThrow(() -> new TicketNotFoundException(id));
        return toResponse(ticket);
    }

    @Transactional(readOnly = true)
    public PageResponse<TicketResponse> search(TicketSearchCriteria criteria) {
        Page<TicketResponse> result = repository.findAll(
                TicketSpecifications.matching(criteria.status(), criteria.priority(), criteria.category(), criteria.q()),
                criteria.pageable()).map(this::toResponse);
        return new PageResponse<>(result.getContent(), result.getNumber(), result.getSize(),
                result.getTotalElements(), result.getTotalPages());
    }

    private TicketResponse toResponse(Ticket ticket) {
        return new TicketResponse(ticket.getId(), ticket.getTitle(), ticket.getDescription(), ticket.getStatus(),
                ticket.getPriority(), ticket.getCategory(), ticket.getRequesterEmail(), ticket.getAssignee(),
                ticket.getCreatedAt(), ticket.getUpdatedAt());
    }
}
