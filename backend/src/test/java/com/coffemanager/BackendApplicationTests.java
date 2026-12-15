package com.coffemanager;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import com.coffemanager.support.PostgresTestConfig;

@SpringBootTest
@Import(PostgresTestConfig.class)
class BackendApplicationTests {

	@Test
	void contextLoads() {
	}

}
