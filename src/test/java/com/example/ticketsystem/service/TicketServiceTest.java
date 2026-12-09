package com.example.ticketsystem.service;

import com.example.ticketsystem.dto.CreateTicketRequest;
import com.example.ticketsystem.dto.TicketResponse;
import com.example.ticketsystem.exception.TicketNotFoundException;
import com.example.ticketsystem.model.Ticket;
import com.example.ticketsystem.model.TicketCategory;
import com.example.ticketsystem.model.TicketPriority;
import com.example.ticketsystem.model.TicketStatus;
import com.example.ticketsystem.repository.TicketRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TicketServiceTest {

    private final TicketRepository repository;
    private final TicketService service;

    TicketServiceTest(@Mock TicketRepository repository) {
        this.repository = repository;
        this.service = new TicketService(repository);
    }

    @Test
    @DisplayName("TC-SVC-01: Create saves once with OPEN, MEDIUM, and OTHER defaults")
    void createsWithDefaults() {
        when(repository.save(any(Ticket.class))).thenAnswer(invocation -> invocation.getArgument(0));

        TicketResponse response = service.create(
                new CreateTicketRequest("Login bug", "Cannot login", "asha@example.com", null, null, null));

        ArgumentCaptor<Ticket> saved = ArgumentCaptor.forClass(Ticket.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getStatus()).isEqualTo(TicketStatus.OPEN);
        assertThat(saved.getValue().getPriority()).isEqualTo(TicketPriority.MEDIUM);
        assertThat(saved.getValue().getCategory()).isEqualTo(TicketCategory.OTHER);
        assertThat(response.status()).isEqualTo(TicketStatus.OPEN);
    }

    @Test
    @DisplayName("TC-SVC-02: Create keeps explicit priority, category, and assignee")
    void keepsOptionalValues() {
        when(repository.save(any(Ticket.class))).thenAnswer(invocation -> invocation.getArgument(0));

        TicketResponse response = service.create(new CreateTicketRequest("Login bug", "Cannot login",
                "asha@example.com", TicketPriority.HIGH, TicketCategory.BUG, "Asha"));

        assertThat(response.priority()).isEqualTo(TicketPriority.HIGH);
        assertThat(response.category()).isEqualTo(TicketCategory.BUG);
        assertThat(response.assignee()).isEqualTo("Asha");
    }

    @Test
    @DisplayName("TC-SVC-03: Service trims title and description defensively before saving")
    void trimsBeforeSaving() {
        // Bypass record construction to exercise the service's own trim.
        CreateTicketRequest request = mock(CreateTicketRequest.class);
        when(request.title()).thenReturn("  Login bug  ");
        when(request.description()).thenReturn("  Cannot login  ");
        when(request.requesterEmail()).thenReturn("asha@example.com");
        when(repository.save(any(Ticket.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.create(request);

        ArgumentCaptor<Ticket> saved = ArgumentCaptor.forClass(Ticket.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getTitle()).isEqualTo("Login bug");
        assertThat(saved.getValue().getDescription()).isEqualTo("Cannot login");
    }

    @Test
    @DisplayName("TC-SVC-04: Get existing ID maps the saved ticket to a response")
    void getsExistingTicket() {
        Ticket ticket = mock(Ticket.class);
        Instant createdAt = Instant.parse("2026-12-09T10:15:30Z");
        Instant updatedAt = Instant.parse("2026-12-09T11:15:30Z");
        when(ticket.getId()).thenReturn(12L);
        when(ticket.getTitle()).thenReturn("Cannot log in");
        when(ticket.getDescription()).thenReturn("Password reset email never arrives");
        when(ticket.getStatus()).thenReturn(TicketStatus.IN_PROGRESS);
        when(ticket.getPriority()).thenReturn(TicketPriority.HIGH);
        when(ticket.getCategory()).thenReturn(TicketCategory.ACCOUNT);
        when(ticket.getRequesterEmail()).thenReturn("asha@example.com");
        when(ticket.getAssignee()).thenReturn("Asha");
        when(ticket.getCreatedAt()).thenReturn(createdAt);
        when(ticket.getUpdatedAt()).thenReturn(updatedAt);
        when(repository.findById(12L)).thenReturn(Optional.of(ticket));

        assertThat(service.getById(12L)).isEqualTo(new TicketResponse(12L, "Cannot log in",
                "Password reset email never arrives", TicketStatus.IN_PROGRESS, TicketPriority.HIGH,
                TicketCategory.ACCOUNT, "asha@example.com", "Asha", createdAt, updatedAt));
    }

    @Test
    @DisplayName("TC-SVC-05: Get missing ID throws TicketNotFoundException")
    void failsForMissingTicket() {
        when(repository.findById(12L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getById(12L))
                .isInstanceOf(TicketNotFoundException.class)
                .hasMessageContaining("12");
    }
}
