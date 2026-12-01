# CLAUDE.md

Comparador CBS/IBS: recebe os dados de **uma operação de uma empresa do Simples Nacional** (NF-e/NFC-e, vários itens), chama as calculadoras locais da Receita Federal (regime regular e Simples Nacional) e mostra lado a lado o CBS e o IBS que cada regime produz.

## Stack

- Java 21+ (`java.version` 21 no pom; as calculadoras da Receita usam Java 25)
- Spring Boot 4.1.2 (mesma versão das calculadoras): `spring-boot-starter-webmvc`, `-restclient`, `-validation`
- **Jackson 3**: os pacotes são `tools.jackson.*`. As anotações continuam em `com.fasterxml.jackson.annotation`. Em `JsonNode` use `asString()`, não `asText()`.
- Frontend estático em HTML/JS puro, em `src/main/resources/static` (`index.html`, `app.js`, `style.css`). Sem framework nem build de frontend.
- Identidade visual: verde-escuro `#084403` (marca, botões, lado do Simples) e cinza `#C6C3C3` (bordas, separadores); o lado do regular usa o cinza-escuro `#4a4747`. **Fundo branco, sem modo escuro.** Use as variáveis CSS de `:root`.

## Comandos

```powershell
.\mvnw.cmd spring-boot:run      # sobe o comparador em http://localhost:8090
.\mvnw.cmd test                 # testes (não precisam das calculadoras no ar)
.\mvnw.cmd test -Dtest=NomeDaClasseTest
```

O comparador usa a porta 8090. A 8080 e a 8082 são das calculadoras.

### Docker

- `docker compose up --build` sobe as três aplicações. As portas podem ser trocadas com `COMPARADOR_PORTA`, `REGIME_REGULAR_PORTA` e `SIMPLES_NACIONAL_PORTA`.
- `docker/calculadora-receita.Dockerfile` serve às duas calculadoras: clona o repositório **oficial** (build args `REPO_URL` e `GIT_REF`), gera o banco com `flyway:migrate` **sempre a partir do repositório do regime regular** (`BANCO_REPO_URL`/`BANCO_GIT_REF`; o do Simples não tem a pasta `flyway/` nem o plugin), empacota com `-DskipTests` e executa com o perfil `offline` a partir de `/app`.
- O build das calculadoras usa a imagem `maven:3.9-eclipse-temurin-25` (já traz git) e `mvn`, não `./mvnw`: o `maven-wrapper.jar` não é versionado nos repositórios oficiais, e a imagem do JDK não tem curl/wget para o `mvnw` baixá-lo. Assim nada é instalado com apt.
- O health check bate no Actuator (`/health` nas portas 9101 e 9103) usando bash `/dev/tcp`, porque a imagem JRE não tem curl.
- O `Dockerfile` da raiz é o do comparador (Java 21). As URLs das calculadoras vêm por variável de ambiente: `CALCULADORAS_REGIMEREGULAR_URL` e `CALCULADORAS_SIMPLESNACIONAL_URL`.
- O `mvnw` precisa de fim de linha LF (`.gitattributes`); com CRLF ele quebra no Linux.

## Estrutura (`br.rtc.comparador`)

- `web`: `ComparacaoController` (`POST /api/comparacoes` e `GET /api/atividades`, que é um proxy do catálogo do Simples) e `TratadorErros` (400/502 em problem+json, com `erros[{campo, mensagem}]`)
- `servico`:
  - `ComparadorService`: orquestra; bases em paralelo, depois as duas calculadoras em paralelo
  - `MapeadorPayloads`: entrada → payloads
  - `MontadorComparacao`: respostas → resultado; função pura, sem I/O
  - `AtividadesService`
- `cliente`:
  - `CalculadorasClient`: nunca lança exceção por status HTTP; devolve `RespostaApi`
  - `LeitorJson`: lê respostas como árvore `JsonNode` com `BigDecimal`
- `dto.entrada` (formulário, com Bean Validation), `integracao` (payloads enviados), `dto.saida` (resultado; valores como **string**)

## Repositórios da Receita: SOMENTE LEITURA

Repositórios oficiais (licença MIT): https://github.com/ReceitaFederal/calculadora-rtc-regime-regular e https://github.com/ReceitaFederal/calculadora-rtc-simples-nacional. **Não copie código deles para este repositório:** aponte para os oficiais (o README faz isso).

Cópias locais:

- `../calculadora-rtc-regime-regular`
- `../calculadora-rtc-simples-nacional`

Leia esses repositórios para entender contratos, regras e exemplos. **Nunca** edite, formate, faça commit, rode `flyway:migrate`, `clean` ou qualquer comando que escreva neles. Se algo nas calculadoras parecer errado, registre aqui ou avise o usuário, e trate o problema do lado do comparador.

