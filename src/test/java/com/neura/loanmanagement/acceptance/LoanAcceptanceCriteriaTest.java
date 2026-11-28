package com.neura.loanmanagement.acceptance;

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
@DisplayName("Formal Acceptance Criteria Verification (AC-01 through AC-12)")
class LoanAcceptanceCriteriaTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    private HttpHeaders jsonHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        return headers;
    }

    private long createCustomer(String uid, String income, String empType, int score) throws Exception {
        String payload = String.format(
                "{\"firstName\":\"Acc\",\"lastName\":\"User\",\"email\":\"ac.%s@example.com\",\"phone\":\"+1-555-4000\",\"nationalId\":\"NAT-AC-%s\",\"address\":\"100 AC Rd\",\"dateOfBirth\":\"1990-05-10\",\"monthlyIncome\":%s,\"employmentType\":\"%s\",\"creditScore\":%d}",
                uid, uid, income, empType, score);
        ResponseEntity<String> resp = restTemplate.withBasicAuth("admin", "password")
                .postForEntity("/api/customers", new HttpEntity<>(payload, jsonHeaders()), String.class);
        assertEquals(HttpStatus.CREATED, resp.getStatusCode());
        return objectMapper.readTree(resp.getBody()).get("data").get("id").asLong();
    }

    private long submitLoan(long customerId, String loanType, String amount, int tenure, String income, String empType) throws Exception {
        String payload = String.format(
                "{\"customerId\":%d,\"loanType\":\"%s\",\"requestedAmount\":%s,\"interestRate\":10.00,\"tenureMonths\":%d,\"employmentType\":\"%s\",\"monthlyIncome\":%s}",
                customerId, loanType, amount, tenure, empType, income);
        ResponseEntity<String> resp = restTemplate.withBasicAuth("officer", "password")
                .postForEntity("/api/loans/applications", new HttpEntity<>(payload, jsonHeaders()), String.class);
        assertEquals(HttpStatus.CREATED, resp.getStatusCode());
        return objectMapper.readTree(resp.getBody()).get("data").get("id").asLong();
    }

    @Test
    @DisplayName("AC-01: Customer onboarding and KYC status update")
    void test_AC01_CustomerOnboardingAndKyc() throws Exception {
        String uid = UUID.randomUUID().toString().substring(0, 8);
        long customerId = createCustomer(uid, "75000.00", "SALARIED", 740);

        ResponseEntity<String> kycResp = restTemplate.withBasicAuth("officer", "password")
                .exchange("/api/customers/" + customerId + "/kyc?status=VERIFIED",
                        HttpMethod.PATCH, null, String.class);
        assertEquals(HttpStatus.OK, kycResp.getStatusCode());
        assertEquals("VERIFIED", objectMapper.readTree(kycResp.getBody()).get("data").get("kycStatus").asString());
    }

    @Test
    @DisplayName("AC-02: Loan application submission and lookup")
    void test_AC02_LoanApplicationSubmissionAndLookup() throws Exception {
        String uid = UUID.randomUUID().toString().substring(0, 8);
        long customerId = createCustomer(uid, "80000.00", "SALARIED", 750);
        long appId = submitLoan(customerId, "PERSONAL", "50000.00", 12, "80000.00", "SALARIED");

        ResponseEntity<String> getResp = restTemplate.withBasicAuth("officer", "password")
                .getForEntity("/api/loans/applications/" + appId, String.class);
        assertEquals(HttpStatus.OK, getResp.getStatusCode());
        assertEquals("SUBMITTED", objectMapper.readTree(getResp.getBody()).get("data").get("status").asString());
    }

    @Test
    @DisplayName("AC-03: Eligibility engine approves qualified applicant and rejects unqualified applicant")
    void test_AC03_EligibilityEngineAssessment() throws Exception {
        String passPayload = "{\"loanType\":\"PERSONAL\",\"requestedAmount\":50000.00,\"tenureMonths\":12,\"monthlyIncome\":80000.00,\"employmentType\":\"SALARIED\",\"creditScore\":760}";
        ResponseEntity<String> passResp = restTemplate.withBasicAuth("officer", "password")
                .postForEntity("/api/loans/eligibility", new HttpEntity<>(passPayload, jsonHeaders()), String.class);
        assertEquals(HttpStatus.OK, passResp.getStatusCode());
        assertTrue(objectMapper.readTree(passResp.getBody()).get("data").get("eligible").asBoolean());

        String failPayload = "{\"loanType\":\"PERSONAL\",\"requestedAmount\":500000.00,\"tenureMonths\":12,\"monthlyIncome\":20000.00,\"employmentType\":\"UNEMPLOYED\",\"creditScore\":500}";
        ResponseEntity<String> failResp = restTemplate.withBasicAuth("officer", "password")
                .postForEntity("/api/loans/eligibility", new HttpEntity<>(failPayload, jsonHeaders()), String.class);
        assertEquals(HttpStatus.OK, failResp.getStatusCode());
        assertFalse(objectMapper.readTree(failResp.getBody()).get("data").get("eligible").asBoolean());
    }

    @Test
    @DisplayName("AC-04: State transition validation blocks disbursement of non-approved or rejected loan")
    void test_AC04_StateTransitionValidation() throws Exception {
        String uid = UUID.randomUUID().toString().substring(0, 8);
        long customerId = createCustomer(uid, "70000.00", "SALARIED", 740);
        long appId = submitLoan(customerId, "VEHICLE", "40000.00", 12, "70000.00", "SALARIED");

        ResponseEntity<String> disbResp = restTemplate.withBasicAuth("officer", "password")
                .postForEntity("/api/loans/" + appId + "/disburse",
                        new HttpEntity<>("{\"amount\":40000.00}", jsonHeaders()), String.class);
        assertEquals(HttpStatus.CONFLICT, disbResp.getStatusCode());
    }

    @Test
    @DisplayName("AC-05: Duplicate disbursement prevention returns 409 Conflict")
    void test_AC05_DuplicateDisbursementPrevention() throws Exception {
        String uid = UUID.randomUUID().toString().substring(0, 8);
        long customerId = createCustomer(uid, "85000.00", "SALARIED", 760);
        long appId = submitLoan(customerId, "PERSONAL", "30000.00", 12, "85000.00", "SALARIED");

        restTemplate.withBasicAuth("officer", "password")
                .exchange("/api/loans/applications/" + appId + "/approve", HttpMethod.PATCH,
                        new HttpEntity<>("{\"reviewNotes\":\"OK\"}", jsonHeaders()), String.class);

        ResponseEntity<String> first = restTemplate.withBasicAuth("officer", "password")
                .postForEntity("/api/loans/" + appId + "/disburse",
                        new HttpEntity<>("{\"amount\":30000.00,\"accountNumber\":\"LN-AC5-" + uid + "\"}", jsonHeaders()), String.class);
        assertEquals(HttpStatus.CREATED, first.getStatusCode());

        ResponseEntity<String> second = restTemplate.withBasicAuth("officer", "password")
                .postForEntity("/api/loans/" + appId + "/disburse",
                        new HttpEntity<>("{\"amount\":30000.00,\"accountNumber\":\"LN-AC5B-" + uid + "\"}", jsonHeaders()), String.class);
        assertEquals(HttpStatus.CONFLICT, second.getStatusCode());
    }

    @Test
    @DisplayName("AC-06: Reducing-balance EMI schedule generation matches tenure")
    void test_AC06_EmiScheduleGeneration() throws Exception {
        String uid = UUID.randomUUID().toString().substring(0, 8);
        long customerId = createCustomer(uid, "85000.00", "SALARIED", 760);
        long appId = submitLoan(customerId, "EDUCATION", "48000.00", 12, "85000.00", "SALARIED");

        restTemplate.withBasicAuth("officer", "password")
                .exchange("/api/loans/applications/" + appId + "/approve", HttpMethod.PATCH,
                        new HttpEntity<>("{\"reviewNotes\":\"OK\"}", jsonHeaders()), String.class);
        long loanId = objectMapper.readTree(restTemplate.withBasicAuth("officer", "password")
                .postForEntity("/api/loans/" + appId + "/disburse",
                        new HttpEntity<>("{\"amount\":48000.00,\"accountNumber\":\"LN-AC6-" + uid + "\"}", jsonHeaders()), String.class)
                .getBody()).get("data").get("loanAccountId").asLong();

        ResponseEntity<String> schedResp = restTemplate.withBasicAuth("officer", "password")
                .getForEntity("/api/loans/" + loanId + "/schedule", String.class);
        assertEquals(HttpStatus.OK, schedResp.getStatusCode());
        JsonNode schedData = objectMapper.readTree(schedResp.getBody()).get("data");
        assertEquals(12, schedData.get("schedules").size());
    }

    @Test
    @DisplayName("AC-07: Idempotency key prevents duplicate repayment processing (409 Conflict)")
    void test_AC07_RepaymentIdempotency() throws Exception {
        String uid = UUID.randomUUID().toString().substring(0, 8);
        long customerId = createCustomer(uid, "85000.00", "SALARIED", 760);
        long appId = submitLoan(customerId, "PERSONAL", "30000.00", 12, "85000.00", "SALARIED");
        restTemplate.withBasicAuth("officer", "password")
                .exchange("/api/loans/applications/" + appId + "/approve", HttpMethod.PATCH,
                        new HttpEntity<>("{\"reviewNotes\":\"OK\"}", jsonHeaders()), String.class);
        long loanId = objectMapper.readTree(restTemplate.withBasicAuth("officer", "password")
                .postForEntity("/api/loans/" + appId + "/disburse",
                        new HttpEntity<>("{\"amount\":30000.00,\"accountNumber\":\"LN-AC7-" + uid + "\"}", jsonHeaders()), String.class)
                .getBody()).get("data").get("loanAccountId").asLong();

        String repayPayload = "{\"idempotencyKey\":\"AC7-IDEM-" + uid + "\",\"amount\":2637.48,\"paymentMethod\":\"SIMULATED_GATEWAY\"}";
        assertEquals(HttpStatus.CREATED, restTemplate.withBasicAuth("admin", "password")
                .postForEntity("/api/loans/" + loanId + "/repayments", new HttpEntity<>(repayPayload, jsonHeaders()), String.class)
                .getStatusCode());
        assertEquals(HttpStatus.CONFLICT, restTemplate.withBasicAuth("admin", "password")
                .postForEntity("/api/loans/" + loanId + "/repayments", new HttpEntity<>(repayPayload, jsonHeaders()), String.class)
                .getStatusCode());
    }

    @Test
    @DisplayName("AC-08: Partial payment updates schedule without closing loan")
    void test_AC08_PartialPaymentAndBalanceTracking() throws Exception {
        String uid = UUID.randomUUID().toString().substring(0, 8);
        long customerId = createCustomer(uid, "85000.00", "SALARIED", 760);
        long appId = submitLoan(customerId, "PERSONAL", "30000.00", 12, "85000.00", "SALARIED");
        restTemplate.withBasicAuth("officer", "password")
                .exchange("/api/loans/applications/" + appId + "/approve", HttpMethod.PATCH,
                        new HttpEntity<>("{\"reviewNotes\":\"OK\"}", jsonHeaders()), String.class);
        long loanId = objectMapper.readTree(restTemplate.withBasicAuth("officer", "password")
                .postForEntity("/api/loans/" + appId + "/disburse",
                        new HttpEntity<>("{\"amount\":30000.00,\"accountNumber\":\"LN-AC8-" + uid + "\"}", jsonHeaders()), String.class)
                .getBody()).get("data").get("loanAccountId").asLong();

        String repayPayload = "{\"idempotencyKey\":\"AC8-PARTIAL-" + uid + "\",\"amount\":1000.00,\"paymentMethod\":\"SIMULATED_GATEWAY\"}";
        ResponseEntity<String> repayResp = restTemplate.withBasicAuth("admin", "password")
                .postForEntity("/api/loans/" + loanId + "/repayments", new HttpEntity<>(repayPayload, jsonHeaders()), String.class);
        assertEquals(HttpStatus.CREATED, repayResp.getStatusCode());
        assertEquals("ACTIVE", objectMapper.readTree(repayResp.getBody()).get("data").get("loanAccountStatus").asString());
    }

    @Test
    @DisplayName("AC-09 & AC-10 (BR-12): Full payoff closes loan and rejects subsequent repayments with 422")
    void test_AC09_AC10_FullPayoffClosureAndClosedLoanRejection() throws Exception {
        String uid = UUID.randomUUID().toString().substring(0, 8);
        long customerId = createCustomer(uid, "95000.00", "SALARIED", 780);
        long appId = submitLoan(customerId, "PERSONAL", "20000.00", 6, "95000.00", "SALARIED");
        restTemplate.withBasicAuth("officer", "password")
                .exchange("/api/loans/applications/" + appId + "/approve", HttpMethod.PATCH,
                        new HttpEntity<>("{\"reviewNotes\":\"OK\"}", jsonHeaders()), String.class);
        long loanId = objectMapper.readTree(restTemplate.withBasicAuth("officer", "password")
                .postForEntity("/api/loans/" + appId + "/disburse",
                        new HttpEntity<>("{\"amount\":20000.00,\"accountNumber\":\"LN-AC10-" + uid + "\"}", jsonHeaders()), String.class)
                .getBody()).get("data").get("loanAccountId").asLong();

        // Full payoff
        String payoffPayload = "{\"idempotencyKey\":\"AC10-PAYOFF-" + uid + "\",\"amount\":25000.00,\"paymentMethod\":\"SIMULATED_GATEWAY\"}";
        ResponseEntity<String> payoffResp = restTemplate.withBasicAuth("admin", "password")
                .postForEntity("/api/loans/" + loanId + "/repayments", new HttpEntity<>(payoffPayload, jsonHeaders()), String.class);
        assertEquals(HttpStatus.CREATED, payoffResp.getStatusCode());
        assertEquals("CLOSED", objectMapper.readTree(payoffResp.getBody()).get("data").get("loanAccountStatus").asString());

        // BR-12: Repayment on CLOSED loan must be rejected with 422 Unprocessable Entity
        String afterClosePayload = "{\"idempotencyKey\":\"AC10-AFTER-" + uid + "\",\"amount\":500.00,\"paymentMethod\":\"SIMULATED_GATEWAY\"}";
        ResponseEntity<String> rejectedResp = restTemplate.withBasicAuth("admin", "password")
                .postForEntity("/api/loans/" + loanId + "/repayments", new HttpEntity<>(afterClosePayload, jsonHeaders()), String.class);
        assertEquals(HttpStatus.UNPROCESSABLE_CONTENT, rejectedResp.getStatusCode());
    }

    @Test
    @DisplayName("AC-11: Customer role data isolation prevents reading another customer's loan")
    void test_AC11_CustomerDataIsolation() throws Exception {
        String uid = UUID.randomUUID().toString().substring(0, 8);
        String c1Email = "ac." + uid + "@example.com";
        createCustomer(uid, "75000.00", "SALARIED", 750);
        long c2Id = createCustomer("2-" + uid, "75000.00", "SALARIED", 750);

        ResponseEntity<String> forbidden = restTemplate.withBasicAuth(c1Email, "password")
                .getForEntity("/api/customers/" + c2Id, String.class);
        assertEquals(HttpStatus.FORBIDDEN, forbidden.getStatusCode());
    }

    @Test
    @DisplayName("AC-12: Actuator health endpoint answers 200 UP")
    void test_AC12_HealthEndpoint() {
        ResponseEntity<String> health = restTemplate.getForEntity("/actuator/health", String.class);
        assertEquals(HttpStatus.OK, health.getStatusCode());
        assertTrue(health.getBody().contains("\"status\":\"UP\""));
    }
}
