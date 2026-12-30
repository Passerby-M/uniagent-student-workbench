package com.uniagent.identity;

import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class IdentityService implements UserDetailsService {
    record Grant(String role, String scope) {}
    record Profile(long id, String displayName, String timezone, List<Grant> grants) {}
    record Preferences(String preferredSlots, Integer sessionMinutes) {}
    private record Account(long id, String username, String displayName, String timezone) {}

    private final JdbcClient db;

    IdentityService(JdbcClient db) {
        this.db = db;
    }

    private List<Grant> grants(long userId) {
        return db.sql("SELECT role_name AS role, resource_scope AS scope FROM user_role WHERE user_id = ?")
                .param(userId).query(Grant.class).list();
    }

    @Override
    public UserDetails loadUserByUsername(String username) {
        var account = account(username);
        var roles = grants(account.id()).stream().map(Grant::role).distinct().toArray(String[]::new);
        if (roles.length == 0) {
            throw new UsernameNotFoundException("未授权");
        }
        String hash = db.sql("SELECT password_hash FROM app_user WHERE id = ?")
                .param(account.id()).query(String.class).single();
        return User.withUsername(account.username()).password(hash).roles(roles).build();
    }

    private Account account(String name) {
        return db.sql("SELECT id, username, display_name, timezone FROM app_user WHERE username = ?")
                .param(name).query(Account.class).optional()
                .orElseThrow(() -> new UsernameNotFoundException("账号不可用"));
    }

    Profile profile(String name) {
        var user = account(name);
        return new Profile(user.id(), user.displayName(), user.timezone(), grants(user.id()));
    }

    Preferences preferences(String name) {
        var user = profile(name);
        if (!user.grants().contains(new Grant("STUDENT", "self"))) {
            throw new AccessDeniedException("无本人偏好权限");
        }
        return db.sql("SELECT preferred_slots, session_minutes FROM user_preference WHERE user_id = ?")
                .param(user.id()).query(Preferences.class).optional().orElse(new Preferences(null, null));
    }
}
