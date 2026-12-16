import { randomUUID } from 'expo-crypto';

import type { MoneyDto } from './money';

/**
 * Thin client for the finapp API. In development it obtains a token from the dev-only
 * `/dev/token` endpoint; production will use the OIDC provider chosen later (ADR 0006).
 */
const BASE_URL = process.env.EXPO_PUBLIC_API_URL ?? 'http://localhost:8080';
const DEV_SUBJECT = process.env.EXPO_PUBLIC_DEV_SUBJECT ?? 'dev-user';

export type AccountType = 'CASH' | 'BANK' | 'WALLET' | 'OTHER';

export type Account = {
  id: string;
  name: string;
  type: AccountType;
  kind: 'ASSET' | 'LIABILITY';
  currency: string;
  balance: MoneyDto;
  createdAt: string;
  /** Latest reconciliation, or creation when the opening balance is the last stated balance. */
  lastReconciledAt: string;
  stale: boolean;
};

export type Reconciliation = {
  id: string;
  accountId: string;
  reconciledAt: string;
  effectiveDate: string;
  ledgerBalance: MoneyDto;
  actualBalance: MoneyDto;
  adjustment: MoneyDto;
  adjustmentTransactionId: string | null;
};

export type Category = { id: string; name: string };

export type CategoryLine = {
  categoryId: string;
  name: string;
  assigned: MoneyDto;
  activity: MoneyDto;
  available: MoneyDto;
};

export type BudgetPeriod = {
  periodStart: string;
  periodEnd: string;
  currency: string;
  editable: boolean;
  availableToAssign: MoneyDto;
  categories: CategoryLine[];
  totalAssigned: MoneyDto;
  totalActivity: MoneyDto;
  totalAvailable: MoneyDto;
};

export type NewTransaction = {
  type: 'INCOME' | 'EXPENSE';
  accountId: string;
  amount: MoneyDto;
  effectiveDate: string;
  categoryId: string | null;
  payee: string | null;
  memo: string | null;
};

export type NewTransfer = {
  sourceAccountId: string;
  sourceAmount: MoneyDto;
  destinationAccountId: string;
  destinationAmount: MoneyDto;
  fee: { chargedTo: 'SOURCE' | 'DESTINATION'; amount: MoneyDto; categoryId: string } | null;
  effectiveDate: string;
  memo: string | null;
  confirmOverAssign: boolean;
};

export type Transfer = Omit<NewTransfer, 'fee' | 'confirmOverAssign'> & {
  id: string;
  kind: 'TRANSFER' | 'CONVERSION';
  rate: string;
  rateSource: string;
  fee: { transactionId: string; accountId: string; amount: MoneyDto; categoryId: string } | null;
  createdAt: string;
};

export class ApiError extends Error {
  constructor(
    readonly status: number,
    readonly code: string,
    message: string,
    readonly details: Record<string, unknown> = {},
  ) {
    super(message);
  }
}

let token: string | null = null;

async function fetchDevToken(): Promise<string> {
  const response = await fetch(`${BASE_URL}/dev/token`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ subject: DEV_SUBJECT }),
  });
  if (!response.ok) {
    throw new ApiError(response.status, 'AUTH_FAILED', 'Could not obtain a development token');
  }
  const body = (await response.json()) as { accessToken: string };
  return body.accessToken;
}

type RequestOptions = { method?: 'GET' | 'POST' | 'PUT'; body?: unknown; idempotencyKey?: string };

async function request<T>(path: string, options: RequestOptions = {}, retried = false): Promise<T> {
  token ??= await fetchDevToken();
  const headers: Record<string, string> = { Authorization: `Bearer ${token}` };
  if (options.body !== undefined) headers['Content-Type'] = 'application/json';
  if (options.idempotencyKey) headers['Idempotency-Key'] = options.idempotencyKey;

  let response: Response;
  try {
    response = await fetch(`${BASE_URL}${path}`, {
      method: options.method ?? 'GET',
      headers,
      body: options.body === undefined ? undefined : JSON.stringify(options.body),
    });
  } catch {
    throw new ApiError(0, 'NETWORK', 'Network request failed');
  }
  if (response.status === 401 && !retried) {
    // Dev tokens die when the API restarts; fetch a new one once.
    token = null;
    return request<T>(path, options, true);
  }
  const text = await response.text();
  const body = text ? JSON.parse(text) : undefined;
  if (!response.ok) {
    const { code, detail, ...details } = (body ?? {}) as { code?: string; detail?: string };
    throw new ApiError(response.status, code ?? 'HTTP_' + response.status, detail ?? 'Request failed', details);
  }
  return body as T;
}

export const newIdempotencyKey = (): string => randomUUID();

export const api = {
  listAccounts: () => request<Account[]>('/api/accounts'),
  getAccount: (id: string) => request<Account>(`/api/accounts/${encodeURIComponent(id)}`),
  reconcile: (key: string, accountId: string, actualBalance: MoneyDto) =>
    request<Reconciliation>(`/api/accounts/${encodeURIComponent(accountId)}/reconciliations`,
      { method: 'POST', body: { actualBalance }, idempotencyKey: key }),
  createAccount: (
    key: string,
    body: { name: string; type: AccountType; currency: string; openingBalance: MoneyDto | null },
  ) => request<Account>('/api/accounts', { method: 'POST', body, idempotencyKey: key }),
  listCategories: () => request<Category[]>('/api/categories'),
  createCategory: (key: string, name: string) =>
    request<Category>('/api/categories', { method: 'POST', body: { name }, idempotencyKey: key }),
  createTransaction: (key: string, body: NewTransaction) =>
    request<unknown>('/api/transactions', { method: 'POST', body, idempotencyKey: key }),
  createTransfer: (key: string, body: NewTransfer) =>
    request<Transfer>('/api/transfers', { method: 'POST', body, idempotencyKey: key }),
  getPeriod: (periodStart: string, currency: string) =>
    request<BudgetPeriod>(`/api/budget/periods/${periodStart}?currency=${encodeURIComponent(currency)}`),
  assign: (periodStart: string, categoryId: string, amount: MoneyDto, confirmOverAssign: boolean) =>
    request<BudgetPeriod>(`/api/budget/periods/${periodStart}/categories/${categoryId}/assigned`, {
      method: 'PUT',
      body: { amount, confirmOverAssign },
    }),
};
