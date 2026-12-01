package br.rtc.comparador;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

import br.rtc.comparador.dto.entrada.AliquotasNominaisRequest;
import br.rtc.comparador.dto.entrada.AliquotasSimplesRequest;
import br.rtc.comparador.dto.entrada.ComparacaoRequest;
import br.rtc.comparador.dto.entrada.ComponentesNotaRequest;
import br.rtc.comparador.dto.entrada.CreditosEntradaRequest;
import br.rtc.comparador.dto.entrada.ItemRequest;

/**
 * Dados de teste. Fixtures em {@code src/test/resources/fixtures}:
 * <ul>
 * <li>{@code simples-200.json}: resposta real de {@code /simples-nacional/nao-assistido} (8082).</li>
 * <li>{@code simples-422.json}: resposta real de erro global do Simples ({@code VSN-015}).</li>
 * <li>{@code regular-200.json}: resposta do regime regular resumida (sem os grupos zerados). Campos e
 * valores conferidos contra a API real (8,8% / 0,05% / 0,05% sobre 820,00).</li>
 * <li>{@code base-200.json}: estrutura do exemplo da base unificada em {@code docs/exemplos.md}.</li>
 * </ul>
 */
public final class Dados {

    private Dados() {
    }

    public static ItemRequest item() {
        return new ItemRequest("10063021", null, "000001", "000", "01",
                new ComponentesNotaRequest(new BigDecimal("1000.00"), null, null, null, null,
                        new BigDecimal("180.00"), null, null, null, null, null));
    }

    public static ComparacaoRequest requisicao(ItemRequest... itens) {
        return requisicao(null, itens);
    }

    public static ComparacaoRequest requisicao(CreditosEntradaRequest creditos, ItemRequest... itens) {
        return new ComparacaoRequest(LocalDate.of(2027, 3, 15), "55", "1", "RS", "4314902",
                new AliquotasNominaisRequest(new BigDecimal("8.8"), new BigDecimal("0.05"), new BigDecimal("0.05")),
                aliquotasSimples(),
                creditos,
                itens.length == 0 ? List.of(item()) : List.of(itens));
    }

    /** Só o Anexo I preenchido (atividade 01 = revenda de mercadorias). */
    public static AliquotasSimplesRequest aliquotasSimples() {
        return new AliquotasSimplesRequest(null,
                new AliquotasSimplesRequest.Par(new BigDecimal("1.1612"), new BigDecimal("0.0129")),
                null, null, null, null);
    }

    public static String recurso(String caminho) {
        try (InputStream in = Dados.class.getResourceAsStream("/" + caminho)) {
            if (in == null) {
                throw new IllegalArgumentException("recurso não encontrado: " + caminho);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
