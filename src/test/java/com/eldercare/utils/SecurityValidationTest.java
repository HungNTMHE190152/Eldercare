package com.eldercare.utils;

import com.eldercare.constants.Constants;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SecurityValidationTest {

    @Test
    void passwordRequiresLengthUppercaseAndSpecialCharacter() {
        assertFalse(Validation.isValidPassword(null));
        assertFalse(Validation.isValidPassword("Abc@123"));
        assertFalse(Validation.isValidPassword("lowercase@123"));
        assertFalse(Validation.isValidPassword("Uppercase123"));
        assertFalse(Validation.isValidPassword("Uppercase 123"));
        assertFalse(Validation.isValidPassword("Abc@1234\n"));
        assertFalse(Validation.isValidPassword("Abc@1234\t"));
        assertFalse(Validation.isValidPassword("A".repeat(128) + "!"));

        assertTrue(Validation.isValidPassword("Abc@1234"));
        assertTrue(Validation.isValidPassword("ElderCare#2026"));
        assertTrue(Validation.isValidPassword("Đặng123!"));
    }

    @Test
    void rejectsVnExpressPasteAndMaliciousSnippetsAcrossAllInputFields() {
        String snippet = """
                [Thứ tư, 16/12/2026](https://vnexpress.net/lich-van-nien)[Mới nhất](https://vnexpress.net/tin-tuc-24h)Tin theo khu vực
                [Thời sự](https://vnexpress.net/thoi-su)
                Phạm Văn HiếuĐịa chỉ: Tầng 10, Tòa A FPT Tower, số 10 Phạm Văn Bạch, phường Cầu Giấy, Hà NộiĐường dây nóng: 083 888 0123Email: [bandoc@vnexpress.net](mailto:bandoc@vnexpress.net)
                © 1997-2026. Toàn bộ bản quyền thuộc VnExpress
                """;
        String largePaste = snippet.repeat(50); // ~16 KB payload
        assertTrue(largePaste.length() > 15_000);

        // Full 16 KB paste must be rejected by every validator
        assertFalse(Validation.isEmail(largePaste));
        assertFalse(Validation.isPersonName(largePaste));
        assertFalse(Validation.isOptionalPhone(largePaste));
        assertFalse(Validation.isValidPassword(largePaste));
        assertFalse(Constants.CCCD.matcher(largePaste).matches());
        assertFalse(Constants.OTP.matcher(largePaste).matches());

        // Email edge cases extracted from the VnExpress text
        assertFalse(Validation.isEmail("[bandoc@vnexpress.net](mailto:bandoc@vnexpress.net)"));
        assertFalse(Validation.isEmail("a@b.c/path"));
        assertFalse(Validation.isEmail("a..b@vnexpress.net"));
        assertTrue(Validation.isEmail("bandoc@vnexpress.net"));
        assertTrue(Validation.isEmail("admin@eldercare.demo"));
        assertTrue(Validation.isEmail("ngocanh@123.com"));

        // Person name edge cases
        assertFalse(Validation.isPersonName("[Thời sự](https://vnexpress.net/thoi-su)"));
        assertFalse(Validation.isPersonName("15 học sinh"));
        assertFalse(Validation.isPersonName("© 1997-2026"));
        assertTrue(Validation.isPersonName("Phạm Văn Hiếu"));
        assertTrue(Validation.isPersonName("BS. Trần Minh Đức"));

        // Phone edge cases
        assertFalse(Validation.isPhone(null));
        assertFalse(Validation.isPhone(""));
        assertFalse(Validation.isOptionalPhone("083 888 0123"));
        assertFalse(Validation.isOptionalPhone("[Xe](https://v.vn)"));
        assertTrue(Validation.isOptionalPhone(""));
        assertTrue(Validation.isPhone("0838880123"));
        assertTrue(Validation.isPhone("+84902939644"));
        assertTrue(Validation.isOptionalPhone("0838880123"));
        assertTrue(Validation.isOptionalPhone("+84902939644"));
        assertEquals("0912345678", Validation.normalizePhone(" +84912345678 "));
        assertEquals("0912345678", Validation.normalizePhone("0912345678"));
        assertEquals("", Validation.normalizePhone(null));
    }

    @Test
    void phoneEncryptionRoundTripsWithRandomIvAndLegacyFallback() {
        assertNull(DataProtection.encrypt(null));
        assertNull(DataProtection.encrypt(""));

        String first = DataProtection.encrypt("0912345678");
        String second = DataProtection.encrypt("0912345678");
        assertTrue(first.startsWith(DataProtection.PREFIX));
        assertTrue(second.startsWith(DataProtection.PREFIX));
        assertNotEquals(first, second);
        assertEquals("0912345678", DataProtection.decrypt(first));
        assertEquals("0912345678", DataProtection.decrypt(second));
        assertEquals(first, DataProtection.encrypt(first));

        String intl = DataProtection.encrypt("+84912345678");
        assertEquals("+84912345678", DataProtection.decrypt(intl));
        assertEquals("0987654321", DataProtection.decrypt("0987654321"));
        assertNull(DataProtection.decrypt(null));
    }

    @Test
    void passwordHashVerifiesAndUsesSaltedPbkdf2() {
        String hash1 = Passwords.hash("ElderCare@2026");
        String hash2 = Passwords.hash("ElderCare@2026");
        assertTrue(hash1.startsWith("pbkdf2-sha256$"));
        assertNotEquals(hash1, hash2);
        assertTrue(Passwords.matches("ElderCare@2026", hash1));
        assertFalse(Passwords.matches("Wrong@2026", hash1));
    }
}
