FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
COPY src ./src
RUN mvn -B package -DskipTests

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/target/cosmetic-ai-1.0.0.jar app.jar
ENV DATA_DIR=/data
EXPOSE 8080
ENTRYPOINT ["java","-jar","app.jar"]