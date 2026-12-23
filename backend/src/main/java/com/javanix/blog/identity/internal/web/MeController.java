package com.javanix.blog.identity.internal.web;

import com.javanix.blog.api.MeApi;
import com.javanix.blog.api.model.AccountExport;
import com.javanix.blog.api.model.Me;
import com.javanix.blog.identity.AccountExports;
import com.javanix.portal.identity.AccountEndpoints;
import com.javanix.portal.identity.CurrentUserProvider;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

@RestController
class MeController implements MeApi {

    private final CurrentUserProvider currentUser;
    private final AccountEndpoints endpoints;
    private final IdentityMapper mapper;
    private final AccountExports exports;
    private final HttpSession session;

    MeController(CurrentUserProvider currentUser, AccountEndpoints endpoints, IdentityMapper mapper,
            AccountExports exports, HttpSession session) {
        this.currentUser = currentUser;
        this.endpoints = endpoints;
        this.mapper = mapper;
        this.exports = exports;
        this.session = session;
    }

    @Override
    public ResponseEntity<Me> getMe() {
        return ResponseEntity.ok(mapper.toMe(currentUser.current()));
    }

    @Override
    // the CSRF header is declared in the API contract; the shared security filter chain verifies it
    public ResponseEntity<Void> deleteMe(String xXSRFTOKEN) {
        endpoints.deleteMe(session);
        return ResponseEntity.noContent().build();
    }

    @Override
    public ResponseEntity<AccountExport> exportMe() {
        return endpoints.export("blog", exports::build);
    }
}
