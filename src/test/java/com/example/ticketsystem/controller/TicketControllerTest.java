package com.example.ticketsystem.controller;

import com.example.ticketsystem.dto.CreateTicketRequest;
import com.example.ticketsystem.dto.PageResponse;
import com.example.ticketsystem.dto.TicketResponse;
import com.example.ticketsystem.dto.TicketSearchCriteria;
import com.example.ticketsystem.exception.InvalidTicketOperationException;
import com.example.ticketsystem.exception.TicketNotFoundException;
import com.example.ticketsystem.model.TicketCategory;
import com.example.ticketsystem.model.TicketPriority;
import com.example.ticketsystem.model.TicketStatus;
import com.example.ticketsystem.service.TicketService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(TicketController.class)
@MockitoBean(types = TicketService.class)
@TestConstructor(autowireMode = TestConstructor.AutowireMode.ALL)
class TicketControllerTest {

    private static final String TICKETS = "/api/tickets";
    private static final String TIMESTAMP = "2026-12-09T10:15:30Z";
    private static final TicketResponse TICKET = new TicketResponse(1L, "Cannot log in", "No reset email",
            TicketStatus.OPEN, TicketPriority.HIGH, TicketCategory.ACCOUNT, "asha@example.com", null,
            Instant.parse(TIMESTAMP), Instant.parse(TIMESTAMP));

    private final MockMvc mvc;
    private final TicketService service;
    private final JsonMapper json = JsonMapper.builder().build();

    TicketControllerTest(MockMvc mvc, TicketService service) {
        this.mvc = mvc;
        this.service = service;
    }

    @Test
    @DisplayName("TC-API-01: Create returns 201, Location, ID, and OPEN status")
    void createsTicket() throws Exception {
        when(service.create(any(CreateTicketRequest.class))).thenReturn(TICKET);

        create(validBody())
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", TICKETS + "/1"))
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.createdAt").value(TIMESTAMP));
    }

    @Test
    @DisplayName("TC-API-02: Missing title returns a field error")
    void rejectsMissingTitle() throws Exception {
        Map<String, Object> body = validBody();
        body.remove("title");
        expectBadField(create(body), "title");
    }

    @Test
    @DisplayName("TC-API-03: Two-character title returns a field error")
    void rejectsShortTitle() throws Exception {
        expectInvalidValue("title", "Hi");
    }

    @Test
    @DisplayName("TC-API-04: A 121-character title returns 400")
    void rejectsLongTitle() throws Exception {
        expectInvalidValue("title", "a".repeat(121));
    }

    @Test
    @DisplayName("TC-API-05: Blank description returns a field error")
    void rejectsBlankDescription() throws Exception {
        expectInvalidValue("description", "   ");
    }

    @Test
    @DisplayName("TC-API-06: A 4001-character description returns 400")
    void rejectsLongDescription() throws Exception {
        expectInvalidValue("description", "a".repeat(4001));
    }

    @Test
    @DisplayName("TC-API-07: An invalid requester email returns a field error")
    void rejectsInvalidEmail() throws Exception {
        expectInvalidValue("requesterEmail", "abc");
    }

