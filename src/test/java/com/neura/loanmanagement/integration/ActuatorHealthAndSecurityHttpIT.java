package com.neura.loanmanagement.integration;

import com.neura.loanmanagement.LoanManagementApplication;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(classes = LoanManagementApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@AutoConfigureTestRestTemplate
@DisplayName("HTTP Integration Tests: Actuator Health & Error Masking")
class ActuatorHealthAndSecurityHttpIT {

    @Autowired
    private TestRestTemplate restTemplate;

    @Test
    @DisplayName("GET /actuator/health returns 200 UP without requiring authentication")
    void testHealthEndpoint() {
        ResponseEntity<String> response = restTemplate.getForEntity("/actuator/health", String.class);
        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertTrue(response.getBody().contains("\"status\":\"UP\""));
    }

    @Test
    @DisplayName("Error responses mask internal SQL and stack traces")
    void testFailureResponseContainsNoSqlText() {
        ResponseEntity<String> response = restTemplate.withBasicAuth("admin", "password")
                .getForEntity("/api/customers/999999", String.class);
        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
        String body = response.getBody();
        assertNotNull(body);
        assertFalse(body.toLowerCase().contains("select "), "Error body must not leak SQL");
        assertFalse(body.toLowerCase().contains("org.hibernate"), "Error body must not leak Hibernate internals");
        assertFalse(body.toLowerCase().contains("sqlexception"), "Error body must not leak SQLException");
    }

    @Test
    @DisplayName("Unauthenticated access to /api/customers returns 401 Unauthorized")
    void testUnauthenticatedReturns401() {
        ResponseEntity<String> response = restTemplate.getForEntity("/api/customers/1", String.class);
        assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
    }
}
