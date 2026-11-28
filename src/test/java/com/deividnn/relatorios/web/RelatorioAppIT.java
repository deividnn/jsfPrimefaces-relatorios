package com.deividnn.relatorios.web;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.deividnn.relatorios.config.DatabaseConnectionFactory;
import java.io.File;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.Arrays;
import java.util.List;
import org.apache.catalina.Context;
import org.apache.catalina.startup.Tomcat;
import org.apache.tomcat.util.scan.StandardJarScanFilter;
import org.apache.tomcat.util.scan.StandardJarScanner;
import org.htmlunit.HttpMethod;
import org.htmlunit.Page;
import org.htmlunit.UnexpectedPage;
import org.htmlunit.WebClient;
import org.htmlunit.WebRequest;
import org.htmlunit.WebResponse;
import org.htmlunit.html.HtmlButton;
import org.htmlunit.html.HtmlInput;
import org.htmlunit.html.HtmlPage;
import org.htmlunit.util.NameValuePair;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Teste integrado ponta a ponta (E2E) executado pelo Maven Failsafe.
 * Sobe o WAR real empacotado em um Apache Tomcat 11 embarcado (porta aleatoria) conectado
 * a um banco H2 em memoria (modo PostgreSQL) e exercita a aplicacao via HtmlUnit.
 */
class RelatorioAppIT {

    /** Context path configurado no descritor da aplicacao. */
    private static final String CONTEXT_PATH = "/jsfPrimefaces-relatorios";

    /** URL JDBC do banco H2 em memoria usado durante o teste integrado. */
    private static final String H2_URL = "jdbc:h2:mem:relatorios_it;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1";

    /** Instancia do Apache Tomcat 11 embarcado. */
    private static Tomcat tomcat;

    /** Diretorio temporario de trabalho do Tomcat embarcado. */
    private static Path tomcatBaseDir;

    /** URL base (http://localhost:<porta>/jsfPrimefaces-relatorios) calculada apos o start. */
    private static String baseUrl;

    /**
     * Inicializa o banco H2 com registros de teste, configura as propriedades de conexao
     * e sobe o WAR real no Apache Tomcat 11 embarcado com suporte a JNDI (enableNaming).
     */
    @BeforeAll
    static void startServer() throws Exception {
        try (Connection conn = DriverManager.getConnection(H2_URL, "sa", "test");
             Statement stmt = conn.createStatement()) {
            stmt.execute("DROP TABLE IF EXISTS cliente");
            stmt.execute("CREATE TABLE cliente (id BIGINT PRIMARY KEY, nome VARCHAR(120), email VARCHAR(160), endereco VARCHAR(255))");
            stmt.execute("""
                    INSERT INTO cliente (id, nome, email, endereco) VALUES
                    (1, 'Arion Valmont', 'arion.valmont1@example.com', 'Rua Ficticia Alfa, 100 - Bairro Exemplo, Cidade Exemplo/EX - CEP 00101-000'),
                    (2, 'Lyra Solari', 'lyra.solari2@example.org', 'Avenida Imaginaria Beta, 250 - Setor Ficticio, Nova Ficticia/FC - CEP 00202-000'),
                    (3, 'Kaelen Montclair', 'kaelen.montclair3@example.net', 'Alameda Exemplo Gama, 300 - Distrito Simulado, Porto Simulado/SM - CEP 00303-000')
                    """);
        }

        System.setProperty(DatabaseConnectionFactory.PROP_DB_URL, H2_URL);
        System.setProperty(DatabaseConnectionFactory.PROP_DB_USER, "sa");
        System.setProperty(DatabaseConnectionFactory.PROP_DB_PASSWORD, "test");

        String warPath = System.getProperty("app.war.path", "target/jsfPrimefaces-relatorios.war");
        File warFile = new File(warPath).getAbsoluteFile();
        assertTrue(warFile.exists(), "WAR empacotado nao encontrado em: " + warFile);

        tomcatBaseDir = Files.createTempDirectory("tomcat-it-");
        Files.createDirectories(tomcatBaseDir.resolve("webapps"));
        tomcat = new Tomcat();
        tomcat.setBaseDir(tomcatBaseDir.toString());
        tomcat.setPort(0);
        tomcat.enableNaming();
        tomcat.getConnector();

        // Impede o Tomcat de varrer JARs de teste (HtmlUnit, Mockito, JUnit), acelerando o boot
        Context context = tomcat.addWebapp(CONTEXT_PATH, warFile.getAbsolutePath());
        StandardJarScanner jarScanner = (StandardJarScanner) context.getJarScanner();
        StandardJarScanFilter scanFilter = new StandardJarScanFilter();
        scanFilter.setDefaultPluggabilityScan(false);
        scanFilter.setPluggabilityScan("jakarta.faces*,primefaces*,weld*,tomcat-embed-websocket*");
        scanFilter.setDefaultTldScan(false);
        scanFilter.setTldScan("jakarta.faces*,primefaces*");
        jarScanner.setJarScanFilter(scanFilter);

        tomcat.start();

        int port = tomcat.getConnector().getLocalPort();
        baseUrl = "http://localhost:" + port + CONTEXT_PATH;
    }

    /**
     * Limpa as propriedades de sistema e encerra o Tomcat embarcado ao final da suite.
     */
    @AfterAll
    static void stopServer() throws Exception {
        System.clearProperty(DatabaseConnectionFactory.PROP_DB_URL);
        System.clearProperty(DatabaseConnectionFactory.PROP_DB_USER);
        System.clearProperty(DatabaseConnectionFactory.PROP_DB_PASSWORD);

        if (tomcat != null) {
            tomcat.stop();
            tomcat.destroy();
        }
    }

