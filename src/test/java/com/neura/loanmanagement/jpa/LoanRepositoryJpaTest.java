package com.neura.loanmanagement.jpa;

import com.neura.loanmanagement.entity.Customer;
import com.neura.loanmanagement.entity.LoanAccount;
import com.neura.loanmanagement.entity.LoanApplication;
import com.neura.loanmanagement.entity.LoanRepayment;
import com.neura.loanmanagement.entity.enums.*;
import com.neura.loanmanagement.repository.CustomerRepository;
import com.neura.loanmanagement.repository.LoanAccountRepository;
import com.neura.loanmanagement.repository.LoanApplicationRepository;
import com.neura.loanmanagement.repository.LoanRepaymentRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@ActiveProfiles("test")
@DisplayName("JPA Data Slice Tests: LoanApplication, LoanAccount & LoanRepayment Repositories")
class LoanRepositoryJpaTest {

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private LoanApplicationRepository loanApplicationRepository;

    @Autowired
    private LoanAccountRepository loanAccountRepository;

    @Autowired
    private LoanRepaymentRepository loanRepaymentRepository;

    @Test
    @DisplayName("Should persist and query loan applications, accounts, and repayments by idempotency key")
    void testSaveAndQueryLoanEntities() {
        Customer customer = customerRepository.saveAndFlush(new Customer(
                "Loan", "Jpa", "loan.jpa@example.com", "+1-555-7702",
                "NAT-JPA-002", "200 JPA Lane", LocalDate.of(1988, 9, 20),
                new BigDecimal("85000.00"), EmploymentType.SALARIED, 760, KycStatus.VERIFIED));

        LoanApplication app = loanApplicationRepository.saveAndFlush(new LoanApplication(
                customer, LoanType.HOME, new BigDecimal("120000.00"),
                new BigDecimal("8.50"), 24, EmploymentType.SALARIED, new BigDecimal("85000.00")));

        List<LoanApplication> byCustomer = loanApplicationRepository.findByCustomerId(customer.getId());
        assertEquals(1, byCustomer.size());
        assertEquals(LoanType.HOME, byCustomer.get(0).getLoanType());

        LoanAccount account = loanAccountRepository.saveAndFlush(new LoanAccount(
                app, customer, "LN-JPA-ACC-01", new BigDecimal("120000.00"),
                new BigDecimal("8.50"), 24, new BigDecimal("5454.68"),
                new BigDecimal("120000.00"), LocalDateTime.now()));

        assertTrue(loanAccountRepository.findByApplicationId(app.getId()).isPresent());

        LoanRepayment repayment = loanRepaymentRepository.saveAndFlush(new LoanRepayment(
                account, "PAY-JPA-REF-1", "IDEM-JPA-KEY-1",
                new BigDecimal("5454.68"), LocalDateTime.now(),
                PaymentMethod.SIMULATED_GATEWAY, new BigDecimal("4604.68"),
                new BigDecimal("850.00"), BigDecimal.ZERO, RepaymentStatus.SUCCESS, "JPA slice test"));

        assertNotNull(repayment.getId());
        assertTrue(loanRepaymentRepository.existsByIdempotencyKey("IDEM-JPA-KEY-1"));
        assertEquals(1, loanRepaymentRepository.findByLoanAccountIdOrderByPaymentDateDesc(account.getId()).size());
    }
}
