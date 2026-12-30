package com.uniagent.identity;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Profile("demo")
class DemoAccounts implements ApplicationRunner {
    private final JdbcClient db;
    private final PasswordEncoder encoder;

    @Value("${demo.student-a}") private String studentA;
    @Value("${demo.student-b}") private String studentB;
    @Value("${demo.admin}") private String admin;

    DemoAccounts(JdbcClient db, PasswordEncoder encoder) {
        this.db = db;
        this.encoder = encoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        create("student-a", studentA, "学生甲", "STUDENT", "self", 45);
        create("student-b", studentB, "学生乙", "STUDENT", "self", 60);
        create("club-admin", admin, "社团管理员", "ADMIN", "club:1", null);
    }

    private void create(String name, String password, String display, String role, String scope, Integer minutes) {
        if (password.isBlank()) {
            throw new IllegalArgumentException("演示密码不能为空");
        }
        var lookup = db.sql("SELECT id FROM app_user WHERE username = ?").param(name);
        if (lookup.query(Long.class).optional().isPresent()) {
            return;
        }
        db.sql("INSERT INTO app_user(username,password_hash,display_name) VALUES (?,?,?)")
                .params(name, encoder.encode(password), display).update();
        long id = lookup.query(Long.class).single();
        db.sql("INSERT INTO user_role(user_id,role_name,resource_scope) VALUES (?,?,?)")
                .params(id, role, scope).update();
        if (minutes != null) {
            db.sql("INSERT INTO user_preference(user_id,session_minutes) VALUES (?,?)")
                    .params(id, minutes).update();
        }
    }
}
