FROM eclipse-temurin:25-jre-noble@sha256:e1f573688f5faf6da5726c0edc3a52bfd8b160f512532ba3aa5a37a79d5c9ffb
RUN useradd --system --no-create-home homestock
WORKDIR /app
COPY build/libs/app.jar app.jar
USER homestock
EXPOSE 8083
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
