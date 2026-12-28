# syntax=docker/dockerfile:1
FROM maven:3.9.9-eclipse-temurin-17 AS sources
WORKDIR /workspace
# Primero los POM: las dependencias se reutilizan mientras no cambien.
COPY pom.xml ./
COPY domain/pom.xml domain/
COPY application/pom.xml application/
COPY infrastructure/pom.xml infrastructure/
COPY bootstrap/pom.xml bootstrap/
# Sin código todavía no hay clase principal que empaquetar.
RUN mvn -B -q -DskipTests -Dspring-boot.repackage.skip=true install
COPY . .

FROM sources AS test
CMD ["mvn", "-B", "-ntp", "verify"]

FROM sources AS build
RUN mvn -B -q -DskipTests package

FROM eclipse-temurin:17-jre-alpine AS runtime
WORKDIR /app
RUN addgroup -S app && adduser -S app -G app
COPY --from=build /workspace/bootstrap/target/bootstrap-*.jar app.jar
USER app
EXPOSE 8081
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=60", "-jar", "app.jar"]
