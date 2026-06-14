package com.iyzipay.archive;

import com.iyzipay.archive.desensitize.SensitiveDataDesensitizer;
import com.iyzipay.archive.export.BatchExporter;
import com.iyzipay.archive.export.ExportFormat;
import com.iyzipay.archive.hashchain.ChainVerificationResult;
import com.iyzipay.archive.hashchain.HashChainManager;
import com.iyzipay.archive.model.*;
import com.iyzipay.archive.retention.RetentionManager;
import com.iyzipay.archive.retention.RetentionPolicy;
import com.iyzipay.archive.search.EvidenceSearchService;
import com.iyzipay.archive.storage.TieredStorageManager;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

public class TransactionEvidenceArchive {

    private static volatile TransactionEvidenceArchive INSTANCE;

    private final TieredStorageManager storage;
    private final EvidenceSearchService search;
    private final HashChainManager hashChain;
    private final SensitiveDataDesensitizer desensitizer;
    private final BatchExporter exporter;
    private final RetentionManager retention;
    private final Map<String, EvidenceSession> activeSessions;
    private final Map<String, EvidenceNode> lastNodeBySession;
    private final AtomicInteger nodeIdSeq;
    private final AtomicInteger sessionIdSeq;
    private final Object chainLock;

    private TransactionEvidenceArchive() {
        this.storage = new TieredStorageManager();
        this.search = new EvidenceSearchService(this.storage);
        this.hashChain = new HashChainManager();
        this.desensitizer = new SensitiveDataDesensitizer();
        this.exporter = new BatchExporter();
        this.retention = new RetentionManager(this.storage, this.search);
        this.activeSessions = new ConcurrentHashMap<String, EvidenceSession>();
        this.lastNodeBySession = new ConcurrentHashMap<String, EvidenceNode>();
        this.nodeIdSeq = new AtomicInteger(0);
        this.sessionIdSeq = new AtomicInteger(0);
        this.chainLock = new Object();
    }

    public static TransactionEvidenceArchive getInstance() {
        if (INSTANCE == null) {
            synchronized (TransactionEvidenceArchive.class) {
                if (INSTANCE == null) {
                    INSTANCE = new TransactionEvidenceArchive();
                }
            }
        }
        return INSTANCE;
    }

    public static void resetForTesting() {
        synchronized (TransactionEvidenceArchive.class) {
            INSTANCE = new TransactionEvidenceArchive();
        }
    }

    public String startSession(String conversationId, String merchantId, String paymentId, String orderId, String retentionPolicyCode) {
        String sessionId = generateSessionId();
        EvidenceSession session = new EvidenceSession();
        session.setSessionId(sessionId);
        session.setConversationId(conversationId);
        session.setMerchantId(merchantId);
        session.setPaymentId(paymentId);
        session.setOrderId(orderId);
        long now = System.currentTimeMillis();
        session.setStartTime(now);
        session.setCreatedAt(now);
        session.setUpdatedAt(now);
        session.setCurrentTier(StorageTier.HOT);
        session.setNodeCount(0);
        if (retentionPolicyCode != null && retention.getPolicy(retentionPolicyCode) != null) {
            session.setRetentionPolicyCode(retentionPolicyCode);
        } else {
            session.setRetentionPolicyCode(RetentionPolicy.standardPayment().getCode());
        }
        activeSessions.put(sessionId, session);
        retention.recordAudit(sessionId, null, "SESSION_START",
                "Session started for conversationId=" + conversationId);
        return sessionId;
    }

    public EvidenceNode archiveRequestPayload(String sessionId, String conversationId,
                                              String apiEndpoint, String httpMethod,
                                              String rawRequestJson, Map<String, String> httpHeaders,
                                              String operator, String sourceIp) {
        EvidenceSession session = getOrCreateSession(sessionId, conversationId);
        String sanitized = desensitizer.deserializeAndSanitize(rawRequestJson);
        EvidenceNode node = new EvidenceNode();
        node.setNodeId(generateNodeId());
        node.setSessionId(session.getSessionId());
        node.setConversationId(conversationId);
        node.setEvidenceType(EvidenceType.REQUEST_PAYLOAD);
        node.setTimestamp(System.currentTimeMillis());
        node.setRawPayload(rawRequestJson);
        node.setSanitizedPayload(sanitized);
        node.setApiEndpoint(apiEndpoint);
        node.setHttpMethod(httpMethod);
        node.setOperator(operator);
        node.setSourceIp(sourceIp);
        node.setCurrentTier(StorageTier.HOT);
        node.setRetentionPolicyCode(session.getRetentionPolicyCode());
        node.setTags("request");

        EvidenceNode last;
        synchronized (chainLock) {
            last = lastNodeBySession.get(session.getSessionId());
            hashChain.linkNode(node, last);
            lastNodeBySession.put(session.getSessionId(), node);
            session.addNode(node);
            storage.storeNode(node);
        }
        search.indexNode(node);
        retention.recordAudit(session.getSessionId(), node.getNodeId(), "ARCHIVE_REQUEST",
                "Request payload archived for endpoint=" + apiEndpoint);
        return node;
    }

