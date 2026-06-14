package com.iyzipay.archive.model;

public enum StorageTier {
    HOT(0),
    WARM(1),
    COLD(2),
    ARCHIVE(3);

    private final int level;

    StorageTier(int level) {
        this.level = level;
    }

    public int getLevel() {
        return level;
    }

    public boolean isWarmerThan(StorageTier other) {
        return this.level < other.level;
    }
}
