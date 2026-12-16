import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useRouter } from 'expo-router';
import { useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';

import { Body, Button, Choice, ErrorView, Field, Loading, Screen, useErrorMessage } from '@/components/ui';
import { api, newIdempotencyKey, type NewTransaction } from '@/lib/api';
import { isValidIsoDate, todayIso } from '@/lib/dates';
import { useLanguage } from '@/lib/i18n';
import { closeScreen } from '@/lib/navigation';
import { currencyLabel, parseAmountInput } from '@/lib/money';

type EntryType = NewTransaction['type'];
type Errors = Partial<Record<'account' | 'amount' | 'date' | 'category', string>>;

export default function NewTransactionScreen() {
  const { t } = useTranslation();
  const { language } = useLanguage();
  const router = useRouter();
  const queryClient = useQueryClient();
  const errorMessage = useErrorMessage();

  const accounts = useQuery({ queryKey: ['accounts'], queryFn: api.listAccounts });
  const categories = useQuery({ queryKey: ['categories'], queryFn: api.listCategories });

  const [type, setType] = useState<EntryType>('EXPENSE');
  const [accountId, setAccountId] = useState<string | null>(null);
  const [amount, setAmount] = useState('');
  const [date, setDate] = useState(todayIso());
  const [categoryId, setCategoryId] = useState<string | null>(null);
  const [payee, setPayee] = useState('');
  const [memo, setMemo] = useState('');
  const [errors, setErrors] = useState<Errors>({});
  // Kept while the form is unchanged, so a retried save cannot post the transaction twice.
  const key = useRef(newIdempotencyKey());

  const save = useMutation({
    mutationFn: (body: NewTransaction) => api.createTransaction(key.current, body),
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
  if (accounts.data.length === 0) return <Screen><Body>{t('transaction.needAccount')}</Body></Screen>;

  const account = accounts.data.find((a) => a.id === accountId) ?? null;

  const submit = () => {
    const next: Errors = {};
    let parsedAmount: string | null = null;
    if (!account) next.account = t('errors.accountRequired');
    else {
      const parsed = parseAmountInput(amount, account.currency);
      if (parsed.ok) parsedAmount = parsed.amount;
      else next.amount = t(`errors.${parsed.error}`);
    }
    if (!isValidIsoDate(date)) next.date = t('errors.dateInvalid');
    if (type === 'EXPENSE' && !categoryId) next.category = t('errors.categoryRequired');
    setErrors(next);
    if (Object.keys(next).length > 0 || !account || !parsedAmount) return;
    save.mutate({
      type,
      accountId: account.id,
      amount: { amount: parsedAmount, currency: account.currency },
      effectiveDate: date,
      categoryId: type === 'EXPENSE' ? categoryId : null,
      payee: payee.trim() || null,
      memo: memo.trim() || null,
    });
  };

  return (
    <Screen>
      <Choice
        options={[
          { value: 'EXPENSE' as const, label: t('transaction.expense') },
          { value: 'INCOME' as const, label: t('transaction.income') },
        ]}
        value={type}
        onChange={edited(setType)}
      />
      <Choice
        label={t('transaction.account')}
        options={accounts.data.map((a) => ({ value: a.id, label: `${a.name} · ${currencyLabel(a.currency, language)}` }))}
        value={accountId}
        onChange={edited(setAccountId)}
      />
      {errors.account ? <Body tone="danger">{errors.account}</Body> : null}
      <Field
        label={account ? `${t('transaction.amount')} (${currencyLabel(account.currency, language)})` : t('transaction.amount')}
        value={amount}
        onChangeText={edited(setAmount)}
        keyboardType="decimal-pad"
        placeholder="0.00"
        error={errors.amount}
      />
      <Field label={t('transaction.date')} value={date} onChangeText={edited(setDate)} error={errors.date}
        autoCapitalize="none" autoCorrect={false} />
      {type === 'EXPENSE' ? (
        categories.data.length === 0 ? (
          <Body tone="secondary">{t('transaction.needCategory')}</Body>
        ) : (
          <>
            <Choice
              label={t('transaction.category')}
              options={categories.data.map((c) => ({ value: c.id, label: c.name }))}
              value={categoryId}
              onChange={edited(setCategoryId)}
            />
            {errors.category ? <Body tone="danger">{errors.category}</Body> : null}
          </>
        )
      ) : null}
      <Field label={`${t('transaction.payee')} ${t('common.optional')}`} value={payee} onChangeText={edited(setPayee)} />
      <Field label={`${t('transaction.memo')} ${t('common.optional')}`} value={memo} onChangeText={edited(setMemo)} multiline />
      {save.error ? <Body tone="danger">{errorMessage(save.error)}</Body> : null}
      <Button title={t('transaction.save')} busy={save.isPending} onPress={submit} />
    </Screen>
  );
}
