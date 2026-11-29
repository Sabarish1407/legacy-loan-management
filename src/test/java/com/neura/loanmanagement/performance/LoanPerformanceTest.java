package com.neura.loanmanagement.performance;

import tools.jackson.databind.ObjectMapper;
import com.neura.loanmanagement.LoanManagementApplication;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.http.*;
import org.springframework.test.context.ActiveProfiles;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

@Tag("performance")
@SpringBootTest(classes = LoanManagementApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@AutoConfigureTestRestTemplate
@DisplayName("Performance & Concurrency Benchmark Tests")
class LoanPerformanceTest {

    private static final Logger log = LoggerFactory.getLogger(LoanPerformanceTest.class);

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
    @DisplayName("Eligibility endpoint meets latency SLA (mean < 250ms, p95 < 500ms)")
    void testEligibilityLatencySlaBenchmark() {
        String payload = "{\"loanType\":\"PERSONAL\",\"requestedAmount\":50000.00,\"tenureMonths\":12,\"monthlyIncome\":75000.00,\"employmentType\":\"SALARIED\",\"creditScore\":750}";

        // Warm-up
        for (int i = 0; i < 5; i++) {
            restTemplate.withBasicAuth("officer", "password")
                    .postForEntity("/api/loans/eligibility", new HttpEntity<>(payload, jsonHeaders()), String.class);
        }

        List<Double> latenciesMs = new ArrayList<>();
        int iterations = 30;
        for (int i = 0; i < iterations; i++) {
            long start = System.nanoTime();
            ResponseEntity<String> resp = restTemplate.withBasicAuth("officer", "password")
                    .postForEntity("/api/loans/eligibility", new HttpEntity<>(payload, jsonHeaders()), String.class);
            double elapsedMs = (System.nanoTime() - start) / 1_000_000.0;
            assertEquals(HttpStatus.OK, resp.getStatusCode());
            latenciesMs.add(elapsedMs);
        }

        Collections.sort(latenciesMs);
        double mean = latenciesMs.stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
        double p50 = latenciesMs.get((int) (iterations * 0.50));
        double p95 = latenciesMs.get((int) (iterations * 0.95));
        double p99 = latenciesMs.get(Math.min(iterations - 1, (int) (iterations * 0.99)));

        log.info("Eligibility Latency Benchmark -> mean={}ms, p50={}ms, p95={}ms, p99={}ms",
                String.format("%.2f", mean), String.format("%.2f", p50),
                String.format("%.2f", p95), String.format("%.2f", p99));

        assertTrue(mean < 250.0, "Mean latency should be < 250ms, was: " + mean);
        assertTrue(p95 < 500.0, "p95 latency should be < 500ms, was: " + p95);
    }

    @Test
    @DisplayName("Concurrent read throughput (30 requests across 6 threads)")
    void testConcurrentReadThroughput() throws InterruptedException {
        int threads = 6;
        int requestsPerThread = 5;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch readyLatch = new CountDownLatch(threads);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(threads);
        AtomicInteger successCount = new AtomicInteger(0);

        long startTime = System.nanoTime();
        for (int t = 0; t < threads; t++) {
            executor.submit(() -> {
                readyLatch.countDown();
                try {
                    startLatch.await();
                    for (int i = 0; i < requestsPerThread; i++) {
                        ResponseEntity<String> resp = restTemplate.withBasicAuth("admin", "password")
                                .getForEntity("/api/customers/1", String.class);
                        if (resp.getStatusCode() == HttpStatus.OK) {
                            successCount.incrementAndGet();
                        }
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        readyLatch.await();
        startLatch.countDown();
        assertTrue(doneLatch.await(30, TimeUnit.SECONDS));
        executor.shutdown();

        double totalSec = (System.nanoTime() - startTime) / 1_000_000_000.0;
        double throughput = successCount.get() / Math.max(0.001, totalSec);
        log.info("Concurrent Read Throughput: {}/{} succeeded in {}s ({} req/s)",
                successCount.get(), threads * requestsPerThread,
                String.format("%.2f", totalSec), String.format("%.2f", throughput));

        assertEquals(threads * requestsPerThread, successCount.get());
        assertTrue(throughput > 5.0, "Throughput should exceed 5 req/s");
    }

    @Test
    @DisplayName("Concurrent duplicate repayment race condition allows at most one 201 and rejects duplicates")
    void testConcurrentDuplicateRepaymentIdempotency() throws Exception {
        String uid = UUID.randomUUID().toString().substring(0, 8);
        String custPayload = String.format(
                "{\"firstName\":\"Perf\",\"lastName\":\"User\",\"email\":\"perf.%s@example.com\",\"phone\":\"+1-555-6001\",\"nationalId\":\"NAT-PRF-%s\",\"address\":\"100 Perf St\",\"dateOfBirth\":\"1990-01-01\",\"monthlyIncome\":80000.00,\"employmentType\":\"SALARIED\",\"creditScore\":760}",
                uid, uid);
        long custId = objectMapper.readTree(restTemplate.withBasicAuth("admin", "password")
                .postForEntity("/api/customers", new HttpEntity<>(custPayload, jsonHeaders()), String.class)
                .getBody()).get("data").get("id").asLong();

        String appPayload = String.format(
                "{\"customerId\":%d,\"loanType\":\"PERSONAL\",\"requestedAmount\":30000.00,\"interestRate\":10.00,\"tenureMonths\":12,\"employmentType\":\"SALARIED\",\"monthlyIncome\":80000.00}",
                custId);
        long appId = objectMapper.readTree(restTemplate.withBasicAuth("officer", "password")
                .postForEntity("/api/loans/applications", new HttpEntity<>(appPayload, jsonHeaders()), String.class)
                .getBody()).get("data").get("id").asLong();

        restTemplate.withBasicAuth("officer", "password")
                .exchange("/api/loans/applications/" + appId + "/approve", HttpMethod.PATCH,
                        new HttpEntity<>("{\"reviewNotes\":\"Perf OK\"}", jsonHeaders()), String.class);

        long loanId = objectMapper.readTree(restTemplate.withBasicAuth("officer", "password")
                .postForEntity("/api/loans/" + appId + "/disburse",
                        new HttpEntity<>("{\"amount\":30000.00,\"accountNumber\":\"LN-PRF-" + uid + "\"}", jsonHeaders()), String.class)
                .getBody()).get("data").get("loanAccountId").asLong();

        int threads = 8;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch readyLatch = new CountDownLatch(threads);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(threads);
        AtomicInteger createdCount = new AtomicInteger(0);
        AtomicInteger rejectedCount = new AtomicInteger(0);

        String sameIdemPayload = "{\"idempotencyKey\":\"RACE-KEY-" + uid + "\",\"amount\":2637.48,\"paymentMethod\":\"SIMULATED_GATEWAY\"}";

        for (int i = 0; i < threads; i++) {
            executor.submit(() -> {
                readyLatch.countDown();
                try {
                    startLatch.await();
                    ResponseEntity<String> resp = restTemplate.withBasicAuth("admin", "password")
                            .postForEntity("/api/loans/" + loanId + "/repayments",
                                    new HttpEntity<>(sameIdemPayload, jsonHeaders()), String.class);
                    if (resp.getStatusCode() == HttpStatus.CREATED) {
                        createdCount.incrementAndGet();
                    } else if (resp.getStatusCode() == HttpStatus.CONFLICT) {
                        rejectedCount.incrementAndGet();
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        readyLatch.await();
        startLatch.countDown();
        assertTrue(doneLatch.await(30, TimeUnit.SECONDS));
        executor.shutdown();

        assertEquals(1, createdCount.get(), "Exactly one repayment must succeed for the same idempotency key");
        assertEquals(threads - 1, rejectedCount.get(), "All concurrent duplicates must be rejected with 409 Conflict");
    }
}
