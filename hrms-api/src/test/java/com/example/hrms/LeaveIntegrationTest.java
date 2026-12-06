package com.example.hrms;

import com.example.hrms.support.AbstractIntegrationTest;
import com.example.hrms.support.TestClient;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpStatus;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Leave management: ledger transactionality, overlap, refund (mirrors M6). */
class LeaveIntegrationTest extends AbstractIntegrationTest {

        static final String ADMIN_EMAIL = "test-admin@hrms.local";
        static final String ADMIN_PASSWORD = "Admin@12345";
    @Autowired
    WebApplicationContext context;

        static TestClient client;
        static String admin;
        static String annualTypeId;

        record Employee(String id, String email) {
        }

        @BeforeAll
        static void setup(ApplicationContext ctx) throws Exception {
                client = new TestClient((WebApplicationContext) ctx);
                admin = client.login(ADMIN_EMAIL, ADMIN_PASSWORD);
                var types = com.fasterxml.jackson.databind.json.JsonMapper.builder().build()
                                .readTree(client.get("/leave-types", admin).getResponse().getContentAsString())
                                .path("result");
                annualTypeId = null;
                for (var t : types) {
                    if ("ANNUAL".equals(t.path("typeCode").asText())) {
                                annualTypeId = t.path("leaveTypeId").asText();
                                break;
                    }
                }
                assertThat(annualTypeId).isNotBlank();
        }

        Employee createEmployeeWithMonFriShift() throws Exception {
                String email = "lv-" + UUID.randomUUID().toString().substring(0, 8) + "@hrms.local";
                var emp = client.post("/employees", admin, Map.of(
                                "employeeCode", "EMP-" + UUID.randomUUID().toString().substring(0, 8),
                                "fullName", "Leave Test", "email", email,
                                "password", "Password@123", "hireDate", "2026-01-01"));
                assertThat(emp.getResponse().getStatus())
                                .withFailMessage("employee create: " + emp.getResponse().getContentAsString())
                                .isEqualTo(201);
                String empId = com.fasterxml.jackson.databind.json.JsonMapper.builder().build()
                                .readTree(emp.getResponse().getContentAsString()).path("result").path("employeeId")
                                .asText();
                String suffix = UUID.randomUUID().toString().substring(0, 8);
                var shiftRes = client.post("/shifts", admin, Map.of(
                                "shiftCode", "SH-" + suffix,
                                "shiftName", "LV 0-24 " + suffix, "startTime", "00:00:00", "endTime", "23:59:00",
                                "breakMinutes", 0, "lateGraceMinutes", 600, "earlyLeaveGraceMinutes",
                                600,
                                "isOvernight", false));
                assertThat(shiftRes.getResponse().getStatus())
                                .withFailMessage("shift create: " + shiftRes.getResponse().getContentAsString())
                                .isEqualTo(201);
                String shift = com.fasterxml.jackson.databind.json.JsonMapper.builder().build()
                                .readTree(shiftRes.getResponse().getContentAsString())
                                .path("result").path("shiftId").asText();
                client.post("/shift-assignments", admin, Map.of(
                                "employeeId", empId, "shiftId", shift,
                                "effectiveFrom", "2026-01-01", "daysOfWeek", List.of(1, 2, 3, 4, 5)));
                return new Employee(empId, email);
        }

        @Test
        void submit_computesWorkingDays_skippingWeekend() throws Exception {
                Employee e = createEmployeeWithMonFriShift();
                String token = client.login(e.email(), "Password@123");

                // Mon 2026-12-07 → Sun 2026-12-13 = 5 working days per schedule
                var res = client.post("/leave-requests", token, Map.of(
                                "leaveTypeId", annualTypeId,
                                "startDate", "2026-12-07", "endDate", "2026-12-13",
                                "reason", "Family trip"));
                assertThat(res.getResponse().getContentAsString())
                .withFailMessage("submit status=" + res.getResponse().getStatus())
                .contains("\"totalDays\":5.00");
                assertThat(res.getResponse().getStatus()).isEqualTo(201);
        }

