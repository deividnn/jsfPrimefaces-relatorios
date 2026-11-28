package com.deividnn.relatorios.service;

/**
 * Excecao de dominio lancada quando ocorre falha na validacao, compilacao
 * ou geracao de um relatorio PDF pelo JasperReports.
 */
public class RelatorioException extends RuntimeException {

    /**
     * Cria uma excecao com mensagem descritiva do erro ocorrido.
     *
     * @param message descricao do problema
     */
    public RelatorioException(String message) {
        super(message);
    }

    /**
     * Cria uma excecao com mensagem descritiva e a causa raiz encapsulada.
     *
     * @param message descricao do problema
     * @param cause excecao original (ex.: SQLException, JRException, IOException)
     */
    public RelatorioException(String message, Throwable cause) {
        super(message, cause);
    }
}
