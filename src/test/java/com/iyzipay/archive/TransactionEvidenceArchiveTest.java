package com.iyzipay.archive;

import com.iyzipay.archive.export.BatchExporter;
import com.iyzipay.archive.export.ExportFormat;
import com.iyzipay.archive.hashchain.ChainVerificationResult;
import com.iyzipay.archive.model.*;
import com.iyzipay.archive.retention.RetentionManager;
import com.iyzipay.archive.retention.RetentionPolicy;
import com.iyzipay.archive.storage.TieredStorageManager;
import org.junit.*;
import org.junit.rules.TemporaryFolder;

import java.util.*;

import static org.junit.Assert.*;

public class TransactionEvidenceArchiveTest {

    private TransactionEvidenceArchive archive;

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Before
    public void setUp() {
        TransactionEvidenceArchive.resetForTesting();
        archive = TransactionEvidenceArchive.getInstance();
    }

    @Test
    public void testFullTransactionArchiveFlow() {
        String conversationId = "conv-test-" + System.nanoTime();
        String sessionId = archive.startSession(conversationId, "MERCH-001", "PAY-12345", "ORD-67890", null);
        assertNotNull(sessionId);

        String requestJson = "{\"conversationId\":\"" + conversationId + "\"," +
                "\"paymentCard\":{\"cardNumber\":\"5528790000000008\",\"cvc\":\"123\"}," +
                "\"buyer\":{\"email\":\"john@test.com\",\"gsmNumber\":\"5551234567\"}," +
                "\"price\":\"100.00\"}";

        EvidenceNode requestNode = archive.archiveRequestPayload(sessionId, conversationId,
                "/payment/auth", "POST", requestJson, new HashMap<String, String>(), "api-user", "192.168.1.1");

        assertNotNull(requestNode);
        assertEquals(EvidenceType.REQUEST_PAYLOAD, requestNode.getEvidenceType());
        assertNotNull(requestNode.getSanitizedPayload());
        assertFalse(requestNode.getSanitizedPayload().contains("5528790000000008"));
        assertFalse(requestNode.getSanitizedPayload().contains("john@test.com"));

        String responseJson = "{\"conversationId\":\"" + conversationId + "\"," +
                "\"status\":\"success\",\"paymentId\":\"PAY-12345\",\"token\":\"tkn_secret_abc\"}";
        String sig = "abc123def456";

        EvidenceNode responseNode = archive.archiveResponsePayload(sessionId, conversationId,
                "/payment/auth", "POST", 200, responseJson, sig, "HMAC-SHA256", "api-user");

        assertNotNull(responseNode);
        assertEquals(Integer.valueOf(200), responseNode.getHttpStatusCode());
        assertNotNull(responseNode.getResponseSignature());

        EvidenceNode stateNode = archive.archiveStateTransition(sessionId, conversationId,
                "INIT", "AUTHORIZED", "payment.auth", "system", "Payment authorized successfully", "PAYMENT_ENGINE");

        assertNotNull(stateNode);
        assertNotNull(stateNode.getStateTransition());
        assertEquals("INIT", stateNode.getStateTransition().getFromState());
        assertEquals("AUTHORIZED", stateNode.getStateTransition().getToState());

        EvidenceSession session = archive.finalizeSession(sessionId);

        assertNotNull(session);
        assertTrue(session.getNodeCount() >= 4);
        assertNotNull(session.getSessionRootHash());
        assertNotNull(session.getInitialStatus());
        assertNotNull(session.getFinalStatus());
        assertTrue(Boolean.TRUE.equals(session.getChainVerified()));
    }

    @Test
    public void testChainVerificationAfterFullFlow() {
        String sessionId = archive.startSession("conv-verify", null, null, null, null);

        for (int i = 0; i < 5; i++) {
            if (i % 2 == 0) {
                archive.archiveRequestPayload(sessionId, "conv-verify", "/api/" + i, "POST",
                        "{\"step\":" + i + "}", new HashMap<String, String>(), "user", null);
            } else {
                archive.archiveResponsePayload(sessionId, "conv-verify", "/api/" + (i - 1), "POST",
                        200, "{\"result\":\"ok\"}", "sig-" + i, "HMAC-SHA256", "system");
            }
        }

        EvidenceSession finalized = archive.finalizeSession(sessionId);
        assertNotNull(finalized);

        ChainVerificationResult vr = archive.verifySessionChain(sessionId);
        assertTrue("Chain should be valid: " + vr.getMessage(), vr.isValid());
        assertTrue(vr.isMerkleMatch());
        assertEquals(finalized.getNodeCount(), vr.getVerifiedCount());
    }

