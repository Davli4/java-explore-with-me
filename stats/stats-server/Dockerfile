FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build
COPY pom.xml .
COPY stats/pom.xml stats/
COPY stats/stats-dto/pom.xml stats/stats-dto/
COPY stats/stats-client/pom.xml stats/stats-client/
COPY stats/stats-server/pom.xml stats/stats-server/
COPY main-service/pom.xml main-service/
RUN --mount=type=cache,target=/root/.m2 mvn -B -q -pl stats/stats-server -am dependency:go-offline -DskipTests || true
COPY stats stats
RUN --mount=type=cache,target=/root/.m2 mvn -B -pl stats/stats-server -am package -DskipTests

FROM eclipse-temurin:17-jre-alpine
RUN apk add --no-cache curl
COPY --from=build /build/stats/stats-server/target/*.jar app.jar
ENTRYPOINT ["java", "-jar", "/app.jar"]
