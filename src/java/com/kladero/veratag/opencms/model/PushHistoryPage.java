package com.kladero.veratag.opencms.model;

import java.util.List;

public record PushHistoryPage(List<Row> content, long totalElements, int pageNumber, int pageSize) {
    public PushHistoryPage {
        content = List.copyOf(content);
        if (pageNumber < 0 || pageSize < 1) throw new IllegalArgumentException("Invalid paging");
    }

    public record Row(long id, PushHistoryEntry value) {}

    public long totalPages() {
        return totalElements == 0 ? 0 : 1 + (totalElements - 1) / pageSize;
    }

    public boolean first() {
        return pageNumber == 0;
    }

    public boolean last() {
        return totalPages() == 0 || pageNumber + 1 >= totalPages();
    }
}
