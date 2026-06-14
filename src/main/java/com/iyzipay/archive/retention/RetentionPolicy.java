package com.iyzipay.archive.retention;

import com.iyzipay.archive.model.StorageTier;

import java.io.Serializable;

public class RetentionPolicy implements Serializable {

    private static final long serialVersionUID = 1L;

    private String code;
    private String name;
    private String description;
    private long hotRetentionMs;
    private long warmRetentionMs;
    private long coldRetentionMs;
    private long totalRetentionMs;
    private StorageTier targetInitialTier;
    private StorageTier targetExpireTier;
    private boolean autoMigrateEnabled;
    private boolean deleteOnExpire;
    private boolean legalHold;
    private String jurisdiction;
    private String complianceStandard;

    public RetentionPolicy() {
        this.hotRetentionMs = 7L * 24L * 60L * 60L * 1000L;
        this.warmRetentionMs = 30L * 24L * 60L * 60L * 1000L;
        this.coldRetentionMs = 365L * 24L * 60L * 60L * 1000L;
        this.totalRetentionMs = 7L * 365L * 24L * 60L * 60L * 1000L;
        this.targetInitialTier = StorageTier.HOT;
        this.targetExpireTier = StorageTier.ARCHIVE;
        this.autoMigrateEnabled = true;
        this.deleteOnExpire = false;
        this.legalHold = false;
    }

    public StorageTier determineTier(long createdAt, long now) {
        long age = now - createdAt;
        if (age <= hotRetentionMs) {
            return StorageTier.HOT;
        } else if (age <= hotRetentionMs + warmRetentionMs) {
            return StorageTier.WARM;
        } else if (age <= hotRetentionMs + warmRetentionMs + coldRetentionMs) {
            return StorageTier.COLD;
        } else {
            return StorageTier.ARCHIVE;
        }
    }

    public boolean isExpired(long createdAt, long now) {
        if (legalHold) {
            return false;
        }
        return (now - createdAt) > totalRetentionMs;
    }

    public boolean shouldMigrate(long createdAt, long now, StorageTier currentTier) {
        if (!autoMigrateEnabled || currentTier == null) {
            return false;
        }
        StorageTier expected = determineTier(createdAt, now);
        return expected != currentTier && expected.getLevel() > currentTier.getLevel();
    }

    public static RetentionPolicy standardPayment() {
        RetentionPolicy p = new RetentionPolicy();
        p.setCode("STD-PAYMENT-7Y");
        p.setName("Standard Payment 7-Year");
        p.setDescription("PCI-DSS compliant payment data retention, 7 years total");
        p.setComplianceStandard("PCI-DSS, GDPR");
        p.setJurisdiction("GLOBAL");
        p.setHotRetentionMs(3L * 24L * 60L * 60L * 1000L);
        p.setWarmRetentionMs(30L * 24L * 60L * 60L * 1000L);
        p.setColdRetentionMs(365L * 24L * 60L * 60L * 1000L);
        p.setTotalRetentionMs(7L * 365L * 24L * 60L * 60L * 1000L);
        p.setDeleteOnExpire(false);
        return p;
    }

    public static RetentionPolicy auditPermanent() {
        RetentionPolicy p = new RetentionPolicy();
        p.setCode("AUDIT-PERMANENT");
        p.setName("Permanent Audit Retention");
        p.setDescription("Audit log data retained permanently in archive tier");
        p.setComplianceStandard("SOX, BASEL");
        p.setHotRetentionMs(24L * 60L * 60L * 1000L);
        p.setWarmRetentionMs(7L * 24L * 60L * 60L * 1000L);
        p.setColdRetentionMs(365L * 24L * 60L * 60L * 1000L);
        p.setTotalRetentionMs(Long.MAX_VALUE);
        p.setDeleteOnExpire(false);
        p.setLegalHold(true);
        return p;
    }

    public static RetentionPolicy disputeShort() {
        RetentionPolicy p = new RetentionPolicy();
        p.setCode("DISPUTE-SHORT-18M");
        p.setName("Dispute Short 18-Month");
        p.setDescription("Short-term retention for dispute resolution, 18 months");
        p.setComplianceStandard("SCHEME-RULES");
        p.setHotRetentionMs(90L * 24L * 60L * 60L * 1000L);
        p.setWarmRetentionMs(180L * 24L * 60L * 60L * 1000L);
        p.setColdRetentionMs(270L * 24L * 60L * 60L * 1000L);
        p.setTotalRetentionMs(540L * 24L * 60L * 60L * 1000L);
        p.setDeleteOnExpire(true);
        return p;
    }

    public String getCode() { return code; }
    public void setCode(String v) { this.code = v; }
    public String getName() { return name; }
    public void setName(String v) { this.name = v; }
    public String getDescription() { return description; }
    public void setDescription(String v) { this.description = v; }
    public long getHotRetentionMs() { return hotRetentionMs; }
    public void setHotRetentionMs(long v) { this.hotRetentionMs = v; }
    public long getWarmRetentionMs() { return warmRetentionMs; }
    public void setWarmRetentionMs(long v) { this.warmRetentionMs = v; }
    public long getColdRetentionMs() { return coldRetentionMs; }
    public void setColdRetentionMs(long v) { this.coldRetentionMs = v; }
    public long getTotalRetentionMs() { return totalRetentionMs; }
    public void setTotalRetentionMs(long v) { this.totalRetentionMs = v; }
    public StorageTier getTargetInitialTier() { return targetInitialTier; }
    public void setTargetInitialTier(StorageTier v) { this.targetInitialTier = v; }
    public StorageTier getTargetExpireTier() { return targetExpireTier; }
    public void setTargetExpireTier(StorageTier v) { this.targetExpireTier = v; }
    public boolean isAutoMigrateEnabled() { return autoMigrateEnabled; }
    public void setAutoMigrateEnabled(boolean v) { this.autoMigrateEnabled = v; }
    public boolean isDeleteOnExpire() { return deleteOnExpire; }
    public void setDeleteOnExpire(boolean v) { this.deleteOnExpire = v; }
    public boolean isLegalHold() { return legalHold; }
    public void setLegalHold(boolean v) { this.legalHold = v; }
    public String getJurisdiction() { return jurisdiction; }
    public void setJurisdiction(String v) { this.jurisdiction = v; }
    public String getComplianceStandard() { return complianceStandard; }
    public void setComplianceStandard(String v) { this.complianceStandard = v; }
}
