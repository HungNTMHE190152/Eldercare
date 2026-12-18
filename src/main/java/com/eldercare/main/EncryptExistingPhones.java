package com.eldercare.main;

import com.eldercare.utils.DataProtection;
import com.eldercare.utils.Jdbc;

import java.util.List;
import java.util.Map;

/**
 * One-off local CLI utility to encrypt any remaining plaintext phone numbers in dbo.Users.
 */
public final class EncryptExistingPhones {
    private EncryptExistingPhones() {}

    public static void main(String[] args) throws Exception {
        int updated = Jdbc.transaction(connection -> {
            List<Map<String, Object>> rows = Jdbc.rows(connection, """
                    SELECT UserID AS id, Phone AS phone
                    FROM dbo.Users
                    WHERE Phone IS NOT NULL AND LTRIM(RTRIM(Phone)) <> N'' AND Phone NOT LIKE N'enc:v1:%'
                    """);
            int count = 0;
            for (var row : rows) {
                int id = (Integer) row.get("id");
                String plain = row.get("phone").toString().strip();
                count += Jdbc.update(connection, "UPDATE dbo.Users SET Phone = ? WHERE UserID = ?",
                        DataProtection.encrypt(plain), id);
            }
            return count;
        });
        System.out.println("Encrypted phone numbers for " + updated + " user(s).");
    }
}
