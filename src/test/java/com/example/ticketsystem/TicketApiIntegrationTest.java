package com.example.ticketsystem;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@MockitoBean(types = Clock.class)
@ActiveProfiles("test")
@TestConstructor(autowireMode = TestConstructor.AutowireMode.ALL)
@Transactional
class TicketApiIntegrationTest {

    private static final String TICKETS = "/api/tickets";

    private final MockMvc mvc;
    private final EntityManager entityManager;
    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final JsonMapper json = JsonMapper.builder().build();

    TicketApiIntegrationTest(MockMvc mvc, EntityManager entityManager, JdbcTemplate jdbc, Clock clock) {
        this.mvc = mvc;
        this.entityManager = entityManager;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @BeforeEach
    void setClock() {
        when(clock.instant()).thenReturn(Instant.parse("2030-01-01T00:00:00Z"));
    }

    @Test
    @DisplayName("TC-INT-01: A created ticket appears with the same data in get and list")
    void createsGetsAndListsTheSameTicket() throws Exception {
        JsonNode created = createTicket("Cannot log in", "HIGH");
        long id = created.path("id").asLong();
        entityManager.clear();

        byte[] retrieved = mvc.perform(get(TICKETS + "/{id}", id))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        byte[] listed = mvc.perform(get(TICKETS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andReturn().getResponse().getContentAsByteArray();

        assertThat(json.readTree(retrieved)).isEqualTo(created);
        assertThat(json.readTree(listed).path("content").path(0)).isEqualTo(created);
    }

    @Test
    @DisplayName("TC-INT-02: Ticket progresses from OPEN to IN_PROGRESS, RESOLVED, and CLOSED")
    void completesTicketLifecycle() throws Exception {
        long id = createTicket("Login issue", "HIGH").path("id").asLong();

        changeStatus(id, "IN_PROGRESS").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("IN_PROGRESS"));
        changeStatus(id, "RESOLVED").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("RESOLVED"));
        changeStatus(id, "CLOSED").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CLOSED"));

        entityManager.flush();
        entityManager.clear();
        mvc.perform(get(TICKETS + "/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"));
    }

    @Test
    @DisplayName("TC-INT-03: A closed ticket rejects PUT and PATCH and keeps its state")
    void keepsClosedTicketUnchanged() throws Exception {
        long id = createTicket("Login issue", "HIGH").path("id").asLong();
        byte[] closed = changeStatus(id, "CLOSED").andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        entityManager.flush();
        entityManager.clear();

        updateTicket(id, "Changed title", "LOW")
                .andExpect(status().isConflict());
        changeStatus(id, "OPEN")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Cannot change status from CLOSED to OPEN"));

        byte[] retrieved = mvc.perform(get(TICKETS + "/{id}", id))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(json.readTree(retrieved)).isEqualTo(json.readTree(closed));
    }

    @Test
    @DisplayName("TC-INT-04: A RESOLVED ticket can reopen and be edited")
    void reopensAndEditsTicket() throws Exception {
        long id = createTicket("Login issue", "HIGH").path("id").asLong();
        changeStatus(id, "IN_PROGRESS").andExpect(status().isOk());
        changeStatus(id, "RESOLVED").andExpect(status().isOk());

        changeStatus(id, "OPEN").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("OPEN"));
        updateTicket(id, "  Updated login issue  ", "LOW")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.title").value("Updated login issue"))
                .andExpect(jsonPath("$.priority").value("LOW"));
    }

