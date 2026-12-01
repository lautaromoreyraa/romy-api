package com.catalogo.api;

import org.junit.jupiter.api.Test;
import com.catalogo.api.fixture.FixtureDeMysql;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@Import(FixtureDeMysql.class)
@SpringBootTest(properties = {
        "app.jwt.secret=integration-test-secret-key-at-least-32-bytes-long",
        "app.admin.username=admin",
        "app.admin.password-hash=$2a$10$1lBUFJewmbH3jPlhO7yFEuCRUTSGxf26k7CByJ4HqBvVA2GVdb/xu"
})
class CatalogoApiApplicationTests {

	@Test
	void contextLoads() {
	}

}
