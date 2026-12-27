FROM maven:3.9-eclipse-temurin-21@sha256:99e61abcff91a9b1333463bd8451fb18495d6eba9250ac66a338b518f8278320 AS build
WORKDIR /build
COPY pom.xml .
COPY src/main src/main
RUN --mount=type=cache,target=/root/.m2 mvn -B -ntp -Dmaven.test.skip=true package

FROM eclipse-temurin:21-jre@sha256:29a28010cbba870b62ada5c495c258393aef8476c9ba886059de4901024bbd6b
WORKDIR /app
COPY --from=build /build/target/live-*.jar live.jar
USER 10001
ENV SPRING_PROFILES_ACTIVE=render
EXPOSE 10000
# Leave room for native buffers, class metadata and threads on a 512 MB instance.
ENTRYPOINT ["java","-XX:ActiveProcessorCount=2","-XX:+UseSerialGC","-XX:MaxRAMPercentage=42","-Xss512k","-XX:+ExitOnOutOfMemoryError","-jar","live.jar"]
