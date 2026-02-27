-- =============================================================================
-- V3__picking_initial.sql
-- Flyway migration — contexto Picking
--
-- Depende de: V1, V2
-- Sem FK para outros contextos — mesma decisão arquitetural do Inventory.
-- =============================================================================

-- -----------------------------------------------------------------------------
-- Ondas de Separação
-- -----------------------------------------------------------------------------
CREATE TABLE ondas_separacao (
    id           BIGSERIAL    PRIMARY KEY,
    armazem_id   BIGINT       NOT NULL,
    operador_id  BIGINT,
    modo         VARCHAR(20)  NOT NULL,
    status       VARCHAR(20)  NOT NULL DEFAULT 'RASCUNHO',
    pedidos_ref  TEXT         NOT NULL,   -- JSON array: '["PED-001","PED-002"]'
    criada_em    TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    iniciada_em  TIMESTAMPTZ,
    concluida_em TIMESTAMPTZ,

    CONSTRAINT ck_onda_modo   CHECK (modo   IN ('PEDIDO_UNICO','WAVE')),
    CONSTRAINT ck_onda_status CHECK (status IN ('RASCUNHO','CONFIRMADA','EM_ANDAMENTO','CONCLUIDA','CANCELADA'))
);

COMMENT ON TABLE  ondas_separacao            IS 'Onda de separação — agrupa pedidos em um roteiro de picking';
COMMENT ON COLUMN ondas_separacao.modo       IS 'PEDIDO_UNICO: um pedido por onda | WAVE: múltiplos pedidos consolidados';
COMMENT ON COLUMN ondas_separacao.pedidos_ref IS 'JSON array com as referências dos pedidos incluídos na onda';

-- -----------------------------------------------------------------------------
-- Tarefas de Picking
-- -----------------------------------------------------------------------------
CREATE TABLE tarefas_picking (
    id                               BIGSERIAL    PRIMARY KEY,
    onda_id                          BIGINT       NOT NULL REFERENCES ondas_separacao(id),
    sequencia                        SMALLINT     NOT NULL,
    endereco_id                      BIGINT       NOT NULL,
    codigo_endereco                  VARCHAR(20)  NOT NULL,
    sku_id                           BIGINT       NOT NULL,
    lote_numero                      VARCHAR(50)  NOT NULL,
    lote_validade                    VARCHAR(10),
    posicao_estoque_id               BIGINT       NOT NULL,
    quantidade_solicitada            INTEGER      NOT NULL CHECK (quantidade_solicitada > 0),
    quantidade_coletada              INTEGER      CHECK (quantidade_coletada >= 0),
    instrucoes                       TEXT         NOT NULL,  -- JSON array de InstrucaoColeta
    status                           VARCHAR(25)  NOT NULL DEFAULT 'PENDENTE',
    divergencia_motivo               VARCHAR(30),
    divergencia_quantidade_encontrada INTEGER,
    divergencia_observacao           VARCHAR(500),
    divergencia_registrada_em        TIMESTAMPTZ,
    iniciada_em                      TIMESTAMPTZ,
    concluida_em                     TIMESTAMPTZ,

    CONSTRAINT ck_tarefa_status CHECK (
        status IN ('PENDENTE','EM_COLETA','COLETADA','DIVERGENTE','NAO_ENCONTRADO')
    ),
    CONSTRAINT ck_tarefa_divergencia_consistente CHECK (
        (divergencia_motivo IS NULL AND divergencia_quantidade_encontrada IS NULL)
        OR
        (divergencia_motivo IS NOT NULL AND divergencia_quantidade_encontrada IS NOT NULL)
    )
);

COMMENT ON TABLE  tarefas_picking                        IS 'Uma parada no roteiro — operador coleta neste endereço';
COMMENT ON COLUMN tarefas_picking.sequencia              IS 'Ordem de visita no roteiro S-shape otimizado';
COMMENT ON COLUMN tarefas_picking.instrucoes             IS 'JSON: lista de pedidos e quantidades a distribuir neste endereço';
COMMENT ON COLUMN tarefas_picking.posicao_estoque_id     IS 'Referência à PosicaoEstoque do Inventory (sem FK)';

-- -----------------------------------------------------------------------------
-- Índices operacionais
-- -----------------------------------------------------------------------------

-- Listagem de ondas por armazém e status (painel do supervisor)
CREATE INDEX idx_onda_armazem_status
    ON ondas_separacao (armazem_id, status);

-- Onda ativa de um operador — consultada a cada leitura do coletor
CREATE INDEX idx_onda_operador_em_andamento
    ON ondas_separacao (operador_id)
    WHERE status = 'EM_ANDAMENTO';

-- Roteiro do operador — busca sequencial das tarefas
CREATE INDEX idx_tarefa_onda_pendente
    ON tarefas_picking (onda_id, sequencia)
    WHERE status = 'PENDENTE';

-- Tarefas por endereço — útil para supervisor ver o que está pendente num corredor
CREATE INDEX idx_tarefa_endereco_pendente
    ON tarefas_picking (endereco_id)
    WHERE status IN ('PENDENTE', 'EM_COLETA');

-- Divergências — para relatório de acuracidade
CREATE INDEX idx_tarefa_divergencias
    ON tarefas_picking (onda_id)
    WHERE status IN ('DIVERGENTE', 'NAO_ENCONTRADO');
