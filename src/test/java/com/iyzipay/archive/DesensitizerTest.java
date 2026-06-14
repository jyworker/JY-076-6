package com.iyzipay.archive;

import com.iyzipay.archive.desensitize.MaskStrategy;
import com.iyzipay.archive.desensitize.Masker;
import com.iyzipay.archive.desensitize.SensitiveDataDesensitizer;
import com.iyzipay.archive.desensitize.SensitiveFieldRule;
import org.junit.Before;
import org.junit.Test;

import static org.junit.Assert.*;

public class DesensitizerTest {

    private SensitiveDataDesensitizer desensitizer;
    private Masker masker;

    @Before
    public void setUp() {
        masker = new Masker();
        desensitizer = new SensitiveDataDesensitizer();
    }

    @Test
    public void testCardNumberMasking() {
        SensitiveFieldRule rule = new SensitiveFieldRule("cardNumber", MaskStrategy.CARD_NUMBER);
        String masked = masker.mask("5528790000000008", rule);
        assertNotNull(masked);
        assertTrue(masked.startsWith("5528"));
        assertTrue(masked.endsWith("0008"));
        assertTrue(masked.contains("*"));
        assertTrue(masked.contains("-"));
        String digitsOnly = masked.replace("-", "");
        assertTrue(digitsOnly.startsWith("552879"));
    }

    @Test
    public void testPhoneNumberMasking() {
        SensitiveFieldRule rule = new SensitiveFieldRule("gsmNumber", MaskStrategy.PHONE_NUMBER);
        String masked = masker.mask("5551234567", rule);
        assertNotNull(masked);
        assertEquals("555****4567", masked);
    }

    @Test
    public void testEmailMasking() {
        SensitiveFieldRule rule = new SensitiveFieldRule("email", MaskStrategy.EMAIL);
        String masked = masker.mask("john.doe@example.com", rule);
        assertNotNull(masked);
        assertTrue(masked.contains("@"));
        assertTrue(masked.startsWith("j"));
        assertTrue(masked.endsWith("@example.com"));
        assertTrue(masked.contains("*"));
    }

    @Test
    public void testFullMask() {
        SensitiveFieldRule rule = new SensitiveFieldRule("cvc", MaskStrategy.FULL_MASK);
        String masked = masker.mask("123", rule);
        assertEquals("***", masked);
    }

    @Test
    public void testPartialMask() {
        SensitiveFieldRule rule = new SensitiveFieldRule("name", MaskStrategy.PARTIAL_MASK);
        rule.setPrefixKeep(2);
        rule.setSuffixKeep(1);
        String masked = masker.mask("Christopher", rule);
        assertNotNull(masked);
        assertTrue(masked.startsWith("Ch"));
        assertTrue(masked.endsWith("r"));
        assertTrue(masked.contains("*"));
    }

    @Test
    public void testHashSha256() {
        SensitiveFieldRule rule = new SensitiveFieldRule("password", MaskStrategy.HASH_SHA256);
        String hashed1 = masker.mask("mySecret123", rule);
        String hashed2 = masker.mask("mySecret123", rule);
        assertNotNull(hashed1);
        assertEquals(64, hashed1.length());
        assertEquals(hashed1, hashed2);
        String hashed3 = masker.mask("different", rule);
        assertNotEquals(hashed1, hashed3);
    }

    @Test
    public void testRemoveStrategy() {
        SensitiveFieldRule rule = new SensitiveFieldRule("secret", MaskStrategy.REMOVE);
        assertNull(masker.mask("anyvalue", rule));
    }

    @Test
    public void testJsonDesensitizeCard() {
        String json = "{\"cardNumber\":\"5528790000000008\",\"cvc\":\"123\",\"expireMonth\":\"12\",\"expireYear\":\"2025\"}";
        String sanitized = desensitizer.deserializeAndSanitize(json);
        assertNotNull(sanitized);
        assertFalse(sanitized.contains("5528790000000008"));
        assertTrue(sanitized.contains("***"));
    }

    @Test
    public void testJsonDesensitizeEmail() {
        String json = "{\"email\":\"john@example.com\",\"gsmNumber\":\"5551234567\"}";
        String sanitized = desensitizer.deserializeAndSanitize(json);
        assertNotNull(sanitized);
        assertTrue(sanitized.contains("*"));
        assertFalse(sanitized.contains("john@example.com"));
        assertFalse(sanitized.contains("5551234567"));
    }

    @Test
    public void testNestedJsonDesensitize() {
        String json = "{\"buyer\":{\"email\":\"john@example.com\",\"gsmNumber\":\"5551234567\"},\"paymentCard\":{\"cardNumber\":\"4111111111111111\"}}";
        String sanitized = desensitizer.deserializeAndSanitize(json);
        assertNotNull(sanitized);
        assertFalse(sanitized.contains("john@example.com"));
        assertFalse(sanitized.contains("4111111111111111"));
        assertFalse(sanitized.contains("5551234567"));
    }

    @Test
    public void testIdNumberMasking() {
        SensitiveFieldRule rule = new SensitiveFieldRule("tcKimlikNo", MaskStrategy.ID_NUMBER);
        String masked = masker.mask("12345678901", rule);
        assertNotNull(masked);
        assertTrue(masked.startsWith("123456"));
        assertTrue(masked.endsWith("8901"));
    }

    @Test
    public void testBankAccountMasking() {
        SensitiveFieldRule rule = new SensitiveFieldRule("iban", MaskStrategy.BANK_ACCOUNT);
        String masked = masker.mask("TR320010009999901234567890", rule);
        assertNotNull(masked);
        assertTrue(masked.startsWith("TR32"));
        assertTrue(masked.endsWith("7890"));
        assertTrue(masked.contains("*"));
    }

    @Test
    public void testCustomRuleAddition() {
        SensitiveFieldRule customRule = new SensitiveFieldRule("customField", MaskStrategy.FULL_MASK);
        desensitizer.addRule(customRule);
        String json = "{\"customField\":\"secretvalue\"}";
        String sanitized = desensitizer.deserializeAndSanitize(json);
        assertTrue(sanitized.contains("\"***********\""));
    }

    @Test
    public void testNullAndEmptyHandling() {
        assertNull(masker.mask(null, new SensitiveFieldRule()));
        assertEquals("", masker.mask("", new SensitiveFieldRule()));
        assertNull(desensitizer.deserializeAndSanitize(null));
        assertEquals("", desensitizer.deserializeAndSanitize(""));
    }
}
