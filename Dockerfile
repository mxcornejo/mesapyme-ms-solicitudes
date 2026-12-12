FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
COPY src src
RUN mvn -B -DskipTests package
FROM eclipse-temurin:21-jre
COPY --from=build /app/target/*.jar /app.jar
USER 10001
ENV SPRING_PROFILES_ACTIVE=oracle
ENTRYPOINT ["java","-Xmx192m","-jar","/app.jar"]
