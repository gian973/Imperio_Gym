package pe.imperiogym.security;

import org.springframework.context.annotation.*;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import pe.imperiogym.repository.MemberRepository;

@Configuration
public class SecurityConfig {

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    UserDetailsService users(MemberRepository members) {
        return email ->
            members
                .findByEmail(email.trim().toLowerCase(java.util.Locale.ROOT))
                .map(m ->
                    User.withUsername(m.email)
                        .password(m.passwordHash)
                        .roles(m.role)
                        .disabled(!m.enabled || m.deleted)
                        .build()
                )
                .orElseThrow(() -> new UsernameNotFoundException("Acceso no válido"));
    }

    @Bean
    SecurityFilterChain security(
        HttpSecurity http,
        Environment environment,
        MemberRepository members
    ) throws Exception {
        boolean local = environment.acceptsProfiles(Profiles.of("local"));
        http.authorizeHttpRequests(a -> {
            if (local) a.requestMatchers("/h2-console", "/h2-console/**").permitAll();
            a
                .requestMatchers("/webhooks/mercadopago")
                .permitAll()
                .requestMatchers("/admin/**")
                .hasRole("ADMIN")
                .requestMatchers("/coach/**")
                .hasRole("COACH")
                .requestMatchers("/clases/**", "/pagos/**")
                .hasRole("MEMBER")
                .requestMatchers("/gestion/**")
                .hasAnyRole("ADMIN", "COACH")
                .requestMatchers(
                    "/",
                    "/login",
                    "/registro",
                    "/seleccionar/**",
                    "/accesibilidad-privacidad",
                    "/css/**",
                    "/js/**",
                    "/images/**",
                    "/fonts/**",
                    "/actuator/health",
                    "/error"
                )
                .permitAll()
                .anyRequest()
                .authenticated();
        });
        http.csrf(c -> {
            c.ignoringRequestMatchers("/webhooks/mercadopago");
            if (local) c.ignoringRequestMatchers("/h2-console", "/h2-console/**");
        });
        return http
            .addFilterBefore(
                new AccountStatusFilter(members),
                org.springframework.security.web.access.intercept.AuthorizationFilter.class
            )
            .formLogin(f ->
                f
                    .loginPage("/login")
                    .usernameParameter("email")
                    .defaultSuccessUrl("/continuar", true)
                    .failureUrl("/login?error")
            )
            .logout(l -> l.logoutSuccessUrl("/?salida"))
            .headers(h -> {
                if (local) {
                    h
                        .frameOptions(f -> f.sameOrigin())
                        .contentSecurityPolicy(c ->
                            c.policyDirectives(
                                "default-src 'self'; img-src 'self' data:; style-src 'self' 'unsafe-inline'; font-src 'self'; script-src 'self' 'unsafe-inline'; object-src 'none'; base-uri 'self'; frame-ancestors 'self'; form-action 'self'"
                            )
                        );
                } else {
                    h.contentSecurityPolicy(c ->
                        c.policyDirectives(
                            "default-src 'self'; img-src 'self' data:; style-src 'self'; font-src 'self'; script-src 'self'; object-src 'none'; base-uri 'self'; frame-ancestors 'none'; form-action 'self'"
                        )
                    );
                }
            })
            .build();
    }
}
