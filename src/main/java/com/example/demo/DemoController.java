package com.example.demo;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** All HTTP endpoints. Records are turned into JSON automatically, fields in declared order. */
@RestController
public class DemoController {

    public record Hello(String message, String version) {}

    public record Message(String message) {}

    public record WhoAmI(String pod, String version) {}

    public record Status(String status) {}

    private final AppState state;

    public DemoController(AppState state) {
        this.state = state;
    }

    @GetMapping("/hello")
    public Hello hello() {
        return new Hello("Hello, World!", state.version());
    }

    @GetMapping("/api1")
    public Message api1() {
        return new Message("This is a new API 1");
    }

    /** Says which pod handled the request. Call it in a loop to see traffic spread across replicas. */
    @GetMapping("/whoami")
    public WhoAmI whoami() {
        return new WhoAmI(state.hostname(), state.version());
    }

    /** Liveness: if the process can answer at all, it is alive. */
    @GetMapping("/health/live")
    public Status liveness() {
        return new Status("alive");
    }

    /** Readiness: only OK once warm-up has finished and we are not shutting down. */
    @GetMapping("/health/ready")
    public ResponseEntity<Status> readiness() {
        if (state.isReady()) {
            return ResponseEntity.ok(new Status("ready"));
        }
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(new Status("not ready"));
    }
}
