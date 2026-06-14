package com.iyzipay.archive.model;

import java.io.Serializable;
import java.util.Objects;

public class EvidenceNode implements Serializable {

    private static final long serialVersionUID = 1L;

    private String nodeId;
    private String sessionId;
    private String conversationId;
    private EvidenceType evidenceType;
    private Long timestamp;
    private String previousHash;
    private String nodeHash;
    private String merkleHash;
    private String rawPayload;
    private String sanitizedPayload;
    private String responseSignature;
    private String signatureAlgorithm;
    private StateTransition stateTransition;
    private String httpMethod;
    private String apiEndpoint;
    private Integer httpStatusCode;
    private String operator;
    private String sourceIp;
    private StorageTier currentTier;
    private Long createdAt;
    private Long updatedAt;
    private Integer chainSequence;
    private Boolean verified;
    private String retentionPolicyCode;
    private String tags;

    public String getNodeId() {
        return nodeId;
    }

    public void setNodeId(String nodeId) {
        this.nodeId = nodeId;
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

    public EvidenceType getEvidenceType() {
        return evidenceType;
    }

    public void setEvidenceType(EvidenceType evidenceType) {
        this.evidenceType = evidenceType;
    }

    public Long getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(Long timestamp) {
        this.timestamp = timestamp;
    }

    public String getPreviousHash() {
        return previousHash;
    }

    public void setPreviousHash(String previousHash) {
        this.previousHash = previousHash;
    }

    public String getNodeHash() {
        return nodeHash;
    }

    public void setNodeHash(String nodeHash) {
        this.nodeHash = nodeHash;
    }

    public String getMerkleHash() {
        return merkleHash;
    }

    public void setMerkleHash(String merkleHash) {
        this.merkleHash = merkleHash;
    }

    public String getRawPayload() {
        return rawPayload;
    }

    public void setRawPayload(String rawPayload) {
        this.rawPayload = rawPayload;
    }

    public String getSanitizedPayload() {
        return sanitizedPayload;
    }

    public void setSanitizedPayload(String sanitizedPayload) {
        this.sanitizedPayload = sanitizedPayload;
    }

    public String getResponseSignature() {
        return responseSignature;
    }

    public void setResponseSignature(String responseSignature) {
        this.responseSignature = responseSignature;
    }

    public String getSignatureAlgorithm() {
        return signatureAlgorithm;
    }

    public void setSignatureAlgorithm(String signatureAlgorithm) {
        this.signatureAlgorithm = signatureAlgorithm;
    }

    public StateTransition getStateTransition() {
        return stateTransition;
    }

    public void setStateTransition(StateTransition stateTransition) {
        this.stateTransition = stateTransition;
    }

    public String getHttpMethod() {
        return httpMethod;
    }

    public void setHttpMethod(String httpMethod) {
        this.httpMethod = httpMethod;
    }

    public String getApiEndpoint() {
        return apiEndpoint;
    }

    public void setApiEndpoint(String apiEndpoint) {
        this.apiEndpoint = apiEndpoint;
    }

    public Integer getHttpStatusCode() {
        return httpStatusCode;
    }

    public void setHttpStatusCode(Integer httpStatusCode) {
        this.httpStatusCode = httpStatusCode;
    }

    public String getOperator() {
        return operator;
    }

    public void setOperator(String operator) {
        this.operator = operator;
    }

    public String getSourceIp() {
        return sourceIp;
    }

    public void setSourceIp(String sourceIp) {
        this.sourceIp = sourceIp;
    }

    public StorageTier getCurrentTier() {
        return currentTier;
    }

    public void setCurrentTier(StorageTier currentTier) {
        this.currentTier = currentTier;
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

    public Integer getChainSequence() {
        return chainSequence;
    }

    public void setChainSequence(Integer chainSequence) {
        this.chainSequence = chainSequence;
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

    public String getTags() {
        return tags;
    }

    public void setTags(String tags) {
        this.tags = tags;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        EvidenceNode that = (EvidenceNode) o;
        return Objects.equals(nodeId, that.nodeId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(nodeId);
    }

    public String toCanonicalString() {
        StringBuilder sb = new StringBuilder();
        sb.append(nodeId).append("|");
        sb.append(sessionId).append("|");
        sb.append(conversationId).append("|");
        sb.append(evidenceType).append("|");
        sb.append(timestamp).append("|");
        sb.append(previousHash).append("|");
        sb.append(rawPayload != null ? rawPayload.length() : 0).append("|");
        sb.append(responseSignature).append("|");
        sb.append(chainSequence);
        if (stateTransition != null) {
            sb.append("|").append(stateTransition.toCanonicalString());
        }
        return sb.toString();
    }
}
