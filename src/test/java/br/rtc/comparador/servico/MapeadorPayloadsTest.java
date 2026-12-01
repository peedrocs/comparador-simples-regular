package br.rtc.comparador.servico;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

import br.rtc.comparador.Dados;
import br.rtc.comparador.cliente.LeitorJson;
import br.rtc.comparador.dto.entrada.ComparacaoRequest;
import br.rtc.comparador.servico.MapeadorPayloads.ItemComBase;
import tools.jackson.databind.json.JsonMapper;

class MapeadorPayloadsTest {

    private final JsonMapper mapper = JsonMapper.builder().build();
    private final LeitorJson leitor = new LeitorJson();

    private final ComparacaoRequest req = Dados.requisicao();
    private final List<ItemComBase> itens = List.of(
            new ItemComBase(1, req.itens().get(0), new BigDecimal("820.00"), new BigDecimal("1000.00")));

    @Test
    void baseUnificadaEnviaComponentesPlanosSemNulos() {
        assertJsonIgual(MapeadorPayloads.baseUnificada(req, req.itens().get(0)), "payloads/base.json");
    }

    @Test
    void regularUsaBaseRGDataHoraComOffsetEAliquotasPorItem() {
        assertJsonIgual(MapeadorPayloads.regimeRegular("op-teste", req, itens), "payloads/regular.json");
    }

    @Test
    void simplesUsaBaseSNEValoresComoTexto() {
        assertJsonIgual(MapeadorPayloads.simplesNacional("op-teste", req, itens), "payloads/simples.json");
    }

    @Test
    void duasCasasNaoArredonda() {
        assertThat(MapeadorPayloads.duasCasas(new BigDecimal("870.00000000"))).isEqualTo(new BigDecimal("870.00"));
        assertThatThrownBy(() -> MapeadorPayloads.duasCasas(new BigDecimal("870.005")))
                .isInstanceOf(ArithmeticException.class);
    }

    private void assertJsonIgual(Object payload, String esperado) {
        String gerado = mapper.writeValueAsString(payload);
        assertThat(leitor.ler(gerado)).isEqualTo(leitor.ler(Dados.recurso(esperado)));
    }
}
