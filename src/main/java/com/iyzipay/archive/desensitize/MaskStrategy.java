package com.iyzipay.archive.desensitize;

public enum MaskStrategy {
    FULL_MASK,
    PARTIAL_MASK,
    CARD_NUMBER,
    PHONE_NUMBER,
    EMAIL,
    ID_NUMBER,
    BANK_ACCOUNT,
    HASH_SHA256,
    REMOVE
}
