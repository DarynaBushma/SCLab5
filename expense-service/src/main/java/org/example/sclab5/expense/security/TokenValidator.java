package org.example.sclab5.expense.security;

import java.util.Optional;

public interface TokenValidator {

    Optional<AuthenticatedUser> validateToken(String token);
}
