package com.neura.loanmanagement.e2e;

import com.fasterxml.jackson.databind.JsonNode;
import com.neura.loanmanagement.dto.request.CreateCustomerRequest;
import com.neura.loanmanagement.dto.request.LoanApplicationRequest;
import com.neura.loanmanagement.dto.request.LoanApprovalRequest;
import com.neura.loanmanagement.dto.request.LoanDisbursementRequest;
import com.neura.loanmanagement.dto.request.LoanRepaymentRequest;
import com.neura.loanmanagement.entity.enums.EmploymentType;
import com.neura.loanmanagement.entity.enums.LoanType;
import com.neura.loanmanagement.entity.enums.PaymentMethod;
import io.restassured.response.Response;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import static org.hamcrest.Matchers.equalTo;

@DisplayName("E2E Scenario 5: Closed Loan Rejects Subsequent Repayments (BR-12)")
class Scenario5ClosedLoanRepaymentBlockedE2ETest extends AbstractE2ESupport {

    @Test
    @DisplayName("Pay off loan to CLOSED -> Subsequent repayment rejected with 422 Unprocessable Entity")
    void testClosedLoanRejectsRepayment() throws Exception {
        String uid = UUID.randomUUID().toString().substring(0, 8);

        CreateCustomerRequest custRequest = new CreateCustomerRequest(
                "Jordan", "Blake", "jordan." + uid + "@example.com", "+1-555-8005",
                "NAT-E2E5-" + uid, "900 Close Ave", LocalDate.of(1988, 6, 12),
                new BigDecimal("95000.00"), EmploymentType.SALARIED, 780);

        Response custRes = givenAuth("admin", "password")
                .body(objectMapper.writeValueAsString(custRequest))
                .when().post("/api/customers")
                .then().statusCode(201)
                .extract().response();
        long customerId = objectMapper.readTree(custRes.asString()).get("data").get("id").asLong();

        LoanApplicationRequest appReq = new LoanApplicationRequest(
                customerId, LoanType.PERSONAL, new BigDecimal("25000.00"),
                new BigDecimal("10.00"), 6, EmploymentType.SALARIED, new BigDecimal("95000.00"));
        Response appRes = givenAuth("officer", "password")
                .body(objectMapper.writeValueAsString(appReq))
                .when().post("/api/loans/applications")
                .then().statusCode(201)
                .extract().response();
        long appId = objectMapper.readTree(appRes.asString()).get("data").get("id").asLong();

        givenAuth("officer", "password")
                .body(objectMapper.writeValueAsString(new LoanApprovalRequest(new BigDecimal("25000.00"), 6, new BigDecimal("10.00"), "Approved")))
                .when().patch("/api/loans/applications/" + appId + "/approve")
                .then().statusCode(200);

        Response disbRes = givenAuth("officer", "password")
                .body(objectMapper.writeValueAsString(new LoanDisbursementRequest(new BigDecimal("25000.00"), null, "LN-E2E5-" + uid)))
                .when().post("/api/loans/" + appId + "/disburse")
                .then().statusCode(201)
                .extract().response();
        JsonNode disbData = objectMapper.readTree(disbRes.asString()).get("data");
        long loanAccountId = disbData.get("loanAccountId").asLong();

        // Full payoff closes the loan
        LoanRepaymentRequest payoff = new LoanRepaymentRequest(
                "IDEM-E2E5-PAYOFF-" + uid, new BigDecimal("30000.00"),
                PaymentMethod.SIMULATED_GATEWAY, "Full payoff");
        givenAuth("officer", "password")
                .body(objectMapper.writeValueAsString(payoff))
                .when().post("/api/loans/" + loanAccountId + "/repayments")
                .then().statusCode(201)
                .body("data.loanAccountStatus", equalTo("CLOSED"));

        // BR-12: Subsequent repayment on CLOSED loan must be rejected with 422
        LoanRepaymentRequest afterClose = new LoanRepaymentRequest(
                "IDEM-E2E5-AFTER-" + uid, new BigDecimal("500.00"),
                PaymentMethod.SIMULATED_GATEWAY, "Should be rejected");
        givenAuth("officer", "password")
                .body(objectMapper.writeValueAsString(afterClose))
                .when().post("/api/loans/" + loanAccountId + "/repayments")
                .then().statusCode(422)
                .body("status", equalTo(422));
    }
}
