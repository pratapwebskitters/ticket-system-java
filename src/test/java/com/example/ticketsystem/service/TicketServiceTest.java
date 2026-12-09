package com.example.ticketsystem.service;

import com.example.ticketsystem.dto.ChangeTicketStatusRequest;
import com.example.ticketsystem.dto.CreateTicketRequest;
import com.example.ticketsystem.dto.TicketResponse;
import com.example.ticketsystem.dto.UpdateTicketRequest;
import com.example.ticketsystem.exception.InvalidTicketOperationException;
import com.example.ticketsystem.exception.TicketNotFoundException;
import com.example.ticketsystem.model.Ticket;
import com.example.ticketsystem.model.TicketCategory;
import com.example.ticketsystem.model.TicketPriority;
import com.example.ticketsystem.model.TicketStatus;
import com.example.ticketsystem.repository.TicketRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.util.ReflectionTestUtils.setField;

@ExtendWith(MockitoExtension.class)
class TicketServiceTest {

    private static final Instant CREATED_AT = Instant.parse("2026-12-09T10:15:30Z");
    private static final Instant UPDATED_AT = CREATED_AT.plusSeconds(60);

    private final TicketRepository repository;
    private final Clock clock;
    private final TicketService service;

    TicketServiceTest(@Mock TicketRepository repository, @Mock Clock clock) {
        this.repository = repository;
        this.clock = clock;
        this.service = new TicketService(repository, clock);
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

    @Test
    @DisplayName("TC-SVC-06: Update replaces editable fields and preserves creation, status, and requester")
    void updatesOpenTicket() {
        givenTicket(TicketStatus.OPEN);
        when(clock.instant()).thenReturn(UPDATED_AT);

        TicketResponse response = service.update(12, updateRequest());

        assertThat(response).isEqualTo(new TicketResponse(12L, "Updated title", "Updated description",
                TicketStatus.OPEN, TicketPriority.URGENT, TicketCategory.ACCOUNT, "asha@example.com", "Dev",
                CREATED_AT, UPDATED_AT));
    }

    @Test
    @DisplayName("TC-SVC-07: Updating a CLOSED ticket throws InvalidTicketOperationException")
    void cannotUpdateClosedTicket() {
        Ticket ticket = givenTicket(TicketStatus.CLOSED);

        assertThatThrownBy(() -> service.update(12, updateRequest()))
                .isInstanceOf(InvalidTicketOperationException.class);
        assertThat(ticket.getTitle()).isEqualTo("Original title");
        assertThat(ticket.getUpdatedAt()).isEqualTo(CREATED_AT);
    }

    @Test
    @DisplayName("TC-SVC-08: Updating a missing ticket throws TicketNotFoundException")
    void cannotUpdateMissingTicket() {
        when(repository.findByIdForUpdate(12)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.update(12, updateRequest())).isInstanceOf(TicketNotFoundException.class);
    }

    @Test
    @DisplayName("TC-SVC-09: OPEN can transition to IN_PROGRESS")
    void transitionsOpenToInProgress() {
        assertTransition(TicketStatus.OPEN, TicketStatus.IN_PROGRESS);
    }

    @Test
    @DisplayName("TC-SVC-10: OPEN can transition to CLOSED")
    void transitionsOpenToClosed() {
        assertTransition(TicketStatus.OPEN, TicketStatus.CLOSED);
    }

    @Test
    @DisplayName("TC-SVC-11: IN_PROGRESS can transition to RESOLVED")
    void transitionsInProgressToResolved() {
        assertTransition(TicketStatus.IN_PROGRESS, TicketStatus.RESOLVED);
    }

    @Test
    @DisplayName("TC-SVC-12: IN_PROGRESS can transition back to OPEN")
    void transitionsInProgressToOpen() {
        assertTransition(TicketStatus.IN_PROGRESS, TicketStatus.OPEN);
    }

    @Test
    @DisplayName("TC-SVC-13: RESOLVED can transition to CLOSED")
    void transitionsResolvedToClosed() {
        assertTransition(TicketStatus.RESOLVED, TicketStatus.CLOSED);
    }

    @Test
    @DisplayName("TC-SVC-14: RESOLVED can reopen to OPEN")
    void transitionsResolvedToOpen() {
        assertTransition(TicketStatus.RESOLVED, TicketStatus.OPEN);
    }

    @Test
    @DisplayName("TC-SVC-15: OPEN to RESOLVED is rejected with both statuses")
    void cannotSkipInProgress() {
        assertRejectedTransition(TicketStatus.OPEN, TicketStatus.RESOLVED);
    }

    @ParameterizedTest
    @EnumSource(TicketStatus.class)
    @DisplayName("TC-SVC-16: A CLOSED ticket cannot transition to any status")
    void cannotTransitionFromClosed(TicketStatus next) {
        assertRejectedTransition(TicketStatus.CLOSED, next);
    }

    @Test
    @DisplayName("TC-SVC-17: A ticket cannot transition to its current status")
    void cannotTransitionToSameStatus() {
        assertRejectedTransition(TicketStatus.OPEN, TicketStatus.OPEN);
    }

    @Test
    @DisplayName("TC-SVC-18: Status change advances updatedAt using the injected clock")
    void statusChangeUpdatesTimestamp() {
        Ticket ticket = givenTicket(TicketStatus.OPEN);
        when(clock.instant()).thenReturn(UPDATED_AT);

        TicketResponse response = service.changeStatus(12, new ChangeTicketStatusRequest(TicketStatus.IN_PROGRESS));

        assertThat(response.createdAt()).isEqualTo(CREATED_AT);
        assertThat(response.updatedAt()).isEqualTo(UPDATED_AT).isAfter(response.createdAt());
        assertThat(ticket.getUpdatedAt()).isEqualTo(UPDATED_AT);
    }

    @Test
    @DisplayName("TC-SVC-19: Deleting an existing ticket calls deleteById")
    void deletesTicket() {
        givenTicket(TicketStatus.OPEN);

        service.delete(12);

        verify(repository).deleteById(12L);
    }

    @Test
    @DisplayName("TC-SVC-20: Deleting a missing ticket throws TicketNotFoundException")
    void cannotDeleteMissingTicket() {
        when(repository.findByIdForUpdate(12)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.delete(12)).isInstanceOf(TicketNotFoundException.class);
        verify(repository, never()).deleteById(12L);
    }

    private Ticket givenTicket(TicketStatus status) {
        Ticket ticket = new Ticket("Original title", "Original description", status, TicketPriority.MEDIUM,
                TicketCategory.OTHER, "asha@example.com", null);
        setField(ticket, "id", 12L);
        setField(ticket, "createdAt", CREATED_AT);
        setField(ticket, "updatedAt", CREATED_AT);
        when(repository.findByIdForUpdate(12)).thenReturn(Optional.of(ticket));
        return ticket;
    }

    private UpdateTicketRequest updateRequest() {
        return new UpdateTicketRequest("  Updated title  ", "  Updated description  ", TicketPriority.URGENT,
                TicketCategory.ACCOUNT, "Dev");
    }

    private void assertTransition(TicketStatus previous, TicketStatus next) {
        Ticket ticket = givenTicket(previous);
        when(clock.instant()).thenReturn(UPDATED_AT);

        assertThat(service.changeStatus(12, new ChangeTicketStatusRequest(next)).status()).isEqualTo(next);
        assertThat(ticket.getStatus()).isEqualTo(next);
    }

    private void assertRejectedTransition(TicketStatus previous, TicketStatus next) {
        Ticket ticket = givenTicket(previous);

        assertThatThrownBy(() -> service.changeStatus(12, new ChangeTicketStatusRequest(next)))
                .isInstanceOf(InvalidTicketOperationException.class)
                .hasMessage("Cannot change status from " + previous + " to " + next);
        assertThat(ticket.getStatus()).isEqualTo(previous);
        assertThat(ticket.getUpdatedAt()).isEqualTo(CREATED_AT);
    }
}
