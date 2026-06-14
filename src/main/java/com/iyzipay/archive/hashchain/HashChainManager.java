package com.iyzipay.archive.hashchain;

import com.iyzipay.archive.model.EvidenceNode;
import com.iyzipay.archive.model.EvidenceSession;

import java.nio.charset.Charset;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class HashChainManager {

    private static final String SHA_256 = "SHA-256";
    private static final Charset UTF8 = Charset.forName("UTF-8");
    private static final String GENESIS_PREVIOUS_HASH = "0000000000000000000000000000000000000000000000000000000000000000";

    private final MerkleTree merkleTree;

    public HashChainManager() {
        this.merkleTree = new MerkleTree();
    }

    public String computeNodeHash(EvidenceNode node) {
        if (node == null) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        sb.append(nullSafe(node.getNodeId())).append("|");
        sb.append(nullSafe(node.getSessionId())).append("|");
        sb.append(nullSafe(node.getConversationId())).append("|");
        sb.append(node.getEvidenceType() != null ? node.getEvidenceType().name() : "").append("|");
        sb.append(node.getTimestamp() != null ? node.getTimestamp() : "").append("|");
        sb.append(nullSafe(node.getPreviousHash())).append("|");
        sb.append(nullSafe(node.getRawPayload())).append("|");
        sb.append(nullSafe(node.getResponseSignature())).append("|");
        sb.append(node.getChainSequence() != null ? node.getChainSequence() : "").append("|");
        if (node.getStateTransition() != null) {
            sb.append(node.getStateTransition().toCanonicalString());
        }
        return sha256(sb.toString());
    }

    public void linkNode(EvidenceNode node, EvidenceNode previous) {
        if (node == null) {
            return;
        }
        long now = System.currentTimeMillis();
        if (node.getTimestamp() == null) {
            node.setTimestamp(now);
        }
        if (node.getCreatedAt() == null) {
            node.setCreatedAt(now);
        }
        if (previous == null) {
            node.setPreviousHash(GENESIS_PREVIOUS_HASH);
            node.setChainSequence(0);
        } else {
            node.setPreviousHash(previous.getNodeHash());
            int seq = previous.getChainSequence() != null ? previous.getChainSequence() + 1 : 1;
            node.setChainSequence(seq);
        }
        String computed = computeNodeHash(node);
        node.setNodeHash(computed);
        node.setVerified(true);
        if (node.getUpdatedAt() == null) {
            node.setUpdatedAt(now);
        }
    }

    public boolean verifyNodeChain(EvidenceNode node, EvidenceNode previous) {
        if (node == null) {
            return false;
        }
        String computedHash = computeNodeHash(node);
        if (!computedHash.equals(node.getNodeHash())) {
            return false;
        }
        if (previous == null) {
            return GENESIS_PREVIOUS_HASH.equals(node.getPreviousHash());
        }
        return node.getPreviousHash() != null && node.getPreviousHash().equals(previous.getNodeHash());
    }

    public ChainVerificationResult verifySessionChain(EvidenceSession session) {
        ChainVerificationResult result = new ChainVerificationResult();
        if (session == null || session.getNodes() == null || session.getNodes().isEmpty()) {
            result.setValid(false);
            result.setMessage("Session has no nodes");
            return result;
        }
        List<EvidenceNode> sorted = new ArrayList<EvidenceNode>(session.getNodes());
        Collections.sort(sorted, new java.util.Comparator<EvidenceNode>() {
            @Override
            public int compare(EvidenceNode a, EvidenceNode b) {
                Integer sa = a.getChainSequence() != null ? a.getChainSequence() : 0;
                Integer sb = b.getChainSequence() != null ? b.getChainSequence() : 0;
                return sa.compareTo(sb);
            }
        });

        List<String> nodeHashes = new ArrayList<String>();
        EvidenceNode prev = null;
        for (int i = 0; i < sorted.size(); i++) {
            EvidenceNode current = sorted.get(i);
            nodeHashes.add(current.getNodeHash());
            boolean nodeOk = verifyNodeChain(current, prev);
            if (!nodeOk) {
                result.setValid(false);
                result.setMessage("Chain broken at node index " + i + " (nodeId=" + current.getNodeId() + ")");
                result.setFailedNodeId(current.getNodeId());
                result.setFailedIndex(i);
                return result;
            }
            prev = current;
        }

        String merkleRoot = merkleTree.buildRoot(nodeHashes);
        result.setValid(true);
        result.setComputedMerkleRoot(merkleRoot);
        result.setSessionMerkleRoot(session.getSessionRootHash());
        result.setMerkleMatch(merkleRoot.equals(session.getSessionRootHash()));
        result.setVerifiedCount(sorted.size());
        result.setMessage("Chain verification passed. " + sorted.size() + " nodes verified.");
        return result;
    }

    public String computeSessionMerkleRoot(List<EvidenceNode> nodes) {
        if (nodes == null || nodes.isEmpty()) {
            return sha256("empty");
        }
        List<String> hashes = new ArrayList<String>();
        for (EvidenceNode n : nodes) {
            hashes.add(n.getNodeHash());
        }
        return merkleTree.buildRoot(hashes);
    }

    public void finalizeSession(EvidenceSession session) {
        if (session == null || session.getNodes() == null) {
            return;
        }
        String root = computeSessionMerkleRoot(session.getNodes());
        session.setSessionRootHash(root);
        for (EvidenceNode n : session.getNodes()) {
            n.setMerkleHash(root);
        }
        if (session.getNodes().size() > 0) {
            EvidenceNode first = session.getNodes().get(0);
            EvidenceNode last = session.getNodes().get(session.getNodes().size() - 1);
            if (first.getTimestamp() != null && session.getStartTime() == null) {
                session.setStartTime(first.getTimestamp());
            }
            if (last.getTimestamp() != null && session.getEndTime() == null) {
                session.setEndTime(last.getTimestamp());
            }
        }
        ChainVerificationResult vr = verifySessionChain(session);
        session.setChainVerified(vr.isValid() && vr.isMerkleMatch());
    }

    public static String sha256(String input) {
        if (input == null) {
            input = "";
        }
        try {
            MessageDigest digest = MessageDigest.getInstance(SHA_256);
            byte[] hash = digest.digest(input.getBytes(UTF8));
            StringBuilder hex = new StringBuilder();
            for (byte b : hash) {
                String h = Integer.toHexString(0xff & b);
                if (h.length() == 1) {
                    hex.append("0");
                }
                hex.append(h);
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-256 not available", e);
        }
    }

    private static String nullSafe(String s) {
        return s != null ? s : "";
    }
}
