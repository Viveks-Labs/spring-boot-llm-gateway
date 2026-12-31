FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src src
RUN mvn -B -q package -DskipTests

FROM eclipse-temurin:21-jre
WORKDIR /app
RUN useradd --system --no-create-home app
COPY --from=build /build/target/llm-gateway.jar app.jar
USER app
# The container must listen on all interfaces. The gateway has no login, so publish its port only to
# this computer: docker run -p 127.0.0.1:8080:8080
ENV SERVER_ADDRESS=0.0.0.0
# Inside a container, 127.0.0.1 is the container itself. This name reaches Ollama on the computer.
ENV GATEWAY_OLLAMA_BASEURL=http://host.docker.internal:11434
# The app user can't write to the folder, so keep the database in memory.
ENV SPRING_DATASOURCE_URL="jdbc:h2:mem:gateway;DB_CLOSE_DELAY=-1"
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
