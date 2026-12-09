package com.example.ticketsystem.repository;

import com.example.ticketsystem.model.Ticket;
import com.example.ticketsystem.model.TicketCategory;
import com.example.ticketsystem.model.TicketPriority;
import com.example.ticketsystem.model.TicketStatus;
import org.springframework.data.jpa.domain.Specification;

public final class TicketSpecifications {

    private TicketSpecifications() {
    }

    public static Specification<Ticket> matching(TicketStatus status, TicketPriority priority,
                                                  TicketCategory category, String q) {
        return Specification.allOf(
                equalTo("status", status),
                equalTo("priority", priority),
                equalTo("category", category),
                titleContains(q));
    }

    private static Specification<Ticket> equalTo(String attribute, Enum<?> value) {
        if (value == null) {
            return Specification.unrestricted();
        }
        return (root, query, builder) -> builder.equal(root.get(attribute), value);
    }

    private static Specification<Ticket> titleContains(String q) {
        if (q == null || q.isBlank()) {
            return Specification.unrestricted();
        }

        // Escape the escape character first so the other replacements stay intact.
        String escaped = q.strip().replace("!", "!!").replace("%", "!%").replace("_", "!_");
        String pattern = "%" + escaped + "%";
        return (root, query, builder) -> builder.like(
                builder.lower(root.get("title")), builder.lower(builder.literal(pattern)), '!');
    }
}
