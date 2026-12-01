package br.rtc.comparador.servico;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

import br.rtc.comparador.dto.entrada.AliquotasNominaisRequest;
import br.rtc.comparador.dto.entrada.AliquotasSimplesRequest;
import br.rtc.comparador.dto.entrada.ComparacaoRequest;
import br.rtc.comparador.dto.entrada.ComponentesNotaRequest;
import br.rtc.comparador.dto.entrada.ItemRequest;
import br.rtc.comparador.integracao.BaseUnificadaPayload;
import br.rtc.comparador.integracao.RegularOperacaoPayload;
import br.rtc.comparador.integracao.SimplesOperacaoPayload;

/**
 * Monta, a partir da operação informada, os corpos enviados às calculadoras.
 */
public final class MapeadorPayloads {

    static final String VERSAO_REGULAR = "1.0.0";
    static final String VERSAO_SIMPLES = "3.0.0";

    /** O formulário só tem a data; o regular exige data e hora com offset. Usa meio-dia em Brasília. */
    static final int HORA_FATO_GERADOR = 12;
    static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");

    /** Imposto Seletivo fora do escopo desta versão. */
    static final String SEM_IMPOSTO_SELETIVO = "0.00";

    /** Item com as bases de cada regime já calculadas pela base unificada. */
    public record ItemComBase(int numero, ItemRequest item, BigDecimal baseRG, BigDecimal baseSN) {
    }

    private MapeadorPayloads() {
    }

    public static BaseUnificadaPayload baseUnificada(ComparacaoRequest req, ItemRequest item) {
        ComponentesNotaRequest c = item.componentes();
        return new BaseUnificadaPayload(
                req.data().getYear(),
                Integer.parseInt(req.tpDoc()),
                item.natureza(),
                c.vProd(), c.vFrete(), c.vSeg(), c.vOutro(), c.vDesc(),
                c.vICMS(), c.vFCP(), c.vICMSUFDest(), c.vFCPUFDest(), c.vICMSMono(), c.vII());
    }

    public static RegularOperacaoPayload regimeRegular(String id, ComparacaoRequest req, List<ItemComBase> itens) {
        String dhFatoGerador = req.data().atTime(HORA_FATO_GERADOR, 0).atZone(FUSO)
                .format(DateTimeFormatter.ISO_OFFSET_DATE_TIME);
        AliquotasNominaisRequest a = req.aliquotasNominais();
        RegularOperacaoPayload.AliquotasNominais aliquotas =
                new RegularOperacaoPayload.AliquotasNominais(a.cbs(), a.ibsUf(), a.ibsMun());

        List<RegularOperacaoPayload.Item> itensPayload = itens.stream()
                .map(i -> new RegularOperacaoPayload.Item(
                        i.numero(),
                        i.item().ncm(),
                        i.item().nbs(),
                        i.item().cst(),
                        i.item().cClassTrib(),
                        i.baseRG(),
                        aliquotas))
                .toList();

        return new RegularOperacaoPayload(id, VERSAO_REGULAR, dhFatoGerador,
                Long.parseLong(req.municipio()), req.uf(), Integer.parseInt(req.tpDoc()), itensPayload);
    }

    public static SimplesOperacaoPayload simplesNacional(String id, ComparacaoRequest req, List<ItemComBase> itens) {
        List<SimplesOperacaoPayload.Item> itensPayload = itens.stream()
                .map(i -> new SimplesOperacaoPayload.Item(
                        i.numero(),
                        i.item().cAtivSN(),
                        i.item().cClassTrib(),
                        i.item().ncm(),
                        i.item().nbs(),
                        i.baseSN().toPlainString(),
                        SEM_IMPOSTO_SELETIVO))
                .toList();

        return new SimplesOperacaoPayload(id, VERSAO_SIMPLES, req.data().toString(), req.tpDoc(), req.crt(),
                aliquotasEfetivas(req), itensPayload);
    }

    private static SimplesOperacaoPayload.AliquotasEfetivas aliquotasEfetivas(ComparacaoRequest req) {
        AliquotasSimplesRequest a = req.aliquotasSimples();
        return new SimplesOperacaoPayload.AliquotasEfetivas(
                a.fatorR(),
                req.impedimentoSublimite(),
                par(a.anexoI()), par(a.anexoII()),
                parComIss(a.anexoIII()), parComIss(a.anexoIV()), parComIss(a.anexoV()));
    }

    private static SimplesOperacaoPayload.Par par(AliquotasSimplesRequest.Par p) {
        return p == null ? null : new SimplesOperacaoPayload.Par(texto(p.pCBSSN()), texto(p.pIBSSN()));
    }

    private static SimplesOperacaoPayload.ParComIss parComIss(AliquotasSimplesRequest.ParComIss p) {
        return p == null ? null
                : new SimplesOperacaoPayload.ParComIss(texto(p.pCBSSN()), texto(p.pIBSSN()),
                        par(p.semRedistribuicaoISS()));
    }

    private static String texto(BigDecimal v) {
        return v == null ? null : v.toPlainString();
    }

    /**
     * Ajusta uma base monetária a 2 casas sem arredondar: a base unificada devolve valores já
     * arredondados com zeros à direita (ex.: {@code 870.00000000}).
     *
     * @throws ArithmeticException se houver casas significativas além da segunda
     */
    public static BigDecimal duasCasas(BigDecimal valor) {
        return valor.setScale(2, RoundingMode.UNNECESSARY);
    }
}
