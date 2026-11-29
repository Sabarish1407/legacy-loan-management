package com.neura.loanmanagement.webslice;

import tools.jackson.databind.ObjectMapper;
import com.neura.loanmanagement.controller.LoanRepaymentController;
import com.neura.loanmanagement.dto.request.LoanRepaymentRequest;
import com.neura.loanmanagement.dto.response.LoanRepaymentResponse;
import com.neura.loanmanagement.dto.response.OutstandingBalanceResponse;
import com.neura.loanmanagement.entity.enums.LoanAccountStatus;
import com.neura.loanmanagement.entity.enums.PaymentMethod;
import com.neura.loanmanagement.entity.enums.RepaymentStatus;
import com.neura.loanmanagement.security.CustomerSecurityService;
import com.neura.loanmanagement.security.CustomUserDetailsService;
import com.neura.loanmanagement.security.RestAccessDeniedHandler;
import com.neura.loanmanagement.security.RestAuthenticationEntryPoint;
import com.neura.loanmanagement.security.SecurityConfig;
import com.neura.loanmanagement.service.LoanRepaymentService;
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

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(LoanRepaymentController.class)
@Import(SecurityConfig.class)
@DisplayName("Web Slice Tests: LoanRepaymentController")
class LoanRepaymentControllerWebSliceTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private LoanRepaymentService loanRepaymentService;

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
    @DisplayName("POST /api/loans/{id}/repayments returns 201 Created")
    void testProcessRepaymentEndpoint() throws Exception {
        LoanRepaymentRequest request = new LoanRepaymentRequest(
                "SLICE-KEY-1", new BigDecimal("4395.79"),
                PaymentMethod.SIMULATED_GATEWAY, "Slice payment");

        LoanRepaymentResponse response = new LoanRepaymentResponse();
        response.setRepaymentId(1L);
        response.setLoanAccountId(5L);
        response.setIdempotencyKey("SLICE-KEY-1");
        response.setStatus(RepaymentStatus.SUCCESS);

        when(loanRepaymentService.processRepayment(eq(5L), any(LoanRepaymentRequest.class), anyString(), anyString()))
                .thenReturn(response);

        mockMvc.perform(post("/api/loans/5/repayments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("SUCCESS"));
    }

    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("GET /api/loans/{id}/balance returns 200 OK")
    void testGetBalanceEndpoint() throws Exception {
        OutstandingBalanceResponse response = new OutstandingBalanceResponse();
        response.setLoanAccountId(5L);
        response.setOutstandingPrincipal(new BigDecimal("45000.00"));
        response.setStatus(LoanAccountStatus.ACTIVE);

        when(loanRepaymentService.getOutstandingBalance(5L)).thenReturn(response);

        mockMvc.perform(get("/api/loans/5/balance"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.loanAccountId").value(5))
                .andExpect(jsonPath("$.data.status").value("ACTIVE"));
    }
}
