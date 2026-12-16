-- Slice 2: own-account transfers and FX conversions (ADR 0007).

alter table txn drop constraint txn_type_check;
alter table txn add constraint txn_type_check
    check (type in ('OPENING_BALANCE', 'INCOME', 'EXPENSE', 'TRANSFER', 'CONVERSION'));

alter table journal_line drop constraint journal_line_system_account_check;
alter table journal_line add constraint journal_line_system_account_check
    check (system_account in ('OPENING_BALANCE_EQUITY', 'INCOME', 'EXPENSE', 'FX_CLEARING'));

-- Business facts of a transfer or conversion. The journal holds the movements; this row keeps
-- both native amounts, the derived executed rate and the link to an optional fee expense.
create table transfer_detail (
    txn_id                 uuid          primary key,
    user_id                uuid          not null,
    source_account_id      uuid          not null,
    source_currency        char(3)       not null,
    source_amount_minor    bigint        not null check (source_amount_minor > 0),
    destination_account_id uuid          not null,
    destination_currency   char(3)       not null,
    destination_amount_minor bigint      not null check (destination_amount_minor > 0),
    rate                   numeric(30, 12) not null check (rate > 0),
    rate_source            text          not null check (rate_source in ('EXECUTED')),
    fee_txn_id             uuid          unique,
    foreign key (txn_id, user_id) references txn (id, user_id),
    foreign key (source_account_id, user_id, source_currency) references account (id, user_id, currency),
    foreign key (destination_account_id, user_id, destination_currency) references account (id, user_id, currency),
    foreign key (fee_txn_id, user_id) references txn (id, user_id),
    check (source_account_id <> destination_account_id),
    -- A same-currency transfer moves an equal amount at rate 1.
    check (source_currency <> destination_currency
           or (source_amount_minor = destination_amount_minor and rate = 1))
);
create index transfer_detail_user_idx on transfer_detail (user_id);
