package com.pos.backend;

import org.junit.jupiter.api.Test;

// If this passes: the container started, ALL Flyway migrations ran on an empty database,
// and every entity matches the schema (ddl-auto: validate).
class BackendApplicationTests extends AbstractIntegrationTest {

    @Test
    void contextLoads() {
    }
}