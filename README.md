# Comparador CBS/IBS — Simples Nacional × Regime Regular

> **Aviso:** este projeto é uma **simulação educacional**. Ele **não é orientação tributária** e não substitui a análise de um contador ou advogado tributarista. Os resultados dependem das alíquotas digitadas pelo usuário e das calculadoras de teste da Receita Federal, que ainda estão em desenvolvimento e podem mudar. Não use os valores para recolher tributos, emitir documentos fiscais ou decidir o regime tributário de uma empresa.

## O que o projeto faz

Na Reforma Tributária do Consumo (LC 214/2025), a CBS e o IBS substituem PIS, Cofins, ICMS e ISS. Uma empresa do Simples Nacional pode recolher esses tributos dentro do Simples ou pelo regime regular. Este comparador recebe os dados de **uma operação** (NF-e ou NFC-e, com um ou mais itens) e mostra, lado a lado, quanto de CBS e IBS ela gera em cada regime.

Para isso, o comparador chama duas calculadoras oficiais da Receita Federal, que rodam localmente:

1. **Base de cálculo unificada** (calculadora do regime regular). Recebe os valores da nota (produto, frete, desconto, ICMS...) e devolve a base de cada regime. Em 2027 as bases são diferentes: o regime regular deduz o ICMS da base e o Simples não.
2. **Regime regular** (`/calculadora/observabilidade/regime-geral`). Calcula CBS, IBS estadual e IBS municipal com as alíquotas nominais informadas.
3. **Simples Nacional** (`/calculadora/observabilidade/simples-nacional/nao-assistido`). Calcula CBS e IBS com as alíquotas efetivas do contribuinte, informadas por anexo. A calculadora escolhe o anexo de cada item pela atividade (`cAtivSN`) e pelo fator r.

O resultado mostra:

- totais lado a lado (base, CBS, IBS e CBS + IBS) e a diferença entre os regimes;
- o **CBS + IBS líquido**, depois de abater os créditos das compras informados pelo usuário. Esses créditos só abatem no regime regular; no Simples, a empresa não os aproveita;
- o **crédito gerado para o cliente**, se ele for do regime regular. Na nota do regime regular, o cliente se credita da CBS/IBS destacada; na nota do Simples, só do valor devido pelo Simples;
- qual regime sai mais barato nesta operação, pelo valor líquido, quando os dois calcularam os mesmos itens;
- o detalhe de cada item: estado, alíquota aplicada, memória de cálculo e erros devolvidos pelas calculadoras;
- os avisos das APIs. Passando o mouse sobre um valor, aparece o campo de origem na resposta da calculadora.

Se uma das calculadoras estiver fora do ar ou rejeitar a operação, o comparador mostra o erro daquele lado e continua exibindo o outro.

**Limites desta versão:**

- só operações a partir de 01/01/2027;
- só NF-e (55) e NFC-e (65);
- Imposto Seletivo não é tratado;
- os créditos das compras são um valor único informado pelo usuário, não calculados nota a nota;
- só CBS e IBS desta operação entram na comparação; ficam de fora a apuração do período e os demais tributos do Simples.

## Tecnologias

- Java 21+ e Spring Boot 4 (Spring MVC, RestClient, Bean Validation)
- Frontend em HTML, CSS e JavaScript puros, servido pelo próprio Spring Boot
- Testes com JUnit 5, MockMvc e `MockRestServiceServer`, sem depender das calculadoras no ar

O código das calculadoras **não** faz parte deste repositório. O comparador só conversa com elas por HTTP.

## Jeito mais rápido: Docker Compose