    @Test
    public void testSessionSearchByIdentifiers() {
        String cid = "conv-search-" + System.nanoTime();
        String pid = "PAY-SEARCH-1";
        String oid = "ORD-SEARCH-1";
        String sid = archive.startSession(cid, "MERCH", pid, oid, null);

        archive.archiveRequestPayload(sid, cid, "/test", "POST", "{}", new HashMap<String, String>(), "u", null);
        archive.archiveResponsePayload(sid, cid, "/test", "POST", 200, "{}", null, null, "u");
        archive.finalizeSession(sid);

        assertNotNull(archive.findSession(sid));
        assertNotNull(archive.findSessionByConversation(cid));
        assertNotNull(archive.findSessionByPayment(pid));

        List<EvidenceNode> nodes = archive.getSessionNodes(sid);
        assertFalse(nodes.isEmpty());
    }

    @Test
    public void testPagedSearchSessions() {
        for (int i = 0; i < 15; i++) {
            String cid = "batch-conv-" + i;
            String sid = archive.startSession(cid, null, null, null, null);
            archive.archiveRequestPayload(sid, cid, "/api/" + i, "POST",
                    "{\"idx\":" + i + "}", new HashMap<String, String>(), "u", null);
            if (i % 3 == 0) {
                archive.archiveStateTransition(sid, cid, "A", "B", "op-" + i, "u", "r", "s");
            }
            archive.finalizeSession(sid);
        }

        ArchiveQueryCriteria criteria = new ArchiveQueryCriteria();
        criteria.setPageSize(5);
        criteria.setPage(0);
        PagedResult<EvidenceSession> page1 = archive.searchSessions(criteria);

        assertNotNull(page1);
        assertEquals(Integer.valueOf(5), page1.getPageSize());
        assertEquals(Integer.valueOf(0), page1.getPage());
        assertTrue(page1.getTotalCount() >= 15);
        assertTrue(page1.getHasNext());
        assertFalse(page1.getHasPrevious());
        assertEquals(5, page1.getData().size());

        criteria.setPage(2);
        PagedResult<EvidenceSession> page3 = archive.searchSessions(criteria);
        assertNotNull(page3);
    }

    @Test
    public void testNodeSearchWithFilters() {
        String baseCid = "node-filter-" + System.nanoTime();
        String sid = archive.startSession(baseCid, null, null, null, null);

        archive.archiveRequestPayload(sid, baseCid, "/payment/create", "POST",
                "{\"a\":1}", new HashMap<String, String>(), "u1", null);
        archive.archiveResponsePayload(sid, baseCid, "/payment/create", "POST",
                200, "{\"ok\":true}", "s1", "HMAC", "u1");
        archive.archiveRequestPayload(sid, baseCid, "/payment/3ds", "POST",
                "{\"a\":2}", new HashMap<String, String>(), "u2", null);
        archive.archiveResponsePayload(sid, baseCid, "/payment/3ds", "POST",
                400, "{\"error\":true}", null, null, "u2");
        archive.archiveStateTransition(sid, baseCid, "S1", "S2", "x", "u", "r", "s");
        archive.finalizeSession(sid);

        ArchiveQueryCriteria reqFilter = new ArchiveQueryCriteria();
        reqFilter.setEvidenceTypes(Arrays.asList(EvidenceType.REQUEST_PAYLOAD));
        PagedResult<EvidenceNode> reqNodes = archive.searchNodes(reqFilter);
        assertTrue(reqNodes.getTotalCount() >= 2);

        ArchiveQueryCriteria statusFilter = new ArchiveQueryCriteria();
        statusFilter.setHttpStatusCodes(Arrays.asList(400));
        PagedResult<EvidenceNode> errNodes = archive.searchNodes(statusFilter);
        assertTrue(errNodes.getTotalCount() >= 1);

        ArchiveQueryCriteria endpointFilter = new ArchiveQueryCriteria();
        endpointFilter.setApiEndpointContains("3ds");
        PagedResult<EvidenceNode> tdsNodes = archive.searchNodes(endpointFilter);
        assertTrue(tdsNodes.getTotalCount() >= 2);
    }

