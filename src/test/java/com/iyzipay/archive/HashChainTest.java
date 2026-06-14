package com.iyzipay.archive;

import com.iyzipay.archive.hashchain.ChainVerificationResult;
import com.iyzipay.archive.hashchain.HashChainManager;
import com.iyzipay.archive.hashchain.MerkleTree;
import com.iyzipay.archive.model.*;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.*;

public class HashChainTest {

    private HashChainManager hashChain;
    private MerkleTree merkleTree;

    @Before
    public void setUp() {
        hashChain = new HashChainManager();
        merkleTree = new MerkleTree();
    }

    @Test
    public void testSingleNodeGenesisHash() {
        EvidenceNode node = new EvidenceNode();
        node.setNodeId("node-1");
        node.setSessionId("session-1");
        node.setConversationId("conv-1");
        node.setEvidenceType(EvidenceType.REQUEST_PAYLOAD);
        node.setRawPayload("{\"key\":\"value\"}");

        hashChain.linkNode(node, null);

        assertNotNull(node.getNodeHash());
        assertNotNull(node.getPreviousHash());
        assertEquals(Integer.valueOf(0), node.getChainSequence());
        assertTrue(node.getVerified());
    }

    @Test
    public void testChainLinking() {
        EvidenceNode prev = createNode("prev-1");
        hashChain.linkNode(prev, null);

        EvidenceNode node = createNode("node-2");
        hashChain.linkNode(node, prev);

        assertEquals(prev.getNodeHash(), node.getPreviousHash());
        assertEquals(Integer.valueOf(1), node.getChainSequence());
    }

    @Test
    public void testChainVerificationValid() {
        EvidenceNode n1 = createNode("n1");
        EvidenceNode n2 = createNode("n2");
        EvidenceNode n3 = createNode("n3");

        hashChain.linkNode(n1, null);
        hashChain.linkNode(n2, n1);
        hashChain.linkNode(n3, n2);

        assertTrue(hashChain.verifyNodeChain(n1, null));
        assertTrue(hashChain.verifyNodeChain(n2, n1));
        assertTrue(hashChain.verifyNodeChain(n3, n2));
    }

    @Test
    public void testChainVerificationTampered() {
        EvidenceNode n1 = createNode("n1");
        EvidenceNode n2 = createNode("n2");

        hashChain.linkNode(n1, null);
        hashChain.linkNode(n2, n1);

        n2.setRawPayload("{\"tampered\":true}");
        assertFalse(hashChain.verifyNodeChain(n2, n1));
    }

    @Test
    public void testSessionChainVerification() {
        EvidenceSession session = createSession(5);
        List<EvidenceNode> nodes = session.getNodes();
        for (int i = 0; i < nodes.size(); i++) {
            hashChain.linkNode(nodes.get(i), i == 0 ? null : nodes.get(i - 1));
        }
        hashChain.finalizeSession(session);

        ChainVerificationResult result = hashChain.verifySessionChain(session);
        assertTrue(result.isValid());
        assertTrue(result.isMerkleMatch());
        assertEquals(Integer.valueOf(5), result.getVerifiedCount());
    }

    @Test
    public void testSessionChainBroken() {
        EvidenceSession session = createSession(5);
        List<EvidenceNode> nodes = session.getNodes();
        for (int i = 0; i < nodes.size(); i++) {
            hashChain.linkNode(nodes.get(i), i == 0 ? null : nodes.get(i - 1));
        }
        hashChain.finalizeSession(session);

        nodes.get(2).setRawPayload("TAMPERED");
        ChainVerificationResult result = hashChain.verifySessionChain(session);
        assertFalse(result.isValid());
        assertNotNull(result.getFailedNodeId());
        assertNotNull(result.getMessage());
    }

    @Test
    public void testMerkleTreeBuildRoot() {
        List<String> hashes = Arrays.asList(
                HashChainManager.sha256("a"),
                HashChainManager.sha256("b"),
                HashChainManager.sha256("c"),
                HashChainManager.sha256("d")
        );
        String root1 = merkleTree.buildRoot(hashes);
        String root2 = merkleTree.buildRoot(hashes);
        assertNotNull(root1);
        assertEquals(root1, root2);

        List<String> hashes2 = Arrays.asList(
                HashChainManager.sha256("a"),
                HashChainManager.sha256("b"),
                HashChainManager.sha256("x"),
                HashChainManager.sha256("d")
        );
        String root3 = merkleTree.buildRoot(hashes2);
        assertNotEquals(root1, root3);
    }

    @Test
    public void testMerkleProof() {
        List<String> hashes = new ArrayList<String>();
        for (int i = 0; i < 8; i++) {
            hashes.add(HashChainManager.sha256("leaf-" + i));
        }
        String root = merkleTree.buildRoot(hashes);
        int proofIndex = 3;
        List<String> proof = merkleTree.generateProof(hashes, proofIndex);
        assertFalse(proof.isEmpty());
        boolean valid = merkleTree.verifyProof(hashes.get(proofIndex), proofIndex, proof, root);
        assertTrue(valid);

        boolean invalid = merkleTree.verifyProof(HashChainManager.sha256("wrong"), proofIndex, proof, root);
        assertFalse(invalid);
    }

    @Test
    public void testSha256Deterministic() {
        String h1 = HashChainManager.sha256("test string");
        String h2 = HashChainManager.sha256("test string");
        assertEquals(h1, h2);
        assertEquals(64, h1.length());
    }

    @Test
    public void testSessionMerkleRootFinalize() {
        EvidenceSession session = createSession(4);
        for (int i = 0; i < session.getNodes().size(); i++) {
            hashChain.linkNode(session.getNodes().get(i), i == 0 ? null : session.getNodes().get(i - 1));
        }
        hashChain.finalizeSession(session);

        assertNotNull(session.getSessionRootHash());
        for (EvidenceNode n : session.getNodes()) {
            assertEquals(session.getSessionRootHash(), n.getMerkleHash());
        }
    }

    @Test
    public void testEmptyMerkleTree() {
        String root = merkleTree.buildRoot(new ArrayList<String>());
        assertNotNull(root);
        String root2 = merkleTree.buildRoot(null);
        assertEquals(root, root2);
    }

    private EvidenceNode createNode(String id) {
        EvidenceNode n = new EvidenceNode();
        n.setNodeId(id);
        n.setSessionId("session-1");
        n.setConversationId("conv-1");
        n.setEvidenceType(EvidenceType.REQUEST_PAYLOAD);
        n.setRawPayload("{\"id\":\"" + id + "\",\"data\":\"test\"}");
        return n;
    }

    private EvidenceSession createSession(int nodeCount) {
        EvidenceSession session = new EvidenceSession();
        session.setSessionId("session-" + System.nanoTime());
        session.setConversationId("conv-123");
        session.setMerchantId("MERCHANT_1");
        for (int i = 0; i < nodeCount; i++) {
            EvidenceNode n = createNode("node-" + i + "-" + System.nanoTime());
            n.setSessionId(session.getSessionId());
            n.setEvidenceType(i % 2 == 0 ? EvidenceType.REQUEST_PAYLOAD : EvidenceType.RESPONSE_PAYLOAD);
            n.setHttpStatusCode(i % 2 == 0 ? null : 200);
            session.addNode(n);
        }
        return session;
    }
}
