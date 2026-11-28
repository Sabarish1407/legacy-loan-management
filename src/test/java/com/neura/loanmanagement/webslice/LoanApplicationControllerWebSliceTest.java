package com.neura.loanmanagement.webslice;

import tools.jackson.databind.ObjectMapper;
import com.neura.loanmanagement.controller.LoanApplicationController;
import com.neura.loanmanagement.dto.request.LoanApplicationRequest;
import com.neura.loanmanagement.dto.request.LoanApprovalRequest;
import com.neura.loanmanagement.dto.response.LoanApplicationResponse;
import com.neura.loanmanagement.entity.enums.EmploymentType;
import com.neura.loanmanagement.entity.enums.LoanApplicationStatus;
import com.neura.loanmanagement.entity.enums.LoanType;
import com.neura.loanmanagement.security.CustomUserDetailsService;
import com.neura.loanmanagement.security.CustomerSecurityService;
import com.neura.loanmanagement.security.RestAccessDeniedHandler;
import com.neura.loanmanagement.security.RestAuthenticationEntryPoint;
import com.neura.loanmanagement.security.SecurityConfig;
import com.neura.loanmanagement.service.LoanApplicationService;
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

@WebMvcTest(LoanApplicationController.class)
@Import(SecurityConfig.class)
@DisplayName("Web Slice Tests: LoanApplicationController")
class LoanApplicationControllerWebSliceTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private LoanApplicationService loanApplicationService;

    @MockitoBean
    private CustomerSecurityService customerSecurityService;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @MockitoBean
    private RestAuthenticationEntryPoint restAuthenticationEntryPoint;

    @MockitoBean
    private RestAccessDeniedHandler restAccessDeniedHandler;

    @Test
    @WithMockUser(username = "officer", roles = "LOAN_OFFICER")
    @DisplayName("POST /api/loans/applications returns 201 Created")
    void testSubmitApplicationEndpoint() throws Exception {
        LoanApplicationRequest request = new LoanApplicationRequest(
                1L, LoanType.PERSONAL, new BigDecimal("50000.00"),
                new BigDecimal("10.00"), 12, EmploymentType.SALARIED, new BigDecimal("75000.00"));

        LoanApplicationResponse response = new LoanApplicationResponse();
        response.setId(10L);
        response.setCustomerId(1L);
        response.setStatus(LoanApplicationStatus.SUBMITTED);

        when(loanApplicationService.submitApplication(any(LoanApplicationRequest.class), anyString(), anyString()))
                .thenReturn(response);

        mockMvc.perform(post("/api/loans/applications")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id").value(10))
                .andExpect(jsonPath("$.data.status").value("SUBMITTED"));
    }

    @Test
    @WithMockUser(username = "officer", roles = "LOAN_OFFICER")
    @DisplayName("PATCH /api/loans/applications/{id}/approve returns 200 OK")
    void testApproveApplicationEndpoint() throws Exception {
        LoanApplicationResponse response = new LoanApplicationResponse();
        response.setId(10L);
        response.setStatus(LoanApplicationStatus.APPROVED);

        when(loanApplicationService.approveApplication(eq(10L), any(), anyString(), anyString()))
                .thenReturn(response);

        mockMvc.perform(patch("/api/loans/applications/10/approve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoanApprovalRequest(
                                new BigDecimal("50000.00"), 12, new BigDecimal("10.00"), "Approved"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));
    }

    @Test
    @WithMockUser(username = "officer", roles = "LOAN_OFFICER")
    @DisplayName("POST /api/loans/applications with malformed JSON returns 400 Bad Request")
    void testMalformedJsonReturns400() throws Exception {
        mockMvc.perform(post("/api/loans/applications")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ bad json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    @WithMockUser(username = "officer", roles = "LOAN_OFFICER")
    @DisplayName("POST /api/loans/applications with text/plain returns 415 Unsupported Media Type")
    void testWrongContentTypeReturns415() throws Exception {
        mockMvc.perform(post("/api/loans/applications")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content("hello"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.status").value(415));
    }
}
