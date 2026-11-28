# Estagio 1 (builder): compila o projeto Maven utilizando Java 25 LTS (Eclipse Temurin)
FROM maven:3.9-eclipse-temurin-25 AS builder

# Define o diretorio de trabalho dentro do container de build
WORKDIR /workspace

# Copia apenas o pom.xml primeiro para aproveitar o cache de camadas do Docker nas dependencias
COPY pom.xml .
RUN mvn dependency:go-offline -B

# Copia o codigo-fonte e empacota o artefato WAR (testes sao executados no pipeline/verify)
COPY src ./src
RUN mvn package -DskipTests -B

# Estagio 2 (runtime): imagem enxuta do Apache Tomcat 11 com JRE 25
FROM tomcat:11-jre25

# Remove as aplicacoes padrao do Tomcat (docs, examples, manager) para reduzir superficie de ataque
RUN rm -rf /usr/local/tomcat/webapps/*

# Copia o WAR gerado no estagio builder preservando o context path /jsfPrimefaces-relatorios
COPY --from=builder /workspace/target/jsfPrimefaces-relatorios.war /usr/local/tomcat/webapps/jsfPrimefaces-relatorios.war

# Expoe a porta HTTP padrao do Tomcat
EXPOSE 8080
