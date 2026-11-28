package com.neura.loanmanagement.unit;

import com.neura.loanmanagement.dto.request.CreateCustomerRequest;
import com.neura.loanmanagement.dto.request.UpdateCustomerRequest;
import com.neura.loanmanagement.dto.response.CustomerResponse;
import com.neura.loanmanagement.entity.AppUser;
import com.neura.loanmanagement.entity.Customer;
import com.neura.loanmanagement.entity.enums.EmploymentType;
import com.neura.loanmanagement.entity.enums.KycStatus;
import com.neura.loanmanagement.exception.BusinessRuleException;
import com.neura.loanmanagement.exception.ResourceNotFoundException;
import com.neura.loanmanagement.mapper.CustomerMapper;
import com.neura.loanmanagement.repository.AppUserRepository;
import com.neura.loanmanagement.repository.CustomerRepository;
import com.neura.loanmanagement.service.AuditLogService;
import com.neura.loanmanagement.service.impl.CustomerServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Unit Tests: CustomerService")
class CustomerServiceTest {

    @Mock
    private CustomerRepository customerRepository;

    @Mock
    private AppUserRepository appUserRepository;

    @Mock
    private CustomerMapper customerMapper;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private AuditLogService auditLogService;

    @InjectMocks
    private CustomerServiceImpl customerService;

    private Customer customer;
    private CustomerResponse customerResponse;

    @BeforeEach
    void setUp() {
        customer = new Customer("Alex", "Taylor", "alex.t@example.com", "+1-555-0101",
                "NAT-101", "100 Main St", LocalDate.of(1990, 5, 15),
                new BigDecimal("75000.00"), EmploymentType.SALARIED, 740, KycStatus.PENDING);
        customer.setId(1L);

        customerResponse = new CustomerResponse();
        customerResponse.setId(1L);
        customerResponse.setFirstName("Alex");
        customerResponse.setLastName("Taylor");
        customerResponse.setEmail("alex.t@example.com");
        customerResponse.setKycStatus(KycStatus.PENDING);
    }

    @Test
    @DisplayName("Should create customer, provision user account, and audit log")
    void testCreateCustomerSuccess() {
        CreateCustomerRequest request = new CreateCustomerRequest(
                "Alex", "Taylor", "alex.t@example.com", "+1-555-0101",
                "NAT-101", "100 Main St", LocalDate.of(1990, 5, 15),
                new BigDecimal("75000.00"), EmploymentType.SALARIED, 740);

        when(customerRepository.existsByEmail("alex.t@example.com")).thenReturn(false);
        when(customerRepository.existsByNationalId("NAT-101")).thenReturn(false);
        when(customerMapper.toEntity(request)).thenReturn(customer);
        when(customerRepository.save(customer)).thenReturn(customer);
        when(appUserRepository.existsByUsername("alex.t@example.com")).thenReturn(false);
        when(passwordEncoder.encode(anyString())).thenReturn("encoded-pw");
        when(customerMapper.toResponse(customer)).thenReturn(customerResponse);

        CustomerResponse result = customerService.createCustomer(request, "admin", "127.0.0.1");

        assertNotNull(result);
        assertEquals(1L, result.getId());
        assertEquals("alex.t@example.com", result.getEmail());
        verify(appUserRepository).save(any(AppUser.class));
        verify(auditLogService).logAction(eq("Customer"), eq("1"), eq("CREATE_CUSTOMER"), eq("admin"), anyString(), eq("127.0.0.1"));
    }

    @Test
    @DisplayName("Should reject duplicate email on customer creation")
    void testCreateCustomerDuplicateEmail() {
        CreateCustomerRequest request = new CreateCustomerRequest(
                "Alex", "Taylor", "alex.t@example.com", "+1-555-0101",
                "NAT-101", "100 Main St", LocalDate.of(1990, 5, 15),
                new BigDecimal("75000.00"), EmploymentType.SALARIED, 740);

        when(customerRepository.existsByEmail("alex.t@example.com")).thenReturn(true);

        assertThrows(BusinessRuleException.class,
                () -> customerService.createCustomer(request, "admin", "127.0.0.1"));
        verify(customerRepository, never()).save(any());
    }

    @Test
    @DisplayName("Should throw ResourceNotFoundException for unknown customer ID")
    void testGetNonExistentCustomer() {
        when(customerRepository.findById(999L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> customerService.getCustomerById(999L));
    }

    @Test
    @DisplayName("Should update customer fields and KYC status")
    void testUpdateCustomerAndKyc() {
        UpdateCustomerRequest request = new UpdateCustomerRequest();
        request.setPhone("+1-555-9999");
        request.setKycStatus(KycStatus.VERIFIED);

        when(customerRepository.findById(1L)).thenReturn(Optional.of(customer));
        when(customerRepository.save(customer)).thenReturn(customer);
        when(customerMapper.toResponse(customer)).thenReturn(customerResponse);

        CustomerResponse updated = customerService.updateCustomer(1L, request, "admin", "127.0.0.1");

        assertNotNull(updated);
        assertEquals("+1-555-9999", customer.getPhone());
        assertEquals(KycStatus.VERIFIED, customer.getKycStatus());
    }

    @Test
    @DisplayName("Should return all customers mapped to DTOs")
    void testGetAllCustomers() {
        when(customerRepository.findAll()).thenReturn(List.of(customer));
        when(customerMapper.toResponse(customer)).thenReturn(customerResponse);

        List<CustomerResponse> list = customerService.getAllCustomers();

        assertEquals(1, list.size());
        assertEquals("alex.t@example.com", list.get(0).getEmail());
    }
}
