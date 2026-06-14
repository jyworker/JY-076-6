package com.iyzipay.archive.interceptor;

import com.iyzipay.Request;
import com.iyzipay.archive.TransactionEvidenceArchive;
import com.iyzipay.archive.model.EvidenceNode;
import com.google.gson.Gson;

import java.util.HashMap;
import java.util.Map;

public class ArchiveHttpClientInterceptor {

    private final TransactionEvidenceArchive archive;
    private final Gson gson;
    private final ThreadLocal<InterceptorContext> contextHolder;
    private String defaultOperator;
    private String defaultRetentionPolicy;
    private boolean enabled = true;

    public ArchiveHttpClientInterceptor() {
        this(TransactionEvidenceArchive.getInstance());
    }

    public ArchiveHttpClientInterceptor(TransactionEvidenceArchive archive) {
        this.archive = archive;
        this.gson = new Gson();
        this.contextHolder = new ThreadLocal<InterceptorContext>();
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setDefaultOperator(String operator) {
        this.defaultOperator = operator;
    }

    public void setDefaultRetentionPolicy(String policyCode) {
        this.defaultRetentionPolicy = policyCode;
    }

    public String beforeRequest(String url, String httpMethod, Map<String, String> headers, Object requestBody) {
        if (!enabled) {
            return null;
        }
        String conversationId = extractConversationId(headers, requestBody);
        String paymentId = extractField(requestBody, "paymentId");
        String orderId = extractField(requestBody, "orderId");
        String merchantId = extractField(requestBody, "merchantId");
        String sessionId = archive.startSession(conversationId, merchantId, paymentId, orderId, defaultRetentionPolicy);

        InterceptorContext ctx = new InterceptorContext();
        ctx.sessionId = sessionId;
        ctx.conversationId = conversationId;
        ctx.url = url;
        ctx.httpMethod = httpMethod;
        ctx.requestTime = System.currentTimeMillis();
        ctx.requestJson = requestBody != null ? gson.toJson(requestBody) : null;
        ctx.headers = headers != null ? new HashMap<String, String>(headers) : new HashMap<String, String>();
        contextHolder.set(ctx);

        try {
            String sourceIp = ctx.headers.get("X-Forwarded-For");
            if (sourceIp == null) {
                sourceIp = ctx.headers.get("X-Real-IP");
            }
            archive.archiveRequestPayload(sessionId, conversationId, url, httpMethod,
                    ctx.requestJson, ctx.headers, defaultOperator, sourceIp);
        } catch (Exception e) {
            // Archive failure should not break the actual request
        }
        return sessionId;
    }

    public void afterResponse(String sessionId, int httpStatusCode, String responseBody,
                              String responseSignature, String signatureAlgorithm) {
        if (!enabled) {
            return;
        }
        InterceptorContext ctx = sessionId != null ? contextHolder.get() : null;
        if (ctx == null) {
            return;
        }
        try {
            archive.archiveResponsePayload(ctx.sessionId, ctx.conversationId, ctx.url,
                    ctx.httpMethod, httpStatusCode, responseBody, responseSignature,
                    signatureAlgorithm, defaultOperator);
        } catch (Exception e) {
            // Archive failure should not break flow
        }
    }

    public EvidenceNode recordStateChange(String sessionId, String fromState, String toState,
                                          String operation, String reason, String source) {
        if (!enabled) {
            return null;
        }
        InterceptorContext ctx = contextHolder.get();
        String convId = ctx != null ? ctx.conversationId : null;
        return archive.archiveStateTransition(sessionId, convId, fromState, toState,
                operation, defaultOperator, reason, source);
    }

    public void complete(String sessionId) {
        if (!enabled) {
            return;
        }
        try {
            archive.finalizeSession(sessionId);
        } catch (Exception e) {
            // ignore
        } finally {
            contextHolder.remove();
        }
    }

    public String getCurrentSessionId() {
        InterceptorContext ctx = contextHolder.get();
        return ctx != null ? ctx.sessionId : null;
    }

    private String extractConversationId(Map<String, String> headers, Object requestBody) {
        if (headers != null) {
            String h = headers.get("x-conversation-id");
            if (h != null) return h;
            h = headers.get("X-Conversation-Id");
            if (h != null) return h;
        }
        String field = extractField(requestBody, "conversationId");
        if (field != null) {
            return field;
        }
        return "conv-" + System.currentTimeMillis() + "-" + Thread.currentThread().getId();
    }

    @SuppressWarnings("unchecked")
    private String extractField(Object obj, String fieldName) {
        if (obj == null || fieldName == null) {
            return null;
        }
        if (obj instanceof Request) {
            try {
                Request req = (Request) obj;
                if ("conversationId".equals(fieldName)) {
                    return req.getConversationId();
                }
                java.lang.reflect.Method m = findGetter(req.getClass(), fieldName);
                if (m != null) {
                    Object v = m.invoke(req);
                    return v != null ? v.toString() : null;
                }
            } catch (Exception e) {
                // ignore
            }
        }
        try {
            String json = gson.toJson(obj);
            Map<String, Object> map = gson.fromJson(json, Map.class);
            if (map != null && map.containsKey(fieldName)) {
                Object v = map.get(fieldName);
                return v != null ? v.toString() : null;
            }
        } catch (Exception e) {
            // ignore
        }
        return null;
    }

    private java.lang.reflect.Method findGetter(Class<?> clazz, String fieldName) {
        String suffix = Character.toUpperCase(fieldName.charAt(0)) + fieldName.substring(1);
        String[] names = {"get" + suffix, "is" + suffix};
        for (String name : names) {
            try {
                return clazz.getMethod(name);
            } catch (NoSuchMethodException e) {
                // try next
            }
        }
        return null;
    }

    private static class InterceptorContext {
        String sessionId;
        String conversationId;
        String url;
        String httpMethod;
        long requestTime;
        String requestJson;
        Map<String, String> headers;
    }
}
