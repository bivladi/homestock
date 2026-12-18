FROM eclipse-temurin:25-jre-noble@sha256:4d4dcd22a86e89648ddee73ca484ae307df38d26c33a7475fe0b0458d2da2c0e
RUN useradd --system --no-create-home homestock
WORKDIR /app
COPY build/libs/app.jar app.jar
USER homestock
EXPOSE 8083
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
