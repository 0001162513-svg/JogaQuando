# Estágio de compilação: Maven 3.9 + JDK 26 oficial.
FROM maven:3.9.16-eclipse-temurin-26-noble AS build

WORKDIR /workspace

COPY pom.xml ./
COPY lib ./lib
COPY src ./src

# O Jasypt é carregado do JAR local e incluído no executável Spring Boot.
RUN mvn -B verify

# Estágio de execução: somente JRE 26, sem Maven nem código-fonte.
FROM eclipse-temurin:26-jre

WORKDIR /app
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=65.0 -XX:InitialRAMPercentage=15.0 -XX:+UseSerialGC -Dfile.encoding=UTF-8"

COPY --from=build /workspace/target/agendagamer-backend-0.0.1-SNAPSHOT.jar /app/app.jar

EXPOSE 10000
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
