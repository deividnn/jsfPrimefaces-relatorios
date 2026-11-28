package com.deividnn.relatorios.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.deividnn.relatorios.config.DatabaseConnectionFactory;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Arrays;
import net.sf.jasperreports.engine.JasperReport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Testes unitarios para o RelatorioService utilizando banco H2 em memoria (modo PostgreSQL)
 * e mocks para validacao de falhas de conexao, path traversal e cache de compilacao.
 */
class RelatorioServiceTest {

    /** URL JDBC do banco H2 em memoria configurado em modo de compatibilidade PostgreSQL. */
    private static final String H2_URL = "jdbc:h2:mem:relatorios_unit;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1";

    /** Usuario padrao do H2 para os testes unitarios. */
    private static final String H2_USER = "sa";

    /** Senha padrao vazia do H2 para os testes unitarios. */
    private static final String H2_PASSWORD = "";

    /** Fabrica de conexoes apontando para o banco H2 de teste. */
    private DatabaseConnectionFactory connectionFactory;

    /** Instancia do servico sob teste. */
    private RelatorioService relatorioService;

    /**
     * Recria a tabela cliente com dados de exemplo antes de cada caso de teste.
     */
    @BeforeEach
    void setUp() throws SQLException {
        try (Connection conn = DriverManager.getConnection(H2_URL, H2_USER, H2_PASSWORD);
             Statement stmt = conn.createStatement()) {
            stmt.execute("DROP TABLE IF EXISTS cliente");
            stmt.execute("CREATE TABLE cliente (id BIGINT PRIMARY KEY, nome VARCHAR(120), email VARCHAR(160), endereco VARCHAR(255))");
            stmt.execute("""
                    INSERT INTO cliente (id, nome, email, endereco) VALUES
                    (1, 'Arion Valmont', 'arion.valmont1@example.com', 'Rua Ficticia Alfa, 120 - Bairro Exemplo, Cidade Exemplo/EX - CEP 00100-001'),
                    (2, 'Lyra Solari', 'lyra.solari2@example.org', 'Avenida Imaginaria Beta, 450 - Setor Ficticio, Nova Ficticia/FC - CEP 00200-002')
                    """);
        }

        connectionFactory = new DatabaseConnectionFactory() {
            @Override
            public Connection openConnection() throws SQLException {
                return DriverManager.getConnection(H2_URL, H2_USER, H2_PASSWORD);
            }
        };
        relatorioService = new RelatorioService(connectionFactory);
    }

    /**
     * Verifica o caminho feliz: compilacao do template clientes.jrxml, geracao de PDF valido (%PDF-)
     * e reutilizacao da instancia compilada a partir do cache interno.
     */
    @Test
    void deveGerarPdfValidoParaRelatorioClientes() {
        byte[] pdfBytes = relatorioService.gerarPdf("clientes");

        assertNotNull(pdfBytes);
        assertTrue(pdfBytes.length > 100, "PDF gerado deve ter conteudo substancial");
        assertArrayEquals("%PDF-".getBytes(StandardCharsets.US_ASCII), Arrays.copyOf(pdfBytes, 5));

        JasperReport first = relatorioService.obterRelatorioCompilado("clientes");
        JasperReport second = relatorioService.obterRelatorioCompilado("clientes");
        assertSame(first, second, "Template compilado deve ser reutilizado do cache");
    }

    /**
     * Verifica caso de borda: mesmo com a tabela cliente vazia, o PDF valido e gerado sem erro.
     */
    @Test
    void deveGerarPdfMesmoQuandoTabelaEstaVazia() throws SQLException {
        try (Connection conn = DriverManager.getConnection(H2_URL, H2_USER, H2_PASSWORD);
             Statement stmt = conn.createStatement()) {
            stmt.execute("DELETE FROM cliente");
        }

        byte[] pdfBytes = relatorioService.gerarPdf("clientes");

        assertNotNull(pdfBytes);
        assertArrayEquals("%PDF-".getBytes(StandardCharsets.US_ASCII), Arrays.copyOf(pdfBytes, 5));
    }

    /**
     * Garante que nomes invalidos ou tentativas de path traversal sejam bloqueados com RelatorioException.
     */
    @ParameterizedTest
    @ValueSource(strings = {"", " ", "../clientes", "sub/clientes", "clientes.jrxml", "clientes;drop"})
    void deveRejeitarNomeRelatorioInvalidoOuPathTraversal(String nomeInvalido) {
        assertThrows(RelatorioException.class, () -> relatorioService.gerarPdf(nomeInvalido));
    }

    /**
     * Garante rejeicao explicita quando o nome do relatorio informado e nulo.
     */
    @Test
    void deveRejeitarNomeRelatorioNulo() {
        assertThrows(RelatorioException.class, () -> relatorioService.gerarPdf(null));
    }

    /**
     * Verifica que templates inexistentes no classpath lancam RelatorioException informativa.
     */
    @Test
    void deveLancarExcecaoQuandoTemplateNaoExiste() {
        RelatorioException ex = assertThrows(RelatorioException.class, () -> relatorioService.gerarPdf("inexistente"));
        assertTrue(ex.getMessage().contains("inexistente"));
    }

    /**
     * Verifica que falhas de conexao JDBC sao encapsuladas em RelatorioException preservando a causa SQLException.
     */
    @Test
    void deveLancarExcecaoQuandoConexaoBancoFalha() throws SQLException {
        DatabaseConnectionFactory failingFactory = mock(DatabaseConnectionFactory.class);
        when(failingFactory.openConnection()).thenThrow(new SQLException("Banco indisponivel"));

        RelatorioService service = new RelatorioService(failingFactory);
        RelatorioException ex = assertThrows(RelatorioException.class, () -> service.gerarPdf("clientes"));

        assertInstanceOf(SQLException.class, ex.getCause());
    }
}
