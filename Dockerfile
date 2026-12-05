# Этап 1: Сборка приложения
FROM maven:3.9.9-eclipse-temurin-17 AS build
WORKDIR /app

# Копируем корневой pom и pom-файлы модулей для кэширования зависимостей
COPY pom.xml .
COPY antifraud-gateway/pom.xml antifraud-gateway/
COPY antifraud-processor-service/pom.xml antifraud-processor-service/
COPY antifraud-transaction-service/pom.xml antifraud-transaction-service/

# Загружаем зависимости (кэшируется Docker-слоем)
RUN mvn dependency:go-offline -pl antifraud-gateway -B

# Копируем исходный код только нужного модуля и собираем JAR
COPY antifraud-gateway/src antifraud-gateway/src
RUN mvn clean package -pl antifraud-gateway -DskipTests -B

# Этап 2: Легкий образ для запуска
FROM eclipse-temurin:17-jre-jammy
WORKDIR /app

# Устанавливаем curl для healthcheck
RUN apt-get update && apt-get install -y --no-install-recommends curl && rm -rf /var/lib/apt/lists/*

# Копируем собранный JAR из первого этапа
COPY --from=build /app/antifraud-gateway/target/*.jar app.jar

EXPOSE 8085

# Запускаем с оптимизацией памяти под контейнер
ENTRYPOINT ["java", \
  "-XX:+UseContainerSupport", \
  "-XX:MaxRAMPercentage=75.0", \
  "-XX:+UseZGC", \
  "-XX:+AlwaysPreTouch", \
  "-jar", "app.jar"]
