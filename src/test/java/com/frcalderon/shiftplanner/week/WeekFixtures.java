package com.frcalderon.shiftplanner.week;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;

record WeekFixtures(RestTestClient client) {

	record Assignment(String id, String employeeId) {
	}

	String store(String name) {
		var id = id(client.post().uri("/api/v1/stores").contentType(MediaType.APPLICATION_JSON)
				.body("{\"name\":\"" + name + "\"}").exchange().expectStatus().isCreated().expectBody()
				.returnResult().getResponseBodyContent());
		var days = IntStream.rangeClosed(1, 7)
				.mapToObj(d -> "{\"dayOfWeek\":%d,\"closed\":false,\"opensAt\":\"00:00\",\"closesAt\":\"23:45\"}".formatted(d))
				.collect(Collectors.joining(","));
		client.put().uri("/api/v1/stores/{id}/default-hours", id).contentType(MediaType.APPLICATION_JSON)
				.body("{\"days\":[" + days + "]}").exchange().expectStatus().isOk();
		return id;
	}

	String employee(String name) {
		return id(client.post().uri("/api/v1/employees").contentType(MediaType.APPLICATION_JSON)
				.body("{\"name\":\"" + name + "\",\"email\":\"" + name.toLowerCase() + "@example.com\","
						+ "\"defaultContractedHours\":10}")
				.exchange().expectStatus().isCreated().expectBody().returnResult().getResponseBodyContent());
	}

	Assignment assignment(String store, String name, String contractedHours, int year, int week) {
		var employee = employee(name);
		var assignment = id(client.post().uri("/api/v1/stores/" + store + "/weeks/" + year + "/" + week + "/assignments")
				.contentType(MediaType.APPLICATION_JSON)
				.body("{\"employeeId\":\"" + employee + "\",\"contractedHours\":" + contractedHours + "}")
				.exchange().expectStatus().isCreated().expectBody().returnResult().getResponseBodyContent());
		return new Assignment(assignment, employee);
	}

	String shift(Assignment assignment, int day, String start, String end) {
		return id(client.post().uri("/api/v1/shifts").contentType(MediaType.APPLICATION_JSON)
				.body("{\"assignmentId\":\"" + assignment.id() + "\",\"dayOfWeek\":" + day + ",\"startTime\":\""
						+ start + "\",\"endTime\":\"" + end + "\"}").exchange().expectStatus().isCreated()
				.expectBody().returnResult().getResponseBodyContent());
	}

	// Ana +4.00 (surplus), Bea -5.75 (deficit), Carla 0.00 (exact)
	Assignment[] threeEmployees(String store, int year, int week) {
		var ana = assignment(store, "Ana", "8", year, week);
		shift(ana, 1, "09:00", "13:00");
		shift(ana, 1, "17:00", "21:00");
		shift(ana, 2, "09:00", "13:00");
		var bea = assignment(store, "Bea", "10", year, week);
		shift(bea, 1, "09:45", "14:00");
		var carla = assignment(store, "Carla", "8", year, week);
		shift(carla, 3, "09:00", "17:00");
		return new Assignment[] { ana, bea, carla };
	}

	void close(String store, int year, int week) {
		client.post().uri("/api/v1/stores/{s}/weeks/{y}/{w}/close", store, year, week).exchange().expectStatus()
				.isCreated();
	}

	static String id(byte[] body) {
		var matcher = Pattern.compile("\"id\":\"([^\"]+)\"").matcher(new String(body));
		assertThat(matcher.find()).isTrue();
		return matcher.group(1);
	}

}
