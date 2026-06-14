package com.iyzipay.archive.search;

import com.google.gson.Gson;
import com.iyzipay.archive.model.*;
import com.iyzipay.archive.storage.TieredStorageManager;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class EvidenceSearchService {

    private final TieredStorageManager storage;
    private final Map<String, EvidenceSession> sessionBySessionId;
    private final Map<String, EvidenceSession> sessionByConversationId;
    private final Map<String, EvidenceSession> sessionByPaymentId;
    private final Map<String, EvidenceSession> sessionByOrderId;
    private final Map<String, List<EvidenceNode>> nodesBySessionId;
    private final Map<EvidenceType, List<String>> nodeIdsByType;
    private final Map<String, List<String>> sessionIdsByMerchant;
    private final Object indexLock;
    private final Gson gson;

    public EvidenceSearchService(TieredStorageManager storage) {
        this.storage = storage;
        this.sessionBySessionId = new ConcurrentHashMap<String, EvidenceSession>();
        this.sessionByConversationId = new ConcurrentHashMap<String, EvidenceSession>();
        this.sessionByPaymentId = new ConcurrentHashMap<String, EvidenceSession>();
        this.sessionByOrderId = new ConcurrentHashMap<String, EvidenceSession>();
        this.nodesBySessionId = new ConcurrentHashMap<String, List<EvidenceNode>>();
        this.nodeIdsByType = new ConcurrentHashMap<EvidenceType, List<String>>();
        this.sessionIdsByMerchant = new ConcurrentHashMap<String, List<String>>();
        this.indexLock = new Object();
        this.gson = new Gson();
    }

    public void indexSession(EvidenceSession session) {
        if (session == null) {
            return;
        }
        synchronized (indexLock) {
            sessionBySessionId.put(session.getSessionId(), session);
            if (session.getConversationId() != null) {
                sessionByConversationId.put(session.getConversationId(), session);
            }
            if (session.getPaymentId() != null) {
                sessionByPaymentId.put(session.getPaymentId(), session);
            }
            if (session.getOrderId() != null) {
                sessionByOrderId.put(session.getOrderId(), session);
            }
            if (session.getMerchantId() != null) {
                List<String> ids = sessionIdsByMerchant.get(session.getMerchantId());
                if (ids == null) {
                    ids = Collections.synchronizedList(new ArrayList<String>());
                    sessionIdsByMerchant.put(session.getMerchantId(), ids);
                }
                if (!ids.contains(session.getSessionId())) {
                    ids.add(session.getSessionId());
                }
            }
            if (session.getNodes() != null) {
                nodesBySessionId.put(session.getSessionId(),
                        Collections.synchronizedList(new ArrayList<EvidenceNode>(session.getNodes())));
                for (EvidenceNode n : session.getNodes()) {
                    indexNode(n);
                }
            }
        }
    }

    public void indexNode(EvidenceNode node) {
        if (node == null) {
            return;
        }
        synchronized (indexLock) {
            if (node.getSessionId() != null) {
                List<EvidenceNode> list = nodesBySessionId.get(node.getSessionId());
                if (list == null) {
                    list = Collections.synchronizedList(new ArrayList<EvidenceNode>());
                    nodesBySessionId.put(node.getSessionId(), list);
                }
                boolean exists = false;
                for (EvidenceNode existing : list) {
                    if (node.getNodeId().equals(existing.getNodeId())) {
                        exists = true;
                        break;
                    }
                }
                if (!exists) {
                    list.add(node);
                }
            }
            if (node.getEvidenceType() != null) {
                List<String> typeList = nodeIdsByType.get(node.getEvidenceType());
                if (typeList == null) {
                    typeList = Collections.synchronizedList(new ArrayList<String>());
                    nodeIdsByType.put(node.getEvidenceType(), typeList);
                }
                if (!typeList.contains(node.getNodeId())) {
                    typeList.add(node.getNodeId());
                }
            }
        }
    }

    public PagedResult<EvidenceSession> searchSessions(ArchiveQueryCriteria criteria) {
        if (criteria == null) {
            criteria = new ArchiveQueryCriteria();
        }
        List<EvidenceSession> candidates = collectCandidateSessions(criteria);
        List<EvidenceSession> filtered = applySessionFilters(candidates, criteria);
        applySessionSort(filtered, criteria);
        long total = filtered.size();
        int offset = criteria.getOffset();
        int size = criteria.getPageSize() != null ? criteria.getPageSize() : 50;
        int end = Math.min(offset + size, filtered.size());
        List<EvidenceSession> pageData = offset >= filtered.size()
                ? new ArrayList<EvidenceSession>()
                : new ArrayList<EvidenceSession>(filtered.subList(offset, end));
        if (!Boolean.TRUE.equals(criteria.getIncludeRawPayload())) {
            List<EvidenceSession> safeCopy = new ArrayList<EvidenceSession>();
            for (EvidenceSession s : pageData) {
                EvidenceSession copy = gson.fromJson(gson.toJson(s), EvidenceSession.class);
                if (copy.getNodes() != null) {
                    for (EvidenceNode n : copy.getNodes()) {
                        n.setRawPayload(null);
                    }
                }
                safeCopy.add(copy);
            }
            pageData = safeCopy;
        } else {
            List<EvidenceSession> safeCopy = new ArrayList<EvidenceSession>();
            for (EvidenceSession s : pageData) {
                EvidenceSession copy = gson.fromJson(gson.toJson(s), EvidenceSession.class);
                safeCopy.add(copy);
            }
            pageData = safeCopy;
        }
        int page = criteria.getPage() != null ? criteria.getPage() : 0;
        return new PagedResult<EvidenceSession>(pageData, page, size, total);
    }

    public PagedResult<EvidenceNode> searchNodes(ArchiveQueryCriteria criteria) {
        if (criteria == null) {
            criteria = new ArchiveQueryCriteria();
        }
        List<EvidenceNode> candidates = collectCandidateNodes(criteria);
        List<EvidenceNode> filtered = applyNodeFilters(candidates, criteria);
        applyNodeSort(filtered, criteria);
        long total = filtered.size();
        int offset = criteria.getOffset();
        int size = criteria.getPageSize() != null ? criteria.getPageSize() : 50;
        int end = Math.min(offset + size, filtered.size());
        List<EvidenceNode> pageData = offset >= filtered.size()
                ? new ArrayList<EvidenceNode>()
                : new ArrayList<EvidenceNode>(filtered.subList(offset, end));
        List<EvidenceNode> safeCopy = new ArrayList<EvidenceNode>();
        for (EvidenceNode n : pageData) {
            EvidenceNode copy = gson.fromJson(gson.toJson(n), EvidenceNode.class);
            if (!Boolean.TRUE.equals(criteria.getIncludeRawPayload())) {
                copy.setRawPayload(null);
            }
            safeCopy.add(copy);
        }
        pageData = safeCopy;
        int page = criteria.getPage() != null ? criteria.getPage() : 0;
        return new PagedResult<EvidenceNode>(pageData, page, size, total);
    }

    public EvidenceSession findSessionById(String sessionId) {
        if (sessionId == null) {
            return null;
        }
        EvidenceSession s = sessionBySessionId.get(sessionId);
        if (s == null) {
            s = storage.getSession(sessionId);
            if (s != null) {
                indexSession(s);
            }
        }
        return s;
    }

    public EvidenceSession findSessionByConversationId(String conversationId) {
        if (conversationId == null) {
            return null;
        }
        EvidenceSession s = sessionByConversationId.get(conversationId);
        if (s == null) {
            for (EvidenceSession candidate : sessionBySessionId.values()) {
                if (conversationId.equals(candidate.getConversationId())) {
                    s = candidate;
                    indexSession(s);
                    break;
                }
            }
        }
        return s;
    }

    public EvidenceSession findSessionByPaymentId(String paymentId) {
        if (paymentId == null) {
            return null;
        }
        return sessionByPaymentId.get(paymentId);
    }

    public EvidenceSession findSessionByOrderId(String orderId) {
        if (orderId == null) {
            return null;
        }
        return sessionByOrderId.get(orderId);
    }

    public List<EvidenceNode> findNodesBySessionId(String sessionId) {
        if (sessionId == null) {
            return new ArrayList<EvidenceNode>();
        }
        List<EvidenceNode> nodes = nodesBySessionId.get(sessionId);
        if (nodes != null) {
            return new ArrayList<EvidenceNode>(nodes);
        }
        EvidenceSession s = findSessionById(sessionId);
        if (s != null && s.getNodes() != null) {
            return new ArrayList<EvidenceNode>(s.getNodes());
        }
        return new ArrayList<EvidenceNode>();
    }

    public long countSessions(ArchiveQueryCriteria criteria) {
        List<EvidenceSession> candidates = collectCandidateSessions(criteria);
        return applySessionFilters(candidates, criteria).size();
    }

    public long countNodes(ArchiveQueryCriteria criteria) {
        List<EvidenceNode> candidates = collectCandidateNodes(criteria);
        return applyNodeFilters(candidates, criteria).size();
    }

    private List<EvidenceSession> collectCandidateSessions(ArchiveQueryCriteria c) {
        Set<EvidenceSession> result = new LinkedHashSet<EvidenceSession>();
        boolean usedIndex = false;
        if (c.getSessionId() != null) {
            EvidenceSession s = findSessionById(c.getSessionId());
            if (s != null) result.add(s);
            usedIndex = true;
        }
        if (c.getConversationId() != null) {
            EvidenceSession s = findSessionByConversationId(c.getConversationId());
            if (s != null) result.add(s);
            usedIndex = true;
        }
        if (c.getPaymentId() != null) {
            EvidenceSession s = findSessionByPaymentId(c.getPaymentId());
            if (s != null) result.add(s);
            usedIndex = true;
        }
        if (c.getOrderId() != null) {
            EvidenceSession s = findSessionByOrderId(c.getOrderId());
            if (s != null) result.add(s);
            usedIndex = true;
        }
        if (c.getMerchantId() != null) {
            List<String> ids = sessionIdsByMerchant.get(c.getMerchantId());
            if (ids != null) {
                for (String sid : ids) {
                    EvidenceSession s = findSessionById(sid);
                    if (s != null) result.add(s);
                }
                usedIndex = true;
            }
        }
        if (!usedIndex) {
            result.addAll(storage.getAllHotSessions());
            result.addAll(storage.getAllWarmSessions());
        }
        return new ArrayList<EvidenceSession>(result);
    }

    private List<EvidenceNode> collectCandidateNodes(ArchiveQueryCriteria c) {
        Set<EvidenceNode> result = new LinkedHashSet<EvidenceNode>();
        if (c.getSessionId() != null) {
            result.addAll(findNodesBySessionId(c.getSessionId()));
        } else if (c.getEvidenceTypes() != null && !c.getEvidenceTypes().isEmpty()) {
            for (EvidenceType t : c.getEvidenceTypes()) {
                List<String> ids = nodeIdsByType.get(t);
                if (ids != null) {
                    for (String nid : ids) {
                        EvidenceNode n = storage.getNode(nid);
                        if (n != null) result.add(n);
                    }
                }
            }
            if (result.isEmpty()) {
                for (EvidenceNode n : storage.getAllHotNodes()) result.add(n);
                for (EvidenceNode n : storage.getAllWarmNodes()) result.add(n);
            }
        } else {
            for (EvidenceNode n : storage.getAllHotNodes()) result.add(n);
            for (EvidenceNode n : storage.getAllWarmNodes()) result.add(n);
        }
        return new ArrayList<EvidenceNode>(result);
    }

    private List<EvidenceSession> applySessionFilters(List<EvidenceSession> sessions, ArchiveQueryCriteria c) {
        List<EvidenceSession> result = new ArrayList<EvidenceSession>();
        for (EvidenceSession s : sessions) {
            if (!matchBaseFilters(s, c)) continue;
            if (c.getStartTimeFrom() != null) {
                long t = s.getStartTime() != null ? s.getStartTime() : (s.getCreatedAt() != null ? s.getCreatedAt() : 0L);
                if (t < c.getStartTimeFrom()) continue;
            }
            if (c.getStartTimeTo() != null) {
                long t = s.getStartTime() != null ? s.getStartTime() : (s.getCreatedAt() != null ? s.getCreatedAt() : 0L);
                if (t > c.getStartTimeTo()) continue;
            }
            if (c.getInitialStatus() != null && !c.getInitialStatus().equals(s.getInitialStatus())) continue;
            if (c.getFinalStatus() != null && !c.getFinalStatus().equals(s.getFinalStatus())) continue;
            if (c.getStorageTiers() != null && !c.getStorageTiers().isEmpty()) {
                if (s.getCurrentTier() == null || !c.getStorageTiers().contains(s.getCurrentTier())) continue;
            }
            if (c.getVerified() != null) {
                if (s.getChainVerified() == null || !c.getVerified().equals(s.getChainVerified())) continue;
            }
            if (c.getRetentionPolicyCode() != null && !c.getRetentionPolicyCode().equals(s.getRetentionPolicyCode())) continue;
            result.add(s);
        }
        return result;
    }

    private boolean matchBaseFilters(EvidenceSession s, ArchiveQueryCriteria c) {
        if (c.getSessionId() != null && !c.getSessionId().equals(s.getSessionId())) return false;
        if (c.getConversationId() != null && !c.getConversationId().equals(s.getConversationId())) return false;
        if (c.getPaymentId() != null && !c.getPaymentId().equals(s.getPaymentId())) return false;
        if (c.getOrderId() != null && !c.getOrderId().equals(s.getOrderId())) return false;
        if (c.getMerchantId() != null && !c.getMerchantId().equals(s.getMerchantId())) return false;
        return true;
    }

    private List<EvidenceNode> applyNodeFilters(List<EvidenceNode> nodes, ArchiveQueryCriteria c) {
        List<EvidenceNode> result = new ArrayList<EvidenceNode>();
        for (EvidenceNode n : nodes) {
            if (c.getEvidenceTypes() != null && !c.getEvidenceTypes().isEmpty()) {
                if (n.getEvidenceType() == null || !c.getEvidenceTypes().contains(n.getEvidenceType())) continue;
            }
            if (c.getStartTimeFrom() != null) {
                long t = n.getTimestamp() != null ? n.getTimestamp() : 0L;
                if (t < c.getStartTimeFrom()) continue;
            }
            if (c.getStartTimeTo() != null) {
                long t = n.getTimestamp() != null ? n.getTimestamp() : 0L;
                if (t > c.getStartTimeTo()) continue;
            }
            if (c.getHttpStatusCodes() != null && !c.getHttpStatusCodes().isEmpty()) {
                if (n.getHttpStatusCode() == null || !c.getHttpStatusCodes().contains(n.getHttpStatusCode())) continue;
            }
            if (c.getApiEndpointContains() != null) {
                if (n.getApiEndpoint() == null || !n.getApiEndpoint().contains(c.getApiEndpointContains())) continue;
            }
            if (c.getStorageTiers() != null && !c.getStorageTiers().isEmpty()) {
                if (n.getCurrentTier() == null || !c.getStorageTiers().contains(n.getCurrentTier())) continue;
            }
            if (c.getVerified() != null) {
                if (n.getVerified() == null || !c.getVerified().equals(n.getVerified())) continue;
            }
            if (c.getRetentionPolicyCode() != null && !c.getRetentionPolicyCode().equals(n.getRetentionPolicyCode())) continue;
            if (c.getConversationId() != null && !c.getConversationId().equals(n.getConversationId())) continue;
            result.add(n);
        }
        return result;
    }

    private void applySessionSort(List<EvidenceSession> list, ArchiveQueryCriteria c) {
        final String sortBy = c.getSortBy() != null ? c.getSortBy() : "startTime";
        final boolean desc = Boolean.TRUE.equals(c.getSortDesc());
        Collections.sort(list, new Comparator<EvidenceSession>() {
            @Override
            public int compare(EvidenceSession a, EvidenceSession b) {
                int cmp = 0;
                if ("startTime".equals(sortBy)) {
                    long av = a.getStartTime() != null ? a.getStartTime() : 0L;
                    long bv = b.getStartTime() != null ? b.getStartTime() : 0L;
                    cmp = Long.compare(av, bv);
                } else if ("endTime".equals(sortBy)) {
                    long av = a.getEndTime() != null ? a.getEndTime() : 0L;
                    long bv = b.getEndTime() != null ? b.getEndTime() : 0L;
                    cmp = Long.compare(av, bv);
                } else if ("nodeCount".equals(sortBy)) {
                    int av = a.getNodeCount() != null ? a.getNodeCount() : 0;
                    int bv = b.getNodeCount() != null ? b.getNodeCount() : 0;
                    cmp = Integer.compare(av, bv);
                } else {
                    String av = a.getSessionId() != null ? a.getSessionId() : "";
                    String bv = b.getSessionId() != null ? b.getSessionId() : "";
                    cmp = av.compareTo(bv);
                }
                return desc ? -cmp : cmp;
            }
        });
    }

    private void applyNodeSort(List<EvidenceNode> list, ArchiveQueryCriteria c) {
        final String sortBy = c.getSortBy() != null ? c.getSortBy() : "timestamp";
        final boolean desc = Boolean.TRUE.equals(c.getSortDesc());
        Collections.sort(list, new Comparator<EvidenceNode>() {
            @Override
            public int compare(EvidenceNode a, EvidenceNode b) {
                int cmp = 0;
                if ("timestamp".equals(sortBy)) {
                    long av = a.getTimestamp() != null ? a.getTimestamp() : 0L;
                    long bv = b.getTimestamp() != null ? b.getTimestamp() : 0L;
                    cmp = Long.compare(av, bv);
                } else if ("chainSequence".equals(sortBy)) {
                    int av = a.getChainSequence() != null ? a.getChainSequence() : 0;
                    int bv = b.getChainSequence() != null ? b.getChainSequence() : 0;
                    cmp = Integer.compare(av, bv);
                } else {
                    String av = a.getNodeId() != null ? a.getNodeId() : "";
                    String bv = b.getNodeId() != null ? b.getNodeId() : "";
                    cmp = av.compareTo(bv);
                }
                return desc ? -cmp : cmp;
            }
        });
    }
}
