FROM docker.io/library/eclipse-temurin:25-jdk-noble@sha256:e1a6ad3d4280bd8c0e501c240b51c85534caf2322a2ae9156fc64ed263f3892f AS package
WORKDIR /build

# Keep the checksum-pinned Maven ZIP distribution; without unzip,
# Maven Wrapper silently selects a different TAR.GZ archive.
RUN apt-get -o APT::Update::Error-Mode=any update \
    && apt-get install -y --no-install-recommends --no-upgrade \
        unzip=6.0-28ubuntu4.1 \
    && command -v unzip >/dev/null \
    && rm -rf /var/lib/apt/lists/*

COPY pom.xml mvnw ./
COPY .mvn/wrapper/maven-wrapper.properties .mvn/wrapper/maven-wrapper.properties
COPY src/main/ src/main/

# Packaging only. First run clean verify for these exact inputs outside this
# build, including owned Testcontainers and JaCoCo; keep static analysis separate.
# The wrapper pins Maven 3.10.0 and its verified distribution SHA-256.
RUN ./mvnw --batch-mode --no-transfer-progress -DskipTests clean package \
    && cp target/springreactdemo-0.0.1-SNAPSHOT.jar /build/application.jar \
    && java -Djarmode=tools -jar /build/application.jar extract --layers --destination /build/extracted \
    && mkdir -p /build/extracted/snapshot-dependencies

FROM docker.io/library/eclipse-temurin:25-jre-noble@sha256:22979b66470fe2b26bfe2716793388ddcc131cc6965772f1d0383c8154138fdd AS runtime
WORKDIR /app

# Ubuntu Noble security tracker fixes CVE-2026-136270 in glibc
# 2.39-0ubuntu8.13. Keep the update exact, distribution-native and bounded.
RUN apt-get -o APT::Update::Error-Mode=any update \
    && apt-get install -y --no-install-recommends --only-upgrade \
        libc-bin=2.39-0ubuntu8.13 \
        libc6=2.39-0ubuntu8.13 \
        locales=2.39-0ubuntu8.13 \
    && dpkg-query -W -f='${Package}=${Version}\n' libc-bin libc6 locales

COPY --from=package /build/extracted/dependencies/ ./
COPY --from=package /build/extracted/spring-boot-loader/ ./
COPY --from=package /build/extracted/snapshot-dependencies/ ./
COPY --from=package /build/extracted/application/ ./

# Keep /app root-owned; Compose adds read-only rootfs, bounded /tmp, dropped
# capabilities, no-new-privileges and the actual 2 GiB resource limit in 1.4.
USER 10001:10001
EXPOSE 8080

# Private, DB-backed aggregate health using inherited Bash and timeout.
# Require HTTP 200 without redirects, external networking or extra packages.
# Allow 60s for JVM/DB startup; retain the existing retry policy.
HEALTHCHECK --start-period=60s --interval=15s --timeout=4s --retries=3 \
    CMD ["/usr/bin/timeout", "--kill-after=1s", "3s", "/usr/bin/bash", "--noprofile", "--norc", "-c", "exec 3<>/dev/tcp/127.0.0.1/8080 && printf 'GET /actuator/health HTTP/1.1\\r\\nHost: 127.0.0.1:8080\\r\\nConnection: close\\r\\n\\r\\n' >&3 && read -r protocol status remainder <&3 && [[ \"$protocol\" == HTTP/1.0 || \"$protocol\" == HTTP/1.1 ]] && [[ \"$status\" == 200 ]]"]

# 60% of the assumed 2 GiB is about 1229 MiB; verify cgroup sizing at runtime.
# Operators can use JVM-supported options or an explicit entrypoint override.
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=60.0", "-jar", "/app/application.jar"]
