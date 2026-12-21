package com.example.demo;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * demo-app-java: a tiny web service for learning CI/CD (Java version of the Rust demo-app).
 *
 * <pre>
 *   GET /hello         -> greeting + app version (so you can see each deploy change)
 *   GET /api1          -> "This is a new API 1"
 *   GET /whoami        -> which pod answered (shows load balancing across replicas)
 *   GET /health/live   -> liveness:  "is the process alive?"   (Kubernetes restarts the pod if this fails)
 *   GET /health/ready  -> readiness: "can it take traffic now?" (Kubernetes stops sending traffic if this fails)
 * </pre>
 */
@SpringBootApplication
public class DemoApplication {

    public static void main(String[] args) {
        SpringApplication.run(DemoApplication.class, args);
    }
}
