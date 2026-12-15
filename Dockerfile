FROM maven:3.9-amazoncorretto-25 AS build
LABEL org.opencontainers.image.title="BCK-OBRIQ-MOV"
WORKDIR /build
COPY pom.xml .
COPY src ./src
RUN mvn -B -ntp -DskipTests package

FROM amazoncorretto:25-al2023-headless
LABEL org.opencontainers.image.title="BCK-OBRIQ-MOV"
WORKDIR /app
COPY --from=build /build/target/bck-obriq-mov.jar app.jar
USER 10001:10001
EXPOSE 8081
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
