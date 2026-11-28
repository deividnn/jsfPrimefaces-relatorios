package com.deividnn.relatorios.service;

import com.deividnn.relatorios.config.DatabaseConnectionFactory;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.io.IOException;
import java.io.InputStream;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;
import net.sf.jasperreports.engine.JRException;
import net.sf.jasperreports.engine.JasperCompileManager;
import net.sf.jasperreports.engine.JasperExportManager;
import net.sf.jasperreports.engine.JasperFillManager;
import net.sf.jasperreports.engine.JasperPrint;
import net.sf.jasperreports.engine.JasperReport;

/**
 * Servico CDI responsavel por validar, compilar (com cache em memoria),
 * preencher com dados JDBC e exportar relatorios JasperReports para PDF.
 */
@ApplicationScoped
public class RelatorioService {

    /** Logger padrao JUL para registro de erros tecnicos na geracao de relatorios. */
    private static final Logger LOGGER = Logger.getLogger(RelatorioService.class.getName());

    /** Expressao regular restritiva para evitar ataques de path traversal no nome do relatorio. */
    private static final Pattern SAFE_REPORT_NAME = Pattern.compile("^[a-zA-Z0-9_-]+$");

    /** Diretorio base no classpath onde os templates .jrxml estao armazenados. */
    private static final String REPORTS_CLASSPATH_PREFIX = "/relatorios/";

    /** Cache thread-safe dos templates JRXML ja compilados para evitar recompilacao a cada requisicao. */
    private final Map<String, JasperReport> compiledReportCache = new ConcurrentHashMap<>();

    /** Fabrica de conexoes JDBC injetada pelo container CDI. */
    private final DatabaseConnectionFactory connectionFactory;

    /**
     * Construtor sem argumentos exigido pela especificacao CDI para geracao de proxies.
     */
    protected RelatorioService() {
        this.connectionFactory = null;
    }

    /**
     * Construtor principal com injecao da fabrica de conexoes JDBC.
     *
     * @param connectionFactory fabrica responsavel por fornecer conexoes ao banco
     */
    @Inject
    public RelatorioService(DatabaseConnectionFactory connectionFactory) {
        this.connectionFactory = connectionFactory;
    }

    /**
     * Gera o binario PDF de um relatorio a partir do seu template JRXML no classpath.
     * Abre e fecha automaticamente a conexao JDBC via try-with-resources.
     *
     * @param nomeRelatorio identificador seguro do template (sem extensao .jrxml)
     * @return array de bytes contendo o documento PDF gerado
     * @throws RelatorioException se o nome for invalido, o template nao existir ou falhar o banco/Jasper
     */
    public byte[] gerarPdf(String nomeRelatorio) {
        validarNomeRelatorio(nomeRelatorio);
        JasperReport report = obterRelatorioCompilado(nomeRelatorio);

        try (Connection connection = connectionFactory.openConnection()) {
            JasperPrint jasperPrint = JasperFillManager.fillReport(report, new HashMap<>(), connection);
            return JasperExportManager.exportReportToPdf(jasperPrint);
        } catch (SQLException e) {
            LOGGER.log(Level.SEVERE, "Erro ao conectar ao banco de dados para gerar relatorio: " + nomeRelatorio, e);
            throw new RelatorioException("Nao foi possivel conectar ao banco de dados para gerar o relatorio.", e);
        } catch (JRException e) {
            LOGGER.log(Level.SEVERE, "Erro do JasperReports ao gerar relatorio: " + nomeRelatorio, e);
            throw new RelatorioException("Nao foi possivel gerar o relatorio PDF.", e);
        }
    }

    /**
     * Recupera o objeto JasperReport compilado a partir do cache ou realiza a compilacao sob demanda.
     *
     * @param nomeRelatorio identificador do template
     * @return relatorio compilado pronto para preenchimento
     */
    JasperReport obterRelatorioCompilado(String nomeRelatorio) {
        return compiledReportCache.computeIfAbsent(nomeRelatorio, this::compilarRelatorio);
    }

    /**
     * Le o arquivo .jrxml do classpath e o compila usando o JasperCompileManager.
     *
     * @param nomeRelatorio identificador do template
     * @return instancia compilada de JasperReport
     */
    private JasperReport compilarRelatorio(String nomeRelatorio) {
        String resourcePath = REPORTS_CLASSPATH_PREFIX + nomeRelatorio + ".jrxml";
        try (InputStream jrxmlStream = getClass().getResourceAsStream(resourcePath)) {
            if (jrxmlStream == null) {
                throw new RelatorioException("Template de relatorio nao encontrado: " + nomeRelatorio);
            }
            return JasperCompileManager.compileReport(jrxmlStream);
        } catch (IOException | JRException e) {
            LOGGER.log(Level.SEVERE, "Erro ao compilar template JRXML: " + resourcePath, e);
            throw new RelatorioException("Nao foi possivel compilar o template do relatorio: " + nomeRelatorio, e);
        }
    }

    /**
     * Valida se o nome do relatorio contem apenas caracteres alfanumericos, hifen ou sublinhado.
     *
     * @param nomeRelatorio nome recebido da camada web
     * @throws RelatorioException caso seja nulo ou contenha caracteres proibidos
     */
    static void validarNomeRelatorio(String nomeRelatorio) {
        if (nomeRelatorio == null || !SAFE_REPORT_NAME.matcher(nomeRelatorio).matches()) {
            throw new RelatorioException("Nome de relatorio invalido: " + nomeRelatorio);
        }
    }
}
