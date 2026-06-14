package com.iyzipay.archive.storage;

import com.iyzipay.archive.model.EvidenceNode;
import com.iyzipay.archive.model.EvidenceSession;
import com.iyzipay.archive.model.StorageTier;

import java.io.*;
import java.nio.charset.Charset;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

public class TieredStorageManager {

    private static final Charset UTF8 = Charset.forName("UTF-8");
    private static final String NODE_FILE_PREFIX = "evnode_";
    private static final String SESSION_FILE_PREFIX = "evsession_";
    private static final String GZIP_SUFFIX = ".gz";
    private static final String JSON_SUFFIX = ".json";

    private final Map<String, EvidenceNode> hotNodeStore;
    private final Map<String, EvidenceSession> hotSessionStore;
    private final Map<String, EvidenceNode> warmNodeStore;
    private final Map<String, EvidenceSession> warmSessionStore;
    private final String coldStorageDir;
    private final String archiveStorageDir;
    private final Serializer serializer;
    private final long hotCapacity;
    private final long warmCapacity;

    public TieredStorageManager() {
        this("./cold_storage", "./archive_storage", 10000, 100000);
    }

    public TieredStorageManager(String coldDir, String archiveDir, long hotCap, long warmCap) {
        this.hotNodeStore = new ConcurrentHashMap<String, EvidenceNode>();
        this.hotSessionStore = new ConcurrentHashMap<String, EvidenceSession>();
        this.warmNodeStore = new ConcurrentHashMap<String, EvidenceNode>();
        this.warmSessionStore = new ConcurrentHashMap<String, EvidenceSession>();
        this.coldStorageDir = coldDir;
        this.archiveStorageDir = archiveDir;
        this.serializer = new Serializer();
        this.hotCapacity = hotCap;
        this.warmCapacity = warmCap;
        ensureDirectory(coldDir);
        ensureDirectory(archiveDir);
    }

    public void storeNode(EvidenceNode node) {
        if (node == null) {
            return;
        }
        StorageTier tier = node.getCurrentTier();
        if (tier == null) {
            tier = StorageTier.HOT;
            node.setCurrentTier(tier);
        }
        switch (tier) {
            case HOT:
                storeHotNode(node);
                break;
            case WARM:
                storeWarmNode(node);
                break;
            case COLD:
                storeColdNode(node);
                break;
            case ARCHIVE:
                storeArchiveNode(node);
                break;
        }
    }

    public void storeSession(EvidenceSession session) {
        if (session == null) {
            return;
        }
        StorageTier tier = session.getCurrentTier();
        if (tier == null) {
            tier = StorageTier.HOT;
            session.setCurrentTier(tier);
        }
        switch (tier) {
            case HOT:
                storeHotSession(session);
                break;
            case WARM:
                storeWarmSession(session);
                break;
            case COLD:
                storeColdSession(session);
                break;
            case ARCHIVE:
                storeArchiveSession(session);
                break;
        }
    }

    public EvidenceNode getNode(String nodeId) {
        if (nodeId == null) {
            return null;
        }
        EvidenceNode node = hotNodeStore.get(nodeId);
        if (node != null) {
            return node;
        }
        node = warmNodeStore.get(nodeId);
        if (node != null) {
            return node;
        }
        node = loadColdNode(nodeId);
        if (node != null) {
            return node;
        }
        return loadArchiveNode(nodeId);
    }

    public EvidenceSession getSession(String sessionId) {
        if (sessionId == null) {
            return null;
        }
        EvidenceSession session = hotSessionStore.get(sessionId);
        if (session != null) {
            return session;
        }
        session = warmSessionStore.get(sessionId);
        if (session != null) {
            return session;
        }
        session = loadColdSession(sessionId);
        if (session != null) {
            return session;
        }
        return loadArchiveSession(sessionId);
    }

    public void moveNodeToTier(String nodeId, StorageTier targetTier) {
        EvidenceNode node = getNode(nodeId);
        if (node == null) {
            return;
        }
        StorageTier current = node.getCurrentTier();
        if (current == targetTier) {
            return;
        }
        removeFromCurrentTier(node);
        node.setCurrentTier(targetTier);
        node.setUpdatedAt(System.currentTimeMillis());
        storeNode(node);
    }

    public void moveSessionToTier(String sessionId, StorageTier targetTier, boolean includeNodes) {
        EvidenceSession session = getSession(sessionId);
        if (session == null) {
            return;
        }
        StorageTier current = session.getCurrentTier();
        if (current == targetTier) {
            return;
        }
        removeSessionFromCurrentTier(session);
        session.setCurrentTier(targetTier);
        session.setUpdatedAt(System.currentTimeMillis());
        storeSession(session);

        if (includeNodes && session.getNodeIds() != null) {
            for (String nid : session.getNodeIds()) {
                moveNodeToTier(nid, targetTier);
            }
        }
    }