    public EvidenceNode archiveResponsePayload(String sessionId, String conversationId,
                                               String apiEndpoint, String httpMethod,
                                               int httpStatusCode, String rawResponseJson,
                                               String responseSignature, String signatureAlgorithm,
                                               String operator) {
        EvidenceSession session = getOrCreateSession(sessionId, conversationId);
        String sanitized = desensitizer.deserializeAndSanitize(rawResponseJson);
        EvidenceNode node = new EvidenceNode();
        node.setNodeId(generateNodeId());
        node.setSessionId(session.getSessionId());
        node.setConversationId(conversationId);
        node.setEvidenceType(EvidenceType.RESPONSE_PAYLOAD);
        node.setTimestamp(System.currentTimeMillis());
        node.setRawPayload(rawResponseJson);
        node.setSanitizedPayload(sanitized);
        node.setApiEndpoint(apiEndpoint);
        node.setHttpMethod(httpMethod);
        node.setHttpStatusCode(httpStatusCode);
        node.setResponseSignature(responseSignature);
        node.setSignatureAlgorithm(signatureAlgorithm);
        node.setOperator(operator);
        node.setCurrentTier(StorageTier.HOT);
        node.setRetentionPolicyCode(session.getRetentionPolicyCode());
        node.setTags("response");

        EvidenceNode last;
        synchronized (chainLock) {
            last = lastNodeBySession.get(session.getSessionId());
            hashChain.linkNode(node, last);
            lastNodeBySession.put(session.getSessionId(), node);
            session.addNode(node);
            storage.storeNode(node);
        }
        search.indexNode(node);
        if (responseSignature != null) {
            EvidenceNode sigNode = new EvidenceNode();
            sigNode.setNodeId(generateNodeId());
            sigNode.setSessionId(session.getSessionId());
            sigNode.setConversationId(conversationId);
            sigNode.setEvidenceType(EvidenceType.RESPONSE_SIGNATURE);
            sigNode.setTimestamp(System.currentTimeMillis());
            sigNode.setRawPayload(responseSignature);
            sigNode.setSanitizedPayload(responseSignature);
            sigNode.setResponseSignature(responseSignature);
            sigNode.setSignatureAlgorithm(signatureAlgorithm);
            sigNode.setApiEndpoint(apiEndpoint);
            sigNode.setHttpStatusCode(httpStatusCode);
            sigNode.setCurrentTier(StorageTier.HOT);
            sigNode.setRetentionPolicyCode(session.getRetentionPolicyCode());
            sigNode.setTags("signature");
            synchronized (chainLock) {
                EvidenceNode sigLast = lastNodeBySession.get(session.getSessionId());
                hashChain.linkNode(sigNode, sigLast);
                lastNodeBySession.put(session.getSessionId(), sigNode);
                session.addNode(sigNode);
                storage.storeNode(sigNode);
            }
            search.indexNode(sigNode);
        }
        retention.recordAudit(session.getSessionId(), node.getNodeId(), "ARCHIVE_RESPONSE",
                "Response archived status=" + httpStatusCode);
        return node;
    }

    public EvidenceNode archiveStateTransition(String sessionId, String conversationId,
                                               String fromState, String toState,
                                               String operation, String operator,
                                               String reason, String source) {
        EvidenceSession session = getOrCreateSession(sessionId, conversationId);
        StateTransition transition = new StateTransition();
        transition.setTransitionId("TR-" + System.currentTimeMillis() + "-" + nodeIdSeq.incrementAndGet());
        transition.setFromState(fromState);
        transition.setToState(toState);
        transition.setOperation(operation);
        transition.setOperator(operator);
        transition.setReason(reason);
        transition.setTransitionTime(System.currentTimeMillis());
        transition.setSource(source);

        EvidenceNode node = new EvidenceNode();
        node.setNodeId(generateNodeId());
        node.setSessionId(session.getSessionId());
        node.setConversationId(conversationId);
        node.setEvidenceType(EvidenceType.STATE_TRANSITION);
        node.setTimestamp(transition.getTransitionTime());
        node.setStateTransition(transition);
        node.setOperator(operator);
        node.setCurrentTier(StorageTier.HOT);
        node.setRetentionPolicyCode(session.getRetentionPolicyCode());
        node.setTags("state:" + fromState + "->" + toState);
        if (session.getInitialStatus() == null) {
            session.setInitialStatus(fromState);
        }
        session.setFinalStatus(toState);

        EvidenceNode last;
        synchronized (chainLock) {
            last = lastNodeBySession.get(session.getSessionId());
            hashChain.linkNode(node, last);
            lastNodeBySession.put(session.getSessionId(), node);
            session.addNode(node);
            storage.storeNode(node);
        }
        search.indexNode(node);
        retention.recordAudit(session.getSessionId(), node.getNodeId(), "STATE_TRANSITION",
                fromState + " -> " + toState + " via " + operation);
        return node;
    }

