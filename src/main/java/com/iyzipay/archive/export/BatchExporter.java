package com.iyzipay.archive.export;

import com.iyzipay.archive.hashchain.HashChainManager;
import com.iyzipay.archive.model.EvidenceNode;
import com.iyzipay.archive.model.EvidenceSession;
import com.iyzipay.archive.storage.Serializer;

import java.io.*;
import java.nio.charset.Charset;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class BatchExporter {

    private static final Charset UTF8 = Charset.forName("UTF-8");
    private static final String CSV_SEP = ",";
    private static final String CSV_QUOTE = "\"";
    private static final String CSV_LINE_SEP = "\r\n";

    private final Serializer serializer;

    public BatchExporter() {
        this.serializer = new Serializer();
    }

    public ExportResult exportSessions(List<EvidenceSession> sessions, ExportFormat format, boolean includeNodes) {
        ExportResult result = new ExportResult();
        result.setExportTime(System.currentTimeMillis());
        result.setItemCount(sessions != null ? sessions.size() : 0);
        result.setFormat(format);
        StringBuilder manifest = new StringBuilder();
        manifest.append("Export Time: ").append(result.getExportTime()).append("\n");
        manifest.append("Session Count: ").append(sessions != null ? sessions.size() : 0).append("\n");
        manifest.append("Format: ").append(format).append("\n");

        byte[] content;
        switch (format) {
            case CSV:
                content = sessionsToCsv(sessions, includeNodes);
                result.setFileName("evidence_export_" + result.getExportTime() + ".csv");
                break;
            case JSON_ZIP:
                content = sessionsToJsonZip(sessions, includeNodes, manifest.toString());
                result.setFileName("evidence_export_" + result.getExportTime() + ".zip");
                break;
            case CSV_ZIP:
                content = sessionsToCsvZip(sessions, includeNodes, manifest.toString());
                result.setFileName("evidence_export_" + result.getExportTime() + ".zip");
                break;
            case JSON:
            default:
                content = sessionsToJson(sessions, includeNodes);
                result.setFileName("evidence_export_" + result.getExportTime() + ".json");
                break;
        }
        result.setContent(content);
        result.setContentSize(content.length);
        result.setIntegrityHash(HashChainManager.sha256(new String(content, UTF8)));
        return result;
    }

    public ExportResult exportNodes(List<EvidenceNode> nodes, ExportFormat format) {
        ExportResult result = new ExportResult();
        result.setExportTime(System.currentTimeMillis());
        result.setItemCount(nodes != null ? nodes.size() : 0);
        result.setFormat(format);
        StringBuilder manifest = new StringBuilder();
        manifest.append("Export Time: ").append(result.getExportTime()).append("\n");
        manifest.append("Node Count: ").append(nodes != null ? nodes.size() : 0).append("\n");
        manifest.append("Format: ").append(format).append("\n");

        byte[] content;
        switch (format) {
            case CSV:
                content = nodesToCsv(nodes);
                result.setFileName("evidence_nodes_" + result.getExportTime() + ".csv");
                break;
            case JSON_ZIP:
                content = nodesToJsonZip(nodes, manifest.toString());
                result.setFileName("evidence_nodes_" + result.getExportTime() + ".zip");
                break;
            case CSV_ZIP:
                content = nodesToCsvZip(nodes, manifest.toString());
                result.setFileName("evidence_nodes_" + result.getExportTime() + ".zip");
                break;
            case JSON:
            default:
                content = nodesToJson(nodes);
                result.setFileName("evidence_nodes_" + result.getExportTime() + ".json");
                break;
        }
        result.setContent(content);
        result.setContentSize(content.length);
        result.setIntegrityHash(HashChainManager.sha256(new String(content, UTF8)));
        return result;
    }

    public boolean writeToFile(ExportResult result, String dirPath) {
        if (result == null || result.getContent() == null) {
            return false;
        }
        try {
            File dir = new File(dirPath);
            if (!dir.exists()) {
                dir.mkdirs();
            }
            File f = new File(dir, result.getFileName());
            FileOutputStream fos = new FileOutputStream(f);
            try {
                fos.write(result.getContent());
            } finally {
                fos.close();
            }
            File hashFile = new File(dir, result.getFileName() + ".sha256");
            FileWriter fw = new FileWriter(hashFile);
            try {
                fw.write(result.getIntegrityHash() + "  " + result.getFileName() + "\n");
                fw.write("Exported at: " + result.getExportTime() + "\n");
                fw.write("Item count: " + result.getItemCount() + "\n");
            } finally {
                fw.close();
            }
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    public boolean verifyIntegrity(byte[] content, String expectedHash) {
        if (content == null || expectedHash == null) {
            return false;
        }
        String actual = HashChainManager.sha256(new String(content, UTF8));
        return expectedHash.equalsIgnoreCase(actual);
    }

    private byte[] sessionsToJson(List<EvidenceSession> sessions, boolean includeNodes) {
        ExportWrapper wrapper = new ExportWrapper();
        wrapper.type = "SESSIONS";
        wrapper.timestamp = System.currentTimeMillis();
        wrapper.sessions = sessions;
        if (!includeNodes && sessions != null) {
            for (EvidenceSession s : sessions) {
                s.setNodes(null);
            }
        }
        return serializer.toJson(wrapper).getBytes(UTF8);
    }

    private byte[] nodesToJson(List<EvidenceNode> nodes) {
        ExportWrapper wrapper = new ExportWrapper();
        wrapper.type = "NODES";
        wrapper.timestamp = System.currentTimeMillis();
        wrapper.nodes = nodes;
        return serializer.toJson(wrapper).getBytes(UTF8);
    }

    private byte[] sessionsToCsv(List<EvidenceSession> sessions, boolean includeNodes) {
        StringBuilder sb = new StringBuilder();
        sb.append("sessionId,conversationId,paymentId,orderId,merchantId,startTime,endTime,nodeCount,currentTier,initialStatus,finalStatus,chainVerified,sessionRootHash").append(CSV_LINE_SEP);
        if (sessions != null) {
            for (EvidenceSession s : sessions) {
                sb.append(csvCell(s.getSessionId())).append(CSV_SEP);
                sb.append(csvCell(s.getConversationId())).append(CSV_SEP);
                sb.append(csvCell(s.getPaymentId())).append(CSV_SEP);
                sb.append(csvCell(s.getOrderId())).append(CSV_SEP);
                sb.append(csvCell(s.getMerchantId())).append(CSV_SEP);
                sb.append(s.getStartTime() != null ? s.getStartTime() : "").append(CSV_SEP);
                sb.append(s.getEndTime() != null ? s.getEndTime() : "").append(CSV_SEP);
                sb.append(s.getNodeCount() != null ? s.getNodeCount() : 0).append(CSV_SEP);
                sb.append(csvCell(s.getCurrentTier() != null ? s.getCurrentTier().name() : "")).append(CSV_SEP);
                sb.append(csvCell(s.getInitialStatus())).append(CSV_SEP);
                sb.append(csvCell(s.getFinalStatus())).append(CSV_SEP);
                sb.append(s.getChainVerified() != null ? s.getChainVerified() : "").append(CSV_SEP);
                sb.append(csvCell(s.getSessionRootHash())).append(CSV_LINE_SEP);
                if (includeNodes && s.getNodes() != null) {
                    for (EvidenceNode n : s.getNodes()) {
                        sb.append("NODE,").append(nodeToCsvRow(n)).append(CSV_LINE_SEP);
                    }
                }
            }
        }
        return sb.toString().getBytes(UTF8);
    }

    private byte[] nodesToCsv(List<EvidenceNode> nodes) {
        StringBuilder sb = new StringBuilder();
        sb.append("nodeId,sessionId,conversationId,evidenceType,timestamp,previousHash,nodeHash,merkleHash,responseSignature,httpMethod,apiEndpoint,httpStatusCode,chainSequence,currentTier,verified").append(CSV_LINE_SEP);
        if (nodes != null) {
            for (EvidenceNode n : nodes) {
                sb.append(nodeToCsvRow(n)).append(CSV_LINE_SEP);
            }
        }
        return sb.toString().getBytes(UTF8);
    }

    private String nodeToCsvRow(EvidenceNode n) {
        StringBuilder sb = new StringBuilder();
        sb.append(csvCell(n.getNodeId())).append(CSV_SEP);
        sb.append(csvCell(n.getSessionId())).append(CSV_SEP);
        sb.append(csvCell(n.getConversationId())).append(CSV_SEP);
        sb.append(csvCell(n.getEvidenceType() != null ? n.getEvidenceType().name() : "")).append(CSV_SEP);
        sb.append(n.getTimestamp() != null ? n.getTimestamp() : "").append(CSV_SEP);
        sb.append(csvCell(n.getPreviousHash())).append(CSV_SEP);
        sb.append(csvCell(n.getNodeHash())).append(CSV_SEP);
        sb.append(csvCell(n.getMerkleHash())).append(CSV_SEP);
        sb.append(csvCell(n.getResponseSignature())).append(CSV_SEP);
        sb.append(csvCell(n.getHttpMethod())).append(CSV_SEP);
        sb.append(csvCell(n.getApiEndpoint())).append(CSV_SEP);
        sb.append(n.getHttpStatusCode() != null ? n.getHttpStatusCode() : "").append(CSV_SEP);
        sb.append(n.getChainSequence() != null ? n.getChainSequence() : "").append(CSV_SEP);
        sb.append(csvCell(n.getCurrentTier() != null ? n.getCurrentTier().name() : "")).append(CSV_SEP);
        sb.append(n.getVerified() != null ? n.getVerified() : "");
        return sb.toString();
    }

    private byte[] sessionsToJsonZip(List<EvidenceSession> sessions, boolean includeNodes, String manifest) {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try {
            ZipOutputStream zos = new ZipOutputStream(baos);
            zos.putNextEntry(new ZipEntry("MANIFEST.txt"));
            zos.write(manifest.getBytes(UTF8));
            zos.closeEntry();
            zos.putNextEntry(new ZipEntry("sessions.json"));
            zos.write(sessionsToJson(sessions, includeNodes));
            zos.closeEntry();
            if (sessions != null) {
                int sessionFileIndex = 1;
                for (EvidenceSession s : sessions) {
                    zos.putNextEntry(new ZipEntry("session_" + sessionFileIndex + "_" + s.getSessionId() + ".json"));
                    zos.write(serializer.toJson(s).getBytes(UTF8));
                    zos.closeEntry();
                    sessionFileIndex++;
                }
            }
            zos.finish();
            zos.flush();
        } catch (IOException e) {
            // ignore
        }
        return baos.toByteArray();
    }

    private byte[] nodesToJsonZip(List<EvidenceNode> nodes, String manifest) {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try {
            ZipOutputStream zos = new ZipOutputStream(baos);
            zos.putNextEntry(new ZipEntry("MANIFEST.txt"));
            zos.write(manifest.getBytes(UTF8));
            zos.closeEntry();
            zos.putNextEntry(new ZipEntry("nodes.json"));
            zos.write(nodesToJson(nodes));
            zos.closeEntry();
            zos.finish();
            zos.flush();
        } catch (IOException e) {
            // ignore
        }
        return baos.toByteArray();
    }

    private byte[] sessionsToCsvZip(List<EvidenceSession> sessions, boolean includeNodes, String manifest) {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try {
            ZipOutputStream zos = new ZipOutputStream(baos);
            zos.putNextEntry(new ZipEntry("MANIFEST.txt"));
            zos.write(manifest.getBytes(UTF8));
            zos.closeEntry();
            zos.putNextEntry(new ZipEntry("sessions.csv"));
            zos.write(sessionsToCsv(sessions, includeNodes));
            zos.closeEntry();
            zos.finish();
            zos.flush();
        } catch (IOException e) {
            // ignore
        }
        return baos.toByteArray();
    }

    private byte[] nodesToCsvZip(List<EvidenceNode> nodes, String manifest) {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try {
            ZipOutputStream zos = new ZipOutputStream(baos);
            zos.putNextEntry(new ZipEntry("MANIFEST.txt"));
            zos.write(manifest.getBytes(UTF8));
            zos.closeEntry();
            zos.putNextEntry(new ZipEntry("nodes.csv"));
            zos.write(nodesToCsv(nodes));
            zos.closeEntry();
            zos.finish();
            zos.flush();
        } catch (IOException e) {
            // ignore
        }
        return baos.toByteArray();
    }

    private static String csvCell(String value) {
        if (value == null) {
            return "";
        }
        String escaped = value.replace(CSV_QUOTE, CSV_QUOTE + CSV_QUOTE);
        if (escaped.contains(CSV_SEP) || escaped.contains(CSV_LINE_SEP) || escaped.contains("\n")) {
            return CSV_QUOTE + escaped + CSV_QUOTE;
        }
        return escaped;
    }

    public static class ExportResult implements Serializable {
        private static final long serialVersionUID = 1L;
        private String fileName;
        private ExportFormat format;
        private byte[] content;
        private int contentSize;
        private int itemCount;
        private long exportTime;
        private String integrityHash;

        public String getFileName() { return fileName; }
        public void setFileName(String v) { this.fileName = v; }
        public ExportFormat getFormat() { return format; }
        public void setFormat(ExportFormat v) { this.format = v; }
        public byte[] getContent() { return content; }
        public void setContent(byte[] v) { this.content = v; }
        public int getContentSize() { return contentSize; }
        public void setContentSize(int v) { this.contentSize = v; }
        public int getItemCount() { return itemCount; }
        public void setItemCount(int v) { this.itemCount = v; }
        public long getExportTime() { return exportTime; }
        public void setExportTime(long v) { this.exportTime = v; }
        public String getIntegrityHash() { return integrityHash; }
        public void setIntegrityHash(String v) { this.integrityHash = v; }
    }

    private static class ExportWrapper {
        String type;
        long timestamp;
        List<EvidenceSession> sessions;
        List<EvidenceNode> nodes;
    }
}
