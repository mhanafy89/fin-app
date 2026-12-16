import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useLocalSearchParams, useRouter } from 'expo-router';
import { useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';

import { Amount, Body, Button, Card, ErrorView, Field, Label, Loading, Row, Screen, useErrorMessage } from '@/components/ui';
import { api, newIdempotencyKey } from '@/lib/api';
import { useLanguage } from '@/lib/i18n';
import { closeScreen } from '@/lib/navigation';
import { currencyLabel, fromMinor, parseSignedAmountInput, toMinor } from '@/lib/money';

/**
 * Reconcile a manual account to its actual balance (ADR 0008). The difference is previewed here
 * with integer math; the server recomputes it against the ledger when saving.
 */
export default function ReconcileScreen() {
  const { t } = useTranslation();
  const { language } = useLanguage();
  const router = useRouter();
  const queryClient = useQueryClient();
  const errorMessage = useErrorMessage();
  const { id } = useLocalSearchParams<{ id: string }>();

  const account = useQuery({ queryKey: ['accounts', id], queryFn: () => api.getAccount(id) });
  const [actual, setActual] = useState('');
  const [error, setError] = useState<string | undefined>();
  // Kept while the input is unchanged, so a retried save cannot post the adjustment twice.
  const key = useRef(newIdempotencyKey());

  const save = useMutation({
    mutationFn: (amount: string) =>
      api.reconcile(key.current, id, { amount, currency: account.data!.currency }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['accounts'] });
      void queryClient.invalidateQueries({ queryKey: ['period'] });
      closeScreen(router);
    },
  });

  if (account.isPending) return <Screen><Loading /></Screen>;
  if (account.error) return <Screen><ErrorView error={account.error} onRetry={() => account.refetch()} /></Screen>;

  const { currency, balance } = account.data;
  const label = currencyLabel(currency, language);
  const parsed = actual.trim() === '' ? null : parseSignedAmountInput(actual, currency);
  const difference = parsed?.ok
    ? toMinor(parsed.amount, currency) - toMinor(balance.amount, currency)
    : null;

  const submit = () => {
    const result = parseSignedAmountInput(actual, currency);
    if (!result.ok) {
      setError(t(`errors.${result.error}`));
      return;
    }
    setError(undefined);
    save.mutate(result.amount);
  };

  return (
    <Screen>
      <Card>
        <Label secondary>{account.data.name}</Label>
        <Row>
          <Body>{t('reconcile.appBalance')}</Body>
          <Amount money={balance} />
        </Row>
      </Card>
      <Field
        label={t('reconcile.actual', { currency: label })}
        hint={t('reconcile.actualHint')}
        value={actual}
        onChangeText={(value) => {
          key.current = newIdempotencyKey();
          setActual(value);
        }}
        keyboardType="numbers-and-punctuation"
        placeholder={balance.amount}
        error={error}
      />
      {difference === null ? null : difference === 0n ? (
        <Body tone="secondary">{t('reconcile.matches')}</Body>
      ) : (
        <Card>
          <Row>
            <Label>{t('reconcile.adjustment')}</Label>
            <Amount money={fromMinor(difference, currency)} />
          </Row>
          <Body tone="secondary">{t('reconcile.adjustmentHint', { currency: label })}</Body>
        </Card>
      )}
      {save.error ? <Body tone="danger">{errorMessage(save.error)}</Body> : null}
      <Button
        title={difference === 0n ? t('reconcile.confirm') : t('reconcile.save')}
        busy={save.isPending}
        onPress={submit}
      />
    </Screen>
  );
}
