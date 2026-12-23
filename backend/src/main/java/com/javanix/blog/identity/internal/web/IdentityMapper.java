package com.javanix.blog.identity.internal.web;

import com.javanix.blog.api.model.Me;
import com.javanix.portal.identity.CurrentUser;
import java.net.URI;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface IdentityMapper {

    Me toMe(CurrentUser user);

    default URI uri(String value) {
        return value == null ? null : URI.create(value);
    }
}
