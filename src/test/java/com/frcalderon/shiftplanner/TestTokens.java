package com.frcalderon.shiftplanner;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.PrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpHeaders;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

// Signs Keycloak-shaped access tokens with the test key whose public half LocalJwks serves. The key is not a secret.
@TestConfiguration(proxyBeanMethods = false)
public class TestTokens {

	public static final String ISSUER = "http://localhost:8180/realms/shift-planner";
	public static final String AUDIENCE = "shift-planner-api";
	public static final String ADMIN_USERNAME = "admin";
	public static final String MANAGER_USERNAME = "manager";

	private static final String SIGNING_KEY = "security/test-jwt-signing-key.pem";

	private final PrivateKey signingKey = loadSigningKey();

	public String admin() {
		return withRoles(ADMIN_USERNAME, UUID.randomUUID().toString(), "ADMIN");
	}

	public String manager() {
		return manager(UUID.randomUUID().toString());
	}

	public String manager(String sub) {
		return withRoles(MANAGER_USERNAME, sub, "MANAGER");
	}

	public String withoutKnownRoles() {
		return withRoles("nobody", UUID.randomUUID().toString());
	}

	public String withRoles(String username, String sub, String... roles) {
		return sign(claims(username, sub, ISSUER, AUDIENCE, Duration.ofMinutes(5), roles), signingKey);
	}

	public String expired() {
		return sign(claims(ADMIN_USERNAME, UUID.randomUUID().toString(), ISSUER, AUDIENCE, Duration.ofMinutes(-10),
				"ADMIN"), signingKey);
	}

	public String wrongAudience() {
		return sign(claims(ADMIN_USERNAME, UUID.randomUUID().toString(), ISSUER, "another-api",
				Duration.ofMinutes(5), "ADMIN"), signingKey);
	}

	public String wrongIssuer() {
		return sign(claims(ADMIN_USERNAME, UUID.randomUUID().toString(), "http://evil.example/realms/shift-planner",
				AUDIENCE, Duration.ofMinutes(5), "ADMIN"), signingKey);
	}

	public String signedWithOtherKey() {
		return sign(claims(ADMIN_USERNAME, UUID.randomUUID().toString(), ISSUER, AUDIENCE, Duration.ofMinutes(5),
				"ADMIN"), generateKey().getPrivate());
	}

	public String notYetValid() {
		var claims = new JWTClaimsSet.Builder(claims(ADMIN_USERNAME, UUID.randomUUID().toString(), ISSUER, AUDIENCE,
				Duration.ofMinutes(5), "ADMIN")).notBeforeTime(Date.from(Instant.now().plusSeconds(600))).build();
		return sign(claims, signingKey);
	}

	// algorithm confusion attempt: HS256 with the public key bytes as the HMAC secret
	public String hmacSignedWithPublicKey() {
		try {
			var jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.HS256).keyID(LocalJwks.KEY_ID).build(),
					claims(ADMIN_USERNAME, UUID.randomUUID().toString(), ISSUER, AUDIENCE, Duration.ofMinutes(5),
							"ADMIN"));
			jwt.sign(new MACSigner(publicKeyBytes()));
			return jwt.serialize();
		}
		catch (JOSEException | IOException e) {
			throw new IllegalStateException(e);
		}
	}

	public Consumer<HttpHeaders> asAdmin() {
		return bearer(admin());
	}

	public Consumer<HttpHeaders> asManager() {
		return bearer(manager());
	}

	public Consumer<HttpHeaders> asManager(String sub) {
		return bearer(manager(sub));
	}

	public static Consumer<HttpHeaders> bearer(String token) {
		return headers -> headers.setBearerAuth(token);
	}

	private static JWTClaimsSet claims(String username, String sub, String issuer, String audience, Duration validity,
			String... roles) {
		Instant now = Instant.now();
		List<String> realmRoles = new ArrayList<>(List.of("default-roles-shift-planner", "offline_access"));
		realmRoles.addAll(List.of(roles));
		return new JWTClaimsSet.Builder()
				.issuer(issuer)
				.subject(sub)
				.audience(audience)
				.issueTime(Date.from(now.minusSeconds(30)))
				.expirationTime(Date.from(now.plus(validity)))
				.claim("preferred_username", username)
				.claim("azp", "shift-planner-cli")
				.claim("realm_access", Map.of("roles", realmRoles))
				.build();
	}

	private static String sign(JWTClaimsSet claims, PrivateKey key) {
		try {
			var jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(LocalJwks.KEY_ID).build(), claims);
			jwt.sign(new RSASSASigner(key));
			return jwt.serialize();
		}
		catch (JOSEException e) {
			throw new IllegalStateException(e);
		}
	}

	private static PrivateKey loadSigningKey() {
		try {
			String pem = new String(new ClassPathResource(SIGNING_KEY).getInputStream().readAllBytes());
			String base64 = pem.replaceAll("-----[A-Z ]+-----", "").replaceAll("\\s", "");
			return KeyFactory.getInstance("RSA")
					.generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(base64)));
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		catch (java.security.GeneralSecurityException e) {
			throw new IllegalStateException(e);
		}
	}

	private static byte[] publicKeyBytes() throws IOException {
		String pem = new String(new ClassPathResource("security/test-jwt-public.pem").getInputStream().readAllBytes());
		return Base64.getDecoder().decode(pem.replaceAll("-----[A-Z ]+-----", "").replaceAll("\\s", ""));
	}

	private static KeyPair generateKey() {
		try {
			var generator = KeyPairGenerator.getInstance("RSA");
			generator.initialize(2048);
			return generator.generateKeyPair();
		}
		catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

}
