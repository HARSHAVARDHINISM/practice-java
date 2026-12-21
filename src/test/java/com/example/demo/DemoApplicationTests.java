package com.example.demo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;

/** Starts the real app on a random port and calls it over HTTP, like curl would. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"app.startup-delay-secs=0", "app.version=it-test"})
class DemoApplicationTests {

    @Value("${local.server.port}")
    int port;

    private final HttpClient http = HttpClient.newHttpClient();

    private HttpResponse<String> get(String path) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).build();
        return http.send(req, HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void helloReturnsJson() throws Exception {
        HttpResponse<String> res = get("/hello");
        assertEquals(200, res.statusCode());
        assertEquals("{\"message\":\"Hello, World!\",\"version\":\"it-test\"}", res.body());
    }

    @Test
    void becomesReadyAfterWarmUp() throws Exception {
        // STARTUP_DELAY is 0 here, so readiness should flip to 200 almost immediately.
        int status = 0;
        for (int i = 0; i < 50 && status != 200; i++) {
            status = get("/health/ready").statusCode();
            if (status != 200) {
                Thread.sleep(100);
            }
        }
        assertEquals(200, status);
    }

    @Test
    void unknownRouteIs404() throws Exception {
        assertEquals(404, get("/nope").statusCode());
    }

    @Test
    void livenessIsAlwaysOk() throws Exception {
        HttpResponse<String> res = get("/health/live");
        assertEquals(200, res.statusCode());
        assertTrue(res.body().contains("\"alive\""));
    }
}
