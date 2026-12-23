package com.javanix.blog.identity.internal.web;

import com.javanix.blog.api.PortalApi;
import com.javanix.blog.api.model.Portal;
import com.javanix.portal.identity.PortalProperties;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

@RestController
class PortalController implements PortalApi {

    private final PortalProperties portal;

    PortalController(PortalProperties portal) {
        this.portal = portal;
    }

    @Override
    public ResponseEntity<Portal> getPortal() {
        return ResponseEntity.ok(new Portal(portal.appsUrl()));
    }
}
