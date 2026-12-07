package com.frwss.system.config;

import org.springframework.http.HttpMethod;
import com.frwss.system.security.service.CustomUserDetailsService;
import com.frwss.system.security.demo.DemoAccessPolicy;
import com.frwss.system.security.demo.DemoAccountProvisioner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.session.SessionRegistryImpl;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.session.HttpSessionEventPublisher;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final CustomUserDetailsService userDetailsService;

    public SecurityConfig(CustomUserDetailsService userDetailsService) {
        this.userDetailsService = userDetailsService;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, Environment environment, SessionRegistry sessions) throws Exception {
        if (environment.acceptsProfiles(Profiles.of("prod"))
                && !environment.getProperty("security.enabled", Boolean.class, true)) {
            throw new IllegalStateException("Production requires security.enabled=true");
        }
        if (environment.getProperty("frwss.demo.enabled", Boolean.class, false)) {
            DemoAccountProvisioner.verifyIsolatedDatabase(environment);
        }
        return http
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/login", "/css/**", "/js/**", "/images/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/health").permitAll()
                        .requestMatchers(HttpMethod.POST, "/demo/login").permitAll()
                        .requestMatchers("/access-denied").authenticated()
                        // Match the demo identity before the existing evaluator role rules.
                        .requestMatchers(request -> DemoAccessPolicy.isDemo(SecurityContextHolder.getContext().getAuthentication()))
                        .access((authentication, context) -> new AuthorizationDecision(
                                environment.getProperty("frwss.demo.enabled", Boolean.class, false)
                                        && DemoAccessPolicy.allows(context.getRequest())))
                        .requestMatchers("/ingestion/upload", "/ingestion/preview", "/ingestion/save",
                                "/ingestion/manual/**", "/ingestion/bulk-upload", "/upload-csv")
                        .hasAnyRole("ENTRY_STAFF", "ADMIN")
                        // Actions that change money or reconciliation data: entry staff and admin only.
                        // Reading (GET) stays open to every logged-in user so auditors can still view.
                        .requestMatchers(HttpMethod.POST, "/payment/**", "/reconciliation/**", "/api/webhooks/**")
                        .hasAnyRole("ENTRY_STAFF", "ADMIN")
                        .requestMatchers("/audit/**").hasAnyRole("AUDITOR", "ADMIN")
                        .requestMatchers("/workflow/**")
                        .hasAnyRole("APPROVER", "AUDITOR", "ADMIN")
                        .requestMatchers("/admin/**").hasRole("ADMIN")
                        .anyRequest().authenticated()
                )
                .formLogin(login -> login
                        .loginPage("/login")
                        .defaultSuccessUrl("/", true)
                        .failureUrl("/login?error=true")
                        .permitAll()
                )
                .logout(logout -> logout
                        .logoutUrl("/logout")
                        .logoutSuccessUrl("/login?logout=true")
                        .invalidateHttpSession(true)
                        .deleteCookies("JSESSIONID")
                )
                .exceptionHandling(ex -> ex
                        .accessDeniedPage("/access-denied")
                )
                .sessionManagement(session -> session
                        .invalidSessionUrl("/login?expired=true")
                        .maximumSessions(1)
                        .sessionRegistry(sessions)
                )
                .userDetailsService(userDetailsService)
                .build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SessionRegistry sessionRegistry() { return new SessionRegistryImpl(); }

    @Bean
    public HttpSessionEventPublisher httpSessionEventPublisher() { return new HttpSessionEventPublisher(); }

    // Provides Spring Security's AuthenticationManager
    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration configuration)throws Exception {
        return configuration.getAuthenticationManager();
    }
}
