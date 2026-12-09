package com.example.ticketsystem.dto;

import com.example.ticketsystem.model.TicketCategory;
import com.example.ticketsystem.model.TicketPriority;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@JsonIgnoreProperties({"status", "requesterEmail"})
public record UpdateTicketRequest(
        @NotBlank @Size(min = 3, max = 120) String title,
        @NotBlank @Size(max = 4000) String description,
        @NotNull TicketPriority priority,
        @NotNull TicketCategory category,
        @Size(max = 100) String assignee) {

    public UpdateTicketRequest {
        title = title == null ? null : title.strip();
        description = description == null ? null : description.strip();
    }
}