    public Collection<EvidenceNode> getAllHotNodes() {
        return hotNodeStore.values();
    }

    public Collection<EvidenceSession> getAllHotSessions() {
        return hotSessionStore.values();
    }

    public Collection<EvidenceNode> getAllWarmNodes() {
        return warmNodeStore.values();
    }

    public Collection<EvidenceSession> getAllWarmSessions() {
        return warmSessionStore.values();
    }

    public StorageStats getStats() {
        StorageStats stats = new StorageStats();
        stats.setHotNodeCount(hotNodeStore.size());
        stats.setHotSessionCount(hotSessionStore.size());
        stats.setWarmNodeCount(warmNodeStore.size());
        stats.setWarmSessionCount(warmSessionStore.size());
        stats.setColdDirSize(getDirSize(coldStorageDir));
        stats.setArchiveDirSize(getDirSize(archiveStorageDir));
        return stats;
    }

    private void storeHotNode(EvidenceNode node) {
        if (hotNodeStore.size() >= hotCapacity) {
            evictOldestHotToWarm();
        }
        hotNodeStore.put(node.getNodeId(), node);
    }

    private void storeWarmNode(EvidenceNode node) {
        if (warmNodeStore.size() >= warmCapacity) {
            evictOldestWarmToCold();
        }
        warmNodeStore.put(node.getNodeId(), node);
    }

    private void storeColdNode(EvidenceNode node) {
        writeFile(coldStorageDir, NODE_FILE_PREFIX + node.getNodeId() + JSON_SUFFIX + GZIP_SUFFIX,
                serializer.toJson(node), true);
    }

    private void storeArchiveNode(EvidenceNode node) {
        writeFile(archiveStorageDir, NODE_FILE_PREFIX + node.getNodeId() + JSON_SUFFIX + GZIP_SUFFIX,
                serializer.toJson(node), true);
    }

    private void storeHotSession(EvidenceSession session) {
        hotSessionStore.put(session.getSessionId(), session);
    }

    private void storeWarmSession(EvidenceSession session) {
        warmSessionStore.put(session.getSessionId(), session);
    }

    private void storeColdSession(EvidenceSession session) {
        writeFile(coldStorageDir, SESSION_FILE_PREFIX + session.getSessionId() + JSON_SUFFIX + GZIP_SUFFIX,
                serializer.toJson(session), true);
    }

    private void storeArchiveSession(EvidenceSession session) {
        writeFile(archiveStorageDir, SESSION_FILE_PREFIX + session.getSessionId() + JSON_SUFFIX + GZIP_SUFFIX,
                serializer.toJson(session), true);
    }

    private EvidenceNode loadColdNode(String nodeId) {
        String json = readFile(coldStorageDir, NODE_FILE_PREFIX + nodeId + JSON_SUFFIX + GZIP_SUFFIX, true);
        if (json != null) {
            return serializer.fromJson(json, EvidenceNode.class);
        }
        return null;
    }

    private EvidenceNode loadArchiveNode(String nodeId) {
        String json = readFile(archiveStorageDir, NODE_FILE_PREFIX + nodeId + JSON_SUFFIX + GZIP_SUFFIX, true);
        if (json != null) {
            return serializer.fromJson(json, EvidenceNode.class);
        }
        return null;
    }

    private EvidenceSession loadColdSession(String sessionId) {
        String json = readFile(coldStorageDir, SESSION_FILE_PREFIX + sessionId + JSON_SUFFIX + GZIP_SUFFIX, true);
        if (json != null) {
            return serializer.fromJson(json, EvidenceSession.class);
        }
        return null;
    }

    private EvidenceSession loadArchiveSession(String sessionId) {
        String json = readFile(archiveStorageDir, SESSION_FILE_PREFIX + sessionId + JSON_SUFFIX + GZIP_SUFFIX, true);
        if (json != null) {
            return serializer.fromJson(json, EvidenceSession.class);
        }
        return null;
    }

    private void removeFromCurrentTier(EvidenceNode node) {
        StorageTier tier = node.getCurrentTier();
        if (tier == null) {
            return;
        }
        switch (tier) {
            case HOT:
                hotNodeStore.remove(node.getNodeId());
                break;
            case WARM:
                warmNodeStore.remove(node.getNodeId());
                break;
            case COLD:
                deleteFile(coldStorageDir, NODE_FILE_PREFIX + node.getNodeId() + JSON_SUFFIX + GZIP_SUFFIX);
                break;
            case ARCHIVE:
                deleteFile(archiveStorageDir, NODE_FILE_PREFIX + node.getNodeId() + JSON_SUFFIX + GZIP_SUFFIX);
                break;
        }
    }

