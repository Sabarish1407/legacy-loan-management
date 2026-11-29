package com.neura.loanmanagement.webslice;

import tools.jackson.databind.ObjectMapper;
import com.neura.loanmanagement.controller.CustomerController;
import com.neura.loanmanagement.dto.request.CreateCustomerRequest;
import com.neura.loanmanagement.dto.response.CustomerResponse;
import com.neura.loanmanagement.entity.enums.EmploymentType;
import com.neura.loanmanagement.entity.enums.KycStatus;
import com.neura.loanmanagement.exception.ResourceNotFoundException;
import com.neura.loanmanagement.security.CustomUserDetailsService;
import com.neura.loanmanagement.security.CustomerSecurityService;
import com.neura.loanmanagement.security.RestAccessDeniedHandler;
import com.neura.loanmanagement.security.RestAuthenticationEntryPoint;
import com.neura.loanmanagement.security.SecurityConfig;
import com.neura.loanmanagement.service.CustomerService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(CustomerController.class)
@Import(SecurityConfig.class)
@DisplayName("Web Slice Tests: CustomerController")
class CustomerControllerWebSliceTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private CustomerService customerService;

    @MockitoBean
    private CustomerSecurityService customerSecurityService;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @MockitoBean
    private RestAuthenticationEntryPoint restAuthenticationEntryPoint;

    @MockitoBean
    private RestAccessDeniedHandler restAccessDeniedHandler;

    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("POST /api/customers returns 201 Created for valid payload")
    void testCreateCustomerEndpoint() throws Exception {
        CreateCustomerRequest request = new CreateCustomerRequest(
                "Alex", "Taylor", "alex.slice@example.com", "+1-555-0101",
                "NAT-SLICE-1", "100 Main St", LocalDate.of(1990, 5, 15),
                new BigDecimal("75000.00"), EmploymentType.SALARIED, 740);

        CustomerResponse response = new CustomerResponse();
        response.setId(1L);
        response.setFirstName("Alex");
        response.setLastName("Taylor");
        response.setEmail("alex.slice@example.com");
        response.setKycStatus(KycStatus.PENDING);

        when(customerService.createCustomer(any(CreateCustomerRequest.class), anyString(), anyString()))
                .thenReturn(response);

        mockMvc.perform(post("/api/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.id").value(1));
    }

    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("GET /api/customers/{id} returns 200 OK")
    void testGetCustomerByIdEndpoint() throws Exception {
        CustomerResponse response = new CustomerResponse();
        response.setId(1L);
        response.setEmail("alex.slice@example.com");

        when(customerService.getCustomerById(1L)).thenReturn(response);

        mockMvc.perform(get("/api/customers/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value("alex.slice@example.com"));
    }

    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("GET /api/customers/{id} returns 404 when not found")
    void testGetCustomerNotFound() throws Exception {
        when(customerService.getCustomerById(999L))
                .thenThrow(new ResourceNotFoundException("Customer", "id", 999L));

        mockMvc.perform(get("/api/customers/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("GET /api/customers returns 200 OK with list")
    void testListCustomersEndpoint() throws Exception {
        CustomerResponse response = new CustomerResponse();
        response.setId(1L);
        when(customerService.getAllCustomers()).thenReturn(List.of(response));

        mockMvc.perform(get("/api/customers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
    }

    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("GET /api/customers/abc returns 400 Bad Request on type mismatch")
    void testTypeMismatchReturns400() throws Exception {
        mockMvc.perform(get("/api/customers/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }
}
