package com.iyzipay.archive.retention;

import com.iyzipay.archive.model.EvidenceNode;
import com.iyzipay.archive.model.EvidenceSession;
import com.iyzipay.archive.model.StorageTier;
import com.iyzipay.archive.search.EvidenceSearchService;
import com.iyzipay.archive.storage.TieredStorageManager;

import java.io.Serializable;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class RetentionManager {

    private final Map<String, RetentionPolicy> policies;
    private final TieredStorageManager storage;
    private final EvidenceSearchService search;
    private final List<AuditLogEntry> auditLogs;
    private final Object auditLock;

    public RetentionManager(TieredStorageManager storage, EvidenceSearchService search) {
        this.storage = storage;
        this.search = search;
        this.policies = new ConcurrentHashMap<String, RetentionPolicy>();
        this.auditLogs = Collections.synchronizedList(new ArrayList<AuditLogEntry>());
        this.auditLock = new Object();
        registerDefaultPolicies();
    }

    private void registerDefaultPolicies() {
        registerPolicy(RetentionPolicy.standardPayment());
        registerPolicy(RetentionPolicy.auditPermanent());
        registerPolicy(RetentionPolicy.disputeShort());
    }

    public void registerPolicy(RetentionPolicy policy) {
        if (policy != null && policy.getCode() != null) {
            policies.put(policy.getCode(), policy);
        }
    }

    public RetentionPolicy getPolicy(String code) {
        return code != null ? policies.get(code) : null;
    }

    public Collection<RetentionPolicy> getAllPolicies() {
        return Collections.unmodifiableCollection(policies.values());
    }

    public RetentionPolicy resolvePolicyForSession(EvidenceSession session) {
        if (session == null) {
            return RetentionPolicy.standardPayment();
        }
        if (session.getRetentionPolicyCode() != null) {
            RetentionPolicy p = policies.get(session.getRetentionPolicyCode());
            if (p != null) {
                return p;
            }
        }
        return RetentionPolicy.standardPayment();
    }

    public RetentionPolicy resolvePolicyForNode(EvidenceNode node) {
        if (node == null) {
            return RetentionPolicy.standardPayment();
        }
        if (node.getRetentionPolicyCode() != null) {
            RetentionPolicy p = policies.get(node.getRetentionPolicyCode());
            if (p != null) {
                return p;
            }
        }
        return RetentionPolicy.standardPayment();
    }

    public TierMigrationReport runTierMigration() {
        TierMigrationReport report = new TierMigrationReport();
        long now = System.currentTimeMillis();
        int migratedSessions = 0;
        int migratedNodes = 0;
        int alreadyCorrect = 0;
        List<String> migratedSessionIds = new ArrayList<String>();
        List<String> migratedNodeIds = new ArrayList<String>();

        Collection<EvidenceSession> allSessions = new ArrayList<EvidenceSession>();
        allSessions.addAll(storage.getAllHotSessions());
        allSessions.addAll(storage.getAllWarmSessions());
        for (EvidenceSession session : allSessions) {
            RetentionPolicy policy = resolvePolicyForSession(session);
            long createdAt = session.getCreatedAt() != null ? session.getCreatedAt() : now;
            StorageTier expected = policy.determineTier(createdAt, now);
            StorageTier current = session.getCurrentTier() != null ? session.getCurrentTier() : StorageTier.HOT;
            if (expected != current) {
                storage.moveSessionToTier(session.getSessionId(), expected, true);
                migratedSessions++;
                migratedSessionIds.add(session.getSessionId());
                recordAudit(session.getSessionId(), null, "TIER_MIGRATION",
                        "Session moved from " + current + " to " + expected + " per policy " + policy.getCode());
            } else {
                alreadyCorrect++;
            }
        }

        Collection<EvidenceNode> allNodes = new ArrayList<EvidenceNode>();
        allNodes.addAll(storage.getAllHotNodes());
        allNodes.addAll(storage.getAllWarmNodes());
        for (EvidenceNode node : allNodes) {
            RetentionPolicy policy = resolvePolicyForNode(node);
            long createdAt = node.getCreatedAt() != null ? node.getCreatedAt() : now;
            StorageTier expected = policy.determineTier(createdAt, now);
            StorageTier current = node.getCurrentTier() != null ? node.getCurrentTier() : StorageTier.HOT;
            if (expected != current) {
                storage.moveNodeToTier(node.getNodeId(), expected);
                migratedNodes++;
                migratedNodeIds.add(node.getNodeId());
            }
        }

        report.setRunAt(now);
        report.setMigratedSessionCount(migratedSessions);
        report.setMigratedNodeCount(migratedNodes);
        report.setUnchangedCount(alreadyCorrect);
        report.setMigratedSessionIds(migratedSessionIds);
        report.setMigratedNodeIds(migratedNodeIds);
        return report;
    }

    public ExpirationReport runExpirationCheck() {
        ExpirationReport report = new ExpirationReport();
        long now = System.currentTimeMillis();
        int expiredSessions = 0;
        int deletedSessions = 0;
        int expiredNodes = 0;
        int deletedNodes = 0;
        int legalHoldProtected = 0;
        List<String> expiredSessionIds = new ArrayList<String>();
        List<String> deletedSessionIds = new ArrayList<String>();

        Collection<EvidenceSession> allSessions = new ArrayList<EvidenceSession>();
        allSessions.addAll(storage.getAllHotSessions());
        allSessions.addAll(storage.getAllWarmSessions());
        for (EvidenceSession session : allSessions) {
            RetentionPolicy policy = resolvePolicyForSession(session);
            long createdAt = session.getCreatedAt() != null ? session.getCreatedAt() : now;
            if (policy.isExpired(createdAt, now)) {
                expiredSessions++;
                expiredSessionIds.add(session.getSessionId());
                if (policy.isLegalHold()) {
                    legalHoldProtected++;
                } else if (policy.isDeleteOnExpire()) {
                    // Note: actual deletion from cold/archive files is handled by storage layer
                    deletedSessions++;
                    deletedSessionIds.add(session.getSessionId());
                    recordAudit(session.getSessionId(), null, "EXPIRATION_DELETE",
                            "Session deleted per policy " + policy.getCode());
                }
            }
        }

        report.setRunAt(now);
        report.setExpiredSessionCount(expiredSessions);
        report.setDeletedSessionCount(deletedSessions);
        report.setExpiredNodeCount(expiredNodes);
        report.setDeletedNodeCount(deletedNodes);
        report.setLegalHoldProtectedCount(legalHoldProtected);
        report.setExpiredSessionIds(expiredSessionIds);
        report.setDeletedSessionIds(deletedSessionIds);
        return report;
    }

    public ComplianceReport generateComplianceReport(String policyCode) {
        ComplianceReport report = new ComplianceReport();
        long now = System.currentTimeMillis();
        RetentionPolicy policy = policyCode != null ? policies.get(policyCode) : null;
        if (policy == null) {
            policy = RetentionPolicy.standardPayment();
        }
        int hotCount = 0, warmCount = 0, coldCount = 0, archiveCount = 0;
        int verifiedCount = 0, unverifiedCount = 0;
        int expiringSoon = 0;
        long soonThreshold = policy.getTotalRetentionMs() / 10;

        Collection<EvidenceSession> allSessions = new ArrayList<EvidenceSession>();
        allSessions.addAll(storage.getAllHotSessions());
        allSessions.addAll(storage.getAllWarmSessions());
        for (EvidenceSession s : allSessions) {
            StorageTier t = s.getCurrentTier();
            if (t == StorageTier.HOT) hotCount++;
            else if (t == StorageTier.WARM) warmCount++;
            else if (t == StorageTier.COLD) coldCount++;
            else if (t == StorageTier.ARCHIVE) archiveCount++;
            if (Boolean.TRUE.equals(s.getChainVerified())) verifiedCount++;
            else unverifiedCount++;
            long created = s.getCreatedAt() != null ? s.getCreatedAt() : now;
            if (policy.getTotalRetentionMs() - (now - created) < soonThreshold) {
                expiringSoon++;
            }
        }

        report.setGeneratedAt(now);
        report.setPolicyCode(policy.getCode());
        report.setPolicyName(policy.getName());
        report.setComplianceStandard(policy.getComplianceStandard());
        report.setJurisdiction(policy.getJurisdiction());
        report.setHotSessionCount(hotCount);
        report.setWarmSessionCount(warmCount);
        report.setColdSessionCount(coldCount);
        report.setArchiveSessionCount(archiveCount);
        report.setVerifiedCount(verifiedCount);
        report.setUnverifiedCount(unverifiedCount);
        report.setExpiringSoonCount(expiringSoon);
        report.setLegalHoldCount(policy.isLegalHold() ? (hotCount + warmCount) : 0);
        report.setOverallCompliant(unverifiedCount == 0);
        report.setAuditTrailEntryCount(auditLogs.size());
        return report;
    }

    public void recordAudit(String sessionId, String nodeId, String action, String detail) {
        AuditLogEntry entry = new AuditLogEntry();
        entry.setTimestamp(System.currentTimeMillis());
        entry.setSessionId(sessionId);
        entry.setNodeId(nodeId);
        entry.setAction(action);
        entry.setDetail(detail);
        synchronized (auditLock) {
            auditLogs.add(entry);
        }
    }

    public List<AuditLogEntry> getAuditLogs(long fromTime, long toTime) {
        List<AuditLogEntry> result = new ArrayList<AuditLogEntry>();
        synchronized (auditLock) {
            for (AuditLogEntry e : auditLogs) {
                if ((fromTime <= 0 || e.getTimestamp() >= fromTime) &&
                    (toTime <= 0 || e.getTimestamp() <= toTime)) {
                    result.add(e);
                }
            }
        }
        return result;
    }

    public static class TierMigrationReport implements Serializable {
        private static final long serialVersionUID = 1L;
        private long runAt;
        private int migratedSessionCount;
        private int migratedNodeCount;
        private int unchangedCount;
        private List<String> migratedSessionIds;
        private List<String> migratedNodeIds;

        public long getRunAt() { return runAt; }
        public void setRunAt(long v) { this.runAt = v; }
        public int getMigratedSessionCount() { return migratedSessionCount; }
        public void setMigratedSessionCount(int v) { this.migratedSessionCount = v; }
        public int getMigratedNodeCount() { return migratedNodeCount; }
        public void setMigratedNodeCount(int v) { this.migratedNodeCount = v; }
        public int getUnchangedCount() { return unchangedCount; }
        public void setUnchangedCount(int v) { this.unchangedCount = v; }
        public List<String> getMigratedSessionIds() { return migratedSessionIds; }
        public void setMigratedSessionIds(List<String> v) { this.migratedSessionIds = v; }
        public List<String> getMigratedNodeIds() { return migratedNodeIds; }
        public void setMigratedNodeIds(List<String> v) { this.migratedNodeIds = v; }
    }

    public static class ExpirationReport implements Serializable {
        private static final long serialVersionUID = 1L;
        private long runAt;
        private int expiredSessionCount;
        private int deletedSessionCount;
        private int expiredNodeCount;
        private int deletedNodeCount;
        private int legalHoldProtectedCount;
        private List<String> expiredSessionIds;
        private List<String> deletedSessionIds;

        public long getRunAt() { return runAt; }
        public void setRunAt(long v) { this.runAt = v; }
        public int getExpiredSessionCount() { return expiredSessionCount; }
        public void setExpiredSessionCount(int v) { this.expiredSessionCount = v; }
        public int getDeletedSessionCount() { return deletedSessionCount; }
        public void setDeletedSessionCount(int v) { this.deletedSessionCount = v; }
        public int getExpiredNodeCount() { return expiredNodeCount; }
        public void setExpiredNodeCount(int v) { this.expiredNodeCount = v; }
        public int getDeletedNodeCount() { return deletedNodeCount; }
        public void setDeletedNodeCount(int v) { this.deletedNodeCount = v; }
        public int getLegalHoldProtectedCount() { return legalHoldProtectedCount; }
        public void setLegalHoldProtectedCount(int v) { this.legalHoldProtectedCount = v; }
        public List<String> getExpiredSessionIds() { return expiredSessionIds; }
        public void setExpiredSessionIds(List<String> v) { this.expiredSessionIds = v; }
        public List<String> getDeletedSessionIds() { return deletedSessionIds; }
        public void setDeletedSessionIds(List<String> v) { this.deletedSessionIds = v; }
    }

    public static class ComplianceReport implements Serializable {
        private static final long serialVersionUID = 1L;
        private long generatedAt;
        private String policyCode;
        private String policyName;
        private String complianceStandard;
        private String jurisdiction;
        private int hotSessionCount;
        private int warmSessionCount;
        private int coldSessionCount;
        private int archiveSessionCount;
        private int verifiedCount;
        private int unverifiedCount;
        private int expiringSoonCount;
        private int legalHoldCount;
        private int auditTrailEntryCount;
        private boolean overallCompliant;

        public long getGeneratedAt() { return generatedAt; }
        public void setGeneratedAt(long v) { this.generatedAt = v; }
        public String getPolicyCode() { return policyCode; }
        public void setPolicyCode(String v) { this.policyCode = v; }
        public String getPolicyName() { return policyName; }
        public void setPolicyName(String v) { this.policyName = v; }
        public String getComplianceStandard() { return complianceStandard; }
        public void setComplianceStandard(String v) { this.complianceStandard = v; }
        public String getJurisdiction() { return jurisdiction; }
        public void setJurisdiction(String v) { this.jurisdiction = v; }
        public int getHotSessionCount() { return hotSessionCount; }
        public void setHotSessionCount(int v) { this.hotSessionCount = v; }
        public int getWarmSessionCount() { return warmSessionCount; }
        public void setWarmSessionCount(int v) { this.warmSessionCount = v; }
        public int getColdSessionCount() { return coldSessionCount; }
        public void setColdSessionCount(int v) { this.coldSessionCount = v; }
        public int getArchiveSessionCount() { return archiveSessionCount; }
        public void setArchiveSessionCount(int v) { this.archiveSessionCount = v; }
        public int getVerifiedCount() { return verifiedCount; }
        public void setVerifiedCount(int v) { this.verifiedCount = v; }
        public int getUnverifiedCount() { return unverifiedCount; }
        public void setUnverifiedCount(int v) { this.unverifiedCount = v; }
        public int getExpiringSoonCount() { return expiringSoonCount; }
        public void setExpiringSoonCount(int v) { this.expiringSoonCount = v; }
        public int getLegalHoldCount() { return legalHoldCount; }
        public void setLegalHoldCount(int v) { this.legalHoldCount = v; }
        public int getAuditTrailEntryCount() { return auditTrailEntryCount; }
        public void setAuditTrailEntryCount(int v) { this.auditTrailEntryCount = v; }
        public boolean isOverallCompliant() { return overallCompliant; }
        public void setOverallCompliant(boolean v) { this.overallCompliant = v; }
    }

    public static class AuditLogEntry implements Serializable {
        private static final long serialVersionUID = 1L;
        private long timestamp;
        private String sessionId;
        private String nodeId;
        private String action;
        private String detail;

        public long getTimestamp() { return timestamp; }
        public void setTimestamp(long v) { this.timestamp = v; }
        public String getSessionId() { return sessionId; }
        public void setSessionId(String v) { this.sessionId = v; }
        public String getNodeId() { return nodeId; }
        public void setNodeId(String v) { this.nodeId = v; }
        public String getAction() { return action; }
        public void setAction(String v) { this.action = v; }
        public String getDetail() { return detail; }
        public void setDetail(String v) { this.detail = v; }
    }
}
