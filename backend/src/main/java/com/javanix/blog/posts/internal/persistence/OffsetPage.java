package com.javanix.blog.posts.internal.persistence;

import org.springframework.data.domain.AbstractPageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/** A {@code limit}/{@code offset} window; the order is fixed by the query. */
public final class OffsetPage extends AbstractPageRequest {

    private final long offset;

    private OffsetPage(long offset, int limit) {
        super(0, limit);
        this.offset = offset;
    }

    public static OffsetPage of(int limit, long offset) {
        return new OffsetPage(offset, limit);
    }

    @Override
    public long getOffset() { return offset; }

    @Override
    public Sort getSort() { return Sort.unsorted(); }

    @Override
    public Pageable next() { return new OffsetPage(offset + getPageSize(), getPageSize()); }

    @Override
    public Pageable previous() { return new OffsetPage(Math.max(0, offset - getPageSize()), getPageSize()); }

    @Override
    public Pageable first() { return new OffsetPage(0, getPageSize()); }

    @Override
    public Pageable withPage(int pageNumber) { return new OffsetPage((long) pageNumber * getPageSize(), getPageSize()); }
}
