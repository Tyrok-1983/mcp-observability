-- Demo-фикстуры: PostgreSQL, эмулирующий ReplacingMergeTree-семантику ClickHouse.
-- Дубли версий (тот же ключ, разные version) и надгробия (deleted=1) присутствуют.
-- Агент, забывший FINAL WHERE deleted=0, увидит дубли — это учебный момент.

CREATE TABLE IF NOT EXISTS ch_payments (
                                           payment_id TEXT,
                                           order_id   TEXT,
                                           user_id    TEXT,
                                           amount_minor BIGINT,
                                           currency   TEXT,
                                           status     TEXT,
                                           created_at TIMESTAMPTZ,
                                           version    BIGINT,        -- ReplacingMergeTree: порядок версий
                                           deleted    INT DEFAULT 0  -- надгробие (аналог deleted=1)
);

-- Живые + дубли версий:
INSERT INTO ch_payments VALUES
                            ('p-1','o-1','u-1',150000,'RUB','COMPLETED','2025-11-01T10:00:00Z',1,0),
                            ('p-1','o-1','u-1',150000,'RUB','COMPLETED','2025-11-01T10:00:00Z',2,0),
                            ('p-2','o-2','u-2',80000,'RUB','COMPLETED','2025-11-02T12:00:00Z',1,0),
                            ('p-2','o-2','u-2',80000,'RUB','COMPLETED','2025-11-02T12:00:00Z',2,0),
                            ('p-3','o-3','u-1',120000,'RUB','FAILED','2025-11-03T09:00:00Z',1,0),
                            ('p-4','o-4','u-3',99000,'RUB','COMPLETED','2025-11-04T14:00:00Z',1,0),
                            -- Надгробие: p-5 удалён
                            ('p-5','o-5','u-2',50000,'RUB','COMPLETED','2025-11-05T08:00:00Z',1,1),
                            ('p-5','o-5','u-2',50000,'RUB','COMPLETED','2025-11-05T08:00:00Z',2,1);

CREATE TABLE IF NOT EXISTS ch_agg_daily_revenue (
                                                    day DATE, currency TEXT, revenue_minor BIGINT
);
INSERT INTO ch_agg_daily_revenue VALUES
                                     ('2025-11-01','RUB',150000),
                                     ('2025-11-02','RUB',80000),
                                     ('2025-11-03','RUB',0),
                                     ('2025-11-04','RUB',99000);

CREATE TABLE IF NOT EXISTS ch_agg_top_users (
                                                user_id TEXT, total_minor BIGINT, cnt INT
);
INSERT INTO ch_agg_top_users VALUES
                                 ('u-1',270000,3), ('u-2',80000,2), ('u-3',99000,1);

-- Inbox для durable idempotency demo PaymentStubServer:
CREATE TABLE IF NOT EXISTS payment_inbox (
                                             idempotency_key TEXT PRIMARY KEY,
                                             order_id TEXT, user_id TEXT,
                                             amount_minor BIGINT, currency TEXT,
                                             status TEXT,             -- PENDING | COMPLETED | FAILED
                                             payment_id TEXT,
                                             created_at TIMESTAMPTZ DEFAULT now()
    );

-- Аналог таблицы payments в ClickHouse: вьюха возвращает сырые строки —
-- дубли версий и надгробия видны, если агент забыл FINAL WHERE deleted = 0.
-- Семантику FINAL эмулирует DemoClickHouseSource (Postgres не знает слова FINAL).
CREATE VIEW payments AS
SELECT payment_id, order_id, user_id, amount_minor, currency, status, created_at, version, deleted
FROM ch_payments;
