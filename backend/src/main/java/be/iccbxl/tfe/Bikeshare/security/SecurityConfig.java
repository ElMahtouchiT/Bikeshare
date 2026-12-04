package be.iccbxl.tfe.Bikeshare.security;

import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.util.matcher.AntPathRequestMatcher;
import org.springframework.web.multipart.support.MultipartFilter;

/**
 * Sécurité : Spring Security + BCrypt,
 * trois niveaux d'accès (visiteur public, membre, administrateur).
 */
@Configuration
public class SecurityConfig {

    private final CustomUserDetailService userDetailService;
    private final LoginSuccessHandler     loginSuccessHandler;

    public SecurityConfig(CustomUserDetailService userDetailService,
                          LoginSuccessHandler loginSuccessHandler) {
        this.userDetailService  = userDetailService;
        this.loginSuccessHandler = loginSuccessHandler;
    }

    @Bean
    public BCryptPasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(); }

    @Bean
    public DaoAuthenticationProvider authenticationProvider() {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider();
        provider.setUserDetailsService(userDetailService);
        provider.setPasswordEncoder(passwordEncoder());
        return provider;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/", "/bikes", "/bikes/**", "/search", "/register",
                                 "/forgot-password", "/reset-password",
                                 "/login", "/error", "/a-propos", "/contact", "/conditions", "/mentions-legales",
                                 "/reclamation", "/faq", "/favicon.ico", "/css/**", "/js/**", "/images/**", "/uploads/**",
                                 "/ws/**", "/v3/api-docs/**", "/swagger-ui.html", "/swagger-ui/**", "/api/bikes/**",
                                 "/api/stripe/webhook").permitAll()
                .requestMatchers("/admin/**", "/api/admin/**", "/api/dashboard/**").hasAuthority("ROLE_ADMIN")
                .requestMatchers("/account/**", "/reservations",
                                 "/api/reservations/**", "/api/messages/**")
                    .hasAnyAuthority("ROLE_MEMBER", "ROLE_ADMIN")
                .anyRequest().authenticated())
            .formLogin(form -> form.loginPage("/login")
                .successHandler(loginSuccessHandler).permitAll())
            .logout(logout -> logout.logoutSuccessUrl("/").permitAll())
            .exceptionHandling(ex -> ex.authenticationEntryPoint(entreeAuthentification()))
            .authenticationProvider(authenticationProvider())
            // CSRF activé pour les formulaires navigateur (Thymeleaf injecte le token).
            // Exempté pour l'API REST stateless (/api) et le WebSocket (/ws).
            .csrf(csrf -> csrf.ignoringRequestMatchers("/api/**", "/ws/**"));
        return http.build();
    }

    /**
     * Visiteur non connecté : l'API (/api/**) répond 401 en JSON, les pages redirigent vers la connexion.
     */
    private AuthenticationEntryPoint entreeAuthentification() {
        AuthenticationEntryPoint connexion = new LoginUrlAuthenticationEntryPoint("/login");
        AuthenticationEntryPoint api = new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED);
        AntPathRequestMatcher requeteApi = new AntPathRequestMatcher("/api/**");
        return (request, response, authException) -> {
            if (requeteApi.matches(request)) {
                api.commence(request, response, authException);
            } else {
                connexion.commence(request, response, authException);
            }
        };
    }

    /**
     * Le MultipartFilter doit s'exécuter AVANT la chaîne de sécurité pour que le token
     * CSRF (champ caché _csrf) soit lisible dans les formulaires multipart (upload de photos).
     */
    @Bean
    public FilterRegistrationBean<MultipartFilter> multipartFilterRegistration() {
        FilterRegistrationBean<MultipartFilter> registration =
                new FilterRegistrationBean<>(new MultipartFilter());
        // Juste APRÈS le filtre d'encodage UTF-8 de Spring Boot (HIGHEST_PRECEDENCE) : sinon, à priorité égale,
        // le multipart est lu en ISO-8859-1 et les accents sont doublement encodés (ex. "é" -> "Ã©").
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 1);
        return registration;
    }
}