    @Test
    @DisplayName("TC-API-08: Missing requester email returns 400")
    void rejectsMissingEmail() throws Exception {
        Map<String, Object> body = validBody();
        body.remove("requesterEmail");
        expectBadField(create(body), "requesterEmail");
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"SUPER\"", "\"1\"", "1"})
    @DisplayName("TC-API-09: Invalid priority returns 400 with errors.priority")
    void rejectsInvalidPriority(String value) throws Exception {
        expectInvalidValue("priority", json.readTree(value));
    }

    @Test
    @DisplayName("TC-API-10: Malformed JSON returns 400 ProblemDetail without a field map")
    void rejectsMalformedJson() throws Exception {
        mvc.perform(post(TICKETS).contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.detail").isNotEmpty())
                .andExpect(jsonPath("$.errors").doesNotExist());
        verifyNoInteractions(service);
    }

    @Test
    @DisplayName("TC-API-11: The create request ignores a supplied CLOSED status")
    void ignoresSubmittedStatus() throws Exception {
        CreateTicketRequest expected = new CreateTicketRequest(
                "Cannot log in", "No reset email", "asha@example.com", TicketPriority.HIGH, TicketCategory.ACCOUNT, null);
        when(service.create(expected)).thenReturn(TICKET);
        Map<String, Object> body = validBody();
        body.put("status", "CLOSED");
        body.put("extra", "ignored");

        create(body)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("OPEN"));
        verify(service).create(expected);
    }

    @Test
    @DisplayName("TC-API-12: Get returns every ticket field, including ISO-8601 timestamps")
    void getsTicket() throws Exception {
        when(service.getById(1)).thenReturn(TICKET);

        mvc.perform(get(TICKETS + "/1"))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {
                          "id": 1,
                          "title": "Cannot log in",
                          "description": "No reset email",
                          "status": "OPEN",
                          "priority": "HIGH",
                          "category": "ACCOUNT",
                          "requesterEmail": "asha@example.com",
                          "assignee": null,
                          "createdAt": "2026-12-09T10:15:30Z",
                          "updatedAt": "2026-12-09T10:15:30Z"
                        }
                        """));
    }

    @Test
    @DisplayName("TC-API-13: Get missing ticket returns 404 ProblemDetail")
    void returnsNotFound() throws Exception {
        when(service.getById(1)).thenThrow(new TicketNotFoundException(1));

        mvc.perform(get(TICKETS + "/1"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.title").value("Not Found"))
                .andExpect(jsonPath("$.detail").value("Ticket 1 was not found"))
                .andExpect(jsonPath("$.errors").doesNotExist());
    }

    @Test
    @DisplayName("TC-API-14: Non-numeric ID returns 400 with errors.id")
    void rejectsNonNumericId() throws Exception {
        expectBadField(mvc.perform(get(TICKETS + "/abc")), "id");
    }

    @Test
    @DisplayName("TC-API-15: List uses default paging and returns the page response shape")
    void listsWithDefaultPaging() throws Exception {
        TicketSearchCriteria defaults = defaultCriteria();
        when(service.search(defaults)).thenReturn(new PageResponse<>(List.of(TICKET), 0, 20, 1, 1));

        mvc.perform(get(TICKETS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(1))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.totalPages").value(1))
                .andExpect(jsonPath("$.pageable").doesNotExist());
        verify(service).search(defaults);
    }

    @Test
    @DisplayName("TC-API-16: List forwards parsed enum filters to the service")
    void forwardsEnumFilters() throws Exception {
        TicketSearchCriteria criteria = new TicketSearchCriteria(
                TicketStatus.OPEN, TicketPriority.HIGH, TicketCategory.ACCOUNT, null, defaultCriteria().pageable());
        when(service.search(criteria)).thenReturn(new PageResponse<>(List.of(TICKET), 0, 20, 1, 1));

        mvc.perform(get(TICKETS).param("status", "OPEN").param("priority", "HIGH").param("category", "ACCOUNT"))
                .andExpect(status().isOk());
        verify(service).search(criteria);
    }

    @ParameterizedTest
    @CsvSource({"status,WRONG", "status,open", "priority,WRONG", "category,WRONG"})
    @DisplayName("TC-API-17: Invalid enum query values return 400 with a field error")
    void rejectsInvalidEnumFilter(String name, String value) throws Exception {
        expectBadField(mvc.perform(get(TICKETS).param(name, value)), name);
    }

    @Test
    @DisplayName("TC-API-18: Size above 100 returns 400")
    void rejectsOversizePage() throws Exception {
        expectBadField(mvc.perform(get(TICKETS).param("size", "101")), "size");
    }

    @ParameterizedTest
    @CsvSource({"size,0", "size,-1", "page,-1", "page,abc", "size,abc", "page,2147483647"})
    @DisplayName("TC-API-19: Invalid page and size values return 400 with a field error")
    void rejectsInvalidNumericParameters(String name, String value) throws Exception {
        expectBadField(mvc.perform(get(TICKETS).param(name, value)), name);
    }

    @ParameterizedTest
    @ValueSource(strings = {"password,asc", "title,sideways", "title,", "title,asc,desc"})
    @DisplayName("TC-API-20: Unsupported sort fields, directions, and formats return 400")
    void rejectsInvalidSort(String sort) throws Exception {
        expectBadField(mvc.perform(get(TICKETS).param("sort", sort)), "sort");
    }

    @Test
    @DisplayName("TC-API-33: Blank status and paging parameters are treated as omitted")
    void omitsBlankStatusAndPaging() throws Exception {
        TicketSearchCriteria defaults = defaultCriteria();
        when(service.search(defaults)).thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));

        mvc.perform(get(TICKETS).param("status", "").param("page", "").param("size", "").param("sort", ""))
                .andExpect(status().isOk());
        verify(service).search(defaults);
    }

    @Test
    @DisplayName("TC-API-34: Whitespace-only q is treated as omitted")
    void omitsBlankSearch() throws Exception {
        TicketSearchCriteria defaults = defaultCriteria();
        when(service.search(defaults)).thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));

        mvc.perform(get(TICKETS).param("q", "   "))
                .andExpect(status().isOk());
        verify(service).search(defaults);
    }

    @Test
    @DisplayName("TC-API-35: Missing sort direction defaults to ascending with an ID tie-breaker")
    void defaultsExplicitSortToAscending() throws Exception {
        TicketSearchCriteria criteria = new TicketSearchCriteria(
                null, null, null, "login", PageRequest.of(1, 3, Sort.by(Sort.Direction.ASC, "title", "id")));
        when(service.search(criteria)).thenReturn(new PageResponse<>(List.of(), 1, 3, 0, 0));

        mvc.perform(get(TICKETS).param("sort", "title").param("page", "1").param("size", "3")
                        .param("q", "  login  "))
                .andExpect(status().isOk());
        verify(service).search(criteria);
    }

    @Test
    @DisplayName("TC-API-36: Repeated sort parameters return a field error")
    void rejectsRepeatedSort() throws Exception {
        expectBadField(mvc.perform(get(TICKETS).param("sort", "title,asc", "updatedAt,desc")), "sort");
    }

    @Test
    @DisplayName("TC-API-32: Unexpected errors return a safe 500 ProblemDetail")
    void hidesUnexpectedErrorDetails() throws Exception {
        when(service.getById(1)).thenThrow(new IllegalStateException("SQL: SELECT * FROM tickets"));

        mvc.perform(get(TICKETS + "/1"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.title").value("Internal Server Error"))
                .andExpect(jsonPath("$.detail").value("Unexpected error"))
                .andExpect(jsonPath("$.errors").doesNotExist())
                .andExpect(jsonPath("$.trace").doesNotExist())
                .andExpect(content().string(not(containsString("SELECT"))))
                .andExpect(content().string(not(containsString("IllegalStateException"))));
    }

    @Test
    @DisplayName("TC-API-32: Invalid ticket operations map to a 409 ProblemDetail")
    void mapsInvalidOperationToConflict() throws Exception {
        when(service.getById(1)).thenThrow(new InvalidTicketOperationException("Ticket is closed"));

        mvc.perform(get(TICKETS + "/1"))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.title").value("Conflict"))
                .andExpect(jsonPath("$.detail").value("Ticket is closed"))
                .andExpect(jsonPath("$.errors").doesNotExist());
    }

    private TicketSearchCriteria defaultCriteria() {
        return new TicketSearchCriteria(null, null, null, null,
                PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "createdAt", "id")));
    }

    private Map<String, Object> validBody() {
        return new HashMap<>(Map.of("title", "Cannot log in", "description", "No reset email",
                "requesterEmail", "asha@example.com", "priority", "HIGH", "category", "ACCOUNT"));
    }

    private ResultActions create(Map<String, Object> body) throws Exception {
        return mvc.perform(post(TICKETS).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)));
    }

    private void expectInvalidValue(String field, Object value) throws Exception {
        Map<String, Object> body = validBody();
        body.put(field, value);
        expectBadField(create(body), field);
    }

    private void expectBadField(ResultActions result, String field) throws Exception {
        result.andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.title").value("Bad Request"))
                .andExpect(jsonPath("$.detail").isNotEmpty())
                .andExpect(jsonPath("$.errors." + field).isNotEmpty());
        verifyNoInteractions(service);
    }
}
