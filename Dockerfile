# syntax=docker/dockerfile:1
FROM eclipse-temurin:21-jdk-jammy AS build
WORKDIR /workspace
COPY . .
# Gradle Wrapper runs inside Linux; no local Java, Gradle or PowerShell needed.
RUN --mount=type=cache,target=/root/.gradle \
    bash ./gradlew --no-daemon \
      -Dorg.gradle.jvmargs="-Xmx768m -Dfile.encoding=UTF-8" \
      -Pkotlin.compiler.execution.strategy=in-process check bootJar

FROM eclipse-temurin:21-jre-jammy AS runtime
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/*
WORKDIR /app
USER 10001:10001
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=65 -XX:+ExitOnOutOfMemoryError"
ENTRYPOINT ["java", "-jar", "/app/app.jar"]

FROM runtime AS eureka-server
COPY --from=build /workspace/eureka-server/build/libs/eureka-server-1.0.0.jar /app/app.jar
EXPOSE 8761

FROM runtime AS hotel-service
COPY --from=build /workspace/hotel-service/build/libs/hotel-service-1.0.0.jar /app/app.jar
EXPOSE 8081

FROM runtime AS booking-service
COPY --from=build /workspace/booking-service/build/libs/booking-service-1.0.0.jar /app/app.jar
EXPOSE 8082

FROM runtime AS api-gateway
COPY --from=build /workspace/api-gateway/build/libs/api-gateway-1.0.0.jar /app/app.jar
EXPOSE 8080
