FROM maven:3.9.9-eclipse-temurin-17 AS build
WORKDIR /build
COPY pom.xml ./
RUN mvn -q -DskipTests dependency:go-offline
COPY src ./src
RUN mvn -q -DskipTests package

FROM eclipse-temurin:17-jre
RUN groupadd --system --gid 10001 campus && useradd --system --uid 10001 --gid campus campus
WORKDIR /app
COPY --from=build /build/target/campus-melody.jar /app/campus-melody.jar
RUN mkdir -p /data && chown -R campus:campus /data
ENV SERVER_PORT=7100 \
    SERVER_ADDRESS=0.0.0.0 \
    CAMPUS_DATA_DIR=/data \
    CAMPUS_STUDENTS_FILE=/data/students.txt
VOLUME ["/data"]
EXPOSE 7100
USER 10001:10001
ENTRYPOINT ["java", "-jar", "/app/campus-melody.jar"]