Para subir as calculadoras (o usuário costuma fazer isso por conta própria), cada repositório precisa do banco SQLite em `calculadora/db/calculadora-pro.db`:

```powershell
mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=offline"
```

- OpenAPI em JSON: `http://localhost:8080/api/api-docs` e `http://localhost:8082/api/api-docs`. A UI do Swagger fica em `/api/swagger-ui.html`.
- **O `docs/exemplos.md` do Simples é uma cópia do arquivo do regular.** Ele não documenta a API do Simples. Para o Simples, use o OpenAPI ao vivo ou `SimplesNacionalControllerOpenApi.java`.

## As chamadas (URLs base em `application.yml` → `calculadoras.*`)

Uma comparação faz, nesta ordem:

1. **Base unificada, uma chamada por item.** `POST {regular}/calculadora/base-calculo/base-calculo-unificada` com `anoFatoGerador`, `tipoDocumento`, `natureza` (`bem` se NCM, `servico` se NBS) e os componentes da nota num JSON plano (`vProd`, `vFrete`, `vSeg`, `vOutro`, `vDesc`, `vICMS`, `vFCP`, ...). Devolve `baseRG` (vai para o regular) e `baseSN` (vai para o Simples), mais `avisos`. As bases são diferentes porque em 2027 o regular deduz ICMS/FCP e o Simples não. Item cuja base falha não é enviado às calculadoras e aparece como `SEM_BASE`.
2. **Regular.** `POST {regular}/calculadora/observabilidade/regime-geral`. O `/regime-geral` sem observabilidade **não** é usado, porque rejeita a operação inteira com 422 se um item tiver erro.
   - Entrada: `dhFatoGerador` (a data do formulário às 12:00 em `America/Sao_Paulo`), `municipio` (IBGE), `uf`, `tpDoc` (inteiro). Cada item leva `numero`, `ncm`/`nbs`, `cst`, `cClassTrib`, `baseCalculo` (número) e `aliquotasNominais {cbs, ibsEstadual, ibsMunicipal}`.
   - `aliquotasNominais` é **obrigatório a partir de 2027 e proibido antes**. Não há alíquotas de referência cadastradas para 2027, então o usuário digita as alíquotas.
   - Saída: `objetos[].estadoItem` (`CALCULADO`, `CALCULO_SIMULADO`, `INCONSISTENCIA_ENTRADA`, `NAO_IMPLEMENTADO`, `FALHA_TECNICA`), `objetos[].tribCalc.IBSCBS.gIBSCBS` (`vBC`, `gCBS.pCBS/vCBS`, `gIBSUF`, `gIBSMun`, `vIBS`, `gRed.pAliqEfet` quando há redução), `memoriaCalculo {cbs, ibsUF, ibsMun}`, `erros[] {code, title, detail, pointer}`. Totais em `total.tribCalc.IBSCBSTot` (`vBCIBSCBS`, `gCBS.vCBS`, `gIBS.vIBS`, `gIBS.gIBSUF.vIBSUF`, `gIBS.gIBSMun.vIBSMun`).
   - Com alíquotas informadas, os itens saem como `CALCULO_SIMULADO` e vem o cabeçalho `x-warning-dados-simulados: 6`. Isso é esperado em 2027.
