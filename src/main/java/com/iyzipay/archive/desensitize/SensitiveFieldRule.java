package com.iyzipay.archive.desensitize;

public class SensitiveFieldRule {

    private String fieldName;
    private MaskStrategy strategy;
    private Integer prefixKeep;
    private Integer suffixKeep;
    private String maskChar;
    private String salt;
    private Boolean caseInsensitive;

    public SensitiveFieldRule() {
        this.maskChar = "*";
        this.prefixKeep = 1;
        this.suffixKeep = 1;
        this.caseInsensitive = true;
    }

    public SensitiveFieldRule(String fieldName, MaskStrategy strategy) {
        this();
        this.fieldName = fieldName;
        this.strategy = strategy;
    }

    public String getFieldName() {
        return fieldName;
    }

    public void setFieldName(String fieldName) {
        this.fieldName = fieldName;
    }

    public MaskStrategy getStrategy() {
        return strategy;
    }

    public void setStrategy(MaskStrategy strategy) {
        this.strategy = strategy;
    }

    public Integer getPrefixKeep() {
        return prefixKeep;
    }

    public void setPrefixKeep(Integer prefixKeep) {
        this.prefixKeep = prefixKeep;
    }

    public Integer getSuffixKeep() {
        return suffixKeep;
    }

    public void setSuffixKeep(Integer suffixKeep) {
        this.suffixKeep = suffixKeep;
    }

    public String getMaskChar() {
        return maskChar;
    }

    public void setMaskChar(String maskChar) {
        this.maskChar = maskChar;
    }

    public String getSalt() {
        return salt;
    }

    public void setSalt(String salt) {
        this.salt = salt;
    }

    public Boolean getCaseInsensitive() {
        return caseInsensitive;
    }

    public void setCaseInsensitive(Boolean caseInsensitive) {
        this.caseInsensitive = caseInsensitive;
    }

    public boolean matches(String name) {
        if (name == null || fieldName == null) {
            return false;
        }
        if (Boolean.TRUE.equals(caseInsensitive)) {
            return name.equalsIgnoreCase(fieldName);
        }
        return name.equals(fieldName);
    }
}
