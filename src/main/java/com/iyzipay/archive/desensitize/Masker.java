package com.iyzipay.archive.desensitize;

import java.nio.charset.Charset;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class Masker {

    private static final String MASK_CHAR = "*";
    private static final String SHA_256 = "SHA-256";

    public String mask(String value, SensitiveFieldRule rule) {
        if (value == null || value.isEmpty()) {
            return value;
        }
        MaskStrategy strategy = rule != null ? rule.getStrategy() : MaskStrategy.PARTIAL_MASK;
        switch (strategy) {
            case FULL_MASK:
                return fullMask(value, rule);
            case PARTIAL_MASK:
                return partialMask(value, rule);
            case CARD_NUMBER:
                return maskCardNumber(value, rule);
            case PHONE_NUMBER:
                return maskPhoneNumber(value, rule);
            case EMAIL:
                return maskEmail(value, rule);
            case ID_NUMBER:
                return maskIdNumber(value, rule);
            case BANK_ACCOUNT:
                return maskBankAccount(value, rule);
            case HASH_SHA256:
                return hashSha256(value, rule);
            case REMOVE:
                return null;
            default:
                return partialMask(value, rule);
        }
    }

    private String fullMask(String value, SensitiveFieldRule rule) {
        String mask = rule != null && rule.getMaskChar() != null ? rule.getMaskChar() : MASK_CHAR;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            sb.append(mask);
        }
        return sb.toString();
    }

    private String partialMask(String value, SensitiveFieldRule rule) {
        int prefix = rule != null && rule.getPrefixKeep() != null ? rule.getPrefixKeep() : 1;
        int suffix = rule != null && rule.getSuffixKeep() != null ? rule.getSuffixKeep() : 1;
        String mask = rule != null && rule.getMaskChar() != null ? rule.getMaskChar() : MASK_CHAR;

        if (value.length() <= prefix + suffix) {
            return fullMask(value, rule);
        }

        StringBuilder sb = new StringBuilder();
        sb.append(value, 0, prefix);
        int maskLen = value.length() - prefix - suffix;
        for (int i = 0; i < maskLen; i++) {
            sb.append(mask);
        }
        sb.append(value.substring(value.length() - suffix));
        return sb.toString();
    }

    private String maskCardNumber(String value, SensitiveFieldRule rule) {
        String digits = value.replaceAll("\\D", "");
        if (digits.length() < 8) {
            return partialMask(value, rule);
        }
        StringBuilder sb = new StringBuilder();
        sb.append(digits, 0, 6);
        for (int i = 0; i < digits.length() - 10; i++) {
            sb.append("*");
        }
        sb.append(digits.substring(digits.length() - 4));
        String result = sb.toString();
        return formatCardNumber(result);
    }

    private String formatCardNumber(String raw) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < raw.length(); i++) {
            if (i > 0 && i % 4 == 0) {
                sb.append("-");
            }
            sb.append(raw.charAt(i));
        }
        return sb.toString();
    }

    private String maskPhoneNumber(String value, SensitiveFieldRule rule) {
        String digits = value.replaceAll("\\D", "");
        if (digits.length() < 7) {
            return partialMask(value, rule);
        }
        StringBuilder sb = new StringBuilder();
        sb.append(digits, 0, 3);
        sb.append("****");
        sb.append(digits.substring(digits.length() - 4));
        return sb.toString();
    }

    private String maskEmail(String value, SensitiveFieldRule rule) {
        if (!value.contains("@")) {
            return partialMask(value, rule);
        }
        String[] parts = value.split("@");
        String local = parts[0];
        String domain = parts[1];
        if (local.length() <= 2) {
            local = local.charAt(0) + "***";
        } else {
            String prefix = local.substring(0, 1);
            String suffix = local.substring(local.length() - 1);
            StringBuilder sb = new StringBuilder();
            sb.append(prefix);
            for (int i = 0; i < local.length() - 2; i++) {
                sb.append("*");
            }
            sb.append(suffix);
            local = sb.toString();
        }
        return local + "@" + domain;
    }

    private String maskIdNumber(String value, SensitiveFieldRule rule) {
        if (value.length() < 8) {
            return partialMask(value, rule);
        }
        StringBuilder sb = new StringBuilder();
        sb.append(value, 0, 6);
        for (int i = 0; i < value.length() - 10; i++) {
            sb.append("*");
        }
        sb.append(value.substring(value.length() - 4));
        return sb.toString();
    }

    private String maskBankAccount(String value, SensitiveFieldRule rule) {
        if (value.length() < 8) {
            return partialMask(value, rule);
        }
        StringBuilder sb = new StringBuilder();
        sb.append(value, 0, 4);
        for (int i = 0; i < value.length() - 8; i++) {
            sb.append("*");
        }
        sb.append(value.substring(value.length() - 4));
        return sb.toString();
    }

    private String hashSha256(String value, SensitiveFieldRule rule) {
        try {
            String salt = rule != null && rule.getSalt() != null ? rule.getSalt() : "";
            MessageDigest digest = MessageDigest.getInstance(SHA_256);
            byte[] hash = digest.digest((value + salt).getBytes(Charset.forName("UTF-8")));
            StringBuilder hex = new StringBuilder();
            for (byte b : hash) {
                String h = Integer.toHexString(0xff & b);
                if (h.length() == 1) {
                    hex.append("0");
                }
                hex.append(h);
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            return partialMask(value, rule);
        }
    }

    public static List<SensitiveFieldRule> getDefaultRules() {
        List<SensitiveFieldRule> rules = new ArrayList<SensitiveFieldRule>();
        rules.add(new SensitiveFieldRule("cardNumber", MaskStrategy.CARD_NUMBER));
        rules.add(new SensitiveFieldRule("card_token", MaskStrategy.PARTIAL_MASK));
        rules.add(new SensitiveFieldRule("cardHolderName", MaskStrategy.PARTIAL_MASK));
        rules.add(new SensitiveFieldRule("expireYear", MaskStrategy.PARTIAL_MASK));
        rules.add(new SensitiveFieldRule("expireMonth", MaskStrategy.PARTIAL_MASK));
        rules.add(new SensitiveFieldRule("cvc", MaskStrategy.FULL_MASK));
        rules.add(new SensitiveFieldRule("cvv", MaskStrategy.FULL_MASK));
        rules.add(new SensitiveFieldRule("gsmNumber", MaskStrategy.PHONE_NUMBER));
        rules.add(new SensitiveFieldRule("phone", MaskStrategy.PHONE_NUMBER));
        rules.add(new SensitiveFieldRule("mobile", MaskStrategy.PHONE_NUMBER));
        rules.add(new SensitiveFieldRule("email", MaskStrategy.EMAIL));
        rules.add(new SensitiveFieldRule("identityNumber", MaskStrategy.ID_NUMBER));
        rules.add(new SensitiveFieldRule("tcKimlikNo", MaskStrategy.ID_NUMBER));
        rules.add(new SensitiveFieldRule("iban", MaskStrategy.BANK_ACCOUNT));
        rules.add(new SensitiveFieldRule("accountNumber", MaskStrategy.BANK_ACCOUNT));
        rules.add(new SensitiveFieldRule("password", MaskStrategy.HASH_SHA256));
        rules.add(new SensitiveFieldRule("secret", MaskStrategy.HASH_SHA256));
        rules.add(new SensitiveFieldRule("token", MaskStrategy.PARTIAL_MASK));
        rules.add(new SensitiveFieldRule("apiKey", MaskStrategy.HASH_SHA256));
        rules.add(new SensitiveFieldRule("secretKey", MaskStrategy.HASH_SHA256));
        return Collections.unmodifiableList(rules);
    }
}
