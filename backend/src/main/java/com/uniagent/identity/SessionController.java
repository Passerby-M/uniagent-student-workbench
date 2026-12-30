package com.uniagent.identity;

import java.security.Principal;

import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
class SessionController {
    private final IdentityService identity;

    SessionController(IdentityService identity) {
        this.identity = identity;
    }

    @GetMapping("/csrf")
    CsrfToken csrf(CsrfToken token) {
        return token;
    }

    @GetMapping("/me")
    IdentityService.Profile me(Principal principal) {
        return identity.profile(principal.getName());
    }

    @GetMapping("/me/preferences")
    IdentityService.Preferences preferences(Principal principal) {
        return identity.preferences(principal.getName());
    }
}
