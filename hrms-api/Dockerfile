FROM --platform=$BUILDPLATFORM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml ./
COPY src ./src
RUN mvn -B package -DskipTests

FROM eclipse-temurin:21-jre-alpine AS runtime
ENV TZ=Asia/Ho_Chi_Minh \
    JAVA_TOOL_OPTIONS=-Duser.timezone=Asia/Ho_Chi_Minh
RUN apk add --no-cache tzdata curl \
    && addgroup -S hrms && adduser -S -G hrms hrms
WORKDIR /app
COPY --from=build --chown=hrms:hrms /build/target/*.jar /app/hrms-api.jar
RUN mkdir /app/uploads && chown hrms:hrms /app/uploads
USER hrms
EXPOSE 8080

# Spring Boot's servlet context path is /api.
HEALTHCHECK --interval=20s --timeout=5s --start-period=45s --retries=3 \
    CMD curl -fsS --max-time 4 "http://127.0.0.1:${PORT:-${SERVER_PORT:-8080}}/api/actuator/health" || exit 1

ENTRYPOINT ["sh", "-c", "export SERVER_PORT=\"${PORT:-${SERVER_PORT:-8080}}\"; exec java -jar /app/hrms-api.jar"]
