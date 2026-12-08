# Imagen del backend para desplegar. La configuración sale de variables de entorno
# (ver src/main/resources/application.yml.example y DEPLOY.md); ningún secreto va dentro de la imagen.
FROM eclipse-temurin:21-jdk AS build
WORKDIR /src
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN chmod +x mvnw && ./mvnw -q -B dependency:go-offline
COPY src src
# la plantilla sin secretos reemplaza al application.yml local (que no se copia: .dockerignore)
RUN cp src/main/resources/application.yml.example src/main/resources/application.yml \
    && ./mvnw -q -B -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /src/target/*.jar app.jar
# imágenes subidas: montar un volumen persistente en /app/uploads (docker run -v o Railway Volume)
EXPOSE 3000
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
