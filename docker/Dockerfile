# Многоэтапная сборка. Submodule audit-starter собирается ПЕРВЫМ этапом —
# это изолирует его в отдельном слое кэша и не зависит от изменений кода сервера.
FROM eclipse-temurin:21-jdk AS starter-builder
WORKDIR /src
# Копируем только то, что нужно для сборки submodule (для кэша):
COPY audit-starter /src/audit-starter
COPY .mvn /src/.mvn
COPY mvnw pom.xml /src/
RUN ./mvnw -q -pl audit-starter -am -DskipTests install

FROM eclipse-temurin:21-jdk AS builder
WORKDIR /src
COPY audit-starter /src/audit-starter
COPY mcp-server /src/mcp-server
COPY .mvn /src/.mvn
COPY mvnw pom.xml /src/
# Кэш зависимостей: сначала go-offline, потом сборка
RUN ./mvnw -q -B dependency:go-offline || true
COPY proto /src/proto
RUN ./mvnw -q -B -DskipTests package

FROM eclipse-temurin:21-jdk AS test
WORKDIR /src
COPY --from=builder /root/.m2 /root/.m2
COPY . /src
RUN ./mvnw -q -B test

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=builder /src/mcp-server/target/mcp-server-*.jar /app/app.jar
EXPOSE 8080
# Shell-форма: только она подставляет ${SPRING_PROFILES_ACTIVE:-demo} при старте контейнера
ENTRYPOINT ["sh","-c","exec java -jar /app/app.jar --spring.profiles.active=${SPRING_PROFILES_ACTIVE:-demo}"]
