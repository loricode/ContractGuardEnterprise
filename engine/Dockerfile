# syntax=docker/dockerfile:1
FROM maven:3.9.9-eclipse-temurin-17 AS sources
WORKDIR /workspace
# Primero los POM: las dependencias se reutilizan mientras no cambien.
COPY pom.xml ./
COPY domain/pom.xml domain/
COPY application/pom.xml application/
COPY infrastructure/pom.xml infrastructure/
COPY bootstrap/pom.xml bootstrap/
# Surefire descarga parte de lo que necesita al ejecutar la primera prueba: por eso hay una provisional.
# Sin código todavía no hay clase principal que empaquetar.
# La caché conserva lo descargado aunque cambie un POM o se corte la red.
RUN --mount=type=cache,target=/m2-cache mkdir -p domain/src/test/java \
    && echo 'class PreloadTest { @org.junit.jupiter.api.Test void preload() { } }' > domain/src/test/java/PreloadTest.java \
    && mvn -B -ntp -Dmaven.repo.local=/m2-cache -Dspring-boot.repackage.skip=true install \
    && mkdir -p /root/.m2 && cp -r /m2-cache /root/.m2/repository \
    && rm -r domain/src domain/target
COPY . .

FROM sources AS test
# Sin red (-o): todo lo necesario está ya en la imagen.
CMD ["mvn", "-B", "-o", "verify"]

FROM sources AS build
RUN mvn -B -q -DskipTests package

FROM eclipse-temurin:17-jre-alpine AS runtime
WORKDIR /app
RUN addgroup -S app && adduser -S app -G app
COPY --from=build /workspace/bootstrap/target/bootstrap-*.jar app.jar
USER app
EXPOSE 8081
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=60", "-jar", "app.jar"]
