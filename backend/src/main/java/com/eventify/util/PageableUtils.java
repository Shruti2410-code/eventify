package com.eventify.util;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.List;
import java.util.Set;

/**
 * Shared pagination sanitation (PRD §8.1): page is 0-based, size defaults to 10
 * and is capped at 100, and only known sort properties are accepted.
 */
public final class PageableUtils {

    private static final int DEFAULT_PAGE_SIZE = 10;
    private static final int MAX_PAGE_SIZE = 100;

    private PageableUtils() {
    }

    public static Pageable sanitize(Pageable pageable, Set<String> allowedSortProperties,
                                    Sort defaultSort) {
        int pageNumber = Math.max(pageable.getPageNumber(), 0);
        int pageSize = pageable.getPageSize();
        if (pageSize <= 0) {
            pageSize = DEFAULT_PAGE_SIZE;
        }
        pageSize = Math.min(pageSize, MAX_PAGE_SIZE);

        Sort sort = pageable.getSort();
        if (sort == null || sort.isUnsorted()) {
            return PageRequest.of(pageNumber, pageSize, defaultSort);
        }

        List<Sort.Order> orders = sort.stream()
                .filter(order -> allowedSortProperties.contains(order.getProperty()))
                .toList();

        return PageRequest.of(pageNumber, pageSize,
                orders.isEmpty() ? defaultSort : Sort.by(orders.toArray(Sort.Order[]::new)));
    }
}
