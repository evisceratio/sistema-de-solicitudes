# --- Etapa 1: Compilación ---
FROM maven:3.9-eclipse-temurin-21-alpine AS build
WORKDIR /app

# Descargar dependencias primero para aprovechar la caché de Docker
COPY pom.xml .
RUN mvn dependency:go-offline -B

# Copiar código fuente y generar el JAR ejecutable
COPY src ./src
RUN mvn clean package -DskipTests

# --- Etapa 2: Ejecución (imagen liviana) ---
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

# Ejecutar con usuario sin privilegios
RUN addgroup -S spring && adduser -S spring -G spring
USER spring:spring

COPY --from=build /app/target/*.jar app.jar

EXPOSE 8081
ENTRYPOINT ["java", "-jar", "app.jar"]