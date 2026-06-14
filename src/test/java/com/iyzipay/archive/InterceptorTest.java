package com.iyzipay.archive;

import com.iyzipay.archive.interceptor.ArchiveHttpClientInterceptor;
import com.iyzipay.archive.model.EvidenceSession;
import com.iyzipay.archive.storage.TieredStorageManager;
import org.junit.Before;
import org.junit.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.*;

public class InterceptorTest {

    private ArchiveHttpClientInterceptor interceptor;

    @Before
    public void setUp() {
        TransactionEvidenceArchive.resetForTesting();
        interceptor = new ArchiveHttpClientInterceptor();
        interceptor.setDefaultOperator("interceptor-test-user");
    }

    @Test
    public void testBeforeRequestCreatesSession() {
        Map<String, String> headers = new HashMap<String, String>();
        headers.put("x-conversation-id", "interceptor-conv-1");

        String sessionId = interceptor.beforeRequest("/payment/create", "POST", headers,
                new Object());
        assertNotNull(sessionId);

        String currentId = interceptor.getCurrentSessionId();
        assertEquals(sessionId, currentId);
    }

    @Test
    public void testFullInterceptorLifecycle() {
        Map<String, String> headers = new HashMap<String, String>();
        String convId = "lifecycle-conv-" + System.nanoTime();
        headers.put("x-conversation-id", convId);

        Object requestBody = new HashMap<String, Object>();
        ((Map<String, Object>) requestBody).put("conversationId", convId);
        ((Map<String, Object>) requestBody).put("price", "99.00");

        String sessionId = interceptor.beforeRequest(
                "/payment/3ds/auth", "POST", headers, requestBody);
        assertNotNull(sessionId);

        interceptor.afterResponse(sessionId, 200,
                "{\"status\":\"success\",\"paymentId\":\"PAY-INT-1\"}",
                "signature-abc123", "HMAC-SHA256");

        interceptor.recordStateChange(sessionId, "CREATED", "3DS_INIT",
                "3ds.initialize", "3DS challenge started", "PAYMENT_SVC");

        interceptor.complete(sessionId);

        TransactionEvidenceArchive archive = TransactionEvidenceArchive.getInstance();
        EvidenceSession session = archive.findSession(sessionId);
        assertNotNull(session);
        assertTrue(session.getNodeCount() >= 3);
        assertNotNull(session.getSessionRootHash());
        assertTrue(Boolean.TRUE.equals(session.getChainVerified()));
        assertNotNull(archive.findSessionByConversation(convId));
    }

    @Test
    public void testInterceptorDisabledDoesNothing() {
        interceptor.setEnabled(false);

        String sid = interceptor.beforeRequest("/test", "GET", new HashMap<String, String>(), null);
        assertNull(sid);

        interceptor.setEnabled(true);
        sid = interceptor.beforeRequest("/test", "GET", new HashMap<String, String>(), null);
        assertNotNull(sid);
        interceptor.complete(sid);
    }

    @Test
    public void testDefaultRetentionPolicySet() {
        interceptor.setDefaultRetentionPolicy("AUDIT-PERMANENT");
        Map<String, String> headers = new HashMap<String, String>();
        headers.put("x-conversation-id", "ret-conv");
        String sid = interceptor.beforeRequest("/r", "POST", headers, null);
        assertNotNull(sid);
        interceptor.afterResponse(sid, 200, "{}", null, null);
        interceptor.complete(sid);

        EvidenceSession s = TransactionEvidenceArchive.getInstance().findSession(sid);
        assertNotNull(s);
        assertEquals("AUDIT-PERMANENT", s.getRetentionPolicyCode());
    }

    @Test
    public void testStorageStatsTracksInterceptor() {
        interceptor.setEnabled(true);
        for (int i = 0; i < 5; i++) {
            Map<String, String> h = new HashMap<String, String>();
            h.put("x-conversation-id", "track-conv-" + i);
            String sid = interceptor.beforeRequest("/t" + i, "POST", h, null);
            interceptor.afterResponse(sid, 200, "{\"n\":" + i + "}", "s" + i, "H");
            interceptor.complete(sid);
        }
        TieredStorageManager.StorageStats stats = TransactionEvidenceArchive.getInstance().getStorageStats();
        assertTrue(stats.getHotSessionCount() >= 5);
        assertTrue(stats.getHotNodeCount() >= 10);
    }
}
