package com.frcalderon.shiftplanner.store.infrastructure.config;

import java.net.http.HttpClient;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.oauth2.client.AuthorizedClientServiceOAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientProviderBuilder;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.endpoint.RestClientClientCredentialsTokenResponseClient;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.client.OAuth2ClientHttpRequestInterceptor;
import org.springframework.security.oauth2.client.http.OAuth2ErrorResponseErrorHandler;
import org.springframework.security.oauth2.core.http.converter.OAuth2AccessTokenResponseHttpMessageConverter;
import org.springframework.web.client.RestClient;

import com.frcalderon.shiftplanner.store.domain.repository.ManagerDirectory;
import com.frcalderon.shiftplanner.store.infrastructure.adapter.out.keycloak.KeycloakAdminProperties;
import com.frcalderon.shiftplanner.store.infrastructure.adapter.out.keycloak.KeycloakManagerDirectory;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(KeycloakAdminProperties.class)
class KeycloakAdminConfig {

	@Bean
	ManagerDirectory managerDirectory(KeycloakAdminProperties properties, ClientRegistrationRepository registrations,
			OAuth2AuthorizedClientService authorizedClients) {
		var requestFactory = new JdkClientHttpRequestFactory(
				HttpClient.newBuilder().connectTimeout(properties.connectTimeout()).build());
		requestFactory.setReadTimeout(properties.readTimeout());

		var tokenClient = new RestClientClientCredentialsTokenResponseClient();
		tokenClient.setRestClient(RestClient.builder().requestFactory(requestFactory)
				.configureMessageConverters(converters -> converters.addCustomConverter(
						new OAuth2AccessTokenResponseHttpMessageConverter()))
				.defaultStatusHandler(new OAuth2ErrorResponseErrorHandler()).build());
		var manager = new AuthorizedClientServiceOAuth2AuthorizedClientManager(registrations, authorizedClients);
		manager.setAuthorizedClientProvider(OAuth2AuthorizedClientProviderBuilder.builder()
				.clientCredentials(credentials -> credentials.accessTokenResponseClient(tokenClient)).build());

		// one token for the service account, not one per calling user
		var servicePrincipal = new AnonymousAuthenticationToken(properties.clientRegistrationId(),
				properties.clientRegistrationId(), AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS"));
		var interceptor = new OAuth2ClientHttpRequestInterceptor(manager);
		interceptor.setClientRegistrationIdResolver(request -> properties.clientRegistrationId());
		interceptor.setPrincipalResolver(request -> servicePrincipal);

		var client = RestClient.builder().baseUrl(properties.baseUrl()).requestFactory(requestFactory)
				.requestInterceptor(interceptor).build();
		return new KeycloakManagerDirectory(client, properties.realm(), properties.pageSize());
	}

}
