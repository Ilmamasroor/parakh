package com.neuralknights.parakh.common;

import java.util.List;

/** Standard paginated list envelope matching the Parakh API contract. */
public record PageResponse<T>(List<T> items, int page, int size, long total) {}
