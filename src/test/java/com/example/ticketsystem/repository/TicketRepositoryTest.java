package com.example.ticketsystem.repository;

import com.example.ticketsystem.model.Ticket;
import com.example.ticketsystem.model.TicketCategory;
import com.example.ticketsystem.model.TicketPriority;
import com.example.ticketsystem.model.TicketStatus;
import jakarta.persistence.EntityManager;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationState;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestConstructor;

import java.time.Instant;
import java.time.ZoneOffset;

import static com.example.ticketsystem.repository.TicketSpecifications.matching;
import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@TestConstructor(autowireMode = TestConstructor.AutowireMode.ALL)
class TicketRepositoryTest {

    private final TicketRepository repository;
    private final EntityManager entityManager;
    private final JdbcTemplate jdbc;
    private final Flyway flyway;

    TicketRepositoryTest(TicketRepository repository, EntityManager entityManager, JdbcTemplate jdbc, Flyway flyway) {
        this.repository = repository;
        this.entityManager = entityManager;
        this.jdbc = jdbc;
        this.flyway = flyway;
    }

    @Test
    @DisplayName("TC-REPO-01: Insert generates an ID and equal timestamps")
    void insertSetsIdAndTimestamps() {
        Ticket saved = saveTicket("Cannot login");
        assertThat(saved.getId()).isNotNull();

        entityManager.clear();
        Ticket reloaded = repository.findById(saved.getId()).orElseThrow();
        assertThat(reloaded.getCreatedAt()).isNotNull();
        assertThat(reloaded.getUpdatedAt()).isEqualTo(reloaded.getCreatedAt());
    }

    @Test
    @DisplayName("TC-REPO-02: Update refreshes updatedAt and preserves createdAt")
    void updatePreservesCreationTimestamp() {
        Ticket saved = saveTicket("Cannot login");
        Instant earlier = Instant.parse("2020-01-01T00:00:00Z");
        setStoredTimestamps(saved.getId(), earlier);
        entityManager.clear();

        Ticket ticket = repository.findById(saved.getId()).orElseThrow();
        ticket.updateDetails("Cannot log in", ticket.getDescription(), ticket.getPriority(),
                ticket.getCategory(), ticket.getAssignee());
        repository.saveAndFlush(ticket);
        entityManager.clear();

        Ticket reloaded = repository.findById(ticket.getId()).orElseThrow();
        assertThat(reloaded.getTitle()).isEqualTo("Cannot log in");
        assertThat(reloaded.getCreatedAt()).isEqualTo(earlier);
        assertThat(reloaded.getUpdatedAt()).isAfter(earlier);
    }

    @Test
    @DisplayName("TC-REPO-03: Filter by exact status")
    void filtersByStatus() {
        Ticket open = saveTicket("Open issue");
        saveTicket("Closed issue", TicketStatus.CLOSED, TicketPriority.MEDIUM, TicketCategory.OTHER);

        assertThat(repository.findAll(matching(TicketStatus.OPEN, null, null, null)))
                .extracting(Ticket::getId)
                .containsExactly(open.getId());
    }

    @Test
    @DisplayName("TC-REPO-04: Priority and category filters combine with AND")
    void combinesPriorityAndCategory() {
        Ticket match = saveTicket("Billing issue", TicketStatus.OPEN, TicketPriority.HIGH, TicketCategory.BILLING);
        saveTicket("Lower priority billing issue", TicketStatus.OPEN, TicketPriority.LOW, TicketCategory.BILLING);
        saveTicket("High priority bug", TicketStatus.OPEN, TicketPriority.HIGH, TicketCategory.BUG);

        assertThat(repository.findAll(matching(null, TicketPriority.HIGH, TicketCategory.BILLING, null)))
                .extracting(Ticket::getId)
                .containsExactly(match.getId());
    }

    @Test
    @DisplayName("TC-REPO-05: Title search trims the query and matches case-insensitively")
    void findsTitleSubstringCaseInsensitively() {
        saveTicket("Cannot login today");
        saveTicket("Cannot pay");

        assertThat(repository.findAll(matching(null, null, null, "  LOGIN  ")))
                .extracting(Ticket::getTitle)
                .containsExactly("Cannot login today");
    }

