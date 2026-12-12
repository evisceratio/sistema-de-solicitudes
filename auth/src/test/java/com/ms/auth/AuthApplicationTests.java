package com.ms.auth;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class AuthApplicationTests {

	@Test
	void clasePrincipalExiste() {
		assertNotNull(AuthApplication.class);
	}
}