package com.example.ticketsystem.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Entity
@Table(name = "tickets")
public class Ticket {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String title;

    @Column(nullable = false, length = 4000)
    private String description;

    // Use VARCHAR explicitly so Hibernate validates the same Flyway types on both databases.
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private TicketStatus status;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private TicketPriority priority;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 30)
    private TicketCategory category;

    @Column(name = "requester_email", nullable = false, length = 254)
    private String requesterEmail;

    @Column(length = 100)
    private String assignee;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Transient
    private boolean updatedAtSetExplicitly;

    protected Ticket() {
    }

    public Ticket(String title, String description, TicketStatus status, TicketPriority priority,
                  TicketCategory category, String requesterEmail, String assignee) {
        this.title = title;
        this.description = description;
        this.status = status;
        this.priority = priority;
        this.category = category;
        this.requesterEmail = requesterEmail;
        this.assignee = assignee;
    }

    public void updateDetails(String title, String description, TicketPriority priority,
                              TicketCategory category, String assignee) {
        this.title = title;
        this.description = description;
        this.priority = priority;
        this.category = category;
        this.assignee = assignee;
    }

    public void changeStatus(TicketStatus status) {
        this.status = status;
    }

    public void markUpdatedAt(Instant now) {
        Instant timestamp = now.truncatedTo(ChronoUnit.MICROS);
        // A repeated write in the same database clock tick still needs a new timestamp.
        updatedAt = timestamp.isAfter(updatedAt) ? timestamp : updatedAt.plus(1, ChronoUnit.MICROS);
        updatedAtSetExplicitly = true;
    }

    @PrePersist
    private void setCreationTimestamps() {
        // Match the database precision so create and retrieve return the same timestamps.
        createdAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
        updatedAt = createdAt;
    }

    @PreUpdate
    private void refreshUpdatedAt() {
        if (!updatedAtSetExplicitly) {
            markUpdatedAt(Instant.now());
        }
        updatedAtSetExplicitly = false;
    }

    public Long getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public TicketStatus getStatus() {
        return status;
    }

    public TicketPriority getPriority() {
        return priority;
    }

    public TicketCategory getCategory() {
        return category;
    }

    public String getRequesterEmail() {
        return requesterEmail;
    }

    public String getAssignee() {
        return assignee;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