    private void removeSessionFromCurrentTier(EvidenceSession session) {
        StorageTier tier = session.getCurrentTier();
        if (tier == null) {
            return;
        }
        switch (tier) {
            case HOT:
                hotSessionStore.remove(session.getSessionId());
                break;
            case WARM:
                warmSessionStore.remove(session.getSessionId());
                break;
            case COLD:
                deleteFile(coldStorageDir, SESSION_FILE_PREFIX + session.getSessionId() + JSON_SUFFIX + GZIP_SUFFIX);
                break;
            case ARCHIVE:
                deleteFile(archiveStorageDir, SESSION_FILE_PREFIX + session.getSessionId() + JSON_SUFFIX + GZIP_SUFFIX);
                break;
        }
    }

    private void evictOldestHotToWarm() {
        String oldestId = findOldest(hotNodeStore);
        if (oldestId != null) {
            EvidenceNode n = hotNodeStore.remove(oldestId);
            if (n != null) {
                n.setCurrentTier(StorageTier.WARM);
                storeWarmNode(n);
            }
        }
    }

    private void evictOldestWarmToCold() {
        String oldestId = findOldest(warmNodeStore);
        if (oldestId != null) {
            EvidenceNode n = warmNodeStore.remove(oldestId);
            if (n != null) {
                n.setCurrentTier(StorageTier.COLD);
                storeColdNode(n);
            }
        }
    }

    private String findOldest(Map<String, EvidenceNode> store) {
        String oldestId = null;
        long oldestTs = Long.MAX_VALUE;
        for (Map.Entry<String, EvidenceNode> e : store.entrySet()) {
            EvidenceNode n = e.getValue();
            long ts = n.getTimestamp() != null ? n.getTimestamp() : (n.getCreatedAt() != null ? n.getCreatedAt() : 0L);
            if (ts < oldestTs) {
                oldestTs = ts;
                oldestId = e.getKey();
            }
        }
        return oldestId;
    }

    private void ensureDirectory(String dir) {
        try {
            Path p = Paths.get(dir);
            if (!Files.exists(p)) {
                Files.createDirectories(p);
            }
        } catch (IOException e) {
            // ignore
        }
    }

    private void writeFile(String dir, String fileName, String content, boolean gzip) {
        Path path = Paths.get(dir, fileName);
        try {
            ensureDirectory(dir);
            if (gzip) {
                try (GZIPOutputStream gos = new GZIPOutputStream(new FileOutputStream(path.toFile()))) {
                    gos.write(content.getBytes(UTF8));
                }
            } else {
                Files.write(path, content.getBytes(UTF8));
            }
        } catch (IOException e) {
            throw new RuntimeException("Failed to write file: " + path, e);
        }
    }

    private String readFile(String dir, String fileName, boolean gzip) {
        Path path = Paths.get(dir, fileName);
        if (!Files.exists(path)) {
            return null;
        }
        try {
            if (gzip) {
                try (GZIPInputStream gis = new GZIPInputStream(new FileInputStream(path.toFile()));
                     BufferedReader br = new BufferedReader(new InputStreamReader(gis, UTF8))) {
                    StringBuilder sb = new StringBuilder();
                    String line;
                    while ((line = br.readLine()) != null) {
                        sb.append(line);
                    }
                    return sb.toString();
                }
            } else {
                byte[] bytes = Files.readAllBytes(path);
                return new String(bytes, UTF8);
            }
        } catch (IOException e) {
            return null;
        }
    }

    private boolean deleteFile(String dir, String fileName) {
        try {
            Path path = Paths.get(dir, fileName);
            return Files.deleteIfExists(path);
        } catch (IOException e) {
            return false;
        }
    }

    private long getDirSize(String dir) {
        try {
            final long[] size = {0L};
            Files.walk(Paths.get(dir))
                    .filter(Files::isRegularFile)
                    .forEach(p -> {
                        try {
                            size[0] += Files.size(p);
                        } catch (IOException e) {
                            // ignore
                        }
                    });
            return size[0];
        } catch (IOException e) {
            return 0L;
        }
    }

    public static class StorageStats implements Serializable {
        private static final long serialVersionUID = 1L;
        private int hotNodeCount;
        private int hotSessionCount;
        private int warmNodeCount;
        private int warmSessionCount;
        private long coldDirSize;
        private long archiveDirSize;

        public int getHotNodeCount() { return hotNodeCount; }
        public void setHotNodeCount(int v) { this.hotNodeCount = v; }
        public int getHotSessionCount() { return hotSessionCount; }
        public void setHotSessionCount(int v) { this.hotSessionCount = v; }
        public int getWarmNodeCount() { return warmNodeCount; }
        public void setWarmNodeCount(int v) { this.warmNodeCount = v; }
        public int getWarmSessionCount() { return warmSessionCount; }
        public void setWarmSessionCount(int v) { this.warmSessionCount = v; }
        public long getColdDirSize() { return coldDirSize; }
        public void setColdDirSize(long v) { this.coldDirSize = v; }
        public long getArchiveDirSize() { return archiveDirSize; }
        public void setArchiveDirSize(long v) { this.archiveDirSize = v; }
    }
}
