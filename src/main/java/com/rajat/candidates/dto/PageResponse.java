package com.rajat.candidates.dto;

import org.springframework.data.domain.Page;

import java.util.List;

/**
 * Stable JSON shape for paged results. Spring's Page class is not meant to be serialized
 * directly: its JSON can change between versions, which would break API clients.
 */
public record PageResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages) {

    public static <T> PageResponse<T> from(Page<T> page) {
        return new PageResponse<>(page.getContent(), page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages());
    }
}
