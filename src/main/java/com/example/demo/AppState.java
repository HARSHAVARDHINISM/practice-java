package com.example.demo;

import java.net.InetAddress;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Shared state: readiness flag, version, and the pod name. */
@Component
public class AppState {

    private static final Logger log = LoggerFactory.getLogger(AppState.class);

    /** Flips to true once warm-up is done, and back to false when shutting down. */
    private final AtomicBoolean ready;
    private final String version;
    /** Container hostname. In Kubernetes this is the pod name. */
    private final String hostname;
    private final long startupDelaySecs;

    @Autowired
    public AppState(@Value("${app.version}") String version,
                    @Value("${app.startup-delay-secs}") long startupDelaySecs) {
        this(false, version, readHostname(), startupDelaySecs);
    }

    /** For tests. */
    AppState(boolean ready, String version, String hostname) {
        this(ready, version, hostname, 0);
    }

    private AppState(boolean ready, String version, String hostname, long startupDelaySecs) {
        this.ready = new AtomicBoolean(ready);
        this.version = version;
        this.hostname = hostname;
        this.startupDelaySecs = startupDelaySecs;
    }

    public boolean isReady() {
        return ready.get();
    }

    public String version() {
        return version;
    }

    public String hostname() {
        return hostname;
    }

    /** Simulate warm-up work (loading config, connecting to a DB, ...) after the server starts. */
    @EventListener(ApplicationReadyEvent.class)
    public void warmUp() {
        log.info("demo-app-java v{} started; warming up for {}s (readiness = 503 until done)",
                version, startupDelaySecs);
        Thread.ofVirtual().name("warm-up").start(() -> {
            try {
                Thread.sleep(Duration.ofSeconds(startupDelaySecs));
                ready.set(true);
                log.info("ready to receive traffic");
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
    }

    /**
     * Runs first when the app is asked to stop (Ctrl+C, or SIGTERM from Kubernetes), before the web
     * server's graceful shutdown: mark not-ready so no new traffic is routed here while in-flight
     * requests finish.
     */
    @EventListener(ContextClosedEvent.class)
    public void onShutdown() {
        ready.set(false);
        log.info("shutdown signal received, draining connections");
    }

    /** Kubernetes sets each container's hostname to its pod name. */
    static String readHostname() {
        String fromEnv = System.getenv("HOSTNAME");
        if (fromEnv != null && !fromEnv.isBlank()) {
            return fromEnv;
        }
        try {
            return InetAddress.getLocalHost().getHostName();
        } catch (Exception e) {
            return "unknown";
        }
    }
}