    @Test
    public void testBatchExportJsonAndCsv() {
        List<String> sessionIds = new ArrayList<String>();
        for (int i = 0; i < 3; i++) {
            String sid = archive.startSession("export-conv-" + i, null, null, null, null);
            archive.archiveRequestPayload(sid, "export-conv-" + i, "/e" + i, "POST",
                    "{\"n\":" + i + "}", new HashMap<String, String>(), "u", null);
            archive.archiveResponsePayload(sid, "export-conv-" + i, "/e" + i, "POST",
                    200, "{\"ok\":" + i + "}", "sig" + i, "HMAC", "u");
            archive.finalizeSession(sid);
            sessionIds.add(sid);
        }

        BatchExporter.ExportResult jsonExport = archive.exportSessions(sessionIds, ExportFormat.JSON, true);
        assertNotNull(jsonExport);
        assertNotNull(jsonExport.getContent());
        assertTrue(jsonExport.getContentSize() > 0);
        assertEquals(3, jsonExport.getItemCount());
        assertNotNull(jsonExport.getIntegrityHash());
        assertEquals(64, jsonExport.getIntegrityHash().length());

        BatchExporter.ExportResult csvExport = archive.exportSessions(sessionIds, ExportFormat.CSV, false);
        assertNotNull(csvExport);
        assertTrue(csvExport.getContentSize() > 0);
        assertEquals(3, csvExport.getItemCount());
    }

    @Test
    public void testExportZipFormats() {
        List<String> sids = new ArrayList<String>();
        for (int i = 0; i < 2; i++) {
            String sid = archive.startSession("zip-conv-" + i, null, null, null, null);
            archive.archiveRequestPayload(sid, "zip-conv-" + i, "/z" + i, "POST",
                    "{}", new HashMap<String, String>(), "u", null);
            archive.finalizeSession(sid);
            sids.add(sid);
        }

        BatchExporter.ExportResult jsonZip = archive.exportSessions(sids, ExportFormat.JSON_ZIP, true);
        assertNotNull(jsonZip);
        assertTrue(jsonZip.getFileName().endsWith(".zip"));
        assertTrue(jsonZip.getContentSize() > 0);

        BatchExporter.ExportResult csvZip = archive.exportSessions(sids, ExportFormat.CSV_ZIP, false);
        assertNotNull(csvZip);
        assertTrue(csvZip.getFileName().endsWith(".zip"));
    }

    @Test
    public void testExportNodesByCriteria() {
        String cid = "node-exp-" + System.nanoTime();
        String sid = archive.startSession(cid, null, null, null, null);
        archive.archiveRequestPayload(sid, cid, "/r1", "POST", "{}", new HashMap<String, String>(), "u", null);
        archive.archiveRequestPayload(sid, cid, "/r2", "POST", "{}", new HashMap<String, String>(), "u", null);
        archive.archiveResponsePayload(sid, cid, "/r1", "POST", 200, "{}", "s", "H", "u");
        archive.finalizeSession(sid);

        ArchiveQueryCriteria criteria = new ArchiveQueryCriteria();
        criteria.setEvidenceTypes(Arrays.asList(EvidenceType.REQUEST_PAYLOAD));

        BatchExporter.ExportResult result = archive.exportNodesByCriteria(criteria, ExportFormat.JSON);
        assertNotNull(result);
        assertTrue(result.getItemCount() >= 2);
    }

    @Test
    public void testTieredStorageAndMigration() {
        String cid = "tier-conv";
        String sid = archive.startSession(cid, null, null, null, null);
        archive.archiveRequestPayload(sid, cid, "/t", "POST", "{}", new HashMap<String, String>(), "u", null);
        EvidenceSession session = archive.finalizeSession(sid);

        assertNotNull(session);
        assertEquals(StorageTier.HOT, session.getCurrentTier());

        archive.moveSessionToStorageTier(sid, StorageTier.WARM, true);
        EvidenceSession moved = archive.findSession(sid);
        assertNotNull(moved);

        TieredStorageManager.StorageStats stats = archive.getStorageStats();
        assertNotNull(stats);
        assertTrue(stats.getHotSessionCount() >= 0);
    }

    @Test
    public void testRetentionTierMigrationReport() {
        String cid = "ret-conv-" + System.nanoTime();
        String sid = archive.startSession(cid, null, null, null, null);
        archive.archiveRequestPayload(sid, cid, "/ret", "POST", "{}", new HashMap<String, String>(), "u", null);
        archive.finalizeSession(sid);

        RetentionManager.TierMigrationReport report = archive.runTierMigration();
        assertNotNull(report);
        assertTrue(report.getMigratedSessionCount() >= 0);
    }

    @Test
    public void testComplianceReport() {
        String cid = "comp-conv-" + System.nanoTime();
        String sid = archive.startSession(cid, null, null, null, null);
        archive.archiveRequestPayload(sid, cid, "/c", "POST", "{}", new HashMap<String, String>(), "u", null);
        archive.archiveResponsePayload(sid, cid, "/c", "POST", 200, "{}", "s", "H", "u");
        archive.finalizeSession(sid);

        RetentionManager.ComplianceReport report = archive.generateComplianceReport(null);
        assertNotNull(report);
        assertNotNull(report.getPolicyCode());
        assertNotNull(report.getComplianceStandard());
        assertTrue(report.getHotSessionCount() >= 1);
    }

