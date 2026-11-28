package com.deividnn.relatorios.web;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.WriteListener;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/**
 * Testes unitarios para o RelatorioPdfServlet validando respostas HTTP 404 sem sessao/PDF
 * e entrega inline do PDF com cabecalhos adequados quando presente na sessao.
 */
class RelatorioPdfServletTest {

    /** Instancia do servlet sob teste. */
    private final RelatorioPdfServlet servlet = new RelatorioPdfServlet();

    /**
     * Garante retorno HTTP 404 quando a requisicao nao possui sessao HTTP ativa.
     */
    @Test
    void deveRetornar404QuandoNaoHaSessao() throws IOException {
        HttpServletRequest request = mock(HttpServletRequest.class);
        HttpServletResponse response = mock(HttpServletResponse.class);
        when(request.getSession(false)).thenReturn(null);

        servlet.doGet(request, response);

        verify(response).sendError(HttpServletResponse.SC_NOT_FOUND, "Nenhum relatorio gerado na sessao.");
    }

    /**
     * Garante retorno HTTP 404 quando ha sessao ativa mas nenhum PDF foi gerado ainda.
     */
    @Test
    void deveRetornar404QuandoNaoHaPdfNaSessao() throws IOException {
        HttpServletRequest request = mock(HttpServletRequest.class);
        HttpServletResponse response = mock(HttpServletResponse.class);
        HttpSession session = mock(HttpSession.class);
        when(request.getSession(false)).thenReturn(session);
        when(session.getAttribute(RelatorioPdfServlet.SESSION_ATTR_PDF_BYTES)).thenReturn(null);

        servlet.doGet(request, response);

        verify(response).sendError(HttpServletResponse.SC_NOT_FOUND, "Nenhum relatorio disponivel.");
    }

    /**
     * Verifica que o PDF armazenado na sessao e entregue com Content-Type application/pdf,
     * Content-Disposition inline e corpo binario identico ao gerado.
     */
    @Test
    void deveServirPdfInlineComHeadersCorretos() throws IOException {
        byte[] pdfBytes = "%PDF-1.7 content".getBytes(StandardCharsets.US_ASCII);
        HttpServletRequest request = mock(HttpServletRequest.class);
        HttpServletResponse response = mock(HttpServletResponse.class);
        HttpSession session = mock(HttpSession.class);

        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        ServletOutputStream outputStream = new ServletOutputStream() {
            @Override
            public boolean isReady() {
                return true;
            }

            @Override
            public void setWriteListener(WriteListener writeListener) {
            }

            @Override
            public void write(int b) {
                captured.write(b);
            }
        };

        when(request.getSession(false)).thenReturn(session);
        when(session.getAttribute(RelatorioPdfServlet.SESSION_ATTR_PDF_BYTES)).thenReturn(pdfBytes);
        when(session.getAttribute(RelatorioPdfServlet.SESSION_ATTR_PDF_FILENAME)).thenReturn("clientes.pdf");
        when(response.getOutputStream()).thenReturn(outputStream);

        servlet.doGet(request, response);

        verify(response).setContentType("application/pdf");
        verify(response).setHeader("Content-Disposition", "inline; filename=\"clientes.pdf\"");
        verify(response).setContentLength(pdfBytes.length);
        assertArrayEquals(pdfBytes, captured.toByteArray());
    }
}
