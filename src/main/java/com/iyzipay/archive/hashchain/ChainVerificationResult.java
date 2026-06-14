package com.iyzipay.archive.hashchain;

import java.io.Serializable;

public class ChainVerificationResult implements Serializable {

    private static final long serialVersionUID = 1L;

    private boolean valid;
    private boolean merkleMatch;
    private String message;
    private String computedMerkleRoot;
    private String sessionMerkleRoot;
    private String failedNodeId;
    private Integer failedIndex;
    private Integer verifiedCount;

    public boolean isValid() {
        return valid;
    }

    public void setValid(boolean valid) {
        this.valid = valid;
    }

    public boolean isMerkleMatch() {
        return merkleMatch;
    }

    public void setMerkleMatch(boolean merkleMatch) {
        this.merkleMatch = merkleMatch;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public String getComputedMerkleRoot() {
        return computedMerkleRoot;
    }

    public void setComputedMerkleRoot(String computedMerkleRoot) {
        this.computedMerkleRoot = computedMerkleRoot;
    }

    public String getSessionMerkleRoot() {
        return sessionMerkleRoot;
    }

    public void setSessionMerkleRoot(String sessionMerkleRoot) {
        this.sessionMerkleRoot = sessionMerkleRoot;
    }

    public String getFailedNodeId() {
        return failedNodeId;
    }

    public void setFailedNodeId(String failedNodeId) {
        this.failedNodeId = failedNodeId;
    }

    public Integer getFailedIndex() {
        return failedIndex;
    }

    public void setFailedIndex(Integer failedIndex) {
        this.failedIndex = failedIndex;
    }

    public Integer getVerifiedCount() {
        return verifiedCount;
    }

    public void setVerifiedCount(Integer verifiedCount) {
        this.verifiedCount = verifiedCount;
    }
}
