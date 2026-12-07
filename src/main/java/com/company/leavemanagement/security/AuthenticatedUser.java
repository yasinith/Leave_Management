package com.company.leavemanagement.security;

import com.company.leavemanagement.entity.Role;

/** The logged-in user, rebuilt from the database on every request so role changes apply immediately. */
public record AuthenticatedUser(Long id, String email, Role role) {
}
