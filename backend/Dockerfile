# ==========================================
# STAGE 1: Build the application
# ==========================================
FROM maven:3.9.6-eclipse-temurin-17 AS builder

# Set the working directory inside the container
WORKDIR /app

# Copy only the pom.xml first to cache dependencies
COPY pom.xml .
RUN mvn dependency:go-offline

# Copy the actual source code and build the .jar file
COPY src ./src
RUN mvn clean package -DskipTests

# ==========================================
# STAGE 2: Run the application
# ==========================================
FROM eclipse-temurin:17-jre-alpine

RUN addgroup -S appgroup && adduser -S appuser -G appgroup

WORKDIR /app

# Copy the compiled .jar file from the builder stage
COPY --from=builder --chown=appuser:appgroup /app/target/*.jar app.jar

USER appuser

# Expose port 8080 (Spring Boot's default)
EXPOSE 8080

# Start the application (uses JAVA_OPTS instead of JAVA_TOOL_OPTIONS to avoid JVM stderr banner)
ENTRYPOINT ["sh", "-c", "exec java ${JAVA_OPTS:--Xms128m -Xmx512m -XX:+UseContainerSupport} -jar app.jar"]