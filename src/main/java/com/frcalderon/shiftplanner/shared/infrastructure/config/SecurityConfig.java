package com.frcalderon.shiftplanner.shared.infrastructure.config;

import static org.springframework.security.config.Customizer.withDefaults;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.ProblemDetailAccessDeniedHandler;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.ProblemDetailAuthenticationEntryPoint;
import com.frcalderon.shiftplanner.shared.infrastructure.security.KeycloakJwtAuthenticationConverter;

import jakarta.servlet.DispatcherType;
import tools.jackson.databind.json.JsonMapper;

@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity(proxyTargetClass = true)
@Import(CorsConfig.class)
public class SecurityConfig {

	private static final String[] API_DOCUMENTATION_PATHS = { "/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**",
			"/openapi/**" };

	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http, JsonMapper jsonMapper,
			@Value("${springdoc.swagger-ui.enabled:false}") boolean apiDocumentationPublic) {
		var entryPoint = new ProblemDetailAuthenticationEntryPoint(jsonMapper);
		var accessDeniedHandler = new ProblemDetailAccessDeniedHandler(jsonMapper);
		http
				.csrf(AbstractHttpConfigurer::disable)
				.httpBasic(AbstractHttpConfigurer::disable)
				.formLogin(AbstractHttpConfigurer::disable)
				.logout(AbstractHttpConfigurer::disable)
				.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.cors(withDefaults())
				.exceptionHandling(exceptions -> exceptions
						.authenticationEntryPoint(entryPoint)
						.accessDeniedHandler(accessDeniedHandler))
				.oauth2ResourceServer(oauth2 -> oauth2
						.authenticationEntryPoint(entryPoint)
						.accessDeniedHandler(accessDeniedHandler)
						.jwt(jwt -> jwt.jwtAuthenticationConverter(new KeycloakJwtAuthenticationConverter())))
				.authorizeHttpRequests(requests -> {
					requests.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll();
					requests.requestMatchers("/actuator/health", "/actuator/health/**").permitAll();
					if (apiDocumentationPublic) {
						requests.requestMatchers(API_DOCUMENTATION_PATHS).permitAll();
					}
					requests.anyRequest().authenticated();
				});
		return http.build();
	}

}
