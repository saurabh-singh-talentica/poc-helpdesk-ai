package com.helpdesk.ai.utils;

import lombok.extern.slf4j.Slf4j;
import com.helpdesk.ai.exception.BadRequestException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Pageable;

/** Helper for building validated {@link Pageable} objects. */
@Slf4j
public class PaginationUtils {
    /**
     * Builds a {@link Pageable}.
     *
     * @param page zero-based page index, must be {@code >= 0}
     * @param size page size, must be between 1 and 100
     * @throws BadRequestException if page or size is out of range
     */
    public static Pageable create(int page, int size, Sort sort){
        if(page<0){
            log.warn("Invalid page number. page: {}", page);
            throw new BadRequestException("Page must be greater than or equal to zero");
        }
        if(size <1 || size > 100){
            log.warn("Invalid page size. size: {}", size);
            throw new BadRequestException("Page size must be between 1 and 100");
        }
        // Not able to understand
//        if ((long) page * size > Integer.MAX_VALUE) {
//            throw new BadRequestException(
//                    "Requested page offset is too large"
//            );
//        }
        return  PageRequest.of(page,size,sort);
    }
}
