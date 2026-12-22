FROM eclipse-temurin:21-jre
WORKDIR /app
COPY live-0.0.1-SNAPSHOT.jar /app/live.jar
USER 10001
ENTRYPOINT ["java","-XX:ActiveProcessorCount=2","-Xmx384m","-jar","live.jar"]
