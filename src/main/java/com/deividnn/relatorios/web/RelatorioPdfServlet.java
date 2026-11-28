package com.deividnn.relatorios.web;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.io.OutputStream;

/**
 * Servlet HTTP responsavel por servir em memoria o ultimo relatorio PDF gerado
 * na sessao do usuario, consumido pelo componente p:media da pagina index.xhtml.
 * Evita gravar arquivos temporarios no sistema de arquivos do servidor.
 */
@WebServlet(name = "RelatorioPdfServlet", urlPatterns = "/relatorios/pdf")
public class RelatorioPdfServlet extends HttpServlet {

    /** Chave de sessao onde sao armazenados os bytes do PDF gerado. */
    public static final String SESSION_ATTR_PDF_BYTES = "relatorios.pdf.bytes";

    /** Chave de sessao onde e armazenado o nome sugerido do arquivo PDF. */
    public static final String SESSION_ATTR_PDF_FILENAME = "relatorios.pdf.filename";

    /**
     * Responde requisicoes GET devolvendo o PDF armazenado na sessao ativa com exibicao inline.
     * Caso nao exista sessao ou PDF gerado, retorna HTTP 404 (Not Found).
     *
     * @param request requisicao HTTP recebida
     * @param response resposta HTTP onde o PDF sera escrito
     * @throws IOException em caso de falha de escrita no fluxo de saida
     */
    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
        HttpSession session = request.getSession(false);
        if (session == null) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND, "Nenhum relatorio gerado na sessao.");
            return;
        }

        Object attrBytes = session.getAttribute(SESSION_ATTR_PDF_BYTES);
        if (!(attrBytes instanceof byte[] pdfBytes) || pdfBytes.length == 0) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND, "Nenhum relatorio disponivel.");
            return;
        }

        Object attrFilename = session.getAttribute(SESSION_ATTR_PDF_FILENAME);
        String filename = (attrFilename instanceof String name && !name.isBlank()) ? name : "relatorio.pdf";

        response.setContentType("application/pdf");
        response.setHeader("Content-Disposition", "inline; filename=\"" + filename + "\"");
        response.setHeader("Cache-Control", "no-store, no-cache, must-revalidate");
        response.setContentLength(pdfBytes.length);

        try (OutputStream out = response.getOutputStream()) {
            out.write(pdfBytes);
            out.flush();
        }
    }
}