    @Test
    @DisplayName("TC-INT-05: Priority filter returns only the URGENT ticket")
    void filtersByPriority() throws Exception {
        createTicket("Low priority ticket", "LOW");
        createTicket("Medium priority ticket", "MEDIUM");
        JsonNode urgent = createTicket("Urgent ticket", "URGENT");

        mvc.perform(get(TICKETS).param("priority", "URGENT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(urgent.path("id").asLong()))
                .andExpect(jsonPath("$.content[0].priority").value("URGENT"));
    }

    @Test
    @DisplayName("TC-INT-06: A login search returns only matching titles")
    void searchesTitles() throws Exception {
        createTicket("Cannot LOGIN", "MEDIUM");
        createTicket("Cannot pay", "MEDIUM");

        mvc.perform(get(TICKETS).param("q", "login"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Cannot LOGIN"));
    }

    @Test
    @DisplayName("TC-INT-07: A deleted ticket returns 404 on retrieval")
    void deletesAndCannotRetrieve() throws Exception {
        long id = createTicket("Login issue", "HIGH").path("id").asLong();

        mvc.perform(delete(TICKETS + "/{id}", id))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));
        entityManager.flush();
        entityManager.clear();

        mvc.perform(get(TICKETS + "/{id}", id)).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("TC-INT-08: Actuator health reports UP")
    void healthReportsUp() throws Exception {
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("TC-INT-09: Twenty parallel creates return twenty distinct persisted IDs")
    void createsTicketsInParallel() throws Exception {
        int count = 20;
        String email = "parallel-" + UUID.randomUUID() + "@example.com";
        CyclicBarrier ready = new CyclicBarrier(count);
        List<Callable<Long>> tasks = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            tasks.add(() -> {
                ready.await(10, TimeUnit.SECONDS);
                return createTicket("Concurrent ticket", "MEDIUM", email).path("id").asLong();
            });
        }

        try (ExecutorService executor = Executors.newFixedThreadPool(count)) {
            List<Long> ids = new ArrayList<>();
            for (Future<Long> result : executor.invokeAll(tasks, 30, TimeUnit.SECONDS)) {
                ids.add(result.get());
            }

            assertThat(ids).hasSize(count).allMatch(id -> id > 0).doesNotHaveDuplicates();
            assertThat(jdbc.queryForList("select id from tickets where requester_email = ?", Long.class, email))
                    .containsExactlyInAnyOrderElementsOf(ids);
        } finally {
            jdbc.update("delete from tickets where requester_email = ?", email);
        }
    }

    @Test
    @DisplayName("TC-INT-10: Title shorter than three characters after trimming returns 400")
    void rejectsWhitespacePaddedShortTitle() throws Exception {
        mvc.perform(post(TICKETS).contentType(MediaType.APPLICATION_JSON).content("""
                        {"title":"  Hi  ","description":"No reset email","requesterEmail":"asha@example.com"}
                        """))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errors.title").isNotEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"asc", "desc"})
    @DisplayName("TC-INT-11: Tied titles page in ID order without repeats or gaps")
    void pagesTiedTitles(String direction) throws Exception {
        List<Long> createdIds = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            createdIds.add(createTicket("Same title", "MEDIUM").path("id").asLong());
        }

        List<Long> listedIds = new ArrayList<>();
        for (int page = 0; page < 3; page++) {
            byte[] result = mvc.perform(get(TICKETS).param("sort", "title," + direction)
                            .param("page", Integer.toString(page)).param("size", "2"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.page").value(page))
                    .andExpect(jsonPath("$.content.length()").value(page < 2 ? 2 : 1))
                    .andExpect(jsonPath("$.totalElements").value(5))
                    .andExpect(jsonPath("$.totalPages").value(3))
                    .andReturn().getResponse().getContentAsByteArray();
            json.readTree(result).path("content").forEach(ticket -> listedIds.add(ticket.path("id").asLong()));
        }

        List<Long> expectedIds = direction.equals("asc") ? createdIds : createdIds.reversed();
        assertThat(listedIds).containsExactlyElementsOf(expectedIds);
    }

    @Test
    @DisplayName("TC-INT-12: An identical PUT advances and persists updatedAt even on the same clock tick")
    void advancesTimestampOnIdenticalUpdate() throws Exception {
        JsonNode created = createTicket("Identical title", "HIGH");
        long id = created.path("id").asLong();
        Instant previous = Instant.parse(created.path("updatedAt").asText());
        when(clock.instant()).thenReturn(previous);

        byte[] result = updateTicket(id, "Identical title", "HIGH")
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        Instant advanced = previous.plus(1, ChronoUnit.MICROS);
        JsonNode updated = json.readTree(result);
        assertThat(Instant.parse(updated.path("updatedAt").asText())).isEqualTo(advanced);
        assertThat(updated.path("createdAt")).isEqualTo(created.path("createdAt"));
        assertThat(updated.path("title")).isEqualTo(created.path("title"));

        entityManager.flush();
        entityManager.clear();
        byte[] retrieved = mvc.perform(get(TICKETS + "/{id}", id))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(json.readTree(retrieved)).isEqualTo(updated);
    }

    private ResultActions changeStatus(long id, String newStatus) throws Exception {
        return mvc.perform(patch(TICKETS + "/{id}/status", id).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("status", newStatus))));
    }

    private ResultActions updateTicket(long id, String title, String priority)
            throws Exception {
        return mvc.perform(put(TICKETS + "/{id}", id).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("title", title, "description", "Ticket details",
                        "priority", priority, "category", "OTHER"))));
    }

    private JsonNode createTicket(String title, String priority) throws Exception {
        return createTicket(title, priority, "asha@example.com");
    }

    private JsonNode createTicket(String title, String priority, String requesterEmail) throws Exception {
        byte[] result = mvc.perform(post(TICKETS).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("title", title, "description", "Ticket details",
                                "requesterEmail", requesterEmail, "priority", priority))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsByteArray();
        return json.readTree(result);
    }
}
