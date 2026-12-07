package com.company.leavemanagement;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** End-to-end walk through the approval hierarchy using the real Spring context, security and Flyway schema. */
@SpringBootTest
@AutoConfigureMockMvc
class LeaveFlowIntegrationTest {

    private static final String PASSWORD = "Password123";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper om;

    @Test
    void fullApprovalHierarchy() throws Exception {
        LocalDate monday = LocalDate.now().with(TemporalAdjusters.next(DayOfWeek.MONDAY));
        LocalDate wednesday = monday.plusDays(2);

        // --- unauthenticated access is refused ---
        mvc.perform(get("/api/leaves/my")).andExpect(status().isUnauthorized());

        // --- accounts: GM (bootstrapped) creates HR; HR creates manager and employees ---
        String gm = login("gm@test.local", "TestPassword1");
        JsonNode hrUser = call(post("/api/employees"), gm,
                person("hr@test.local", "HR", null, "2020-01-01"), 201);
        String hr = login("hr@test.local", PASSWORD);

        call(post("/api/employees"), hr, person("hr2@test.local", "HR", null, "2020-01-01"), 403); // only GM creates HR

        JsonNode managerUser = call(post("/api/employees"), hr,
                person("manager@test.local", "MANAGER", null, "2020-01-01"), 201);
        long managerId = managerUser.get("id").asLong();
        call(post("/api/employees"), hr, person("emp1@test.local", "EMPLOYEE", managerId, "2020-01-01"), 201);
        call(post("/api/employees"), hr, person("emp2@test.local", "EMPLOYEE", null, "2020-01-01"), 201);
        call(post("/api/employees"), hr, person("emp1@test.local", "EMPLOYEE", null, "2020-01-01"), 409); // duplicate email

        String manager = login("manager@test.local", PASSWORD);
        String emp1 = login("emp1@test.local", PASSWORD);
        String emp2 = login("emp2@test.local", PASSWORD);

        // --- employee with a reporting manager -> that manager, annual leave picked first ---
        JsonNode leave1 = call(post("/api/leaves"), emp1, apply(monday, monday, false, false), 201);
        assertThat(leave1.get("status").asText()).isEqualTo("PENDING");
        assertThat(leave1.get("leaveType").asText()).isEqualTo("ANNUAL");
        assertThat(leave1.get("approverRole").asText()).isEqualTo("MANAGER");
        assertThat(leave1.get("approverId").asLong()).isEqualTo(managerId);

        // overlapping request is refused
        call(post("/api/leaves"), emp1, apply(monday, monday, false, false), 400);

        // someone who is not the approver cannot decide
        call(put("/api/leaves/" + leave1.get("id").asLong() + "/approve"), emp2, null, 403);

        JsonNode pending = call(get("/api/leaves/pending-approvals"), manager, null, 200);
        assertThat(pending.get("content")).hasSize(1);

        JsonNode approved = call(put("/api/leaves/" + leave1.get("id").asLong() + "/approve"), manager, null, 200);
        assertThat(approved.get("status").asText()).isEqualTo("APPROVED");
        assertThat(approved.get("decidedById").asLong()).isEqualTo(managerId);

        // already decided
        call(put("/api/leaves/" + leave1.get("id").asLong() + "/approve"), manager, null, 409);

        // --- employee without a reporting manager -> HR; rejection needs a reason and keeps it ---
        JsonNode leave2 = call(post("/api/leaves"), emp2, apply(monday, monday, false, false), 201);
        assertThat(leave2.get("approverRole").asText()).isEqualTo("HR");
        assertThat(leave2.get("approverId").isNull()).isTrue();

        call(put("/api/leaves/" + leave2.get("id").asLong() + "/reject"), hr, Map.of("reason", " "), 400);
        JsonNode rejected = call(put("/api/leaves/" + leave2.get("id").asLong() + "/reject"), hr,
                Map.of("reason", "Team deadline that week"), 200);
        assertThat(rejected.get("status").asText()).isEqualTo("REJECTED");
        assertThat(rejected.get("rejectionReason").asText()).isEqualTo("Team deadline that week");

        // --- reporting manager -> HR ---
        JsonNode managerLeave = call(post("/api/leaves"), manager, apply(wednesday, wednesday, false, false), 201);
        assertThat(managerLeave.get("approverRole").asText()).isEqualTo("HR");
        call(put("/api/leaves/" + managerLeave.get("id").asLong() + "/approve"), manager, null, 403); // not own request
        call(put("/api/leaves/" + managerLeave.get("id").asLong() + "/approve"), hr, null, 200);

        // --- manager is now on approved leave: employee request escalates to HR ---
        JsonNode escalated = call(post("/api/leaves"), emp1, apply(wednesday, wednesday, false, false), 201);
        assertThat(escalated.get("approverRole").asText()).isEqualTo("HR");
        assertThat(escalated.get("approverId").isNull()).isTrue();

        // --- HR manager -> General Manager ---
        JsonNode hrLeave = call(post("/api/leaves"), hr, apply(monday, monday, true, false), 201);
        assertThat(hrLeave.get("approverRole").asText()).isEqualTo("GM");
        assertThat(hrLeave.get("days").decimalValue()).isEqualByComparingTo("0.5");
        call(put("/api/leaves/" + hrLeave.get("id").asLong() + "/approve"), gm, null, 200);

        // --- General Manager -> recorded as approved, no approval needed ---
        JsonNode gmLeave = call(post("/api/leaves"), gm, apply(monday, monday, false, false), 201);
        assertThat(gmLeave.get("status").asText()).isEqualTo("APPROVED");
        assertThat(gmLeave.get("approverRole").isNull()).isTrue();

        // --- balance is computed on demand; pending and approved both count ---
        JsonNode balance = call(get("/api/balances/my?date=" + monday), emp1, null, 200);
        assertThat(balance.get("phase").asText()).isEqualTo("CALENDAR_YEAR");
        JsonNode annual = balance.get("balances").get(0);
        assertThat(annual.get("leaveType").asText()).isEqualTo("ANNUAL");
        assertThat(annual.get("used").decimalValue()).isEqualByComparingTo("2");
        assertThat(annual.get("remaining").decimalValue()).isEqualByComparingTo("12");

        // --- medical leave is refused while annual / casual leave remain ---
        call(post("/api/leaves"), emp1, apply(monday.plusDays(7), monday.plusDays(7), false, true), 400);

        // --- employee cancels own pending request; weekend-only request is refused ---
        call(put("/api/leaves/" + escalated.get("id").asLong() + "/cancel"), emp1, null, 200);
        LocalDate saturday = monday.plusDays(5);
        call(post("/api/leaves"), emp1, apply(saturday, saturday.plusDays(1), false, false), 400);

        assertThat(hrUser.get("role").asText()).isEqualTo("HR");
    }

    // ---- helpers ----

    private String login(String email, String password) throws Exception {
        JsonNode body = call(post("/api/auth/login"), null, Map.of("email", email, "password", password), 200);
        return body.get("token").asText();
    }

    private JsonNode call(MockHttpServletRequestBuilder request, String token, Object body, int expectedStatus)
            throws Exception {
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsString(body));
        }
        String json = mvc.perform(request)
                .andExpect(status().is(expectedStatus))
                .andReturn().getResponse().getContentAsString();
        return json.isBlank() ? om.nullNode() : om.readTree(json);
    }

    private static Map<String, Object> person(String email, String role, Long managerId, String joinDate) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", email.substring(0, email.indexOf('@')));
        m.put("email", email);
        m.put("password", PASSWORD);
        m.put("role", role);
        m.put("reportingManagerId", managerId);
        m.put("joinDate", joinDate);
        return m;
    }

    private static Map<String, Object> apply(LocalDate start, LocalDate end, boolean halfDay, boolean useMedical) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("startDate", start.toString());
        m.put("endDate", end.toString());
        m.put("halfDay", halfDay);
        m.put("reason", "Personal");
        m.put("useMedical", useMedical);
        return m;
    }
}
