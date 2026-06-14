package com.iyzipay.archive.interceptor;

import com.google.gson.Gson;
import com.iyzipay.HttpClient;
import com.iyzipay.HttpMethod;

import java.lang.reflect.Method;
import java.net.Proxy;
import java.util.HashMap;
import java.util.Map;

public class ArchiveAwareHttpClient {

    private final HttpClient delegate;
    private final ArchiveHttpClientInterceptor interceptor;
    private final Gson gson;

    public ArchiveAwareHttpClient() {
        this(HttpClient.create(), new ArchiveHttpClientInterceptor());
    }

    public ArchiveAwareHttpClient(HttpClient delegate, ArchiveHttpClientInterceptor interceptor) {
        this.delegate = delegate;
        this.interceptor = interceptor;
        this.gson = new Gson();
    }

    public ArchiveHttpClientInterceptor getInterceptor() {
        return interceptor;
    }

    public HttpClient getDelegate() {
        return delegate;
    }

    public <T> T get(String url, Proxy proxy, Class<T> responseType) {
        return exchange(url, proxy, HttpMethod.GET, new HashMap<String, String>(), null, responseType);
    }

    public <T> T get(String url, Proxy proxy, Map<String, String> headers, Object request, Class<T> responseType) {
        return exchange(url, proxy, HttpMethod.GET, headers, request, responseType);
    }

    public <T> T post(String url, Proxy proxy, Map<String, String> headers, Object request, Class<T> responseType) {
        return exchange(url, proxy, HttpMethod.POST, headers, request, responseType);
    }

    public <T> T put(String url, Proxy proxy, Map<String, String> headers, Object request, Class<T> responseType) {
        return exchange(url, proxy, HttpMethod.PUT, headers, request, responseType);
    }

    public <T> T delete(String url, Proxy proxy, Map<String, String> headers, Object request, Class<T> responseType) {
        return exchange(url, proxy, HttpMethod.DELETE, headers, request, responseType);
    }

    @SuppressWarnings("unchecked")
    private <T> T exchange(String url, Proxy proxy, HttpMethod httpMethod,
                           Map<String, String> headers, Object request, Class<T> responseType) {
        String sessionId = interceptor.beforeRequest(url, httpMethod.name(), headers, request);
        String responseJson = null;
        int statusCode = 200;
        String signature = null;
        T result = null;
        Exception error = null;
        try {
            if (httpMethod == HttpMethod.GET) {
                if (headers == null || headers.isEmpty() && request == null) {
                    result = delegate.get(url, proxy, responseType);
                } else {
                    result = delegate.get(url, proxy, headers != null ? headers : new HashMap<String, String>(), request, responseType);
                }
            } else if (httpMethod == HttpMethod.POST) {
                result = delegate.post(url, proxy, headers != null ? headers : new HashMap<String, String>(), request, responseType);
            } else if (httpMethod == HttpMethod.PUT) {
                result = delegate.put(url, proxy, headers != null ? headers : new HashMap<String, String>(), request, responseType);
            } else if (httpMethod == HttpMethod.DELETE) {
                result = delegate.delete(url, proxy, headers != null ? headers : new HashMap<String, String>(), request, responseType);
            }
            responseJson = result != null ? gson.toJson(result) : "{}";
            signature = extractSignature(result);
        } catch (Exception e) {
            error = e;
            statusCode = 500;
            responseJson = "{\"error\":\"" + escape(e.getMessage()) + "\"}";
            throw e;
        } finally {
            try {
                interceptor.afterResponse(sessionId, statusCode, responseJson, signature, "HMAC-SHA256");
                interceptor.complete(sessionId);
            } catch (Exception archiveEx) {
                // Never let archive issues affect the main flow
            }
        }
        return result;
    }

    private String extractSignature(Object responseObj) {
        if (responseObj == null) {
            return null;
        }
        try {
            Method m = responseObj.getClass().getMethod("getSignature");
            Object sig = m.invoke(responseObj);
            return sig != null ? sig.toString() : null;
        } catch (Exception e) {
            try {
                String json = gson.toJson(responseObj);
                @SuppressWarnings("unchecked")
                Map<String, Object> map = gson.fromJson(json, Map.class);
                if (map != null) {
                    Object s = map.get("signature");
                    if (s != null) return s.toString();
                    s = map.get("iyziSignature");
                    if (s != null) return s.toString();
                }
            } catch (Exception ex) {
                // ignore
            }
        }
        return null;
    }

    private static String escape(String s) {
        if (s == null) return "";
        return s.replace("\"", "\\\"").replace("\n", " ").replace("\r", " ");
    }
}
