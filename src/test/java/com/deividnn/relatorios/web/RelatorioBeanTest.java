package com.deividnn.relatorios.web;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import com.deividnn.relatorios.service.RelatorioException;
import com.deividnn.relatorios.service.RelatorioService;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.primefaces.model.StreamedContent;

/**
 * Testes unitarios do RelatorioBean validando o controle de estado de visualizacao,
 * geracao do StreamedContent para download, tratamento de excecoes e sanitizacao de nomes.
 */
@ExtendWith(MockitoExtension.class)
class RelatorioBeanTest {

    /** Mock do servico de relatorios para isolar a logica do bean web. */
    @Mock
    private RelatorioService relatorioService;

    /** Bean sob teste com o mock injetado automaticamente pelo Mockito. */
    @InjectMocks
    private RelatorioBean relatorioBean;

    /**
     * Valida que ao gerar PDF para visualizacao o estado do bean e atualizado corretamente.
     */
    @Test
    void deveGerarPdfParaVisualizacaoEAtualizarEstado() {
        byte[] fakePdf = "%PDF-1.7 mock".getBytes(StandardCharsets.US_ASCII);
        when(relatorioService.gerarPdf("clientes")).thenReturn(fakePdf);

        assertFalse(relatorioBean.isPdfDisponivel());

        relatorioBean.gerarPdfVisualizacao("clientes", "clientes");

        assertTrue(relatorioBean.isPdfDisponivel());
        assertTrue(relatorioBean.getVersaoPdf() > 0);
        assertNotNull(relatorioBean.getNomeArquivoAtual());
        assertTrue(relatorioBean.getNomeArquivoAtual().startsWith("clientes_"));
        assertTrue(relatorioBean.getNomeArquivoAtual().endsWith(".pdf"));
    }

    /**
     * Garante que falhas de RelatorioException nao marcam o PDF como disponivel.
     */
    @Test
    void deveManterEstadoInalteradoQuandoVisualizacaoFalha() {
        when(relatorioService.gerarPdf("clientes")).thenThrow(new RelatorioException("Falha no banco"));

        relatorioBean.gerarPdfVisualizacao("clientes", "clientes");

        assertFalse(relatorioBean.isPdfDisponivel());
        assertNull(relatorioBean.getNomeArquivoAtual());
    }

    /**
     * Valida o fluxo de download verificando nome, content-type e bytes retornados no StreamedContent.
     */
    @Test
    void deveGerarStreamedContentParaDownload() throws IOException {
        byte[] fakePdf = "%PDF-1.7 download".getBytes(StandardCharsets.US_ASCII);
        when(relatorioService.gerarPdf("clientes")).thenReturn(fakePdf);

        StreamedContent content = relatorioBean.gerarPdfDownload("clientes", "clientes");

        assertNotNull(content);
        assertEquals("clientes.pdf", content.getName());
        assertEquals("application/pdf", content.getContentType());
        assertArrayEquals(fakePdf, content.getStream().get().readAllBytes());
    }

    /**
     * Garante que falhas tratadas no download retornem null sem propagar erro nao tratado.
     */
    @Test
    void deveRetornarNullQuandoDownloadFalhar() {
        when(relatorioService.gerarPdf("clientes")).thenThrow(new RelatorioException("Erro de conexao"));

        StreamedContent content = relatorioBean.gerarPdfDownload("clientes", "clientes");

        assertNull(content);
    }

    /**
     * Valida a sanitizacao de nomes de arquivo para evitar caracteres invalidos em cabecalhos HTTP.
     */
    @Test
    void deveSanitizarNomeArquivo() {
        assertEquals("relatorio", RelatorioBean.sanitizarNomeArquivo(null));
        assertEquals("relatorio", RelatorioBean.sanitizarNomeArquivo("   "));
        assertEquals("relatorio", RelatorioBean.sanitizarNomeArquivo("../../../"));
        assertEquals("clientes_2026", RelatorioBean.sanitizarNomeArquivo("clientes_2026!@#"));
    }
}
