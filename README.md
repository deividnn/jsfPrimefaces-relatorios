# jsfPrimefaces-relatorios

Aplicação web modernizada em **Java 25 LTS**, **Jakarta Faces 4.1**, **PrimeFaces 16** e **JasperReports 7** para geração, visualização embutida e download de relatórios em PDF a partir de um banco **PostgreSQL 17**, containerizada e executável via **Kiri** ([runkiri.com](https://runkiri.com/)).

---

## O que o projeto faz

A aplicação consulta os registros da tabela `cliente` (`SELECT id, nome, email, endereco FROM cliente ORDER BY id`) no PostgreSQL (populada automaticamente com 225 clientes com nomes, e-mails e endereços completos aleatórios) e gera um relatório PDF (`clientes.jrxml` em formato Paisagem) por meio de dois fluxos na tela inicial (`index.jsf`):

1. **Ver PDF (AJAX):**
   - Ao clicar em **Ver PDF**, o `RelatorioBean` solicita ao `RelatorioService` a geração dos bytes PDF em memória (compilando e mantendo em cache o template `clientes.jrxml`).
   - Os bytes do PDF são armazenados de forma isolada na sessão HTTP do usuário (sem gravar arquivos temporários em disco).
   - O componente `<p:media player="pdf">` exibe o documento embutido consumindo o endpoint `/relatorios/pdf?v=<timestamp>` servido pelo `RelatorioPdfServlet`.
2. **Salvar PDF (Download):**
   - Ao clicar em **Salvar PDF**, o `RelatorioBean` gera o PDF em memória e devolve um `StreamedContent` (`application/pdf`) via `<p:fileDownload>` para download direto como `clientes.pdf`.

---

## Estrutura do projeto

```text
jsfPrimefaces-relatorios/
├── docker/
│   └── init.sql                                                 # Script SQL (PostgreSQL 17) de criação e carga inicial da tabela cliente
├── scripts/
│   ├── setup-env.ps1                                            # Setup/verificação idempotente no Windows (JDK 25 + Kiri)
│   └── setup-env.sh                                             # Setup/verificação idempotente no Linux (OpenJDK 25 + Kiri, LF)
├── src/
│   ├── main/
│   │   ├── java/com/deividnn/relatorios/
│   │   │   ├── config/DatabaseConnectionFactory.java            # Fábrica JDBC CDI (DB_URL, DB_USER, DB_PASSWORD)
│   │   │   ├── service/RelatorioException.java                  # Exceção de domínio para falhas de relatório
│   │   │   ├── service/RelatorioService.java                    # Validação anti-path-traversal, compilação com cache e exportação PDF
│   │   │   └── web/RelatorioBean.java                           # Managed Bean CDI (@SessionScoped) dos fluxos Ver/Salvar PDF
│   │   │   └── web/RelatorioPdfServlet.java                     # Servlet (/relatorios/pdf) que serve o PDF em memória da sessão
│   │   ├── resources/relatorios/
│   │   │   └── clientes.jrxml                                   # Template JasperReports 7 (XML modular) da listagem de clientes
│   │   └── webapp/
│   │       ├── META-INF/context.xml                             # Context path e registro JNDI do BeanManager (Weld CDI)
│   │       ├── WEB-INF/beans.xml                                # Descritor CDI 4.1 (bean-discovery-mode="annotated")
│   │       ├── WEB-INF/web.xml                                  # Descritor Servlet 6.1 + FacesServlet (*.jsf)
│   │       └── index.xhtml                                      # Página principal Jakarta Faces 4.1 + PrimeFaces 16
│   └── test/
│       └── java/com/deividnn/relatorios/
│           ├── service/RelatorioServiceTest.java                # Testes unitários do serviço (H2 + Mockito)
│           └── web/
│               ├── RelatorioBeanTest.java                       # Testes unitários do bean web
│               ├── RelatorioPdfServletTest.java                 # Testes unitários do servlet PDF
│               └── RelatorioAppIT.java                          # Teste integrado E2E (Tomcat 11 embarcado + HtmlUnit + H2)
├── compose.yaml                                                 # Stack PostgreSQL 17 + Tomcat 11 compatível com Kiri (Windows/WSL 2 e Linux)
├── Dockerfile                                                   # Build multi-stage (maven:3.9-eclipse-temurin-25 -> tomcat:11-jre25)
├── .dockerignore                                                # Exclusões do contexto de build Docker
├── .gitignore                                                   # Exclusões Git (Maven, Java, IDEs, ambiente)
├── pom.xml                                                      # Manifesto Maven (com.deividnn:jsfPrimefaces-relatorios:2.0.0)
└── README.md                                                    # Documentação do projeto
```

---

## Tecnologias e versões

| Camada / Componente | Tecnologia / Artefato | Versão |
| :--- | :--- | :--- |
| **Runtime** | Eclipse Temurin / OpenJDK LTS | `25` (`maven.compiler.release=25`) |
| **Servidor de Aplicação** | Apache Tomcat (`tomcat:11-jre25`) | `11` (Servlet 6.1) |
| **Build Container** | `maven:3.9-eclipse-temurin-25` | Maven `3.9` + JDK `25` |
| **Jakarta EE Web API** | `jakarta.platform:jakarta.jakartaee-web-api` | `11.0.0` (`provided`) |
| **Jakarta Faces** | `org.glassfish:jakarta.faces` (Mojarra) | `4.1.21` |
| **CDI (Servlet Container)** | `org.jboss.weld.servlet:weld-servlet-shaded` | `6.0.4.Final` (CDI 4.1) |
| **UI Components** | `org.primefaces:primefaces` | `16.0.3` |
| **Relatórios PDF** | `net.sf.jasperreports:jasperreports`, `jasperreports-pdf`, `jasperreports-jdt` | `7.1.1` |
| **Driver JDBC** | `org.postgresql:postgresql` | `42.7.15` |
| **Banco de Dados** | `postgres:17-alpine` | `17` |
| **Plugins Maven** | `maven-compiler-plugin` / `maven-war-plugin` / `surefire` & `failsafe` | `3.16.0` / `3.5.1` / `3.6.1` |
| **Testes Unitários** | JUnit Jupiter BOM / Mockito | `6.1.3` / `5.24.0` |
| **Testes Integrados (E2E)** | Tomcat Embed (`core`, `jasper`, `websocket`) / HtmlUnit / H2 | `11.0.29` / `5.6.0` / `2.5.252` |
| **Container Engine** | Kiri ([runkiri.com](https://runkiri.com/)) | CLI Docker compatível |

---

## Pré-requisitos e setup automático

Para instalar ou validar **JDK 25** e **Kiri** automaticamente:

### Windows (PowerShell)
```powershell
# Instalar (caso falte) e validar JDK 25 e Kiri
powershell -ExecutionPolicy Bypass -File scripts\setup-env.ps1

# Apenas revalidar o ambiente sem instalar nada
powershell -ExecutionPolicy Bypass -File scripts\setup-env.ps1 -SkipInstall
```

### Linux (Bash)
```bash
# Instalar (caso falte) e validar OpenJDK 25 e Kiri
chmod +x scripts/setup-env.sh
./scripts/setup-env.sh

# Apenas revalidar o ambiente sem instalar nada
./scripts/setup-env.sh --skip-install
```

---

## Como executar localmente com Kiri

1. Selecione o contexto do **Kiri** e suba a stack completa (**PostgreSQL 17** populado automaticamente + **Tomcat 11 / Java 25**):

```powershell
docker context use kiri
docker compose up -d --build
docker compose ps
```

2. Aguarde ambos os serviços (`db` e `app`) ficarem com status `Up (healthy)`.

3. Acesse a aplicação no navegador:
   - **Página principal:** `http://localhost:8080/jsfPrimefaces-relatorios/` (ou `http://localhost:8080/jsfPrimefaces-relatorios/index.jsf`)

4. **Como testar manualmente:**
   - Clique em **Ver PDF**: o diálogo *Carregando...* será exibido rapidamente e o relatório **Lista de Clientes** (225 registros carregados do PostgreSQL 17) aparecerá embutido na página.
   - Clique em **Salvar PDF**: o navegador fará o download do arquivo `clientes.pdf`.

5. **Logs e encerramento:**

```powershell
# Acompanhar logs dos containers
docker compose logs -f

# Encerrar e remover os containers
docker compose down
```

---

## Como executar os testes

### Com Maven + JDK 25 instalados localmente
```powershell
# Apenas testes unitários (*Test)
mvn test

# Suite completa: testes unitários (*Test) + empacotamento WAR + testes integrados (*IT)
mvn clean verify
```

### Via container oficial Java 25 (sem precisar de JDK 25 ou Maven locais)
```powershell
# Apenas testes unitários (*Test)
docker run --rm -v "${PWD}:/workspace" -v jsf-relatorios-m2:/root/.m2 -w /workspace maven:3.9-eclipse-temurin-25 mvn test -B

# Suite completa (unitários + integrados no Tomcat 11 embarcado)
docker run --rm -v "${PWD}:/workspace" -v jsf-relatorios-m2:/root/.m2 -w /workspace maven:3.9-eclipse-temurin-25 mvn clean verify -B
```
