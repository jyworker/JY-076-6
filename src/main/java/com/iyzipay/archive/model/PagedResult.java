package com.iyzipay.archive.model;

import java.io.Serializable;
import java.util.List;

public class PagedResult<T> implements Serializable {

    private static final long serialVersionUID = 1L;

    private List<T> data;
    private Integer page;
    private Integer pageSize;
    private Long totalCount;
    private Integer totalPages;
    private Boolean hasNext;
    private Boolean hasPrevious;

    public PagedResult() {
    }

    public PagedResult(List<T> data, Integer page, Integer pageSize, Long totalCount) {
        this.data = data;
        this.page = page;
        this.pageSize = pageSize;
        this.totalCount = totalCount;
        this.totalPages = (int) Math.ceil((double) totalCount / (pageSize != null && pageSize > 0 ? pageSize : 50));
        this.hasNext = page < totalPages - 1;
        this.hasPrevious = page > 0;
    }

    public List<T> getData() {
        return data;
    }

    public void setData(List<T> data) {
        this.data = data;
    }

    public Integer getPage() {
        return page;
    }

    public void setPage(Integer page) {
        this.page = page;
    }

    public Integer getPageSize() {
        return pageSize;
    }

    public void setPageSize(Integer pageSize) {
        this.pageSize = pageSize;
    }

    public Long getTotalCount() {
        return totalCount;
    }

    public void setTotalCount(Long totalCount) {
        this.totalCount = totalCount;
    }

    public Integer getTotalPages() {
        return totalPages;
    }

    public void setTotalPages(Integer totalPages) {
        this.totalPages = totalPages;
    }

    public Boolean getHasNext() {
        return hasNext;
    }

    public void setHasNext(Boolean hasNext) {
        this.hasNext = hasNext;
    }

    public Boolean getHasPrevious() {
        return hasPrevious;
    }

    public void setHasPrevious(Boolean hasPrevious) {
        this.hasPrevious = hasPrevious;
    }
}
