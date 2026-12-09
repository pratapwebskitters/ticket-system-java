package com.example.ticketsystem;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestConstructor(autowireMode = TestConstructor.AutowireMode.ALL)
@Transactional
class TicketApiIntegrationTest {

    private static final String TICKETS = "/api/tickets";

    private final MockMvc mvc;
    private final EntityManager entityManager;
    private final JsonMapper json = JsonMapper.builder().build();

    TicketApiIntegrationTest(MockMvc mvc, EntityManager entityManager) {
        this.mvc = mvc;
        this.entityManager = entityManager;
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

    private JsonNode createTicket(String title, String priority) throws Exception {
        byte[] result = mvc.perform(post(TICKETS).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("title", title, "description", "Ticket details",
                                "requesterEmail", "asha@example.com", "priority", priority))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsByteArray();
        return json.readTree(result);
    }
}
