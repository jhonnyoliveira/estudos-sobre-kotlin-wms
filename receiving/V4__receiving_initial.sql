-- =============================================================================
-- V4__receiving_initial.sql
-- Flyway migration — contexto Receiving
--
-- Depende de: V1 (Warehouse Structure), V2 (Inventory), V3 (Picking)
-- Sem FK para outros contextos — integridade garantida pela aplicação.
-- =============================================================================

-- -----------------------------------------------------------------------------
-- Configuração por armazém — governa o comportamento do recebimento
-- -----------------------------------------------------------------------------
CREATE TABLE configuracoes_recebimento (
    armazem_id                   BIGINT   PRIMARY KEY,
    divergencia_bloqueia         BOOLEAN  NOT NULL DEFAULT FALSE,
    putaway_automatico           BOOLEAN  NOT NULL DEFAULT TRUE,
    dias_tolerancia_vencimento   INTEGER  NOT NULL DEFAULT 30
                                     CHECK (dias_tolerancia_vencimento >= 0)
);

COMMENT ON TABLE  configuracoes_recebimento IS 'Configuração de comportamento do recebimento por armazém';
COMMENT ON COLUMN configuracoes_recebimento.divergencia_bloqueia
    IS 'Se TRUE: divergência na conferência bloqueia até aprovação do supervisor';
COMMENT ON COLUMN configuracoes_recebimento.putaway_automatico
    IS 'Se TRUE: sistema sugere endereço de destino após conferência';

-- Registra configuração padrão para novos armazéns
-- (substituída por configuração específica quando necessário)

-- -----------------------------------------------------------------------------
-- Ordens de Recebimento
-- -----------------------------------------------------------------------------
CREATE TABLE ordens_recebimento (
    id                       BIGSERIAL    PRIMARY KEY,
    armazem_id               BIGINT       NOT NULL,
    modalidade               VARCHAR(20)  NOT NULL,
    status                   VARCHAR(30)  NOT NULL DEFAULT 'AGUARDANDO_CHEGADA',
    documento_ref            VARCHAR(60),
    fornecedor_id            BIGINT,
    fornecedor_nome          VARCHAR(150),

    -- Snapshot da configuração no momento da criação
    -- (garante que mudanças futuras na config não afetam ordens em andamento)
    divergencia_bloqueia     BOOLEAN      NOT NULL DEFAULT FALSE,
    putaway_automatico       BOOLEAN      NOT NULL DEFAULT TRUE,
    dias_tolerancia_venc     INTEGER      NOT NULL DEFAULT 30,

    aprovada_por             VARCHAR(80),
    aprovada_em              TIMESTAMPTZ,
    observacoes              VARCHAR(500),
    criada_em                TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    iniciada_em              TIMESTAMPTZ,
    concluida_em             TIMESTAMPTZ,

    CONSTRAINT ck_ordem_modalidade CHECK (
        modalidade IN ('PEDIDO_COMPRA','NFE','CEGO')
    ),
    CONSTRAINT ck_ordem_status CHECK (
        status IN ('AGUARDANDO_CHEGADA','EM_CONFERENCIA','PENDENTE_APROVACAO',
                   'CONFERIDO','PUTAWAY_PENDENTE','CONCLUIDO','REJEITADO','CANCELADO')
    )
);

COMMENT ON TABLE  ordens_recebimento             IS 'Ordem de recebimento — ciclo completo de entrada de mercadoria';
COMMENT ON COLUMN ordens_recebimento.documento_ref IS 'Número do PO, chave da NF-e ou NULL para recebimento cego';
COMMENT ON COLUMN ordens_recebimento.divergencia_bloqueia
    IS 'Snapshot da configuração no momento da criação da ordem';

-- -----------------------------------------------------------------------------
-- Itens de Recebimento
-- -----------------------------------------------------------------------------
CREATE TABLE itens_recebimento (
    id                       BIGSERIAL    PRIMARY KEY,
    ordem_id                 BIGINT       NOT NULL REFERENCES ordens_recebimento(id),
    sku_id                   BIGINT       NOT NULL,
    descricao_sku            VARCHAR(200) NOT NULL,
    quantidade_esperada      INTEGER      CHECK (quantidade_esperada > 0),   -- NULL no cego
    quantidade_recebida      INTEGER      CHECK (quantidade_recebida >= 0),
    lote_numero              VARCHAR(50),
    lote_validade            DATE,
    endereco_destino_id      BIGINT,      -- definido no putaway (sem FK)
    status                   VARCHAR(20)  NOT NULL DEFAULT 'PENDENTE',
    motivo_rejeicao          VARCHAR(300),

    -- Sugestão de putaway calculada pelo PutawayStrategyService
    sugestao_endereco_id     BIGINT,
    sugestao_codigo          VARCHAR(20),
    sugestao_origem          VARCHAR(30),
    sugestao_justificativa   VARCHAR(200),

    conferido_em             TIMESTAMPTZ,

    CONSTRAINT ck_item_status CHECK (
        status IN ('PENDENTE','CONFERIDO','DIVERGENTE','REJEITADO')
    ),
    CONSTRAINT ck_item_rejeicao_consistente CHECK (
        (status != 'REJEITADO') OR (motivo_rejeicao IS NOT NULL)
    )
);

COMMENT ON TABLE  itens_recebimento                 IS 'Item individual dentro de uma ordem de recebimento';
COMMENT ON COLUMN itens_recebimento.quantidade_esperada
    IS 'NULL para recebimento cego — sem quantidade esperada pré-definida';
COMMENT ON COLUMN itens_recebimento.endereco_destino_id
    IS 'Endereço onde o item será guardado (referência ao Warehouse Structure, sem FK)';

-- -----------------------------------------------------------------------------
-- Índices operacionais
-- -----------------------------------------------------------------------------

-- Listagem de ordens por armazém e status (mais frequente)
CREATE INDEX idx_ordem_armazem_status
    ON ordens_recebimento (armazem_id, status);

-- Busca por documento (número do PO ou chave NF-e)
CREATE INDEX idx_ordem_documento
    ON ordens_recebimento (armazem_id, documento_ref)
    WHERE documento_ref IS NOT NULL;

-- Ordens pendentes de aprovação — fila do supervisor
CREATE INDEX idx_ordem_pendente_aprovacao
    ON ordens_recebimento (armazem_id)
    WHERE status = 'PENDENTE_APROVACAO';

-- Itens por ordem — padrão de acesso mais frequente no coletor
CREATE INDEX idx_item_ordem_status
    ON itens_recebimento (ordem_id, status);

-- Rastreabilidade por SKU — para relatórios de entrada
CREATE INDEX idx_item_sku
    ON itens_recebimento (sku_id);

-- Rastreabilidade por lote recebido
CREATE INDEX idx_item_lote
    ON itens_recebimento (lote_numero)
    WHERE lote_numero IS NOT NULL;