    @Test
    public void testDefaultRetentionPolicies() {
        Collection<RetentionPolicy> policies = archive.getRetentionPolicies();
        assertFalse(policies.isEmpty());
        boolean foundStandard = false;
        for (RetentionPolicy p : policies) {
            if ("STD-PAYMENT-7Y".equals(p.getCode())) {
                foundStandard = true;
                assertTrue(p.getTotalRetentionMs() > 0);
            }
        }
        assertTrue(foundStandard);
    }

    @Test
    public void testCustomRetentionPolicy() {
        RetentionPolicy custom = new RetentionPolicy();
        custom.setCode("CUSTOM-30D");
        custom.setName("Custom 30 Day");
        custom.setHotRetentionMs(1000L * 60 * 60 * 24);
        custom.setTotalRetentionMs(1000L * 60 * 60 * 24 * 30);
        archive.registerRetentionPolicy(custom);

        String sid = archive.startSession("custom-policy-conv", null, null, null, "CUSTOM-30D");
        archive.archiveRequestPayload(sid, "custom-policy-conv", "/x", "POST", "{}",
                new HashMap<String, String>(), "u", null);
        EvidenceSession s = archive.finalizeSession(sid);
        assertEquals("CUSTOM-30D", s.getRetentionPolicyCode());
    }

    @Test
    public void testStorageStats() {
        TieredStorageManager.StorageStats stats = archive.getStorageStats();
        assertNotNull(stats);
        assertEquals(0, stats.getHotNodeCount());
        assertEquals(0, stats.getHotSessionCount());

        String sid = archive.startSession("stats-conv", null, null, null, null);
        archive.archiveRequestPayload(sid, "stats-conv", "/s", "POST", "{}",
                new HashMap<String, String>(), "u", null);
        archive.finalizeSession(sid);

        stats = archive.getStorageStats();
        assertTrue(stats.getHotNodeCount() >= 1);
        assertTrue(stats.getHotSessionCount() >= 1);
    }

    @Test
    public void testExpirationReport() {
        RetentionManager.ExpirationReport report = archive.runExpirationCheck();
        assertNotNull(report);
        assertTrue(report.getExpiredSessionCount() >= 0);
        assertTrue(report.getLegalHoldProtectedCount() >= 0);
    }

    @Test
    public void testSessionNodeChainSequenceOrder() {
        String sid = archive.startSession("seq-conv", null, null, null, null);
        for (int i = 0; i < 6; i++) {
            if (i % 2 == 0) {
                archive.archiveRequestPayload(sid, "seq-conv", "/seq/" + i, "POST",
                        "{\"i\":" + i + "}", new HashMap<String, String>(), "u", null);
            } else {
                archive.archiveResponsePayload(sid, "seq-conv", "/seq/" + (i - 1), "POST",
                        200, "{\"ok\":" + i + "}", "sig-" + i, "H", "u");
            }
        }
        EvidenceSession s = archive.finalizeSession(sid);
        List<EvidenceNode> nodes = s.getNodes();
        for (int i = 0; i < nodes.size(); i++) {
            assertEquals(Integer.valueOf(i), nodes.get(i).getChainSequence());
            if (i > 0) {
                assertEquals(nodes.get(i - 1).getNodeHash(), nodes.get(i).getPreviousHash());
            }
        }
    }

    @Test
    public void testRawPayloadNotReturnedByDefaultInSearch() {
        String sid = archive.startSession("raw-conv", null, null, null, null);
        archive.archiveRequestPayload(sid, "raw-conv", "/r", "POST",
                "{\"secret\":\"xyz\"}", new HashMap<String, String>(), "u", null);
        archive.finalizeSession(sid);

        ArchiveQueryCriteria criteria = new ArchiveQueryCriteria();
        criteria.setSessionId(sid);
        PagedResult<EvidenceNode> nodes = archive.searchNodes(criteria);
        for (EvidenceNode n : nodes.getData()) {
            assertNull(n.getRawPayload());
            assertNotNull(n.getSanitizedPayload());
        }

        criteria.setIncludeRawPayload(true);
        PagedResult<EvidenceNode> nodesWithRaw = archive.searchNodes(criteria);
        boolean foundRaw = false;
        for (EvidenceNode n : nodesWithRaw.getData()) {
            if (n.getRawPayload() != null && n.getRawPayload().contains("secret")) {
                foundRaw = true;
            }
        }
        assertTrue(foundRaw);
    }
}
