package com.deividnn.relatorios.web;

import com.deividnn.relatorios.service.RelatorioException;
import com.deividnn.relatorios.service.RelatorioService;
import jakarta.enterprise.context.SessionScoped;
import jakarta.faces.application.FacesMessage;
import jakarta.faces.context.ExternalContext;
import jakarta.faces.context.FacesContext;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import java.io.ByteArrayInputStream;
import java.io.Serializable;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.primefaces.model.DefaultStreamedContent;
import org.primefaces.model.StreamedContent;

/**
 * Managed Bean CDI de escopo de sessao que controla as acoes da tela principal (index.xhtml)
 * para visualizacao embutida e download de relatorios PDF.
 */
@Named("relatorioBean")
@SessionScoped
public class RelatorioBean implements Serializable {

    /** Identificador de serializacao da sessao HTTP. */
    private static final long serialVersionUID = 1L;

    /** Logger padrao JUL para registro de falhas de negocio na camada web. */
    private static final Logger LOGGER = Logger.getLogger(RelatorioBean.class.getName());

    /** Servico de geracao de relatorios PDF injetado via CDI. */
    private RelatorioService relatorioService;

    /** Nome amigavel do ultimo arquivo PDF gerado para exibicao na interface. */
    private String nomeArquivoAtual;

    /** Timestamp usado como parametro de versao para evitar cache do navegador no componente p:media. */
    private long versaoPdf;

    /**
     * Construtor sem argumentos exigido pela especificacao CDI para beans proxied.
     */
    protected RelatorioBean() {
    }

    /**
     * Construtor principal com injecao do servico de relatorios.
     *
     * @param relatorioService servico responsavel pela compilacao e geracao do PDF
     */
    @Inject
    public RelatorioBean(RelatorioService relatorioService) {
        this.relatorioService = relatorioService;
    }

    /**
     * Acionado pelo botao "Ver PDF" via AJAX.
     * Gera o PDF em memoria, armazena os bytes na sessao HTTP para o RelatorioPdfServlet servir
     * e atualiza o estado de exibicao do componente p:media.
     *
     * @param nomeRelatorio nome do template JRXML (ex.: "clientes")
     * @param nomeArquivo prefixo do nome do arquivo PDF exibido ao usuario
     */
    public void gerarPdfVisualizacao(String nomeRelatorio, String nomeArquivo) {
        try {
            byte[] pdfBytes = relatorioService.gerarPdf(nomeRelatorio);
            String nomeSanitizado = sanitizarNomeArquivo(nomeArquivo);
            long novaVersao = System.currentTimeMillis();

            FacesContext facesContext = FacesContext.getCurrentInstance();
            if (facesContext != null) {
                ExternalContext externalContext = facesContext.getExternalContext();
                Map<String, Object> sessionMap = externalContext.getSessionMap();
                sessionMap.put(RelatorioPdfServlet.SESSION_ATTR_PDF_BYTES, pdfBytes);
                sessionMap.put(RelatorioPdfServlet.SESSION_ATTR_PDF_FILENAME, nomeSanitizado + ".pdf");
            }

            this.nomeArquivoAtual = nomeSanitizado + "_" + novaVersao + ".pdf";
            this.versaoPdf = novaVersao;
        } catch (RelatorioException e) {
            LOGGER.log(Level.WARNING, "Falha ao gerar relatorio para visualizacao: " + nomeRelatorio, e);
            adicionarMensagemErro("Erro ao gerar relatorio", e.getMessage());
        }
    }

    /**
     * Acionado pelo botao "Salvar PDF" via componente p:fileDownload.
     * Gera o PDF em memoria e retorna um StreamedContent configurado para download.
     *
     * @param nomeRelatorio nome do template JRXML (ex.: "clientes")
     * @param nomeArquivo prefixo do arquivo baixado
     * @return conteudo em fluxo (application/pdf) ou null em caso de erro tratado
     */
    public StreamedContent gerarPdfDownload(String nomeRelatorio, String nomeArquivo) {
        try {
            byte[] pdfBytes = relatorioService.gerarPdf(nomeRelatorio);
            String nomeSanitizado = sanitizarNomeArquivo(nomeArquivo);
            return DefaultStreamedContent.builder()
                    .name(nomeSanitizado + ".pdf")
                    .contentType("application/pdf")
                    .stream(() -> new ByteArrayInputStream(pdfBytes))
                    .build();
        } catch (RelatorioException e) {
            LOGGER.log(Level.WARNING, "Falha ao gerar relatorio para download: " + nomeRelatorio, e);
            adicionarMensagemErro("Erro ao baixar relatorio", e.getMessage());
            return null;
        }
    }

    /**
     * Adiciona uma mensagem de erro ao FacesContext atual para exibicao no p:messages.
     *
     * @param resumo titulo curto da mensagem
     * @param detalhe descricao detalhada do erro
     */
    private void adicionarMensagemErro(String resumo, String detalhe) {
        FacesContext facesContext = FacesContext.getCurrentInstance();
        if (facesContext != null) {
            facesContext.addMessage(null, new FacesMessage(FacesMessage.SEVERITY_ERROR, resumo, detalhe));
        }
    }

    /**
     * Remove caracteres especiais do nome de arquivo para prevenir injecao em cabecalhos HTTP.
     *
     * @param nomeArquivo nome bruto informado
     * @return nome sanitizado seguro (ou "relatorio" como padrao)
     */
    static String sanitizarNomeArquivo(String nomeArquivo) {
        if (nomeArquivo == null || nomeArquivo.isBlank()) {
            return "relatorio";
        }
        String sanitizado = nomeArquivo.replaceAll("[^a-zA-Z0-9_-]", "");
        return sanitizado.isBlank() ? "relatorio" : sanitizado;
    }

    /**
     * Indica se ja existe um PDF gerado pronto para exibicao no componente p:media.
     *
     * @return true se versaoPdf for maior que zero
     */
    public boolean isPdfDisponivel() {
        return versaoPdf > 0;
    }

    /**
     * Retorna o nome formatado do ultimo arquivo PDF gerado na sessao.
     *
     * @return nome do arquivo atual ou null se ainda nao gerado
     */
    public String getNomeArquivoAtual() {
        return nomeArquivoAtual;
    }

    /**
     * Retorna o timestamp da ultima geracao do PDF para controle de cache da URL.
     *
     * @return timestamp em milissegundos
     */
    public long getVersaoPdf() {
        return versaoPdf;
    }
}
