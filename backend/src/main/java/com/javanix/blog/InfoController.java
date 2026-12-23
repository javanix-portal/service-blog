package com.javanix.blog;

import com.javanix.blog.api.PlatformApi;
import com.javanix.blog.api.model.ServerInfo;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.info.BuildProperties;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** Public version and commit of the running build. */
@RestController
class InfoController implements PlatformApi {

    private final BuildProperties build;

    InfoController(ObjectProvider<BuildProperties> build) {
        this.build = build.getIfAvailable();
    }

    @Override
    public ResponseEntity<ServerInfo> getInfo() {
        var version = build == null ? "unknown" : build.getVersion();
        var commit = build == null ? null : build.get("commit");
        return ResponseEntity.ok(new ServerInfo(version, commit == null ? "unknown" : commit));
    }
}
