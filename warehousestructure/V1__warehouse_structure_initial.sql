-- =============================================================================
-- V1__warehouse_structure_initial.sql
-- Flyway migration — criação inicial das tabelas do contexto Warehouse Structure
-- =============================================================================

-- -----------------------------------------------------------------------------
-- Armazéns
-- -----------------------------------------------------------------------------
CREATE TABLE armazens (
    id         BIGSERIAL    PRIMARY KEY,
    codigo     VARCHAR(20)  NOT NULL,
    nome       VARCHAR(100) NOT NULL,
    cnpj       CHAR(14)     NOT NULL,
    cidade     VARCHAR(80)  NOT NULL,
    uf         CHAR(2)      NOT NULL,
    ativo      BOOLEAN      NOT NULL DEFAULT TRUE,
    criado_em  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    CONSTRAINT uk_armazens_codigo UNIQUE (codigo),
    CONSTRAINT uk_armazens_cnpj   UNIQUE (cnpj),
    CONSTRAINT ck_armazens_uf     CHECK (LENGTH(TRIM(uf)) = 2)
);

COMMENT ON TABLE  armazens         IS 'Cadastro de armazéns — cada armazém é uma unidade física independente';
COMMENT ON COLUMN armazens.codigo  IS 'Código único de identificação (ex: CD-SP-01)';
COMMENT ON COLUMN armazens.cnpj    IS '14 dígitos numéricos sem formatação';
COMMENT ON COLUMN armazens.ativo   IS 'Armazéns são nunca excluídos — apenas desativados';

-- -----------------------------------------------------------------------------
-- Endereços de Armazenagem
-- -----------------------------------------------------------------------------
CREATE TABLE enderecos_armazenagem (
    id                    BIGSERIAL    PRIMARY KEY,
    armazem_id            BIGINT       NOT NULL REFERENCES armazens(id),
    codigo                VARCHAR(20)  NOT NULL,
    corredor              VARCHAR(10)  NOT NULL,
    modulo                SMALLINT     NOT NULL CHECK (modulo BETWEEN 1 AND 99),
    nivel                 SMALLINT     NOT NULL CHECK (nivel BETWEEN 1 AND 99),
    posicao               SMALLINT     NOT NULL CHECK (posicao BETWEEN 1 AND 99),
    tipo                  VARCHAR(20)  NOT NULL,
    capacidade_quantidade INTEGER      NOT NULL CHECK (capacidade_quantidade > 0),
    capacidade_unidade    VARCHAR(20)  NOT NULL,
    descricao             VARCHAR(200),
    ativo                 BOOLEAN      NOT NULL DEFAULT TRUE,

    -- Restrições opcionais
    peso_maximo_kg        NUMERIC(8,2),
    temperatura_min_graus SMALLINT,
    temperatura_max_graus SMALLINT,
    familias_permitidas   VARCHAR(500), -- CSV: 'BEBIDAS,ALIMENTOS_SECOS'

    criado_em             TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    CONSTRAINT uk_endereco_codigo_armazem
        UNIQUE (armazem_id, codigo),

    CONSTRAINT ck_endereco_tipo
        CHECK (tipo IN ('RECEBIMENTO', 'PULMAO', 'PICKING', 'EXPEDICAO', 'AVARIA')),

    CONSTRAINT ck_endereco_capacidade_unidade
        CHECK (capacidade_unidade IN ('PALETE', 'CAIXA', 'UNIDADE')),

    CONSTRAINT ck_endereco_temperatura
        CHECK (
            (temperatura_min_graus IS NULL AND temperatura_max_graus IS NULL)
            OR (temperatura_min_graus IS NOT NULL AND temperatura_max_graus IS NOT NULL
                AND temperatura_min_graus < temperatura_max_graus)
        ),

    CONSTRAINT ck_endereco_peso
        CHECK (peso_maximo_kg IS NULL OR peso_maximo_kg > 0)
);

COMMENT ON TABLE  enderecos_armazenagem             IS 'Endereços físicos de armazenagem — imutáveis, nunca deletados';
COMMENT ON COLUMN enderecos_armazenagem.codigo      IS 'Formato: {CORREDOR}-{MM}-{NN}-{PP} ex: A-01-02-03';
COMMENT ON COLUMN enderecos_armazenagem.tipo        IS 'RECEBIMENTO | PULMAO | PICKING | EXPEDICAO | AVARIA';
COMMENT ON COLUMN enderecos_armazenagem.familias_permitidas IS 'Lista CSV de famílias de produto aceitas neste endereço';

-- -----------------------------------------------------------------------------
-- Índices para queries frequentes
-- -----------------------------------------------------------------------------

-- Busca de endereços por armazém (listagens)
CREATE INDEX idx_enderecos_armazem
    ON enderecos_armazenagem (armazem_id);

-- Busca de endereços por tipo dentro de um armazém (putaway, relatórios)
CREATE INDEX idx_enderecos_armazem_tipo
    ON enderecos_armazenagem (armazem_id, tipo)
    WHERE ativo = TRUE;

-- Listagem de endereços de picking — consulta mais frequente da operação
CREATE INDEX idx_enderecos_picking_ativo
    ON enderecos_armazenagem (armazem_id)
    WHERE tipo = 'PICKING' AND ativo = TRUE;

-- Busca por corredor — usada na roteirização de picking
CREATE INDEX idx_enderecos_corredor
    ON enderecos_armazenagem (armazem_id, corredor, modulo, nivel, posicao)
    WHERE ativo = TRUE;
