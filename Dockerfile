# Build: Maven + JDK 26.
FROM maven:3.9.16-eclipse-temurin-26-noble AS build
WORKDIR /workspace
COPY pom.xml ./
COPY lib ./lib
COPY src ./src
RUN mvn -B verify

# Runtime: only JRE 26.
FROM eclipse-temurin:26-jre
WORKDIR /app
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=65.0 -XX:InitialRAMPercentage=15.0 -XX:+UseSerialGC -Dfile.encoding=UTF-8"
COPY --from=build /workspace/target/jogaquando-0.0.1-SNAPSHOT.jar /app/app.jar
EXPOSE 10000
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
