-- =============================================================================
-- V2__inventory_initial.sql
-- Flyway migration — contexto Inventory
--
-- Depende de: V1__warehouse_structure_initial.sql
-- Nota: não usamos FK para armazens/enderecos porque são contextos separados.
-- A integridade referencial entre contextos é garantida pela aplicação,
-- não pelo banco — decisão deliberada para permitir evolução independente.
-- =============================================================================

CREATE TABLE posicoes_estoque (
    id                   BIGSERIAL    PRIMARY KEY,

    -- Referências cruzadas de contexto — sem FK intencional
    armazem_id           BIGINT       NOT NULL,
    endereco_id          BIGINT       NOT NULL,
    sku_id               BIGINT       NOT NULL,

    -- Rastreabilidade por lote
    lote_numero          VARCHAR(50)  NOT NULL,
    lote_validade        DATE,

    -- Quantidades
    quantidade_total     INTEGER      NOT NULL CHECK (quantidade_total >= 0),
    quantidade_reservada INTEGER      NOT NULL DEFAULT 0
                             CHECK (quantidade_reservada >= 0),

    -- Invariante: reservado nunca excede total
    CONSTRAINT ck_posicao_reservado_nao_excede_total
        CHECK (quantidade_reservada <= quantidade_total),

    -- Status operacional
    status               VARCHAR(20)  NOT NULL DEFAULT 'DISPONIVEL',
    CONSTRAINT ck_posicao_status
        CHECK (status IN ('DISPONIVEL', 'RESERVADO', 'BLOQUEADO', 'AVARIADO', 'CONSUMIDO')),

    -- Timestamps
    entrada_em           TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    atualizado_em        TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    -- Unicidade: um SKU+endereço+lote = uma posição
    CONSTRAINT uk_posicao_sku_endereco_lote
        UNIQUE (sku_id, endereco_id, lote_numero)
);

COMMENT ON TABLE  posicoes_estoque                  IS 'Posição de estoque: SKU + endereço + lote = unidade mínima de rastreabilidade';
COMMENT ON COLUMN posicoes_estoque.armazem_id       IS 'Referência ao armazém (sem FK — contextos independentes)';
COMMENT ON COLUMN posicoes_estoque.endereco_id      IS 'Referência ao endereço de Warehouse Structure (sem FK)';
COMMENT ON COLUMN posicoes_estoque.sku_id           IS 'Referência ao SKU do catálogo de produtos (sem FK)';
COMMENT ON COLUMN posicoes_estoque.lote_numero      IS 'Número do lote do fabricante';
COMMENT ON COLUMN posicoes_estoque.lote_validade    IS 'Data de validade — NULL para produtos sem controle';
COMMENT ON COLUMN posicoes_estoque.quantidade_total IS 'Quantidade física presente no endereço';
COMMENT ON COLUMN posicoes_estoque.quantidade_reservada IS 'Parcela alocada para pedidos confirmados (ainda não separada)';
COMMENT ON COLUMN posicoes_estoque.status           IS 'DISPONIVEL | RESERVADO | BLOQUEADO | AVARIADO | CONSUMIDO';

-- -----------------------------------------------------------------------------
-- Índices para os padrões de acesso da operação
-- -----------------------------------------------------------------------------

-- Consulta de saldo por SKU (mais frequente — toda confirmação de pedido)
CREATE INDEX idx_posicao_armazem_sku
    ON posicoes_estoque (armazem_id, sku_id)
    WHERE status NOT IN ('CONSUMIDO', 'AVARIADO');

-- FEFO / FIFO — alocação de estoque (crítico para performance em pico)
CREATE INDEX idx_posicao_alocacao_fefo
    ON posicoes_estoque (armazem_id, sku_id, lote_validade ASC NULLS LAST, entrada_em ASC)
    WHERE status = 'DISPONIVEL';

CREATE INDEX idx_posicao_alocacao_fifo
    ON posicoes_estoque (armazem_id, sku_id, entrada_em ASC)
    WHERE status = 'DISPONIVEL';

-- Rastreabilidade por lote (recall, auditoria)
CREATE INDEX idx_posicao_lote
    ON posicoes_estoque (armazem_id, lote_numero);

-- Alertas de vencimento (job scheduler diário)
CREATE INDEX idx_posicao_validade_alerta
    ON posicoes_estoque (armazem_id, lote_validade)
    WHERE lote_validade IS NOT NULL
      AND status NOT IN ('CONSUMIDO', 'AVARIADO');

-- Ocupação de endereço (exibição no coletor durante picking)
CREATE INDEX idx_posicao_endereco
    ON posicoes_estoque (endereco_id)
    WHERE status NOT IN ('CONSUMIDO');

-- -----------------------------------------------------------------------------
-- View auxiliar: saldo disponível consolidado por SKU e armazém
-- Usada em consultas do painel de gestão
-- -----------------------------------------------------------------------------
CREATE VIEW vw_saldo_sku AS
SELECT
    armazem_id,
    sku_id,
    SUM(quantidade_total)                                  AS total_geral,
    SUM(CASE WHEN status = 'DISPONIVEL'
             THEN quantidade_total - quantidade_reservada
             ELSE 0 END)                                   AS total_disponivel,
    SUM(quantidade_reservada)                              AS total_reservado,
    SUM(CASE WHEN status = 'BLOQUEADO'
             THEN quantidade_total ELSE 0 END)             AS total_bloqueado,
    COUNT(*)                                               AS total_posicoes,
    MIN(lote_validade)  FILTER (WHERE lote_validade IS NOT NULL
                                  AND status NOT IN ('CONSUMIDO','AVARIADO'))
                                                           AS validade_mais_proxima
FROM posicoes_estoque
WHERE status NOT IN ('CONSUMIDO', 'AVARIADO')
GROUP BY armazem_id, sku_id;

COMMENT ON VIEW vw_saldo_sku IS 'Saldo consolidado por SKU/armazém — atualizado em tempo real';
