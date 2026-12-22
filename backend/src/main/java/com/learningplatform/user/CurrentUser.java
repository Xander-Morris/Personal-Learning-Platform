package com.learningplatform.user;

import java.security.Principal;
import java.util.UUID;

public final class CurrentUser {
    private CurrentUser() {}

    /** LoginUserDetailsService makes the account's ID the name of the signed-in principal. */
    public static UUID id(Principal principal) {
        return UUID.fromString(principal.getName());
    }
}
