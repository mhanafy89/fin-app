// Run with: npm test (uses Node's built-in test runner and TypeScript type stripping).
import assert from 'node:assert/strict';
import { describe, it } from 'node:test';

import {
  formatMoney, fromMinor, isNegative, parseAmountInput, parseSignedAmountInput, previewRate, toMinor,
} from './money.ts';

describe('parseAmountInput', () => {
  it('canonicalizes plain decimals to the currency exponent', () => {
    assert.deepEqual(parseAmountInput('350.5', 'EGP'), { ok: true, amount: '350.50' });
    assert.deepEqual(parseAmountInput('1000', 'SAR'), { ok: true, amount: '1000.00' });
    assert.deepEqual(parseAmountInput('007.10', 'USD'), { ok: true, amount: '7.10' });
    assert.deepEqual(parseAmountInput('12.', 'EGP'), { ok: true, amount: '12.00' });
  });

  it('accepts Arabic-Indic and Persian digits and the Arabic decimal separator', () => {
    assert.deepEqual(parseAmountInput('٣٥٠٫٥٠', 'EGP'), { ok: true, amount: '350.50' });
    assert.deepEqual(parseAmountInput('۱۲۳', 'SAR'), { ok: true, amount: '123.00' });
  });

  it('ignores grouping separators and spaces', () => {
    assert.deepEqual(parseAmountInput('1,234,567.89', 'EGP'), { ok: true, amount: '1234567.89' });
    assert.deepEqual(parseAmountInput('١٬٢٣٤', 'EGP'), { ok: true, amount: '1234.00' });
    assert.deepEqual(parseAmountInput(' 5 000 ', 'EGP'), { ok: true, amount: '5000.00' });
  });

  it('rejects extra precision instead of rounding', () => {
    assert.deepEqual(parseAmountInput('10.555', 'EGP'), { ok: false, error: 'precision' });
    assert.deepEqual(parseAmountInput('10.550', 'EGP'), { ok: true, amount: '10.55' });
  });

  it('rejects invalid, empty and oversized input', () => {
    assert.deepEqual(parseAmountInput('', 'EGP'), { ok: false, error: 'empty' });
    assert.deepEqual(parseAmountInput('-5', 'EGP'), { ok: false, error: 'invalid' });
    assert.deepEqual(parseAmountInput('1e3', 'EGP'), { ok: false, error: 'invalid' });
    assert.deepEqual(parseAmountInput('1.2.3', 'EGP'), { ok: false, error: 'invalid' });
    assert.deepEqual(parseAmountInput('1000000000000', 'EGP'), { ok: false, error: 'tooLarge' });
  });
});

describe('formatMoney', () => {
  it('formats English with the ISO code first', () => {
    assert.equal(formatMoney({ amount: '1649.50', currency: 'EGP' }, 'en'), 'EGP 1,649.50');
    assert.equal(formatMoney({ amount: '-25.00', currency: 'SAR' }, 'en'), 'SAR -25.00');
  });

  it('formats Arabic with an isolated number and a local currency label', () => {
    assert.equal(formatMoney({ amount: '1649.50', currency: 'EGP' }, 'ar'), '⁦1,649.50⁩ ج.م');
    assert.equal(formatMoney({ amount: '-25.00', currency: 'SAR' }, 'ar'), '⁦-25.00⁩ ر.س');
  });

  it('never changes the digits it is given', () => {
    assert.equal(formatMoney({ amount: '999999999999.99', currency: 'USD' }, 'en'), 'USD 999,999,999,999.99');
  });
});

describe('isNegative', () => {
  it('treats -0.00 as not negative', () => {
    assert.equal(isNegative({ amount: '-0.00', currency: 'EGP' }), false);
    assert.equal(isNegative({ amount: '-0.01', currency: 'EGP' }), true);
    assert.equal(isNegative({ amount: '0.00', currency: 'EGP' }), false);
  });
});

describe('previewRate', () => {
  it('divides in major units without floating point', () => {
    assert.equal(previewRate({ amount: '400.00', currency: 'SAR' }, { amount: '5280.00', currency: 'EGP' }), '13.2000');
    assert.equal(previewRate({ amount: '3.00', currency: 'SAR' }, { amount: '1.00', currency: 'USD' }), '0.3333');
    assert.equal(previewRate({ amount: '100.00', currency: 'USD' }, { amount: '375.00', currency: 'SAR' }, 2), '3.75');
  });

  it('returns null for zero amounts', () => {
    assert.equal(previewRate({ amount: '0.00', currency: 'SAR' }, { amount: '1.00', currency: 'EGP' }), null);
  });
});

describe('toMinor', () => {
  it('converts canonical decimals to integer minor units', () => {
    assert.equal(toMinor('350.50', 'EGP'), 35050n);
    assert.equal(toMinor('-0.05', 'EGP'), -5n);
    assert.equal(toMinor('999999999999.99', 'USD'), 99999999999999n);
  });
});

describe('parseSignedAmountInput', () => {
  it('accepts a leading minus in ASCII or U+2212 with Arabic-Indic digits', () => {
    assert.deepEqual(parseSignedAmountInput('-5', 'USD'), { ok: true, amount: '-5.00' });
    assert.deepEqual(parseSignedAmountInput('−١٢٫٥', 'EGP'), { ok: true, amount: '-12.50' });
    assert.deepEqual(parseSignedAmountInput('880.5', 'EGP'), { ok: true, amount: '880.50' });
  });

  it('normalizes negative zero and keeps the unsigned errors', () => {
    assert.deepEqual(parseSignedAmountInput('-0', 'EGP'), { ok: true, amount: '0.00' });
    assert.deepEqual(parseSignedAmountInput('-1.005', 'EGP'), { ok: false, error: 'precision' });
    assert.deepEqual(parseSignedAmountInput('--1', 'EGP'), { ok: false, error: 'invalid' });
  });
});

describe('fromMinor', () => {
  it('round-trips with toMinor', () => {
    for (const amount of ['0.00', '0.05', '-19.50', '999999999999.99', '-0.01']) {
      assert.equal(fromMinor(toMinor(amount, 'EGP'), 'EGP').amount, amount);
    }
  });
});
