package com.example.hrms;

import com.example.hrms.support.AbstractIntegrationTest;
import com.example.hrms.support.TestClient;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationContext;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static org.assertj.core.api.Assertions.assertThat;

class NfcIdentityIntegrationTest extends AbstractIntegrationTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String ENDPOINT = "/me/identity/nfc";
    private static final String PASSWORD = "Password@123";
    private static final String DOB = "1996-04-18";
    private static TestClient client;
    private static String admin;

    @BeforeAll
    static void setup(ApplicationContext context) throws Exception {
        client = new TestClient((WebApplicationContext) context);
        admin = client.login("test-admin@hrms.local", "Admin@12345");
        assertThat(admin).isNotBlank();
    }

    @Test
    void firstScanAndRetryExposeIdentityInAllProfiles() throws Exception {
        String number = number();
        var employee = employee(Map.of("fullName", "DANG   thi ThuY", "address", "Địa chỉ liên hệ"));
        var scan = scan(number);
        scan.put("chipDocumentHash", "a".repeat(64));

        var first = result(client.post(ENDPOINT, employee.token(), scan).getResponse(), 200);
        assertIdentity(first, number);
        assertThat(first.path("fullName").asText()).isEqualTo("Đặng Thị Thủy");
        assertThat(first.path("gender").asText()).isEqualTo("Nữ");
        assertThat(first.path("address").asText()).isEqualTo("Địa chỉ liên hệ");
        assertThat(first.has("chipDocumentHash")).isFalse();

        var replay = new HashMap<>(scan);
        replay.remove("permanentAddress");
        var second = result(client.post(ENDPOINT, employee.token(), replay).getResponse(), 200);
        assertThat(second).isEqualTo(first);

        assertIdentity(result(client.get("/auth/me", employee.token()).getResponse(), 200), number);
        assertIdentity(result(client.get("/employees/" + employee.id(), admin).getResponse(), 200), number);
        assertIdentity(result(client.get("/employees?keyword=" + employee.code(), admin).getResponse(), 200)
                .path("content").get(0), number);
        assertIdentity(result(client.get("/mobile/bootstrap", employee.token()).getResponse(), 200)
                .path("employee"), number);
    }

    @Test
    void rejectsExpiredCardAndEachKindOfProfileMismatch() throws Exception {
        String number = number();
        var employee = employee(Map.of("cccdNumber", number, "dateOfBirth", DOB));
        var expired = scan(number);
        expired.put("cccdExpiryDate", LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).minusDays(1).toString());
        expectError(client.post(ENDPOINT, employee.token(), expired).getResponse(), 400, 1092);
        expectError(client.post(ENDPOINT, employee.token(), scan(number())).getResponse(), 409, 1093);

        var wrongDob = scan(number);
        wrongDob.put("dateOfBirth", "1995-04-18");
        expectError(client.post(ENDPOINT, employee.token(), wrongDob).getResponse(), 409, 1093);

        var wrongName = scan(number);
        wrongName.put("fullName", "Người Khác");
        expectError(client.post(ENDPOINT, employee.token(), wrongName).getResponse(), 409, 1093);
        assertThat(result(client.get("/auth/me", employee.token()).getResponse(), 200)
                .path("identityVerified").asBoolean()).isFalse();
        assertThat(client.post(ENDPOINT, null, scan(number)).getResponse().getStatus()).isEqualTo(401);
    }

    @Test
    void validatesAndRejectsDuplicateCccdInHrAndNfcFlows() throws Exception {
        String number = number();
        employee(Map.of("cccdNumber", " " + number + " "));
        var employee = employee(Map.of());
        String hrPath = "/employees/" + employee.id();
        for (String invalid : new String[] {"12345", "A12345678901"}) {
            var create = newEmployee();
            create.put("cccdNumber", invalid);
            expectError(client.post("/employees", admin, create).getResponse(), 400, 1090);
            expectError(client.put(hrPath, admin, Map.of("cccdNumber", invalid)).getResponse(), 400, 1090);
            expectError(client.post(ENDPOINT, employee.token(), scan(invalid)).getResponse(), 400, 1090);
        }
        var duplicate = newEmployee();
        duplicate.put("cccdNumber", number);
        expectError(client.post("/employees", admin, duplicate).getResponse(), 409, 1091);
        expectError(client.put(hrPath, admin, Map.of("cccdNumber", number)).getResponse(), 409, 1091);
        expectError(client.post(ENDPOINT, employee.token(), scan(number)).getResponse(), 409, 1091);
    }

    @Test
    void hrChangesInvalidateVerificationAndBlankCccdDoesNotEraseExistingNumber() throws Exception {
        String number = number();
        var employee = employee(Map.of());
        var verified = result(client.post(ENDPOINT, employee.token(), scan(number)).getResponse(), 200);
        assertThat(verified.path("address").asText()).isEqualTo("Quận 1, TP Hồ Chí Minh");

        String path = "/employees/" + employee.id();
        var contactOnly = result(client.put(path, admin, Map.of("phone", "0900000000", "cccdNumber", " "))
                .getResponse(), 200);
        assertIdentity(contactOnly, number);
        assertThat(contactOnly.path("identityVerifiedAt").asText()).isEqualTo(verified.path("identityVerifiedAt").asText());

        var changed = result(client.put(path, admin, Map.of("dateOfBirth", "1996-04-19")).getResponse(), 200);
        assertThat(changed.path("identityVerified").asBoolean()).isFalse();
        assertThat(changed.path("identityVerifiedAt").isNull()).isTrue();
        assertThat(changed.path("identityVerificationMethod").isNull()).isTrue();
    }

    private static Map<String, Object> scan(String number) {
        return new HashMap<>(Map.of("cccdNumber", number, "fullName", "Đặng Thị Thủy", "dateOfBirth", DOB,
                "gender", "F", "cccdExpiryDate", "2099-04-18", "nationality", "Việt Nam",
                "placeOfOrigin", "Hà Nội", "permanentAddress", "Quận 1, TP Hồ Chí Minh", "cccdIssueDate", "2024-04-18"));
    }

    private static void assertIdentity(JsonNode profile, String number) {
        assertThat(profile.path("cccdNumber").asText()).isEqualTo(number);
        assertThat(profile.path("identityVerified").asBoolean()).isTrue();
        assertThat(profile.path("identityVerifiedAt").asText()).isNotBlank();
        assertThat(profile.path("identityVerificationMethod").asText()).isEqualTo("NFC_CCCD");
        assertThat(profile.path("nationality").asText()).isEqualTo("Việt Nam");
        assertThat(profile.path("placeOfOrigin").asText()).isEqualTo("Hà Nội");
        assertThat(profile.path("permanentAddress").asText()).isEqualTo("Quận 1, TP Hồ Chí Minh");
        assertThat(profile.path("cccdIssueDate").asText()).isEqualTo("2024-04-18");
        assertThat(profile.path("cccdExpiryDate").asText()).isEqualTo("2099-04-18");
    }

    private static TestEmployee employee(Map<String, Object> fields) throws Exception {
        var payload = newEmployee();
        payload.putAll(fields);
        var created = result(client.post("/employees", admin, payload).getResponse(), 201);
        var token = client.login(payload.get("email").toString(), PASSWORD);
        assertThat(token).isNotBlank();
        return new TestEmployee(created.path("employeeId").asText(), created.path("employeeCode").asText(), token);
    }

    private static Map<String, Object> newEmployee() {
        String key = UUID.randomUUID().toString();
        return new HashMap<>(Map.of("employeeCode", "ID-" + key.substring(0, 12), "fullName", "Đặng Thị Thủy",
                "email", key + "@hrms.local", "password", PASSWORD, "hireDate", "2026-01-01"));
    }

    private static String number() {
        return String.format(Locale.ROOT, "%012d", ThreadLocalRandom.current().nextLong(1_000_000_000_000L));
    }

    private static JsonNode result(MockHttpServletResponse response, int status) throws Exception {
        assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(status);
        var json = JSON.readTree(response.getContentAsByteArray());
        assertThat(json.path("code").asInt()).isEqualTo(1000);
        return json.path("result");
    }

    private static void expectError(MockHttpServletResponse response, int status, int code) throws Exception {
        assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(status);
        assertThat(JSON.readTree(response.getContentAsByteArray()).path("code").asInt()).isEqualTo(code);
    }

    private record TestEmployee(String id, String code, String token) {
    }
}
