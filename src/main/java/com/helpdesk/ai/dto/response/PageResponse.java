package com.helpdesk.ai.dto.response;

import org.springframework.data.domain.Page;

import java.util.List;

/** Simple paged response wrapper. */
public record PageResponse<T>(

        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean first,
        boolean last

) {

    /** Builds a {@code PageResponse} from a Spring Data {@link Page}. */
    public static <T> PageResponse<T> from(Page<T> result) {

        return new PageResponse<>(
                result.getContent(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages(),
                result.isFirst(),
                result.isLast()
        );
    }
}