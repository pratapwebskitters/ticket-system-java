package com.example.ticketsystem.controller;

import com.example.ticketsystem.dto.TicketSearchCriteria;
import com.example.ticketsystem.exception.InvalidQueryParameterException;
import com.example.ticketsystem.model.TicketCategory;
import com.example.ticketsystem.model.TicketPriority;
import com.example.ticketsystem.model.TicketStatus;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.util.MultiValueMap;

import java.util.List;
import java.util.Set;

final class TicketSearchParameters {

    private static final Set<String> SORT_FIELDS = Set.of("createdAt", "updatedAt", "title");

    private TicketSearchParameters() {
    }

    static TicketSearchCriteria parse(MultiValueMap<String, String> parameters) {
        TicketStatus status = parseEnum(parameters, "status", TicketStatus.class);
        TicketPriority priority = parseEnum(parameters, "priority", TicketPriority.class);
        TicketCategory category = parseEnum(parameters, "category", TicketCategory.class);
        String q = optionalValue(parameters, "q");
        int page = parseInteger(parameters, "page", 0, 0, Integer.MAX_VALUE);
        int size = parseInteger(parameters, "size", 20, 1, 100);
        // JPA's offset argument is a signed 32-bit integer.
        if ((long) page * size > Integer.MAX_VALUE) {
            throw new InvalidQueryParameterException("page", "Page is too large for the requested size");
        }
        Sort sort = parseSort(parameters);
        return new TicketSearchCriteria(status, priority, category, q == null ? null : q.strip(),
                PageRequest.of(page, size, sort));
    }

    private static <E extends Enum<E>> E parseEnum(MultiValueMap<String, String> parameters,
            String name, Class<E> type) {
        String value = optionalValue(parameters, name);
        if (value == null) {
            return null;
        }
        try {
            return Enum.valueOf(type, value);
        } catch (IllegalArgumentException exception) {
            throw new InvalidQueryParameterException(name, "Invalid " + name + " value");
        }
    }

    private static int parseInteger(MultiValueMap<String, String> parameters, String name,
            int defaultValue, int min, int max) {
        String value = optionalValue(parameters, name);
        if (value == null) {
            return defaultValue;
        }

        int number;
        try {
            number = Integer.parseInt(value);
        } catch (NumberFormatException exception) {
            throw new InvalidQueryParameterException(name, "Must be an integer");
        }
        if (number < min || number > max) {
            throw new InvalidQueryParameterException(name, "Must be between " + min + " and " + max);
        }
        return number;
    }

    private static Sort parseSort(MultiValueMap<String, String> parameters) {
        List<String> sortValues = parameters.get("sort");
        if (sortValues != null && sortValues.size() > 1) {
            throw new InvalidQueryParameterException("sort", "Supply sort only once");
        }

        String value = optionalValue(parameters, "sort");
        if (value == null) {
            return Sort.by(Sort.Direction.DESC, "createdAt", "id");
        }

        String[] parts = value.split(",", -1);
        if (parts.length > 2 || !SORT_FIELDS.contains(parts[0])) {
            throw new InvalidQueryParameterException("sort", "Use createdAt, updatedAt, or title");
        }

        String direction = parts.length == 1 ? "asc" : parts[1];
        return switch (direction) {
            case "asc" -> Sort.by(Sort.Direction.ASC, parts[0], "id");
            case "desc" -> Sort.by(Sort.Direction.DESC, parts[0], "id");
            default -> throw new InvalidQueryParameterException("sort", "Direction must be asc or desc");
        };
    }

    private static String optionalValue(MultiValueMap<String, String> parameters, String name) {
        String value = parameters.getFirst(name);
        return value == null || value.isBlank() ? null : value;
    }
}
