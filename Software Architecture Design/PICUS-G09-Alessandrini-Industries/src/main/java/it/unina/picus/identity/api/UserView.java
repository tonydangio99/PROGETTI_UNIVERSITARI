package it.unina.picus.identity.api;

import java.util.UUID;

public record UserView(
        UUID id,
        String email,
        String role,
        String roleLabel
) {}
