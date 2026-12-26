FROM --platform=$BUILDPLATFORM eclipse-temurin:21-jre-alpine AS layers
WORKDIR /build
COPY boot/target/lessoner-boot-*.jar lessoner.jar
RUN java -Djarmode=tools -jar lessoner.jar extract --layers --destination extracted

FROM eclipse-temurin:21-jre-alpine
LABEL org.opencontainers.image.source=https://github.com/reinalx/mic-lessoner
WORKDIR /app
COPY --from=layers /build/extracted/dependencies/ ./
COPY --from=layers /build/extracted/snapshot-dependencies/ ./
COPY --from=layers /build/extracted/application/ ./
USER 10001:10001
EXPOSE 8080
HEALTHCHECK --interval=10s --timeout=3s --start-period=60s CMD wget -qO /dev/null http://127.0.0.1:8080/actuator/health
ENTRYPOINT ["java", "-jar", "lessoner.jar"]
