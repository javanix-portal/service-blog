package com.javanix.blog.identity;

import com.javanix.blog.api.model.AccountExport;
import com.javanix.blog.identity.internal.web.IdentityMapper;
import com.javanix.portal.identity.CurrentUser;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.function.BiFunction;
import org.springframework.stereotype.Component;

/** Assembles the portal account export from the contributors of every module; session data is never part of it. */
@Component
public class AccountExports {

    private final List<AccountExportContributor> contributors;
    private final IdentityMapper mapper;

    AccountExports(List<AccountExportContributor> contributors, IdentityMapper mapper) {
        this.contributors = contributors;
        this.mapper = mapper;
    }

    public AccountExport build(CurrentUser user, OffsetDateTime exportedAt) {
        UUID id = user.id();
        return new AccountExport(exportedAt, mapper.toMe(user),
                flatten(AccountExportContributor::posts, id), flatten(AccountExportContributor::likes, id));
    }

    private <T> List<T> flatten(BiFunction<AccountExportContributor, UUID, List<T>> section, UUID userId) {
        return contributors.stream().flatMap(c -> section.apply(c, userId).stream()).toList();
    }
}
