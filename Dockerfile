# syntax=docker/dockerfile:1
FROM node:24 AS console-build
WORKDIR /console
COPY dcc-console/package.json dcc-console/package-lock.json ./
RUN npm ci
COPY dcc-console/ .
RUN npm run build

FROM maven:3.9-eclipse-temurin-17 AS app-build
WORKDIR /src
COPY . .
COPY --from=console-build /console/dist/ /src/dcc-bootstrap/src/main/resources/static/
RUN ./mvnw -q -DskipTests package

FROM eclipse-temurin:17-jre
WORKDIR /app
RUN useradd -r -u 10001 dcc
COPY --from=app-build /src/dcc-bootstrap/target/dcc-bootstrap-2.0.0-SNAPSHOT.jar /app/dcc.jar
USER dcc
EXPOSE 8080
ENV JAVA_OPTS=""
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar /app/dcc.jar"]