    @Test
    @DisplayName("TC-REPO-06: Omitted filters return all rows with paging")
    void returnsUnfilteredPage() {
        saveTicket("First ticket");
        saveTicket("Second ticket", TicketStatus.CLOSED, TicketPriority.LOW, TicketCategory.BUG);

        Page<Ticket> page = repository.findAll(matching(null, null, null, "   "), PageRequest.of(0, 1));

        assertThat(page.getContent()).hasSize(1);
        assertThat(page.getTotalElements()).isEqualTo(2);
        assertThat(page.getTotalPages()).isEqualTo(2);
    }

    @Test
    @DisplayName("TC-REPO-07: Page two of 25 rows at size ten contains five rows")
    void returnsFinalPageAndTotals() {
        for (int number = 1; number <= 25; number++) {
            saveTicket("Ticket " + number);
        }

        Page<Ticket> page = repository.findAll(matching(null, null, null, null),
                PageRequest.of(2, 10, Sort.by("id")));

        assertThat(page.getContent()).hasSize(5);
        assertThat(page.getTotalElements()).isEqualTo(25);
        assertThat(page.getTotalPages()).isEqualTo(3);
    }

    @Test
    @DisplayName("TC-REPO-08: Sort by newest creation time or ascending title")
    void sortsByCreationTimeAndTitle() {
        Ticket older = saveTicket("Alpha ticket");
        Ticket newer = saveTicket("Zulu ticket");
        setStoredTimestamps(older.getId(), Instant.parse("2020-01-01T00:00:00Z"));
        setStoredTimestamps(newer.getId(), Instant.parse("2020-01-02T00:00:00Z"));
        entityManager.clear();

        assertThat(repository.findAll(matching(null, null, null, null), Sort.by(Sort.Direction.DESC, "createdAt")))
                .extracting(Ticket::getTitle)
                .containsExactly("Zulu ticket", "Alpha ticket");
        assertThat(repository.findAll(matching(null, null, null, null), Sort.by("title")))
                .extracting(Ticket::getTitle)
                .containsExactly("Alpha ticket", "Zulu ticket");
    }

    @Test
    @DisplayName("TC-REPO-09: Flyway applied V1 and Hibernate validated the schema")
    void flywayOwnsSchemaValidatedByHibernate() {
        var migration = flyway.info().current();
        assertThat(migration).isNotNull();
        assertThat(migration.getScript()).isEqualTo("V1__create_tickets_table.sql");
        assertThat(migration.getState()).isEqualTo(MigrationState.SUCCESS);
        assertThat(entityManager.getEntityManagerFactory().getProperties())
                .containsEntry("hibernate.hbm2ddl.auto", "validate");
        assertThat(repository.count()).isZero();
    }

    @ParameterizedTest
    @CsvSource({
            "100%, Progress is 100% complete, Progress is 1000 complete",
            "case_id, Missing case_id field, Missing caseXid field",
            "help!, Type help! now, Type help now"
    })
    @DisplayName("TC-REPO-10: Title search matches LIKE special characters literally")
    void matchesWildcardsAndEscapeCharacterLiterally(String q, String matchingTitle, String otherTitle) {
        saveTicket(matchingTitle);
        saveTicket(otherTitle);

        assertThat(repository.findAll(matching(null, null, null, q)))
                .extracting(Ticket::getTitle)
                .containsExactly(matchingTitle);
    }

    private Ticket saveTicket(String title) {
        return saveTicket(title, TicketStatus.OPEN, TicketPriority.MEDIUM, TicketCategory.OTHER);
    }

    private Ticket saveTicket(String title, TicketStatus status, TicketPriority priority, TicketCategory category) {
        return repository.saveAndFlush(new Ticket(title, "Ticket details", status, priority, category,
                "requester@example.com", null));
    }

    private void setStoredTimestamps(Long id, Instant instant) {
        var utc = instant.atOffset(ZoneOffset.UTC);
        jdbc.update("UPDATE tickets SET created_at = ?, updated_at = ? WHERE id = ?", utc, utc, id);
    }
}
