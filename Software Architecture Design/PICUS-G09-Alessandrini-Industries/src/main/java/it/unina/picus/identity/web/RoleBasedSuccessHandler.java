package it.unina.picus.identity.web;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

@Component
public class RoleBasedSuccessHandler implements AuthenticationSuccessHandler {

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request,
                                        HttpServletResponse response,
                                        Authentication authentication) throws IOException, ServletException {
        for (GrantedAuthority authority : authentication.getAuthorities()) {
            String role = authority.getAuthority();
            if ("ROLE_BANCO".equals(role)) {
                response.sendRedirect("/banco");
                return;
            }
            if ("ROLE_OPT".equals(role)) {
                response.sendRedirect("/opt");
                return;
            }
            if ("ROLE_OPERATORE".equals(role)) {
                response.sendRedirect("/operatore");
                return;
            }
        }
        response.sendRedirect("/dashboard");
    }
}