        @Test
        void approveWithoutBalance_rollsBackCompletely() throws Exception {
                Employee e = createEmployeeWithMonFriShift();
                String token = client.login(e.email(), "Password@123");

                var res = client.post("/leave-requests", token, Map.of(
                                "leaveTypeId", annualTypeId, "startDate", "2027-01-04", "endDate", "2027-01-04",
                                "reason", "test"));
                String requestId = com.fasterxml.jackson.databind.json.JsonMapper.builder().build()
                                .readTree(res.getResponse().getContentAsString()).path("result").path("requestId")
                                .asText();

                var approve = client.post("/leave-requests/" + requestId + "/decision", admin,
                                Map.of("decision", "APPROVED"));
                assertThat(approve.getResponse().getStatus())
                                .withFailMessage("approveWithoutBalance status="
                                                + approve.getResponse().getStatus() + " body="
                                                + approve.getResponse().getContentAsString())
                                .isEqualTo(HttpStatus.BAD_REQUEST.value());

                // request still PENDING (rollback worked)
                var mine = client.get("/leave-requests/my", token);
                assertThat(mine.getResponse().getContentAsString()).contains("PENDING");
        }

        @Test
        void approve_deductsBalance_withLedger_thenCancel_refunds() throws Exception {
                Employee e = createEmployeeWithMonFriShift();
                String token = client.login(e.email(), "Password@123");

                // allocate 12 days
                var alloc = client.post("/leave-balances/allocate?employeeId=" + e.id()
                                + "&leaveTypeId=" + annualTypeId + "&year=2027&days=12", admin, null);
                assertThat(alloc.getResponse().getStatus()).isEqualTo(200);

                var res = client.post("/leave-requests", token, Map.of(
                                "leaveTypeId", annualTypeId, "startDate", "2027-01-04", "endDate", "2027-01-04",
                                "reason", "test"));
                String requestId = com.fasterxml.jackson.databind.json.JsonMapper.builder().build()
                                .readTree(res.getResponse().getContentAsString()).path("result").path("requestId")
                                .asText();

                var approve = client.post("/leave-requests/" + requestId + "/decision", admin,
                                Map.of("decision", "APPROVED"));
                assertThat(approve.getResponse().getStatus()).isEqualTo(200);
                assertThat(approve.getResponse().getContentAsString()).contains("APPROVED");

                var balance = client.get("/leave-balances?year=2027", token);
                assertThat(balance.getResponse().getContentAsString()).contains("\"usedDays\":1.00");

                var cancel = client.post("/leave-requests/" + requestId + "/cancel", token, null);
                assertThat(cancel.getResponse().getContentAsString()).contains("CANCELLED");

                var ledger = client.get("/leave-balances/ledger?year=2027", token);
                String body = ledger.getResponse().getContentAsString();
                assertThat(body).contains("USAGE").contains("REFUND");

                var balance2 = client.get("/leave-balances?year=2027", token);
                assertThat(balance2.getResponse().getContentAsString()).contains("\"remainingDays\":12.00");
        }

        @Test
        void employeeCannotSelfApprove_returns403() throws Exception {
                Employee e = createEmployeeWithMonFriShift();
                String token = client.login(e.email(), "Password@123");

                var res = client.post("/leave-requests", token, Map.of(
                                "leaveTypeId", annualTypeId, "startDate", "2027-02-01", "endDate", "2027-02-01",
                                "reason", "self"));
                String requestId = com.fasterxml.jackson.databind.json.JsonMapper.builder().build()
                                .readTree(res.getResponse().getContentAsString()).path("result").path("requestId")
                                .asText();

                var self = client.post("/leave-requests/" + requestId + "/decision", token,
                                Map.of("decision", "APPROVED"));
                assertThat(self.getResponse().getStatus()).isEqualTo(HttpStatus.FORBIDDEN.value());
        }

        @Test
        void employeeCannotAllocate_returns403() throws Exception {
                Employee e = createEmployeeWithMonFriShift();
                String token = client.login(e.email(), "Password@123");
                var res = client.post("/leave-balances/allocate?employeeId=" + e.id()
                                + "&leaveTypeId=" + annualTypeId + "&year=2027&days=99", token, null);
                assertThat(res.getResponse().getStatus()).isEqualTo(HttpStatus.FORBIDDEN.value());
        }
}
