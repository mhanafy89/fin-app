-- Slice 3: reconciling manual account balances (ADR 0008).

alter table txn drop constraint txn_type_check;
alter table txn add constraint txn_type_check
    check (type in ('OPENING_BALANCE', 'INCOME', 'EXPENSE', 'TRANSFER', 'CONVERSION', 'ADJUSTMENT'));

alter table journal_line drop constraint journal_line_system_account_check;
alter table journal_line add constraint journal_line_system_account_check
    check (system_account in ('OPENING_BALANCE_EQUITY', 'INCOME', 'EXPENSE', 'FX_CLEARING', 'BALANCE_ADJUSTMENT'));

create table reconciliation (
    id                   uuid primary key,
    user_id              uuid        not null,
    account_id           uuid        not null,
    currency             char(3)     not null,
    reconciled_at        timestamptz not null,
    effective_date       date        not null,
    ledger_balance_minor bigint      not null,
    actual_balance_minor bigint      not null,
    adjustment_txn_id    uuid unique,
    created_at           timestamptz not null default clock_timestamp(),
    foreign key (account_id, user_id, currency) references account (id, user_id, currency),
    foreign key (adjustment_txn_id, user_id) references txn (id, user_id),
    -- An adjustment exists exactly when the balances differ.
    check ((actual_balance_minor = ledger_balance_minor) = (adjustment_txn_id is null))
);

create index reconciliation_account_idx on reconciliation (account_id, reconciled_at desc, created_at desc);

create function reconciliation_immutable_trg() returns trigger
    language plpgsql as
$$
begin
    raise exception 'reconciliation is append-only' using errcode = '55000';
end;
$$;

create trigger reconciliation_immutable
    before update or delete on reconciliation
    for each row execute function reconciliation_immutable_trg();
