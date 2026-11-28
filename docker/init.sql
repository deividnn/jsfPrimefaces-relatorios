-- Script de inicializacao do PostgreSQL 17 com tabela cliente completa e massa estritamente ficticia
-- Cria a tabela cliente contendo id, nome, email e endereco completo
CREATE TABLE IF NOT EXISTS cliente (
    id BIGSERIAL PRIMARY KEY,
    nome VARCHAR(120) NOT NULL,
    email VARCHAR(160) NOT NULL,
    endereco VARCHAR(255) NOT NULL
);

-- Popula 225 registros aleatorios com nomes, e-mails (dominios RFC 2606/6761) e enderecos ficticios (idempotente)
WITH listas AS (
    SELECT
        ARRAY[
            'Arion', 'Lyra', 'Kaelen', 'Elara', 'Dorian', 'Seraphina', 'Taren', 'Vespera',
            'Orin', 'Mirela', 'Caelum', 'Aurelia', 'Valen', 'Isolde', 'Zephyr', 'Thalia',
            'Cassian', 'Selene', 'Evander', 'Nadia'
        ] AS primeiros_nomes,
        ARRAY[
            'Valmont', 'Solari', 'Montclair', 'Alveron', 'Lumiere', 'Kestrel', 'Veridian', 'Noctis',
            'Maris', 'Corvus', 'Silvanus', 'Aethel', 'Bramwell', 'Vexley', 'Orlov', 'Linden'
        ] AS sobrenomes,
        ARRAY[
            'example.com', 'example.org', 'example.net', 'ficticio.test', 'demo.example'
        ] AS dominios,
        ARRAY[
            'Rua Ficticia Alfa', 'Avenida Imaginaria Beta', 'Alameda Exemplo Gama',
            'Travessa Simulada Delta', 'Estrada Virtual Epsilon', 'Praca Ilusoria Zeta',
            'Via Modelo Eta', 'Largo Teste Teta', 'Boulevard Fantasia Iota', 'Rodovia Demo Kappa'
        ] AS logradouros,
        ARRAY[
            'Bairro Exemplo', 'Setor Ficticio', 'Distrito Simulado',
            'Vila Teste', 'Jardim Imaginario', 'Parque Modelo'
        ] AS bairros,
        ARRAY[
            'Cidade Exemplo/EX', 'Nova Ficticia/FC', 'Porto Simulado/SM',
            'Vila Virtual/VV', 'Monte Teste/TT', 'Vale Ilusorio/IL'
        ] AS cidades
),
gerados AS (
    SELECT
        gs AS seq,
        primeiros_nomes[1 + floor(random() * array_length(primeiros_nomes, 1))::int] AS primeiro_nome,
        sobrenomes[1 + floor(random() * array_length(sobrenomes, 1))::int] AS sobrenome,
        dominios[1 + floor(random() * array_length(dominios, 1))::int] AS dominio,
        logradouros[1 + floor(random() * array_length(logradouros, 1))::int] AS logradouro,
        (10 + floor(random() * 980)::int) AS numero,
        bairros[1 + floor(random() * array_length(bairros, 1))::int] AS bairro,
        cidades[1 + floor(random() * array_length(cidades, 1))::int] AS cidade,
        '00' || lpad((100 + floor(random() * 899)::int)::text, 3, '0') || '-' ||
        lpad(floor(random() * 999)::int::text, 3, '0') AS cep
    FROM generate_series(1, 225) AS gs
    CROSS JOIN listas
)
INSERT INTO cliente (nome, email, endereco)
SELECT
    primeiro_nome || ' ' || sobrenome AS nome,
    lower(primeiro_nome || '.' || sobrenome || seq || '@' || dominio) AS email,
    logradouro || ', ' || numero || ' - ' || bairro || ', ' || cidade || ' - CEP ' || cep AS endereco
FROM gerados
WHERE NOT EXISTS (SELECT 1 FROM cliente LIMIT 1);
