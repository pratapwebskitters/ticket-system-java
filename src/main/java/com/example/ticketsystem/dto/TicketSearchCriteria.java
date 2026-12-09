package com.example.ticketsystem.dto;

import com.example.ticketsystem.model.TicketCategory;
import com.example.ticketsystem.model.TicketPriority;
import com.example.ticketsystem.model.TicketStatus;
import org.springframework.data.domain.Pageable;

public record TicketSearchCriteria(
        TicketStatus status,
        TicketPriority priority,
        TicketCategory category,
        String q,
        Pageable pageable) {
}
