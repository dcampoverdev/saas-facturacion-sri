# ---- Etapa 1: compilación con Maven ----
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src ./src
RUN mvn -q -B -DskipTests package

# ---- Etapa 2: imagen de ejecución ----
FROM eclipse-temurin:21-jre
WORKDIR /app
RUN useradd -r -u 1001 saas
COPY --from=build /app/target/saas-facturacion.jar app.jar
USER saas
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75 -Djava.awt.headless=true"
EXPOSE 8080
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]
