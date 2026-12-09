package com.example.ticketsystem.dto;

import com.example.ticketsystem.model.TicketCategory;
import com.example.ticketsystem.model.TicketPriority;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@JsonIgnoreProperties("status")
public record CreateTicketRequest(
        @NotBlank @Size(min = 3, max = 120) String title,
        @NotBlank @Size(max = 4000) String description,
        @NotBlank @Email @Size(max = 254) String requesterEmail,
        TicketPriority priority,
        TicketCategory category,
        @Size(max = 100) String assignee) {

    public CreateTicketRequest {
        title = title == null ? null : title.strip();
        description = description == null ? null : description.strip();
    }
}
