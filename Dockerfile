# syntax=docker/dockerfile:1
FROM eclipse-temurin:17-jdk AS build
WORKDIR /src
COPY . .
RUN ./mvnw -q -DskipTests package

FROM eclipse-temurin:17-jre
WORKDIR /app
RUN useradd -r -u 10001 dcc
COPY --from=build /src/dcc-bootstrap/target/dcc-bootstrap-2.0.0-SNAPSHOT.jar /app/dcc.jar
USER dcc
EXPOSE 8080
ENV JAVA_OPTS=""
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar /app/dcc.jar"]