Com o [Docker](https://www.docker.com/) instalado, um comando sobe as três aplicações:

```bash
docker compose up --build
```

Abra http://localhost:8090 quando o log mostrar o comparador no ar.

O que acontece:

- As imagens das calculadoras são construídas a partir dos **repositórios oficiais no GitHub** (`docker/calculadora-receita.Dockerfile`). O build clona o projeto, gera o banco SQLite e empacota o jar com Java 25. O banco das duas calculadoras é gerado com os scripts do repositório do regime regular, como orienta o README do Simples. A primeira vez leva alguns minutos e precisa de internet.
- O comparador só sobe depois que as duas calculadoras respondem no health check.
- Dentro da rede do Docker, o comparador acessa as calculadoras pelo nome do serviço (`regime-regular`, `simples-nacional`).

Comandos úteis:

```bash
docker compose up -d            # sobe em segundo plano
docker compose logs -f comparador
docker compose down             # para tudo
docker compose build --no-cache regime-regular   # reconstrói com a versão mais nova do repositório oficial
```

| Variável | Padrão | Para quê |
|---|---|---|
| `COMPARADOR_PORTA` | 8090 | porta do comparador no seu computador |
| `REGIME_REGULAR_PORTA` | 8080 | porta da calculadora do regime regular |
| `SIMPLES_NACIONAL_PORTA` | 8082 | porta da calculadora do Simples |
| `REGIME_REGULAR_REF` | main | branch ou tag do repositório oficial do regime regular (também usada para gerar o banco) |
| `SIMPLES_NACIONAL_REF` | main | branch ou tag do repositório oficial do Simples |

Exemplo: se as calculadoras já estão rodando fora do Docker nas portas 8080 e 8082, troque as portas:

```bash
REGIME_REGULAR_PORTA=18080 SIMPLES_NACIONAL_PORTA=18082 docker compose up
```

No PowerShell, defina as variáveis antes (`$env:REGIME_REGULAR_PORTA=18080`) ou coloque-as num arquivo `.env` ao lado do `docker-compose.yml`.

## Como rodar as calculadoras da Receita (sem Docker)

São dois projetos oficiais da Receita Federal (licença MIT), cada um rodando numa porta:

| Calculadora | Repositório | Porta |
|---|---|---|
| Regime regular | https://github.com/ReceitaFederal/calculadora-rtc-regime-regular | 8080 |
| Simples Nacional | https://github.com/ReceitaFederal/calculadora-rtc-simples-nacional | 8082 |

Elas exigem **Java 25**. Repita os passos abaixo para cada uma. Os comandos são para Windows; no Linux/macOS, use `./mvnw` e barras normais. O README de cada repositório tem os detalhes.

```bat
:: 1. Clonar (troque pelo outro repositório na segunda vez)
git clone https://github.com/ReceitaFederal/calculadora-rtc-regime-regular.git
cd calculadora-rtc-regime-regular

:: 2. Gerar o banco SQLite (obrigatório; sem ele a aplicação não sobe)
mkdir calculadora\db
mvnw.cmd flyway:migrate -Dflyway.configFiles=flyway\flyway-pro.conf --batch-mode --errors

:: 3. Subir com o perfil offline
mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=offline"
```

Para conferir se estão no ar, abra o Swagger de cada uma:

- Regime regular: http://localhost:8080/api/swagger-ui.html
- Simples Nacional: http://localhost:8082/api/swagger-ui.html

## Como rodar o comparador (sem Docker)

Requisitos: Java 21 ou superior. O Maven não precisa ser instalado: o Maven Wrapper baixa a versão certa na primeira execução.

```bat
git clone <url-deste-repositorio>
cd comparador-simples-regular

:: rodar os testes
mvnw.cmd test

:: subir a aplicação
mvnw.cmd spring-boot:run
```

Abra http://localhost:8090. As duas calculadoras precisam estar no ar para a comparação funcionar. Os testes não precisam delas.

Os endereços das calculadoras ficam em `src/main/resources/application.yml`:

```yaml
calculadoras:
  regime-regular:
    url: http://localhost:8080/api
  simples-nacional:
    url: http://localhost:8082/api
```

### Exemplo para testar

| Campo | Valor |
|---|---|
| Data | 15/03/2027 |
| Documento | 55 — NF-e |
| CRT | 1 |
| UF / Município | RS / 4314902 |
| Alíquotas nominais (regular) | CBS 8,8 · IBS estadual 0,05 · IBS municipal 0,05 |
| Alíquotas do Simples | Anexo I: pCBSSN 1,1612 · pIBSSN 0,0129 |
| Item | NCM 10063021 · cClassTrib 000001 · CST 000 · atividade 01 · vProd 1000,00 · vICMS 180,00 |

Resultado esperado:

| | Regime regular | Simples Nacional |
|---|---|---|
| Base | R$ 820,00 | R$ 1.000,00 |
| CBS | R$ 72,16 | R$ 11,61 |
| IBS | R$ 0,82 | R$ 0,13 |
| CBS + IBS (débito) | R$ 72,98 | R$ 11,74 |
| Crédito para o cliente | R$ 72,98 | R$ 11,74 |

Sem créditos das compras, o Simples sai R$ 61,24 mais barato. Informando R$ 62,00 de créditos de CBS, o líquido do regime regular cai para R$ 10,98, e o regime regular passa a sair R$ 0,76 mais barato.

As alíquotas acima são apenas para demonstração. Não são as alíquotas vigentes de nenhum contribuinte.

## API do comparador

| Método | Caminho | Descrição |
|---|---|---|
| `POST` | `/api/comparacoes` | Recebe a operação e devolve a comparação. Dados inválidos voltam como HTTP 400 com a lista `erros[{campo, mensagem}]`. |
| `GET` | `/api/atividades?data=AAAA-MM-DD&tpDoc=55` | Lista as atividades do Simples (`cAtivSN`) vigentes na data. Repassa a consulta à calculadora do Simples. |

## Estrutura do código

```
src/main/java/br/rtc/comparador/
├── web/          controller REST e tratamento de erros (problem+json)
├── servico/      orquestração, montagem dos payloads e do resultado
├── cliente/      cliente HTTP das calculadoras e leitura das respostas
├── dto/          entrada (formulário, com validação) e saída (resultado)
├── integracao/   corpos enviados às calculadoras
└── config/       URLs, timeouts e executor das chamadas paralelas
src/main/resources/static/   página (index.html, app.js, style.css)
```

Valores monetários e alíquotas são tratados como `BigDecimal` no Java e como texto no JavaScript, para não perder precisão.