3. **Simples.** `POST {simples}/calculadora/observabilidade/simples-nacional/nao-assistido`, chamado em paralelo com o regular. Não use o endpoint clássico (sem `/nao-assistido`): ele é deprecated.
   - Com NF-e/NFC-e, só calcula **a partir de 2027**. Em 2026 devolve 422 `VSN-015`. O endpoint também aceita NFS-e (91), mas o comparador ainda não.
   - Entrada: `versao` `"3.0.0"`, `data` (`YYYY-MM-DD`), `tpDoc` (string), `CRT` (1 ou 2), `aliquotasEfetivas` e `itens`.
     - `aliquotasEfetivas` traz `fatorR`, `impedimentoSublimite` e um par `{pCBSSN, pIBSSN}` por anexo (`anexoI`..`anexoV`). Os anexos III a V têm ainda o par opcional `semRedistribuicaoISS`. É obrigatório (422 `VSN-039`).
     - `fatorR` é exigido quando algum item tem atividade sujeita ao fator r (`VSN-040`).
     - `impedimentoSublimite` precisa acompanhar o CRT (CRT 2 = `true`); se divergir, a API devolve um aviso. O comparador deriva esse campo do CRT.
     - `pIBSSN` fica nulo com impedimento.
     - Cada item leva `numero`, `cAtivSN`, `cClassTrib`, `ncm`/`nbs`, `baseCalculo` e `valorImpostoSeletivo` (`"0.00"`). **Tudo como string.**
   - Saída:
     - `resolucaoAliquotas.itens[]` traz `anexoAplicado`, `tipoAliquota`, `regraAliquota`, `motivo` (`RESOLVIDA`, `ANEXO_SEM_ALIQUOTA`, `FATOR_R_AUSENTE`...) e `avisos`. Há também `resolucaoAliquotas.avisos`.
     - `objetos[].tribCalc` traz `vBC`, `vRBSNitem`, `pCBSSN/vCBSSN`, `pIBSSN/vIBSSN`, `v*PendSusp` e `memoriaCalculo {cbs, ibs}`. Há ainda `motivoEstado.descricao` e `erros[]`.
     - Anexo sem alíquota deixa o item em `INCONSISTENCIA_ENTRADA` (`VSN-004`/`VSN-006`).
     - Totais: `total.vBC`, `vRBSNtot`, `vCBSSNtot`, `vIBSSNtot`, `v*totPendSusp`. Campos nulos são omitidos. Com CRT 2, o IBS não vem.
   - Catálogo de atividades: `GET {simples}/calculadora/simples-nacional/atividades?data=`.
     - `tpDocsAdmissiveis`: lista vazia significa que a atividade vale para qualquer documento.
     - `anexoSemFatorR`/`anexoComFatorR`/`sujeitaFatorR`: o formulário usa esses campos para avisar quando falta o anexo de um item.

Erros globais das duas APIs vêm em problem+json, com `title`, `detail` e `errors[]`. As duas casam os itens da resposta com os enviados por `nObj == numero`.

## Regras do comparador

- Datas antes de 01/01/2027 são rejeitadas na validação (`ComparacaoRequest.DATA_MINIMA`).
- **Imposto Seletivo fica fora** desta versão. A `baseSN` da base unificada inclui o `vIS`, mas o Simples exige `baseCalculo` sem IS. Isso precisa ser resolvido antes de suportar IS.
- Se uma API falhar (indisponível, 4xx ou 5xx), o lado dela mostra o erro e o outro lado continua aparecendo. Nunca invente valores.
- Os totais vêm das calculadoras. O comparador só soma CBS + IBS e calcula a diferença Simples − Regular.
- **Créditos:**
  - `creditosEntrada {cbs, ibs}` é opcional, em reais, e vale para a operação toda. Os créditos abatem só no regime regular. A conclusão usa o **CBS + IBS líquido** (débito − créditos).
  - A linha "Crédito para o cliente" mostra o débito de cada lado: na nota do regular, o cliente se credita da CBS/IBS destacada; na nota do Simples, do valor devido pelo Simples. Nessa linha, mais é melhor para o cliente, então a diferença não é colorida.
  - As linhas do resumo têm `secao`: `DEBITO`, `LIQUIDO`, `CLIENTE` ou `DETALHE`.
- **Só há conclusão (qual regime é mais barato) quando os dois lados calcularam os mesmos itens.** No regular, entram nos totais os itens `CALCULADO`/`CALCULO_SIMULADO`; no Simples, só os `CALCULADO`. Se um item entra num total e não no outro, os totais não são comparáveis: a conclusão fica nula e aparece um aviso.
- Todo valor exibido leva o campo de origem (`Valor.campo`), que aparece como tooltip na tela.

## Convenções

- **Dinheiro e alíquotas sempre em `BigDecimal`**, nunca `double`/`float`. Não arredonde valores das calculadoras. `MapeadorPayloads.duasCasas` usa `RoundingMode.UNNECESSARY` e falha se houver casas significativas além da segunda.
- As respostas das calculadoras são lidas como `JsonNode` via JSON Pointer (`LeitorJson.decimal/texto`), e não com DTOs. Os payloads enviados são `record`s próprios. Não copie classes dos repositórios da Receita nem dependa deles no `pom.xml`.
- No JS, valores trafegam como **string**: a entrada é normalizada (aceita `1.234,56` ou `1234.56`) e a saída é formatada para pt-BR sem passar por `Number`. Cálculos ficam no backend. Textos vindos das APIs são inseridos com `textContent`, nunca com `innerHTML`.
- Nomes de domínio em português, seguindo a terminologia da Receita (CBS, IBS, cClassTrib, CST, CRT...).
- Faça um commit a cada etapa que funcionar (testes passando), em vez de acumular mudanças.
- Testes HTTP usam `MockRestServiceServer`, com fixtures em `src/test/resources/fixtures` tiradas de respostas reais. Os testes do serviço usam `Runnable::run` como executor.
