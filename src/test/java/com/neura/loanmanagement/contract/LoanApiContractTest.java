package com.neura.loanmanagement.contract;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.neura.loanmanagement.LoanManagementApplication;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.http.*;
import org.springframework.test.context.ActiveProfiles;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(classes = LoanManagementApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@AutoConfigureTestRestTemplate
@DisplayName("API Schema & Payload Contract Tests")
class LoanApiContractTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    private HttpHeaders jsonHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        return headers;
    }

    @Test
    @DisplayName("Contract: Customer creation & read schemas never expose internal credentials")
    void testCustomerSchemaAndSecurityMaskingContract() throws Exception {
        String uid = UUID.randomUUID().toString().substring(0, 8);
        String payload = String.format(
                "{\"firstName\":\"Contract\",\"lastName\":\"User\",\"email\":\"ctr.%s@example.com\",\"phone\":\"+1-555-3001\",\"nationalId\":\"NAT-CTR-%s\",\"address\":\"100 Contract St\",\"dateOfBirth\":\"1990-01-01\",\"monthlyIncome\":75000.00,\"employmentType\":\"SALARIED\",\"creditScore\":750}",
                uid, uid);

        ResponseEntity<String> resp = restTemplate.withBasicAuth("admin", "password")
                .postForEntity("/api/customers", new HttpEntity<>(payload, jsonHeaders()), String.class);

        assertEquals(HttpStatus.CREATED, resp.getStatusCode());
        assertEquals(MediaType.APPLICATION_JSON, resp.getHeaders().getContentType());

        JsonNode root = objectMapper.readTree(resp.getBody());
        assertTrue(root.get("success").asBoolean());
        assertNotNull(root.get("timestamp").asString());

        JsonNode data = root.get("data");
        assertTrue(data.get("id").asLong() > 0);
        assertEquals("PENDING", data.get("kycStatus").asString());
        assertFalse(data.has("password"), "Customer response must never expose password");
        assertFalse(data.has("passwordHash"), "Customer response must never expose passwordHash");
    }

    @Test
    @DisplayName("Contract: Disbursement & Repayment schemas match expected formats and reference regexes")
    void testDisbursementAndRepaymentSchemaContract() throws Exception {
        String uid = UUID.randomUUID().toString().substring(0, 8);

        String custPayload = String.format(
                "{\"firstName\":\"Schema\",\"lastName\":\"Flow\",\"email\":\"sch.%s@example.com\",\"phone\":\"+1-555-3002\",\"nationalId\":\"NAT-SCH-%s\",\"address\":\"200 Schema St\",\"dateOfBirth\":\"1989-02-02\",\"monthlyIncome\":85000.00,\"employmentType\":\"SALARIED\",\"creditScore\":760}",
                uid, uid);
        long custId = objectMapper.readTree(restTemplate.withBasicAuth("admin", "password")
                .postForEntity("/api/customers", new HttpEntity<>(custPayload, jsonHeaders()), String.class)
                .getBody()).get("data").get("id").asLong();

        String appPayload = String.format(
                "{\"customerId\":%d,\"loanType\":\"PERSONAL\",\"requestedAmount\":50000.00,\"interestRate\":10.00,\"tenureMonths\":12,\"employmentType\":\"SALARIED\",\"monthlyIncome\":85000.00}",
                custId);
        long appId = objectMapper.readTree(restTemplate.withBasicAuth("officer", "password")
                .postForEntity("/api/loans/applications", new HttpEntity<>(appPayload, jsonHeaders()), String.class)
                .getBody()).get("data").get("id").asLong();

        restTemplate.withBasicAuth("officer", "password")
                .exchange("/api/loans/applications/" + appId + "/approve", HttpMethod.PATCH,
                        new HttpEntity<>("{\"reviewNotes\":\"Contract OK\"}", jsonHeaders()), String.class);

        ResponseEntity<String> disbResp = restTemplate.withBasicAuth("officer", "password")
                .postForEntity("/api/loans/" + appId + "/disburse",
                        new HttpEntity<>("{\"amount\":50000.00,\"accountNumber\":\"LN-CTR-" + uid + "\"}", jsonHeaders()),
                        String.class);

        assertEquals(HttpStatus.CREATED, disbResp.getStatusCode());
        JsonNode disbData = objectMapper.readTree(disbResp.getBody()).get("data");
        assertTrue(disbData.get("accountNumber").asString().matches("^LN-CTR-.*"));
        assertEquals("SUCCESS", disbData.get("status").asString());
        assertEquals(12, disbData.get("totalInstallments").asInt());
        assertTrue(disbData.get("monthlyEmi").asDouble() > 0);
        long loanAccId = disbData.get("loanAccountId").asLong();

        ResponseEntity<String> repayResp = restTemplate.withBasicAuth("admin", "password")
                .postForEntity("/api/loans/" + loanAccId + "/repayments",
                        new HttpEntity<>("{\"idempotencyKey\":\"CTR-KEY-" + uid + "\",\"amount\":4395.79,\"paymentMethod\":\"SIMULATED_GATEWAY\"}", jsonHeaders()),
                        String.class);

        assertEquals(HttpStatus.CREATED, repayResp.getStatusCode());
        JsonNode repayData = objectMapper.readTree(repayResp.getBody()).get("data");
        assertTrue(repayData.get("paymentReference").asString().matches("^PG-.*"));
        assertEquals("SUCCESS", repayData.get("status").asString());
    }

    @Test
    @DisplayName("Contract: Validation & NotFound errors follow standard ErrorResponse schema")
    void testErrorResponseSchemaContract() throws Exception {
        ResponseEntity<String> badReq = restTemplate.withBasicAuth("admin", "password")
                .postForEntity("/api/customers", new HttpEntity<>("{}", jsonHeaders()), String.class);

        assertEquals(HttpStatus.BAD_REQUEST, badReq.getStatusCode());
        JsonNode err = objectMapper.readTree(badReq.getBody());
        assertEquals(400, err.get("status").asInt());
        assertEquals("Bad Request", err.get("error").asString());
        assertTrue(err.has("details") && err.get("details").isArray());

        ResponseEntity<String> notFound = restTemplate.withBasicAuth("admin", "password")
                .getForEntity("/api/customers/999999", String.class);
        assertEquals(HttpStatus.NOT_FOUND, notFound.getStatusCode());
        JsonNode nfErr = objectMapper.readTree(notFound.getBody());
        assertEquals(404, nfErr.get("status").asInt());
        assertEquals("Not Found", nfErr.get("error").asString());
    }
}