    /**
     * Valida o ciclo completo da aplicacao:
     * 1) Carregamento inicial da pagina (HTTP 200) e extracao do jakarta.faces.ViewState;
     * 2) Retorno 404 do endpoint PDF antes da geracao;
     * 3) Requisicao JSF partial/ajax do botao "Ver PDF", validacao do partial-response e PDF inline (%PDF-);
     * 4) Submissao do botao "Salvar PDF" (p:fileDownload) e validacao do download com Content-Disposition;
     * 5) Limpeza de cookies de sessao (simulacao de expiracao) e retorno 404 no endpoint PDF.
     */
    @Test
    void deveCarregarPaginaVisualizarPdfEBaixarPdfPontaAPonta() throws Exception {
        try (WebClient webClient = new WebClient()) {
            // Desabilita engine JS Rhino do HtmlUnit (que ainda nao suporta sintaxe ES6 class do PrimeFaces 16)
            webClient.getOptions().setJavaScriptEnabled(false);
            webClient.getOptions().setCssEnabled(false);
            webClient.getOptions().setThrowExceptionOnFailingStatusCode(false);

            // 1. Carregamento inicial
            HtmlPage page = webClient.getPage(baseUrl + "/index.jsf");
            assertEquals(200, page.getWebResponse().getStatusCode());
            assertTrue(page.asNormalizedText().contains("Teste Relatorio com Jakarta Faces e PrimeFaces"));
            assertNull(page.getElementById("relatorioForm:pdfPanel"), "Painel PDF nao deve aparecer inicialmente");

            HtmlInput viewStateInput = page.querySelector("input[name='jakarta.faces.ViewState']");
            assertNotNull(viewStateInput, "ViewState do Jakarta Faces deve estar presente");
            String viewState = viewStateInput.getValue();

            // 2. Endpoint PDF sem gerar retorna 404
            Page beforeGenerate = webClient.getPage(baseUrl + "/relatorios/pdf");
            assertEquals(404, beforeGenerate.getWebResponse().getStatusCode());

            // 3. Requisicao JSF partial/ajax equivalente ao clique em "Ver PDF"
            WebRequest ajaxRequest = new WebRequest(URI.create(baseUrl + "/index.jsf").toURL(), HttpMethod.POST);
            ajaxRequest.setAdditionalHeader("Faces-Request", "partial/ajax");
            ajaxRequest.setAdditionalHeader("X-Requested-With", "XMLHttpRequest");
            ajaxRequest.setRequestParameters(List.of(
                    new NameValuePair("jakarta.faces.partial.ajax", "true"),
                    new NameValuePair("jakarta.faces.source", "relatorioForm:btnVerPdf"),
                    new NameValuePair("jakarta.faces.partial.execute", "@all"),
                    new NameValuePair("jakarta.faces.partial.render", "relatorioForm"),
                    new NameValuePair("relatorioForm:btnVerPdf", "relatorioForm:btnVerPdf"),
                    new NameValuePair("relatorioForm", "relatorioForm"),
                    new NameValuePair("jakarta.faces.ViewState", viewState)
            ));

            Page ajaxResponsePage = webClient.getPage(ajaxRequest);
            assertEquals(200, ajaxResponsePage.getWebResponse().getStatusCode());
            String ajaxBody = ajaxResponsePage.getWebResponse().getContentAsString();
            assertTrue(ajaxBody.contains("relatorioForm:pdfPanel"), "Resposta AJAX deve renderizar o painel PDF");
            assertTrue(ajaxBody.contains("/relatorios/pdf?v="), "Resposta AJAX deve conter a URL do visualizador PDF");

            // Validar PDF servido inline na sessao ativa
            UnexpectedPage pdfInlinePage = webClient.getPage(baseUrl + "/relatorios/pdf");
            WebResponse inlineResponse = pdfInlinePage.getWebResponse();
            assertEquals(200, inlineResponse.getStatusCode());
            assertEquals("application/pdf", inlineResponse.getContentType());
            byte[] inlineBytes = inlineResponse.getContentAsStream().readAllBytes();
            assertArrayEquals("%PDF-".getBytes(StandardCharsets.US_ASCII), Arrays.copyOf(inlineBytes, 5));

            // 4. Recarregar a pagina com a sessao ativa e clicar em "Salvar PDF" (download via p:fileDownload)
            HtmlPage updatedPage = webClient.getPage(baseUrl + "/index.jsf");
            assertNotNull(updatedPage.getElementById("relatorioForm:pdfPanel"), "Painel PDF deve permanecer visivel na sessao");
            HtmlButton btnSalvarPdf = (HtmlButton) updatedPage.getElementById("relatorioForm:btnSalvarPdf");
            assertNotNull(btnSalvarPdf, "Botao Salvar PDF deve estar presente");

            Page downloadPage = btnSalvarPdf.click();
            WebResponse downloadResponse = downloadPage.getWebResponse();
            assertEquals(200, downloadResponse.getStatusCode());
            assertEquals("application/pdf", downloadResponse.getContentType());
            String disposition = downloadResponse.getResponseHeaderValue("Content-Disposition");
            assertNotNull(disposition);
            assertTrue(disposition.contains("clientes.pdf"), "Content-Disposition deve conter clientes.pdf");
            byte[] downloadBytes = downloadResponse.getContentAsStream().readAllBytes();
            assertArrayEquals("%PDF-".getBytes(StandardCharsets.US_ASCII), Arrays.copyOf(downloadBytes, 5));

            // 5. Simular expiracao de sessao (limpar cookies) -> endpoint PDF retorna 404
            webClient.getCookieManager().clearCookies();
            Page afterLogout = webClient.getPage(baseUrl + "/relatorios/pdf");
            assertEquals(404, afterLogout.getWebResponse().getStatusCode());
        }
    }
}
