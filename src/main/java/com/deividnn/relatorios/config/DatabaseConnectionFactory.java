package com.deividnn.relatorios.config;

import jakarta.enterprise.context.ApplicationScoped;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

/**
 * Fabrica CDI responsavel por abrir conexoes JDBC com o banco de dados.
 * Resolve URL, usuario e senha dinamicamente a partir de propriedades de sistema
 * ou variaveis de ambiente, evitando credenciais fixas em producao.
 */
@ApplicationScoped
public class DatabaseConnectionFactory {

    /** Chave de configuracao para a URL JDBC do banco de dados. */
    public static final String PROP_DB_URL = "DB_URL";

    /** Chave de configuracao para o usuario do banco de dados. */
    public static final String PROP_DB_USER = "DB_USER";

    /** Chave de configuracao para a senha do banco de dados. */
    public static final String PROP_DB_PASSWORD = "DB_PASSWORD";

    /** URL JDBC padrao usada quando nenhuma configuracao externa e informada. */
    private static final String DEFAULT_URL = "jdbc:postgresql://localhost:5432/relatorios";

    /** Usuario padrao usado quando nenhuma configuracao externa e informada. */
    private static final String DEFAULT_USER = "relatorios";

    /** Senha padrao usada quando nenhuma configuracao externa e informada. */
    private static final String DEFAULT_PASSWORD = "relatorios";

    /**
     * Abre uma nova conexao JDBC utilizando as configuracoes resolvidas do ambiente.
     * Garante o registro explicito do driver PostgreSQL no classloader do Tomcat quando
     * empacotado em WEB-INF/lib.
     *
     * @return conexao JDBC ativa pronta para uso pelo JasperReports
     * @throws SQLException se ocorrer falha ao conectar no banco de dados
     */
    public Connection openConnection() throws SQLException {
        String url = resolveConfig(PROP_DB_URL, DEFAULT_URL);
        String user = resolveConfig(PROP_DB_USER, DEFAULT_USER);
        String password = resolveConfig(PROP_DB_PASSWORD, DEFAULT_PASSWORD);
        garantirDriverRegistrado(url);
        return DriverManager.getConnection(url, user, password);
    }

    /**
     * Carrega explicitamente a classe do driver JDBC quando necessario em containers Servlet
     * (onde o ServiceLoader inicial do DriverManager nao enxerga JARs de WEB-INF/lib).
     *
     * @param url URL JDBC de destino
     * @throws SQLException se a classe do driver nao estiver disponivel no classpath
     */
    private static void garantirDriverRegistrado(String url) throws SQLException {
        if (url != null && url.startsWith("jdbc:postgresql:")) {
            try {
                Class.forName("org.postgresql.Driver");
            } catch (ClassNotFoundException e) {
                throw new SQLException("Driver JDBC do PostgreSQL nao encontrado no classpath.", e);
            }
        }
    }

    /**
     * Resolve uma chave de configuracao seguindo a ordem de precedencia:
     * 1) Propriedade de sistema JVM (-DCHAVE=valor);
     * 2) Variavel de ambiente do sistema operacional;
     * 3) Valor padrao informado.
     *
     * @param key nome da propriedade/variavel
     * @param defaultValue valor de fallback caso nao esteja configurada
     * @return valor efetivo resolvido
     */
    static String resolveConfig(String key, String defaultValue) {
        String sysProp = System.getProperty(key);
        if (sysProp != null && !sysProp.isBlank()) {
            return sysProp;
        }
        String envVar = System.getenv(key);
        if (envVar != null && !envVar.isBlank()) {
            return envVar;
        }
        return defaultValue;
    }
}
