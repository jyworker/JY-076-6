package com.iyzipay.archive.model;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class EvidenceSession implements Serializable {

    private static final long serialVersionUID = 1L;

    private String sessionId;
    private String conversationId;
    private String merchantId;
    private String paymentId;
    private String orderId;
    private Long startTime;
    private Long endTime;
    private String sessionRootHash;
    private Integer nodeCount;
    private StorageTier currentTier;
    private List<String> nodeIds;
    private List<EvidenceNode> nodes;
    private String initialStatus;
    private String finalStatus;
    private String retentionPolicyCode;
    private Boolean chainVerified;
    private Long createdAt;
    private Long updatedAt;

    public EvidenceSession() {
        this.nodeIds = new ArrayList<String>();
        this.nodes = new ArrayList<EvidenceNode>();
    }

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

    public String getMerchantId() {
        return merchantId;
    }

    public void setMerchantId(String merchantId) {
        this.merchantId = merchantId;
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

    public Long getStartTime() {
        return startTime;
    }

    public void setStartTime(Long startTime) {
        this.startTime = startTime;
    }

    public Long getEndTime() {
        return endTime;
    }

    public void setEndTime(Long endTime) {
        this.endTime = endTime;
    }

    public String getSessionRootHash() {
        return sessionRootHash;
    }

    public void setSessionRootHash(String sessionRootHash) {
        this.sessionRootHash = sessionRootHash;
    }

    public Integer getNodeCount() {
        return nodeCount;
    }

    public void setNodeCount(Integer nodeCount) {
        this.nodeCount = nodeCount;
    }

    public StorageTier getCurrentTier() {
        return currentTier;
    }

    public void setCurrentTier(StorageTier currentTier) {
        this.currentTier = currentTier;
    }

    public List<String> getNodeIds() {
        return nodeIds;
    }

    public void setNodeIds(List<String> nodeIds) {
        this.nodeIds = nodeIds;
    }

    public List<EvidenceNode> getNodes() {
        return nodes;
    }

    public void setNodes(List<EvidenceNode> nodes) {
        this.nodes = nodes;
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

    public String getRetentionPolicyCode() {
        return retentionPolicyCode;
    }

    public void setRetentionPolicyCode(String retentionPolicyCode) {
        this.retentionPolicyCode = retentionPolicyCode;
    }

    public Boolean getChainVerified() {
        return chainVerified;
    }

    public void setChainVerified(Boolean chainVerified) {
        this.chainVerified = chainVerified;
    }

    public Long getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Long createdAt) {
        this.createdAt = createdAt;
    }

    public Long getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Long updatedAt) {
        this.updatedAt = updatedAt;
    }

    public void addNode(EvidenceNode node) {
        this.nodeIds.add(node.getNodeId());
        this.nodes.add(node);
        this.nodeCount = this.nodes.size();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        EvidenceSession that = (EvidenceSession) o;
        return Objects.equals(sessionId, that.sessionId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(sessionId);
    }
}
