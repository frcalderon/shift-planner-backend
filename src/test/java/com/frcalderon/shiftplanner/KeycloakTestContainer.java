package com.frcalderon.shiftplanner;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.MountableFile;

public class KeycloakTestContainer extends GenericContainer<KeycloakTestContainer> {

	public static final String REALM = "shift-planner";

	private static final Path PROJECT_ROOT = projectRoot();
	private static final int HTTP_PORT = 8180;
	private static final Pattern IMAGE = Pattern.compile("image:\\s*(quay\\.io/keycloak/keycloak:\\S+)");

	public KeycloakTestContainer() {
		super(imageFromCompose());
		withExposedPorts(HTTP_PORT);
		withEnv("KC_BOOTSTRAP_ADMIN_USERNAME", "admin");
		withEnv("KC_BOOTSTRAP_ADMIN_PASSWORD", "admin");
		withEnv("KC_HTTP_PORT", String.valueOf(HTTP_PORT));
		withCommand("start-dev", "--import-realm");
		withCopyFileToContainer(MountableFile.forHostPath(PROJECT_ROOT.resolve("keycloak/realm-shift-planner.json")),
				"/opt/keycloak/data/import/realm-shift-planner.json");
		withStartupTimeout(Duration.ofMinutes(3));
		waitingFor(Wait.forHttp("/realms/" + REALM).forPort(HTTP_PORT));
	}

	public String baseUrl() {
		return "http://" + getHost() + ":" + getMappedPort(HTTP_PORT);
	}

	public String issuer() {
		return "http://" + getHost() + ":" + getMappedPort(HTTP_PORT) + "/realms/" + REALM;
	}

	public String adminApi() {
		return "http://" + getHost() + ":" + getMappedPort(HTTP_PORT) + "/admin/realms/" + REALM;
	}

	private static String imageFromCompose() {
		try {
			Matcher matcher = IMAGE.matcher(Files.readString(PROJECT_ROOT.resolve("docker-compose.yml")));
			if (!matcher.find()) {
				throw new IllegalStateException("No Keycloak image found in docker-compose.yml");
			}
			return matcher.group(1);
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static Path projectRoot() {
		Path dir = Path.of("").toAbsolutePath();
		while (dir != null && !Files.exists(dir.resolve("docker-compose.yml"))) {
			dir = dir.getParent();
		}
		if (dir == null) {
			throw new IllegalStateException("docker-compose.yml not found in any parent of the working directory");
		}
		return dir;
	}

}
