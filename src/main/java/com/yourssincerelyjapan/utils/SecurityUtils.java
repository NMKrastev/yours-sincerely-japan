package com.yourssincerelyjapan.utils;

import com.yourssincerelyjapan.model.entity.User;
import org.springframework.security.core.userdetails.UserDetails;

import static com.yourssincerelyjapan.constant.AppConstants.ROLE_ADMIN;

public final class SecurityUtils {

    private SecurityUtils() {
    }

    /**
     * Returns true when the principal has the ADMIN role, regardless of the order of its authorities.
     */
    public static boolean isAdmin(UserDetails principal) {

        return principal != null
                && principal.getAuthorities()
                .stream()
                .anyMatch(a -> ROLE_ADMIN.equals(a.getAuthority()));
    }

    /**
     * Returns true when the principal owns the resource (same email as the owner) or is an admin.
     */
    public static boolean isOwnerOrAdmin(User owner, UserDetails principal) {

        if (principal == null) {
            return false;
        }

        if (isAdmin(principal)) {
            return true;
        }

        return owner != null
                && owner.getEmail() != null
                && owner.getEmail().equalsIgnoreCase(principal.getUsername());
    }
}
