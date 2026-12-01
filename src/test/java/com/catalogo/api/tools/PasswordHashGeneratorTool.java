package com.catalogo.api.tools;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

/**
 * Not a real test -- a runnable utility to generate the ADMIN_PASSWORD_HASH
 * value for .env, without ever sending the real password to a third-party
 * bcrypt generator site.
 *
 * Usage:
 *   ./mvnw test -Dtest=PasswordHashGeneratorTool -Dpassword=your-real-password
 *
 * With no -Dpassword, this is skipped (not failed) so it's silent during a
 * normal `./mvnw test` run.
 */
class PasswordHashGeneratorTool {

    @Test
    void printHash() {
        String rawPassword = System.getProperty("password");
        Assumptions.assumeTrue(rawPassword != null,
                "Skipped: pass -Dpassword=your-password to generate a hash");

        String hash = new BCryptPasswordEncoder().encode(rawPassword);
        System.out.println("\nADMIN_PASSWORD_HASH=" + hash + "\n");
    }
}
