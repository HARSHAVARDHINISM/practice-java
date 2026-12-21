# Multi-stage build (same structure as the Rust demo-app):
#   "base"    – JDK + Maven + downloaded dependencies + your source
#   "test"    – runs the unit + integration tests     (docker build --target test .)
#   "builder" – packages the runnable jar
#   "runtime" – slim JRE image that only receives the jar  (the default target)
# The final image ships without Maven, the JDK compiler or source code: smaller and safer.
# A plain `docker build .` skips the "test" stage, because "runtime" doesn't depend on it.

# ---------- base: JDK + Maven + cached dependencies ----------
FROM maven:3.9-eclipse-temurin-21 AS base
WORKDIR /app

# 1) Copy only pom.xml and download dependencies. Docker caches this layer, so they are
#    NOT downloaded again on every code change — only when pom.xml changes.
COPY pom.xml ./
RUN mvn -B -q dependency:go-offline

# 2) Now copy the real source.
COPY src ./src

# ---------- test: run the tests ----------
FROM base AS test
RUN mvn -B test

# ---------- builder: package the jar ----------
FROM base AS builder
RUN mvn -B -q -DskipTests package \
 && cp target/demo-app-java.jar /app/app.jar

# ---------- runtime: what actually ships ----------
FROM eclipse-temurin:21-jre AS runtime

# Run as an unprivileged user, never as root.
RUN useradd --system --uid 10001 --no-create-home appuser

WORKDIR /app
COPY --from=builder /app/app.jar /app/app.jar

# Pass a version at build time:  docker build --build-arg APP_VERSION=v1 .
ARG APP_VERSION=dev
ENV APP_VERSION=${APP_VERSION} \
    PORT=3000

USER 10001
EXPOSE 3000

# MaxRAMPercentage: size the Java heap from the container's memory limit.
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
