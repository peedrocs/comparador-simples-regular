package br.rtc.comparador.web;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import br.rtc.comparador.servico.AtividadesService.CalculadoraIndisponivelException;

/**
 * Erros do próprio comparador, em problem+json. Erros das calculadoras não passam por aqui:
 * vão dentro da resposta da comparação, em cada lado.
 */
@RestControllerAdvice
public class TratadorErros {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail validacao(MethodArgumentNotValidException e) {
        ProblemDetail p = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
                "Corrija os campos indicados e envie de novo.");
        p.setTitle("Dados inválidos");
        List<Map<String, String>> erros = e.getBindingResult().getFieldErrors().stream()
                .map(f -> Map.of("campo", f.getField(), "mensagem", String.valueOf(f.getDefaultMessage())))
                .toList();
        p.setProperty("erros", erros);
        return p;
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ProblemDetail jsonInvalido(HttpMessageNotReadableException e) {
        ProblemDetail p = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
                "O corpo da requisição não é um JSON válido para a comparação (verifique datas e números).");
        p.setTitle("JSON inválido");
        return p;
    }

    @ExceptionHandler(CalculadoraIndisponivelException.class)
    ProblemDetail calculadoraIndisponivel(CalculadoraIndisponivelException e) {
        ProblemDetail p = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_GATEWAY, e.getMessage());
        p.setTitle("Calculadora indisponível");
        return p;
    }
}
