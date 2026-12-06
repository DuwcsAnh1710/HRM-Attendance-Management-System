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

/** Shift management: CRUD, overnight rules, assignment overlap (mirrors M3). */
class ShiftIntegrationTest extends AbstractIntegrationTest {

        static final String ADMIN_EMAIL = "test-admin@hrms.local";
        static final String ADMIN_PASSWORD = "Admin@12345";
        @Autowired
        WebApplicationContext context;

        static TestClient client;
        static String admin;

        @BeforeAll
        static void setup(ApplicationContext ctx) throws Exception {
                client = new TestClient((WebApplicationContext) ctx);
                admin = client.login(ADMIN_EMAIL, ADMIN_PASSWORD);
        }

        String createShift(String code, String start, String end, boolean overnight, int breakMin) throws Exception {
                var res = client.post("/shifts", admin, Map.of(
                                "shiftCode", code, "shiftName", "Name " + UUID.randomUUID().toString().substring(0, 8),
                                "startTime", start, "endTime", end,
                                "breakMinutes", breakMin, "lateGraceMinutes", 0, "earlyLeaveGraceMinutes", 0,
                                "isOvernight", overnight));
                String body = res.getResponse().getContentAsString();
                return com.fasterxml.jackson.databind.json.JsonMapper.builder().build()
                                .readTree(body).path("result").path("shiftId").asText(null);
        }

        @Test
        void createShift_ok_andDuplicateCodeRejected() throws Exception {
                String code = "SH-" + UUID.randomUUID().toString().substring(0, 8);
                String id = createShift(code, "08:00:00", "17:00:00", false, 60);
                assertThat(id).isNotBlank();

                var dup = client.post("/shifts", admin, Map.of(
                                "shiftCode", code, "shiftName", "Dup",
                                "startTime", "08:00:00", "endTime", "17:00:00",
                                "breakMinutes", 60, "lateGraceMinutes", 0, "earlyLeaveGraceMinutes", 0,
                                "isOvernight", false));
                assertThat(dup.getResponse().getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
        }

        @Test
        void overnightWithoutFlag_rejected() throws Exception {
                var res = client.post("/shifts", admin, Map.of(
                                "shiftCode", "SH-" + UUID.randomUUID().toString().substring(0, 8),
                                "shiftName", "Bad night", "startTime", "22:00:00", "endTime", "06:00:00",
                                "breakMinutes", 30, "lateGraceMinutes", 0, "earlyLeaveGraceMinutes", 0,
                                "isOvernight", false));
                assertThat(res.getResponse().getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
        }

        @Test
        void breakLongerThanDuration_rejected() throws Exception {
                var res = client.post("/shifts", admin, Map.of(
                                "shiftCode", "SH-" + UUID.randomUUID().toString().substring(0, 8),
                                "shiftName", "Bad break", "startTime", "08:00:00", "endTime", "09:00:00",
                                "breakMinutes", 60, "lateGraceMinutes", 0, "earlyLeaveGraceMinutes", 0,
                                "isOvernight", false));
                assertThat(res.getResponse().getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
        }

        @Test
        void assignmentOverlap_rejected() throws Exception {
                // employee
                var emp = client.post("/employees", admin, Map.of(
                                "employeeCode", "EMP-" + UUID.randomUUID().toString().substring(0, 8),
                                "fullName", "Shift Test", "email",
                                "sh-" + UUID.randomUUID().toString().substring(0, 8) + "@hrms.local",
                                "password", "Password@123", "hireDate", "2026-01-01"));
                String empId = com.fasterxml.jackson.databind.json.JsonMapper.builder().build()
                                .readTree(emp.getResponse().getContentAsString()).path("result").path("employeeId")
                                .asText();

                String dayShift = createShift("SH-" + UUID.randomUUID().toString().substring(0, 8),
                                "08:00:00", "17:00:00", false, 60);
                String nightShift = createShift("SHN-" + UUID.randomUUID().toString().substring(0, 8),
                                "22:00:00", "06:00:00", true, 30);

                var asg = client.post("/shift-assignments", admin, Map.of(
                                "employeeId", empId, "shiftId", dayShift,
                                "effectiveFrom", "2027-01-01",
                                "daysOfWeek", List.of(1, 2, 3, 4, 5)));
                assertThat(asg.getResponse().getStatus()).isEqualTo(201);

                var overlap = client.post("/shift-assignments", admin, Map.of(
                                "employeeId", empId, "shiftId", nightShift,
                                "effectiveFrom", "2027-01-05", "effectiveTo", "2027-01-31",
                                "daysOfWeek", List.of(6, 7)));
                assertThat(overlap.getResponse().getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());

                // invalid day_of_week
                var badDay = client.post("/shift-assignments", admin, Map.of(
                                "employeeId", empId, "shiftId", nightShift,
                                "effectiveFrom", "2027-02-01",
                                "daysOfWeek", List.of(8)));
                assertThat(badDay.getResponse().getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
        }

        @Test
        void employeeCannotCreateShift_returns403() throws Exception {
                String email = "pm-" + UUID.randomUUID().toString().substring(0, 8) + "@hrms.local";
                client.post("/employees", admin, Map.of(
                                "employeeCode", "EMP-" + UUID.randomUUID().toString().substring(0, 8),
                                "fullName", "Perm Test", "email", email,
                                "password", "Password@123", "hireDate", "2026-01-01"));
                String empToken = client.login(email, "Password@123");
                assertThat(empToken).isNotNull();

                var res = client.post("/shifts", empToken, Map.of(
                                "shiftCode", "SH-" + UUID.randomUUID().toString().substring(0, 8),
                                "shiftName", "Hack", "startTime", "08:00:00", "endTime", "09:00:00",
                                "breakMinutes", 0, "lateGraceMinutes", 0, "earlyLeaveGraceMinutes", 0,
                                "isOvernight", false));
                assertThat(res.getResponse().getStatus()).isEqualTo(HttpStatus.FORBIDDEN.value());
        }
}
