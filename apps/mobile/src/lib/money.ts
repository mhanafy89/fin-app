/**
 * Money helpers for the client. Amounts travel as decimal strings ("350.50") and are never
 * converted to JavaScript numbers, so no floating-point rounding can occur (ADR 0002).
 */

export type MoneyDto = { amount: string; currency: string };

export type Language = 'en' | 'ar';

/** Minor-unit exponents of the MVP currencies (mirrors the server's currency table). */
export const CURRENCY_EXPONENTS: Record<string, number> = { EGP: 2, SAR: 2, USD: 2 };

export const SUPPORTED_CURRENCIES = Object.keys(CURRENCY_EXPONENTS);

const MAX_INTEGER_DIGITS = 12;

export type ParseResult =
  | { ok: true; amount: string }
  | { ok: false; error: 'empty' | 'invalid' | 'precision' | 'tooLarge' };

/**
 * Normalizes what a person types into a canonical decimal string. Accepts Arabic-Indic (٠–٩)
 * and Persian (۰–۹) digits, the Arabic decimal separator (٫), and ignores grouping separators
 * ("," and "٬") and spaces.
 */
export function parseAmountInput(input: string, currency: string): ParseResult {
  const exponent = CURRENCY_EXPONENTS[currency] ?? 2;
  const normalized = normalizeDigits(input)
    .replace(/[\s,٬]/g, '')
    .replace(/٫/g, '.');
  if (normalized === '') {
    return { ok: false, error: 'empty' };
  }
  const match = /^(\d+)(?:\.(\d*))?$/.exec(normalized);
  if (!match) {
    return { ok: false, error: 'invalid' };
  }
  const integer = match[1].replace(/^0+(?=\d)/, '');
  const fraction = (match[2] ?? '').replace(/0+$/, '');
  if (fraction.length > exponent) {
    return { ok: false, error: 'precision' };
  }
  if (integer.length > MAX_INTEGER_DIGITS) {
    return { ok: false, error: 'tooLarge' };
  }
  return { ok: true, amount: exponent === 0 ? integer : `${integer}.${fraction.padEnd(exponent, '0')}` };
}

export function normalizeDigits(input: string): string {
  return input
    .replace(/[٠-٩]/g, (d) => String(d.charCodeAt(0) - 0x0660))
    .replace(/[۰-۹]/g, (d) => String(d.charCodeAt(0) - 0x06f0));
}

const CURRENCY_LABELS: Record<Language, Record<string, string>> = {
  en: { EGP: 'EGP', SAR: 'SAR', USD: 'USD' },
  ar: { EGP: 'ج.م', SAR: 'ر.س', USD: 'دولار' },
};

export function currencyLabel(currency: string, language: Language): string {
  return CURRENCY_LABELS[language][currency] ?? currency;
}

const LRI = '⁦';
const PDI = '⁩';

/**
 * Formats a decimal string with Latin digits and comma grouping (ADR 0005). The number is
 * wrapped in Unicode isolates so the minus sign stays attached in right-to-left text.
 */
export function formatMoney(money: MoneyDto, language: Language): string {
  const negative = money.amount.startsWith('-');
  const [integer, fraction] = money.amount.replace(/^-/, '').split('.');
  const grouped = integer.replace(/\B(?=(\d{3})+(?!\d))/g, ',');
  const number = `${negative ? '-' : ''}${grouped}${fraction !== undefined ? `.${fraction}` : ''}`;
  const label = currencyLabel(money.currency, language);
  return language === 'ar' ? `${LRI}${number}${PDI} ${label}` : `${label} ${number}`;
}

export function isNegative(money: MoneyDto): boolean {
  return money.amount.startsWith('-') && /[1-9]/.test(money.amount);
}

/** Integer minor units of a canonical decimal string, as a BigInt (no floating point). */
export function toMinor(amount: string, currency: string): bigint {
  const exponent = CURRENCY_EXPONENTS[currency] ?? 2;
  const negative = amount.startsWith('-');
  const [integer, fraction = ''] = amount.replace(/^-/, '').split('.');
  const minor = BigInt(integer + fraction.padEnd(exponent, '0').slice(0, exponent));
  return negative ? -minor : minor;
}

/**
 * Preview of the executed rate (destination per 1 unit of source), truncated to `decimals`
 * places. Display only: the server stores the rate to 12 places and both amounts stay the facts.
 */
export function previewRate(sent: MoneyDto, received: MoneyDto, decimals = 4): string | null {
  const sentMinor = toMinor(sent.amount, sent.currency);
  const receivedMinor = toMinor(received.amount, received.currency);
  if (sentMinor <= 0n || receivedMinor <= 0n) return null;
  const sentExp = BigInt(CURRENCY_EXPONENTS[sent.currency] ?? 2);
  const receivedExp = BigInt(CURRENCY_EXPONENTS[received.currency] ?? 2);
  const scaled = (receivedMinor * 10n ** (sentExp + BigInt(decimals))) / (sentMinor * 10n ** receivedExp);
  const digits = scaled.toString().padStart(decimals + 1, '0');
  return `${digits.slice(0, digits.length - decimals)}.${digits.slice(digits.length - decimals)}`;
}

/** Like {@link parseAmountInput} but allows a leading minus (ASCII or U+2212), e.g. an overdrawn account. */
export function parseSignedAmountInput(input: string, currency: string): ParseResult {
  const trimmed = input.trim();
  const negative = /^[-−]/.test(trimmed);
  const result = parseAmountInput(negative ? trimmed.slice(1) : trimmed, currency);
  if (!result.ok || !negative || !/[1-9]/.test(result.amount)) return result;
  return { ok: true, amount: `-${result.amount}` };
}

/** Canonical decimal string for integer minor units. */
export function fromMinor(minor: bigint, currency: string): MoneyDto {
  const exponent = CURRENCY_EXPONENTS[currency] ?? 2;
  const negative = minor < 0n;
  const digits = (negative ? -minor : minor).toString().padStart(exponent + 1, '0');
  const amount = exponent === 0
    ? digits
    : `${digits.slice(0, digits.length - exponent)}.${digits.slice(digits.length - exponent)}`;
  return { amount: negative ? `-${amount}` : amount, currency };
}
