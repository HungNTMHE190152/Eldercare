package com.eldercare.utils;

import java.util.List;

/** A bounded slice of a list for rendering one page of results. */
public final class PageWindow<T> {
    public static final int DEFAULT_PAGE_SIZE = 10;

    private final List<T> items;
    private final int currentPage;
    private final int pageSize;
    private final int totalItems;
    private final int totalPages;

    private PageWindow(List<T> items, int currentPage, int pageSize, int totalItems, int totalPages) {
        this.items = items;
        this.currentPage = currentPage;
        this.pageSize = pageSize;
        this.totalItems = totalItems;
        this.totalPages = totalPages;
    }

    public static <T> PageWindow<T> of(List<T> source, String requestedPage, int pageSize) {
        List<T> rows = source == null ? List.of() : source;
        int safeSize = Math.max(1, pageSize);
        int count = rows.size();
        int pages = Math.max(1, (int) Math.ceil(count / (double) safeSize));
        int requested = parsePage(requestedPage);
        int current = Math.min(requested, pages);
        int start = (current - 1) * safeSize;
        int end = Math.min(start + safeSize, count);
        List<T> visible = start >= count ? List.of() : List.copyOf(rows.subList(start, end));
        return new PageWindow<>(visible, current, safeSize, count, pages);
    }

    private static int parsePage(String value) {
        try {
            return Math.max(1, Integer.parseInt(value));
        } catch (NumberFormatException exception) {
            return 1;
        }
    }

    public List<T> getItems() { return items; }
    public int getCurrentPage() { return currentPage; }
    public int getPageSize() { return pageSize; }
    public int getTotalItems() { return totalItems; }
    public int getTotalPages() { return totalPages; }
    public boolean isHasPrevious() { return currentPage > 1; }
    public boolean isHasNext() { return currentPage < totalPages; }
    public int getPreviousPage() { return Math.max(1, currentPage - 1); }
    public int getNextPage() { return Math.min(totalPages, currentPage + 1); }
    public int getFirstItem() { return totalItems == 0 ? 0 : (currentPage - 1) * pageSize + 1; }
    public int getLastItem() { return Math.min(currentPage * pageSize, totalItems); }
}
