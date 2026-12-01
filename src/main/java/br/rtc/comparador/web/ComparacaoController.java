package br.rtc.comparador.web;

import java.time.LocalDate;
import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.rtc.comparador.dto.entrada.ComparacaoRequest;
import br.rtc.comparador.dto.saida.ComparacaoResponse;
import br.rtc.comparador.servico.AtividadesService;
import br.rtc.comparador.servico.AtividadesService.Atividade;
import br.rtc.comparador.servico.ComparadorService;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api")
public class ComparacaoController {

    private final ComparadorService comparador;
    private final AtividadesService atividades;

    public ComparacaoController(ComparadorService comparador, AtividadesService atividades) {
        this.comparador = comparador;
        this.atividades = atividades;
    }

    @PostMapping("/comparacoes")
    public ComparacaoResponse comparar(@Valid @RequestBody ComparacaoRequest req) {
        return comparador.comparar(req);
    }

    /** Proxy do catálogo de atividades do Simples, para o frontend não depender de CORS. */
    @GetMapping("/atividades")
    public List<Atividade> atividades(@RequestParam LocalDate data, @RequestParam(required = false) String tpDoc) {
        return atividades.listar(data, tpDoc);
    }
}
