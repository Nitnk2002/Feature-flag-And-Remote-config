package com.nitnk.FeFlagAndReConfig.utils;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

public final class PaginationUtil {

    public static final int DEFAULT_PAGE = 0;
    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_SIZE = 100;

    private PaginationUtil() {
    }

    public static Pageable createPageable(Integer page, Integer size, Sort primarySort) {
        int resolvedPage = page != null ? page : DEFAULT_PAGE;
        int resolvedSize = size != null ? size : DEFAULT_SIZE;

        if (resolvedPage < 0) {
            throw new IllegalArgumentException("Page index must not be negative");
        }
        if (resolvedSize <= 0) {
            throw new IllegalArgumentException("Page size must be greater than zero");
        }
        int clampedSize = Math.min(resolvedSize, MAX_SIZE);

        // Append _id DESC tie-breaker for deterministic stable sorting
        Sort stableSort = primarySort.and(Sort.by(Sort.Direction.DESC, "_id"));
        return PageRequest.of(resolvedPage, clampedSize, stableSort);
    }
}
