package com.uniagent.identity;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "demo.student-a=demo-student-a", "demo.student-b=demo-student-b", "demo.admin=demo-club-admin"
})
@ActiveProfiles({"demo", "test"})
@AutoConfigureMockMvc
class SessionTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @Autowired DemoAccounts accounts;

    @Test
    @Transactional
    void repeatedInitializationPreservesPreferences() {
        db.update("""
                UPDATE user_preference SET session_minutes = 90
                WHERE user_id = (SELECT id FROM app_user WHERE username = 'student-a')
                """);
        accounts.run(null);
        assertThat(db.queryForObject("""
                SELECT p.session_minutes FROM user_preference p JOIN app_user u ON u.id = p.user_id
                WHERE u.username = 'student-a'
                """, Integer.class)).isEqualTo(90);
    }

    private MockHttpSession login(String username) throws Exception {
        return (MockHttpSession) mvc.perform(post("/api/v1/session").with(csrf())
                        .param("username", username).param("password", "demo-" + username))
                .andExpect(status().isNoContent()).andReturn().getRequest().getSession(false);
    }

    @Test
    void anonymousAndInvalidLoginsAreRejected() throws Exception {
        mvc.perform(get("/api/v1/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/csrf")).andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty());
        mvc.perform(post("/api/v1/session")).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/session").with(csrf())
                .param("username", "student-a").param("password", "wrong"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void studentDataBelongsToAuthenticatedUser() throws Exception {
        var a = login("student-a");
        var b = login("student-b");
        mvc.perform(get("/api/v1/me").session(a)).andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("学生甲"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
        mvc.perform(get("/api/v1/me").session(b)).andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("学生乙"));
        mvc.perform(get("/api/v1/me/preferences").session(a).param("userId", "2"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.sessionMinutes").value(45));
        mvc.perform(get("/api/v1/me/preferences").session(b).param("userId", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.sessionMinutes").value(60));
        mvc.perform(get("/api/v1/admin/clubs").session(a)).andExpect(status().isForbidden());
    }

    @Test
    void restrictedAdminHasNoStudentPreferences() throws Exception {
        var admin = login("club-admin");
        mvc.perform(get("/api/v1/me").session(admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.grants.length()").value(1))
                .andExpect(jsonPath("$.grants[0].role").value("ADMIN"))
                .andExpect(jsonPath("$.grants[0].scope").value("club:1"));
        mvc.perform(get("/api/v1/me/preferences").session(admin)).andExpect(status().isForbidden());
    }

    @Test
    void logoutRequiresCsrfAndInvalidatesSession() throws Exception {
        var session = login("student-a");
        mvc.perform(delete("/api/v1/session").session(session)).andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/session").session(session).with(csrf()))
                .andExpect(status().isNoContent());
        assertThat(session.isInvalid()).isTrue();
    }
}
