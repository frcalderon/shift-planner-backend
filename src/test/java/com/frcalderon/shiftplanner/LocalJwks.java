package com.frcalderon.shiftplanner;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.io.ClassPathResource;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.RSAKey;
import com.sun.net.httpserver.HttpServer;

// Serves the public half of the test key as a JWKS and points `jwk-set-uri` at it, so ITs run the same
// decoder wiring (issuer, audience, signature, cached JWKS) as production without a Keycloak.
public class LocalJwks implements ApplicationContextInitializer<ConfigurableApplicationContext> {

	static final String KEY_ID = "test-key";

	private static final String PUBLIC_KEY = "security/test-jwt-public.pem";

	private static volatile HttpServer server;

	// An initializer, not a registrar bean: Boot picks the JwtDecoder by looking at the properties when it
	// registers the bean definitions
	@Override
	public void initialize(ConfigurableApplicationContext context) {
		TestPropertyValues.of("spring.security.oauth2.resourceserver.jwt.jwk-set-uri=http://127.0.0.1:"
				+ start().getAddress().getPort() + "/jwks.json").applyTo(context);
	}

	private static synchronized HttpServer start() {
		if (server == null) {
			try {
				byte[] body = jwks().getBytes(StandardCharsets.UTF_8);
				HttpServer created = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
				created.createContext("/jwks.json", exchange -> {
					exchange.getResponseHeaders().add("Content-Type", "application/json");
					exchange.sendResponseHeaders(200, body.length);
					exchange.getResponseBody().write(body);
					exchange.close();
				});
				created.setExecutor(runnable -> Thread.ofVirtual().start(runnable));
				created.start();
				server = created;
			}
			catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		}
		return server;
	}

	private static String jwks() {
		try {
			String pem = new String(new ClassPathResource(PUBLIC_KEY).getInputStream().readAllBytes());
			String base64 = pem.replaceAll("-----[A-Z ]+-----", "").replaceAll("\\s", "");
			var key = (RSAPublicKey) KeyFactory.getInstance("RSA")
					.generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(base64)));
			return new JWKSet(new RSAKey.Builder(key).keyID(KEY_ID).keyUse(KeyUse.SIGNATURE)
					.algorithm(JWSAlgorithm.RS256).build()).toString();
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		catch (java.security.GeneralSecurityException e) {
			throw new IllegalStateException(e);
		}
	}

}
