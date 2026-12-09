package com.example.ticketsystem.controller;

import com.example.ticketsystem.dto.ChangeTicketStatusRequest;
import com.example.ticketsystem.dto.CreateTicketRequest;
import com.example.ticketsystem.dto.PageResponse;
import com.example.ticketsystem.dto.TicketResponse;
import com.example.ticketsystem.dto.UpdateTicketRequest;
import com.example.ticketsystem.service.TicketService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

@RestController
@RequestMapping("/api/tickets")
public class TicketController {

    private final TicketService service;

    public TicketController(TicketService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<TicketResponse> create(@Valid @RequestBody CreateTicketRequest request) {
        TicketResponse ticket = service.create(request);
        return ResponseEntity.created(URI.create("/api/tickets/" + ticket.id())).body(ticket);
    }

    @GetMapping
    public PageResponse<TicketResponse> search(@RequestParam MultiValueMap<String, String> parameters) {
        return service.search(TicketSearchParameters.parse(parameters));
    }

    @GetMapping("/{id}")
    public TicketResponse getById(@PathVariable("id") long id) {
        return service.getById(id);
    }

    @PutMapping("/{id}")
    public TicketResponse update(@PathVariable("id") long id, @Valid @RequestBody UpdateTicketRequest request) {
        return service.update(id, request);
    }

    @PatchMapping("/{id}/status")
    public TicketResponse changeStatus(@PathVariable("id") long id,
            @Valid @RequestBody ChangeTicketStatusRequest request) {
        return service.changeStatus(id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable("id") long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}
