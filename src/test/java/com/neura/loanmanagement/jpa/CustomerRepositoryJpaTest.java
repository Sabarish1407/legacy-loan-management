package com.neura.loanmanagement.jpa;

import com.neura.loanmanagement.entity.Customer;
import com.neura.loanmanagement.entity.enums.EmploymentType;
import com.neura.loanmanagement.entity.enums.KycStatus;
import com.neura.loanmanagement.repository.CustomerRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@ActiveProfiles("test")
@DisplayName("JPA Data Slice Tests: CustomerRepository")
class CustomerRepositoryJpaTest {

    @Autowired
    private CustomerRepository customerRepository;

    @Test
    @DisplayName("Should persist and query customer by email and nationalId")
    void testSaveAndQueryCustomer() {
        Customer customer = new Customer("Jpa", "Tester", "jpa.tester@example.com", "+1-555-7701",
                "NAT-JPA-001", "100 JPA Lane", LocalDate.of(1992, 4, 10),
                new BigDecimal("70000.00"), EmploymentType.SALARIED, 745, KycStatus.VERIFIED);

        Customer saved = customerRepository.saveAndFlush(customer);
        assertNotNull(saved.getId());

        Optional<Customer> byEmail = customerRepository.findByEmail("jpa.tester@example.com");
        assertTrue(byEmail.isPresent());
        assertEquals("NAT-JPA-001", byEmail.get().getNationalId());
        assertTrue(customerRepository.existsByEmail("jpa.tester@example.com"));
        assertTrue(customerRepository.existsByNationalId("NAT-JPA-001"));
    }
}
