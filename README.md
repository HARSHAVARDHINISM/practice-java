# demo-app-java

Java (Spring Boot 4.1, Java 21) version of the Rust `demo-app` from `cicd-pipeline`. Same endpoints, same behaviour.

## Endpoints

| Method | Path            | Response |
|--------|-----------------|----------|
| GET    | `/hello`        | `{"message":"Hello, World!","version":"…"}` |
| GET    | `/api1`         | `{"message":"This is a new API 1"}` |
| GET    | `/whoami`       | `{"pod":"…","version":"…"}`: the host/pod that answered |
| GET    | `/health/live`  | `200 {"status":"alive"}` whenever the process is running |
| GET    | `/health/ready` | `503` while warming up or shutting down, `200 {"status":"ready"}` when ready |

## Configuration

| Env var              | Default              | Meaning |
|----------------------|----------------------|---------|
| `PORT`               | `3000`               | Port to listen on |
| `STARTUP_DELAY_SECS` | `5`                  | Fake warm-up time before `/health/ready` turns 200 |
| `APP_VERSION`        | version in `pom.xml` | Shown by `/hello` and `/whoami` |

## Run locally (needs Java 21+ and Maven)

```bash
mvn test                 # 10 tests: 6 unit + 4 that start the real server
mvn spring-boot:run      # starts on http://localhost:3000

curl localhost:3000/hello
curl -i localhost:3000/health/ready   # 503 for the first 5s, then 200
```

Or build a jar and run it:
```bash
mvn package
java -jar target/demo-app-java.jar
```

Press Ctrl+C to see graceful shutdown: readiness flips to not-ready, then the server finishes in-flight requests and exits.

## Docker

```bash
docker build --target test -t demo-app-java-test .               # runs the tests inside Docker
docker build --build-arg APP_VERSION=v1 -t demo-app-java:v1 .      # builds the runtime image
docker run --rm -p 3000:3000 --name demo-java demo-app-java:v1

curl localhost:3000/hello            # "version":"v1"
docker stop demo-java                # watch the graceful-shutdown logs
```

The `Dockerfile` has four stages: `base` (Maven + dependencies, cached), `test` (`mvn test`),
`builder` (`mvn package`), and `runtime` (`eclipse-temurin:21-jre` + the jar, running as non-root uid 10001).
If port 3000 is taken (e.g. by the Rust container), use `-p 3001:3000` and `curl localhost:3001/hello`.

## Kubernetes (liveness, readiness and startup probes)

`k8s/` deploys 3 pods into namespace `demo-java` on the same kind cluster as the Rust app.

| Probe | Endpoint | Timing | On failure |
|---|---|---|---|
| **startup** | `/health/live` | every 2s, up to 30 tries (60s) | restart; until it passes, liveness is paused |
| **readiness** | `/health/ready` | every 2s, 1 failure | removed from the Service (no traffic), not restarted |
| **liveness** | `/health/live` | every 10s, 3 failures, 3s timeout | container restarted |

The startup probe exists because the JVM + Spring Boot start much more slowly than the Rust binary:
it stops the liveness probe from killing a pod that is still starting.

```bash
# 1. Build and push the image to the local registry (localhost:5001, from cicd-pipeline/cluster)
docker build --build-arg APP_VERSION=v1 -t localhost:5001/demo-app-java:v1 .
docker push localhost:5001/demo-app-java:v1

# 2. Deploy
kubectl apply -f k8s/
kubectl -n demo-java get pods -w          # 0/1 (starting + 5s warm-up) -> 1/1, then Ctrl+C

# 3. Call it (the Service is internal, so forward a local port to it)
kubectl -n demo-java port-forward svc/demo-app-java 8081:80
curl localhost:8081/hello                 # in another terminal

# See load balancing across the 3 pods (port-forward sticks to one pod, so call from inside the cluster):
kubectl -n demo-java run curl --rm -it --restart=Never --image=curlimages/curl -- \
  sh -c 'for i in $(seq 9); do curl -s demo-app-java/whoami; echo; done'

# See the probes and their history
kubectl -n demo-java describe pod <pod-name>   # "Startup:", "Liveness:", "Readiness:" + Events
```

Clean up: `kubectl delete namespace demo-java`

## Project layout

```
pom.xml                                      dependencies (Spring Boot webmvc) and build
Dockerfile / .dockerignore                   container image (multi-stage)
k8s/                                         namespace, Deployment (with probes), Service
src/main/java/com/example/demo/
  DemoApplication.java                       main()
  DemoController.java                        the endpoints
  AppState.java                              readiness flag, version, pod name, warm-up + shutdown hooks
src/main/resources/application.properties    PORT / STARTUP_DELAY_SECS / APP_VERSION, graceful shutdown
src/test/java/com/example/demo/
  DemoControllerTest.java                    unit tests (no server)
  DemoApplicationTests.java                  starts the app on a random port and calls it over HTTP
```

## Rust → Java mapping

| Rust (`demo-app`) | Java (`demo-app-java`) |
|---|---|
| axum `Router` + handler functions | `@RestController` + `@GetMapping` methods |
| `serde_json::json!` | Java `record`s, turned into JSON by Spring |
| `AtomicBool` in shared `AppState` | `AtomicBoolean` in an `AppState` `@Component` |
| `tokio::spawn` warm-up task | virtual thread started on `ApplicationReadyEvent` |
| SIGTERM handler + `with_graceful_shutdown` | `ContextClosedEvent` listener + `server.shutdown=graceful` |
| `cargo test` | `mvn test` |
| `rust:1-slim-trixie` → `debian:trixie-slim` (2 MB binary) | `maven:3.9-eclipse-temurin-21` → `eclipse-temurin:21-jre` (jar + JVM) |
