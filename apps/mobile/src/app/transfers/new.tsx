import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useRouter } from 'expo-router';
import { useRef, useState } from 'react';
import { Alert } from 'react-native';
import { useTranslation } from 'react-i18next';

import { Body, Button, Choice, ErrorView, Field, Loading, Screen, useErrorMessage } from '@/components/ui';
import { api, ApiError, newIdempotencyKey, type NewTransfer } from '@/lib/api';
import { isValidIsoDate, todayIso } from '@/lib/dates';
import { useLanguage } from '@/lib/i18n';
import { closeScreen } from '@/lib/navigation';
import { currencyLabel, formatMoney, parseAmountInput, previewRate } from '@/lib/money';

type FeeChoice = 'NONE' | 'SOURCE' | 'DESTINATION';
type Errors = Partial<Record<'from' | 'to' | 'sent' | 'received' | 'date' | 'fee' | 'feeCategory', string>>;

/** Own-account transfer (same currency) or conversion (different currencies), ADR 0007. */
export default function NewTransferScreen() {
  const { t } = useTranslation();
  const { language } = useLanguage();
  const router = useRouter();
  const queryClient = useQueryClient();
  const errorMessage = useErrorMessage();

  const accounts = useQuery({ queryKey: ['accounts'], queryFn: api.listAccounts });
  const categories = useQuery({ queryKey: ['categories'], queryFn: api.listCategories });

  const [fromId, setFromId] = useState<string | null>(null);
  const [toId, setToId] = useState<string | null>(null);
  const [sent, setSent] = useState('');
  const [received, setReceived] = useState('');
  const [date, setDate] = useState(todayIso());
  const [feeChoice, setFeeChoice] = useState<FeeChoice>('NONE');
  const [feeAmount, setFeeAmount] = useState('');
  const [feeCategoryId, setFeeCategoryId] = useState<string | null>(null);
  const [memo, setMemo] = useState('');
  const [errors, setErrors] = useState<Errors>({});
  // Kept while the form is unchanged, so a retried save cannot post the transfer twice.
  const key = useRef(newIdempotencyKey());

  const save = useMutation({
    mutationFn: (body: NewTransfer) => api.createTransfer(key.current, body),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['accounts'] });
      void queryClient.invalidateQueries({ queryKey: ['period'] });
      closeScreen(router);
    },
  });

  const edited = <T,>(setter: (v: T) => void) => (v: T) => {
    key.current = newIdempotencyKey();
    setter(v);
  };

  if (accounts.isPending || categories.isPending) return <Screen><Loading /></Screen>;
  if (accounts.error) return <Screen><ErrorView error={accounts.error} onRetry={() => accounts.refetch()} /></Screen>;
  if (categories.error) return <Screen><ErrorView error={categories.error} onRetry={() => categories.refetch()} /></Screen>;
  if (accounts.data.length < 2) return <Screen><Body>{t('transfer.needTwoAccounts')}</Body></Screen>;

  const from = accounts.data.find((a) => a.id === fromId) ?? null;
  const to = accounts.data.find((a) => a.id === toId) ?? null;
  const conversion = from !== null && to !== null && from.currency !== to.currency;
  const label = (currency: string) => currencyLabel(currency, language);

  const parsedSent = from ? parseAmountInput(sent, from.currency) : null;
  const parsedReceived = to && conversion ? parseAmountInput(received, to.currency) : null;
  const rate = from && to && parsedSent?.ok && parsedReceived?.ok
    ? previewRate({ amount: parsedSent.amount, currency: from.currency },
      { amount: parsedReceived.amount, currency: to.currency })
    : null;

  const buildRequest = (): NewTransfer | null => {
    const next: Errors = {};
    if (!from) next.from = t('errors.accountRequired');
    if (!to) next.to = t('errors.accountRequired');
    if (from && to && from.id === to.id) next.to = t('errors.sameAccount');
    if (parsedSent && !parsedSent.ok) next.sent = t(`errors.${parsedSent.error}`);
    if (parsedReceived && !parsedReceived.ok) next.received = t(`errors.${parsedReceived.error}`);
    if (!isValidIsoDate(date)) next.date = t('errors.dateInvalid');
    const feeAccount = feeChoice === 'SOURCE' ? from : feeChoice === 'DESTINATION' ? to : null;
    const parsedFee = feeAccount ? parseAmountInput(feeAmount, feeAccount.currency) : null;
    if (parsedFee && !parsedFee.ok) next.fee = t(`errors.${parsedFee.error}`);
    if (feeChoice !== 'NONE' && !feeCategoryId) next.feeCategory = t('errors.categoryRequired');
    setErrors(next);
    if (Object.keys(next).length > 0 || !from || !to || !parsedSent?.ok) return null;
    const destinationAmount = conversion
      ? (parsedReceived?.ok ? parsedReceived.amount : null)
      : parsedSent.amount;
    if (!destinationAmount) return null;
    return {
      sourceAccountId: from.id,
      sourceAmount: { amount: parsedSent.amount, currency: from.currency },
      destinationAccountId: to.id,
      destinationAmount: { amount: destinationAmount, currency: to.currency },
      fee: feeAccount && parsedFee?.ok && feeCategoryId
        ? {
          chargedTo: feeChoice as 'SOURCE' | 'DESTINATION',
          amount: { amount: parsedFee.amount, currency: feeAccount.currency },
          categoryId: feeCategoryId,
        }
        : null,
      effectiveDate: date,
      memo: memo.trim() || null,
      confirmOverAssign: false,
    };
  };

  const submit = (body: NewTransfer | null) => {
    if (!body) return;
    save.mutate(body, {
      onError: (e) => {
        if (e instanceof ApiError && e.code === 'OVER_ASSIGN') {
          const available = formatMoney(
            { amount: String(e.details.availableToAssign ?? '0'), currency: body.sourceAmount.currency }, language);
          Alert.alert(t('transfer.overAssignTitle'), t('transfer.overAssignBody', { available }), [
            { text: t('common.cancel'), style: 'cancel' },
            { text: t('transfer.convertAnyway'), style: 'destructive',
              onPress: () => submit({ ...body, confirmOverAssign: true }) },
          ]);
        }
      },
    });
  };

  const accountOptions = accounts.data.map((a) => ({ value: a.id, label: `${a.name} · ${label(a.currency)}` }));

  return (
    <Screen>
      <Choice label={t('transfer.from')} options={accountOptions} value={fromId} onChange={edited(setFromId)} />
      {errors.from ? <Body tone="danger">{errors.from}</Body> : null}
      <Choice label={t('transfer.to')} options={accountOptions.filter((o) => o.value !== fromId)}
        value={toId} onChange={edited(setToId)} />
      {errors.to ? <Body tone="danger">{errors.to}</Body> : null}

      <Field
        label={from ? `${t('transfer.sent')} (${label(from.currency)})` : t('transfer.sent')}
        hint={t('transfer.sentHint')}
        value={sent}
        onChangeText={edited(setSent)}
        keyboardType="decimal-pad"
        placeholder="0.00"
        error={errors.sent}
      />
      {conversion && from && to ? (
        <>
          <Field
            label={`${t('transfer.received')} (${label(to.currency)})`}
            value={received}
            onChangeText={edited(setReceived)}
            keyboardType="decimal-pad"
            placeholder="0.00"
            error={errors.received}
          />
          {rate ? <Body>{t('transfer.rate', { from: label(from.currency), rate, to: label(to.currency) })}</Body> : null}
          <Body tone="secondary">
            {t('transfer.conversionHint', { from: label(from.currency), to: label(to.currency) })}
          </Body>
        </>
      ) : from && to ? (
        <Body tone="secondary">{t('transfer.sameCurrencyHint')}</Body>
      ) : null}

      <Choice
        label={t('transfer.fee')}
        options={[
          { value: 'NONE' as const, label: t('transfer.noFee') },
          { value: 'SOURCE' as const, label: t('transfer.feeFromSource') },
          { value: 'DESTINATION' as const, label: t('transfer.feeFromDestination') },
        ]}
        value={feeChoice}
        onChange={edited(setFeeChoice)}
      />
      {feeChoice !== 'NONE' ? (
        <>
          <Field
            label={`${t('transfer.feeAmount')}${(feeChoice === 'SOURCE' ? from : to)
              ? ` (${label((feeChoice === 'SOURCE' ? from : to)!.currency)})` : ''}`}
            value={feeAmount}
            onChangeText={edited(setFeeAmount)}
            keyboardType="decimal-pad"
            placeholder="0.00"
            error={errors.fee}
          />
          {categories.data.length === 0 ? (
            <Body tone="secondary">{t('transaction.needCategory')}</Body>
          ) : (
            <Choice
              label={t('transfer.feeCategory')}
              options={categories.data.map((c) => ({ value: c.id, label: c.name }))}
              value={feeCategoryId}
              onChange={edited(setFeeCategoryId)}
            />
          )}
          {errors.feeCategory ? <Body tone="danger">{errors.feeCategory}</Body> : null}
        </>
      ) : null}

      <Field label={t('transaction.date')} value={date} onChangeText={edited(setDate)} error={errors.date}
        autoCapitalize="none" autoCorrect={false} />
      <Field label={`${t('transaction.memo')} ${t('common.optional')}`} value={memo} onChangeText={edited(setMemo)} />
      {save.error && !(save.error instanceof ApiError && save.error.code === 'OVER_ASSIGN')
        ? <Body tone="danger">{errorMessage(save.error)}</Body> : null}
      <Button title={t('transfer.save')} busy={save.isPending} onPress={() => submit(buildRequest())} />
    </Screen>
  );
}
