package com.iyzipay.archive.model;

import java.io.Serializable;
import java.util.List;

public class ArchiveQueryCriteria implements Serializable {

    private static final long serialVersionUID = 1L;

    private String sessionId;
    private String conversationId;
    private String paymentId;
    private String orderId;
    private String merchantId;
    private List<EvidenceType> evidenceTypes;
    private List<String> tags;
    private Long startTimeFrom;
    private Long startTimeTo;
    private List<Integer> httpStatusCodes;
    private String apiEndpointContains;
    private String initialStatus;
    private String finalStatus;
    private List<StorageTier> storageTiers;
    private Boolean verified;
    private String retentionPolicyCode;
    private Integer page = 0;
    private Integer pageSize = 50;
    private String sortBy = "timestamp";
    private Boolean sortDesc = true;
    private Boolean includeRawPayload = false;

    public String getSessionId() {
        return sessionId;
    }

    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }

    public String getConversationId() {
        return conversationId;
    }

    public void setConversationId(String conversationId) {
        this.conversationId = conversationId;
    }

    public String getPaymentId() {
        return paymentId;
    }

    public void setPaymentId(String paymentId) {
        this.paymentId = paymentId;
    }

    public String getOrderId() {
        return orderId;
    }

    public void setOrderId(String orderId) {
        this.orderId = orderId;
    }

    public String getMerchantId() {
        return merchantId;
    }

    public void setMerchantId(String merchantId) {
        this.merchantId = merchantId;
    }

    public List<EvidenceType> getEvidenceTypes() {
        return evidenceTypes;
    }

    public void setEvidenceTypes(List<EvidenceType> evidenceTypes) {
        this.evidenceTypes = evidenceTypes;
    }

    public List<String> getTags() {
        return tags;
    }

    public void setTags(List<String> tags) {
        this.tags = tags;
    }

    public Long getStartTimeFrom() {
        return startTimeFrom;
    }

    public void setStartTimeFrom(Long startTimeFrom) {
        this.startTimeFrom = startTimeFrom;
    }

    public Long getStartTimeTo() {
        return startTimeTo;
    }

    public void setStartTimeTo(Long startTimeTo) {
        this.startTimeTo = startTimeTo;
    }

    public List<Integer> getHttpStatusCodes() {
        return httpStatusCodes;
    }

    public void setHttpStatusCodes(List<Integer> httpStatusCodes) {
        this.httpStatusCodes = httpStatusCodes;
    }

    public String getApiEndpointContains() {
        return apiEndpointContains;
    }

    public void setApiEndpointContains(String apiEndpointContains) {
        this.apiEndpointContains = apiEndpointContains;
    }

    public String getInitialStatus() {
        return initialStatus;
    }

    public void setInitialStatus(String initialStatus) {
        this.initialStatus = initialStatus;
    }

    public String getFinalStatus() {
        return finalStatus;
    }

    public void setFinalStatus(String finalStatus) {
        this.finalStatus = finalStatus;
    }

    public List<StorageTier> getStorageTiers() {
        return storageTiers;
    }

    public void setStorageTiers(List<StorageTier> storageTiers) {
        this.storageTiers = storageTiers;
    }

    public Boolean getVerified() {
        return verified;
    }

    public void setVerified(Boolean verified) {
        this.verified = verified;
    }

    public String getRetentionPolicyCode() {
        return retentionPolicyCode;
    }

    public void setRetentionPolicyCode(String retentionPolicyCode) {
        this.retentionPolicyCode = retentionPolicyCode;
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

    public String getSortBy() {
        return sortBy;
    }

    public void setSortBy(String sortBy) {
        this.sortBy = sortBy;
    }

    public Boolean getSortDesc() {
        return sortDesc;
    }

    public void setSortDesc(Boolean sortDesc) {
        this.sortDesc = sortDesc;
    }

    public Boolean getIncludeRawPayload() {
        return includeRawPayload;
    }

    public void setIncludeRawPayload(Boolean includeRawPayload) {
        this.includeRawPayload = includeRawPayload;
    }

    public int getOffset() {
        return (page != null ? page : 0) * (pageSize != null ? pageSize : 50);
    }
}
