# Imagem de uma calculadora da Receita Federal, construída a partir do repositório OFICIAL.
# Nenhum código da Receita fica neste repositório: o build clona o projeto do GitHub,
# gera o banco SQLite (obrigatório no perfil offline) e empacota o jar.
#
# Argumentos:
#   REPO_URL       repositório oficial da calculadora (regime regular ou Simples Nacional)
#   GIT_REF        branch ou tag a usar (padrão: main)
#   BANCO_REPO_URL repositório com os scripts do banco (padrão: o do regime regular)
#   BANCO_GIT_REF  branch ou tag desse repositório (padrão: main)
#
# O banco vem sempre do repositório do regime regular: é lá que ficam a pasta flyway/ e o
# flyway-maven-plugin. O repositório do Simples não tem nenhum dos dois; o README dele manda
# usar os scripts do regime regular.
#
# O build usa a imagem oficial do Maven (já traz git) e chama "mvn" em vez do "./mvnw":
# o maven-wrapper.jar não está versionado nos repositórios oficiais, e assim nada precisa
# ser instalado com apt.

# ---------------------------------------------------------------- banco SQLite
FROM maven:3.9-eclipse-temurin-25 AS banco

ARG BANCO_REPO_URL=https://github.com/ReceitaFederal/calculadora-rtc-regime-regular.git
ARG BANCO_GIT_REF=main
RUN git clone --depth 1 --branch "$BANCO_GIT_REF" "$BANCO_REPO_URL" /banco

WORKDIR /banco
# Passo "Gerar o Banco de Dados" do README oficial.
RUN mkdir -p calculadora/db \
    && mvn -B flyway:migrate -Dflyway.configFiles=./flyway/flyway-pro.conf --errors \
    && test -s calculadora/db/calculadora-pro.db

# ---------------------------------------------------------------- build do jar
FROM maven:3.9-eclipse-temurin-25 AS build

ARG REPO_URL
ARG GIT_REF=main
RUN test -n "$REPO_URL" || (echo "Informe o build arg REPO_URL" && exit 1)
RUN git clone --depth 1 --branch "$GIT_REF" "$REPO_URL" /src

WORKDIR /src
# Os testes do projeto oficial ficam de fora da imagem: eles são rodados no repositório deles.
RUN mvn -B package -DskipTests \
    && cp "$(ls target/*.jar | grep -v -E 'original|sources|javadoc' | head -n 1)" /app.jar

# ---------------------------------------------------------------- execução
FROM eclipse-temurin:25-jre

RUN useradd --system --create-home calculadora
WORKDIR /app
COPY --from=banco --chown=calculadora /banco/calculadora/db ./calculadora/db
COPY --from=build --chown=calculadora /app.jar ./app.jar
USER calculadora

# Executar a partir de /app para que ./calculadora/db seja encontrado (como orienta o README oficial).
ENTRYPOINT ["java", "-Dspring.profiles.active=offline", "-jar", "app.jar"]
