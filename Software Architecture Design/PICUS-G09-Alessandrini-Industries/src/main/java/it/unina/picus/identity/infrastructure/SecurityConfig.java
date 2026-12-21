package it.unina.picus.identity.infrastructure;

import it.unina.picus.identity.web.RoleBasedSuccessHandler;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.CredentialsExpiredException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.session.SessionRegistryImpl;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.security.web.session.HttpSessionEventPublisher;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    private final RoleBasedSuccessHandler roleBasedSuccessHandler;

    public SecurityConfig(RoleBasedSuccessHandler roleBasedSuccessHandler) {
        this.roleBasedSuccessHandler = roleBasedSuccessHandler;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SessionRegistry sessionRegistry() {
        return new SessionRegistryImpl();
    }

    @Bean
    public HttpSessionEventPublisher httpSessionEventPublisher() {
        return new HttpSessionEventPublisher();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/login", "/forgot-password", "/reset-password", "/css/**", "/images/**", "/h2-console/**", "/error", "/error/**", "/manifest.webmanifest", "/service-worker.js", "/offline.html").permitAll()
                // ADR-033: polled by the external monitor without logging in, otherwise it gets a 302 to /login.
                .requestMatchers("/actuator/health").permitAll()
                .requestMatchers("/banco/**").hasRole("BANCO")
                .requestMatchers("/opt/**").hasRole("OPT")
                .requestMatchers("/operatore/**").hasRole("OPERATORE")
                .requestMatchers("/comunicazioni/**").hasAnyRole("OPT", "OPERATORE")
                .requestMatchers("/richieste/**").hasRole("OPT")
                .requestMatchers("/incarichi/**").hasAnyRole("OPT", "OPERATORE")
                .requestMatchers("/calendario/**").hasAnyRole("OPT", "OPERATORE")
                // ADR-028: quarterly reports of the Operatore. /banco/rendicontazione/** is already covered by /banco/**.
                .requestMatchers("/schede", "/schede/**").hasRole("OPERATORE")
                .anyRequest().authenticated()
            )
            .exceptionHandling(ex -> ex
                .accessDeniedHandler((request, response, accessDeniedException) -> {
                    if (accessDeniedException instanceof CsrfException && request.getUserPrincipal() == null) {
                        response.sendRedirect("/login?error");
                        return;
                    }
                    response.sendError(HttpServletResponse.SC_NOT_FOUND);
                })
            )
            .formLogin(form -> form
                .loginPage("/login")
                .successHandler(roleBasedSuccessHandler)
                .failureHandler((request, response, exception) -> {
                    if (exception instanceof LockedException) {
                        response.sendRedirect("/login?locked");
                    } else if (exception instanceof CredentialsExpiredException) {
                        response.sendRedirect("/login?expired");
                    } else {
                        response.sendRedirect("/login?error");
                    }
                })
                .permitAll()
            )
            .logout(logout -> logout
                .logoutSuccessUrl("/login?logout")
                .permitAll()
            )
            .sessionManagement(session -> session
                .maximumSessions(-1)
                .sessionRegistry(sessionRegistry())
            )
            .csrf(csrf -> csrf.ignoringRequestMatchers("/h2-console/**"))
            .headers(headers -> headers.frameOptions(frame -> frame.sameOrigin()));

        return http.build();
    }
}
