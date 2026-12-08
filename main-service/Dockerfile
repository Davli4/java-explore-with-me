FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build
COPY pom.xml .
COPY stats/pom.xml stats/
COPY stats/stats-dto/pom.xml stats/stats-dto/
COPY stats/stats-client/pom.xml stats/stats-client/
COPY stats/stats-server/pom.xml stats/stats-server/
COPY main-service/pom.xml main-service/
RUN --mount=type=cache,target=/root/.m2 mvn -B -q -pl main-service -am dependency:go-offline -DskipTests || true
COPY stats stats
COPY main-service/src main-service/src
RUN --mount=type=cache,target=/root/.m2 mvn -B -pl main-service -am package

FROM eclipse-temurin:17-jre-alpine
COPY --from=build /build/main-service/target/*.jar app.jar
ENTRYPOINT ["java", "-jar", "/app.jar"]
