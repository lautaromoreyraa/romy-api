package com.catalogo.api.tools;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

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
