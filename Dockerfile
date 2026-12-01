# Imagem do comparador. Build em duas etapas: Maven no JDK, execução só com o JRE.

# ---------------------------------------------------------------- build
FROM eclipse-temurin:21-jdk AS build
WORKDIR /build

# Dependências primeiro, para o Docker reaproveitar a camada quando só o código muda.
COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN sed -i 's/\r$//' mvnw && chmod +x mvnw && ./mvnw -B -q dependency:go-offline

COPY src src
# Os testes rodam fora da imagem (.\mvnw.cmd test); aqui só empacota.
RUN ./mvnw -B -q package -DskipTests \
    && cp "$(ls target/*.jar | head -n 1)" /app.jar

# ---------------------------------------------------------------- execução
FROM eclipse-temurin:21-jre

RUN useradd --system --create-home comparador
WORKDIR /app
COPY --from=build --chown=comparador /app.jar ./app.jar
USER comparador

EXPOSE 8090
ENTRYPOINT ["java", "-jar", "app.jar"]
