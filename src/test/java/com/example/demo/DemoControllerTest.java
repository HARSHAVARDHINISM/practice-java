package com.example.demo;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

/** Fast unit tests: call the controller directly, no web server. Same cases as the Rust tests. */
class DemoControllerTest {

    private static DemoController controller(boolean ready) {
        return new DemoController(new AppState(ready, "test", "demo-app-abc12"));
    }

    @Test
    void helloReturnsGreetingAndVersion() {
        DemoController.Hello body = controller(true).hello();
        assertEquals("Hello, World!", body.message());
        assertEquals("test", body.version());
    }

    @Test
    void api1ReturnsItsMessage() {
        assertEquals("This is a new API 1", controller(true).api1().message());
    }

    @Test
    void whoamiReturnsPodNameAndVersion() {
        DemoController.WhoAmI body = controller(true).whoami();
        assertEquals("demo-app-abc12", body.pod());
        assertEquals("test", body.version());
    }

    @Test
    void livenessIsOkEvenBeforeReady() {
        assertEquals("alive", controller(false).liveness().status());
    }

    @Test
    void readinessIs503WhileWarmingUp() {
        ResponseEntity<DemoController.Status> res = controller(false).readiness();
        assertEquals(503, res.getStatusCode().value());
        assertEquals("not ready", res.getBody().status());
    }

    @Test
    void readinessIsOkOnceReady() {
        ResponseEntity<DemoController.Status> res = controller(true).readiness();
        assertEquals(200, res.getStatusCode().value());
        assertEquals("ready", res.getBody().status());
    }
}
