package com.javanix.blog.identity;

import com.javanix.blog.identity.internal.persistence.UserRepository;
import com.javanix.portal.identity.NotAuthenticatedException;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
public class UserLock {
    private final UserRepository users;
    UserLock(UserRepository users) { this.users = users; }
    @Transactional(propagation = Propagation.MANDATORY)
    public void lock(UUID userId) { users.findForUpdateById(userId).orElseThrow(NotAuthenticatedException::new); }
}