    public EvidenceSession finalizeSession(String sessionId) {
        EvidenceSession session = activeSessions.get(sessionId);
        if (session == null) {
            session = storage.getSession(sessionId);
        }
        if (session == null) {
            return null;
        }
        session.setEndTime(System.currentTimeMillis());
        session.setUpdatedAt(System.currentTimeMillis());
        synchronized (chainLock) {
            hashChain.finalizeSession(session);
            storage.storeSession(session);
        }
        search.indexSession(session);
        activeSessions.remove(sessionId);
        lastNodeBySession.remove(sessionId);
        retention.recordAudit(sessionId, null, "SESSION_FINALIZE",
                "Session finalized with " + session.getNodeCount() + " nodes, verified=" + session.getChainVerified());
        return session;
    }

    public ChainVerificationResult verifySessionChain(String sessionId) {
        EvidenceSession session = findSession(sessionId);
        if (session == null) {
            ChainVerificationResult r = new ChainVerificationResult();
            r.setValid(false);
            r.setMessage("Session not found: " + sessionId);
            return r;
        }
        return hashChain.verifySessionChain(session);
    }

    public EvidenceSession findSession(String sessionId) {
        EvidenceSession s = search.findSessionById(sessionId);
        if (s == null) {
            s = activeSessions.get(sessionId);
        }
        return s;
    }

    public EvidenceSession findSessionByConversation(String conversationId) {
        return search.findSessionByConversationId(conversationId);
    }

    public EvidenceSession findSessionByPayment(String paymentId) {
        return search.findSessionByPaymentId(paymentId);
    }

    public PagedResult<EvidenceSession> searchSessions(ArchiveQueryCriteria criteria) {
        return search.searchSessions(criteria);
    }

    public PagedResult<EvidenceNode> searchNodes(ArchiveQueryCriteria criteria) {
        return search.searchNodes(criteria);
    }

    public List<EvidenceNode> getSessionNodes(String sessionId) {
        return search.findNodesBySessionId(sessionId);
    }

    public BatchExporter.ExportResult exportSessions(List<String> sessionIds, ExportFormat format, boolean includeNodes) {
        List<EvidenceSession> sessions = new ArrayList<EvidenceSession>();
        for (String sid : sessionIds) {
            EvidenceSession s = findSession(sid);
            if (s != null) {
                sessions.add(s);
            }
        }
        BatchExporter.ExportResult result = exporter.exportSessions(sessions, format, includeNodes);
        if (!sessionIds.isEmpty()) {
            retention.recordAudit(sessionIds.get(0), null, "EXPORT_SESSIONS",
                    "Exported " + sessions.size() + " sessions in " + format + " format");
        }
        return result;
    }

    public BatchExporter.ExportResult exportNodesByCriteria(ArchiveQueryCriteria criteria, ExportFormat format) {
        PagedResult<EvidenceNode> paged = searchNodes(criteria);
        List<EvidenceNode> all = new ArrayList<EvidenceNode>();
        if (paged != null && paged.getData() != null) {
            all.addAll(paged.getData());
        }
        return exporter.exportNodes(all, format);
    }

    public boolean writeExportToFile(BatchExporter.ExportResult result, String outputDir) {
        return exporter.writeToFile(result, outputDir);
    }

    public RetentionManager.TierMigrationReport runTierMigration() {
        return retention.runTierMigration();
    }

    public RetentionManager.ExpirationReport runExpirationCheck() {
        return retention.runExpirationCheck();
    }

    public RetentionManager.ComplianceReport generateComplianceReport(String policyCode) {
        return retention.generateComplianceReport(policyCode);
    }

    public TieredStorageManager.StorageStats getStorageStats() {
        return storage.getStats();
    }

    public SensitiveDataDesensitizer getDesensitizer() {
        return desensitizer;
    }

    public void registerRetentionPolicy(RetentionPolicy policy) {
        retention.registerPolicy(policy);
    }

    public Collection<RetentionPolicy> getRetentionPolicies() {
        return retention.getAllPolicies();
    }

    public void moveSessionToStorageTier(String sessionId, StorageTier tier, boolean includeNodes) {
        storage.moveSessionToTier(sessionId, tier, includeNodes);
    }

    private EvidenceSession getOrCreateSession(String sessionId, String conversationId) {
        if (sessionId != null) {
            EvidenceSession s = activeSessions.get(sessionId);
            if (s != null) {
                return s;
            }
            s = storage.getSession(sessionId);
            if (s != null) {
                activeSessions.put(sessionId, s);
                return s;
            }
        }
        String newSessionId = startSession(conversationId, null, null, null, null);
        return activeSessions.get(newSessionId);
    }

    private String generateNodeId() {
        long ts = System.currentTimeMillis();
        int seq = nodeIdSeq.incrementAndGet();
        return "EVN-" + ts + "-" + seq;
    }

    private String generateSessionId() {
        long ts = System.currentTimeMillis();
        int seq = sessionIdSeq.incrementAndGet();
        String raw = "EVS-" + ts + "-" + seq;
        return HashChainManager.sha256(raw).substring(0, 16).toUpperCase() + "-" + seq;
    }
}
