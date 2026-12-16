import { useMutation, useQueryClient } from '@tanstack/react-query';
import { useRouter } from 'expo-router';
import { useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';

import { Body, Button, Choice, Field, Screen, useErrorMessage } from '@/components/ui';
import { api, newIdempotencyKey, type AccountType } from '@/lib/api';
import { useLanguage } from '@/lib/i18n';
import { closeScreen } from '@/lib/navigation';
import { currencyLabel, parseAmountInput, SUPPORTED_CURRENCIES } from '@/lib/money';

const TYPES: AccountType[] = ['CASH', 'BANK', 'WALLET', 'OTHER'];

export default function NewAccountScreen() {
  const { t } = useTranslation();
  const { language } = useLanguage();
  const router = useRouter();
  const queryClient = useQueryClient();
  const errorMessage = useErrorMessage();

  const [name, setName] = useState('');
  const [type, setType] = useState<AccountType>('CASH');
  const [currency, setCurrency] = useState('EGP');
  const [opening, setOpening] = useState('');
  const [errors, setErrors] = useState<{ name?: string; opening?: string }>({});
  // One key per filled-in form: a retry after a timeout cannot create a second account.
  const key = useRef(newIdempotencyKey());

  const create = useMutation({
    mutationFn: (body: Parameters<typeof api.createAccount>[1]) => api.createAccount(key.current, body),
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

  const submit = () => {
    const next: typeof errors = {};
    if (name.trim() === '') next.name = t('errors.nameRequired');
    let openingBalance = null;
    if (opening.trim() !== '') {
      const parsed = parseAmountInput(opening, currency);
      if (parsed.ok) openingBalance = { amount: parsed.amount, currency };
      else next.opening = t(`errors.${parsed.error}`);
    }
    setErrors(next);
    if (Object.keys(next).length === 0) {
      create.mutate({ name: name.trim(), type, currency, openingBalance });
    }
  };

  return (
    <Screen>
      <Field label={t('accounts.name')} value={name} onChangeText={edited(setName)} error={errors.name} />
      <Choice
        label={t('accounts.type')}
        options={TYPES.map((value) => ({ value, label: t(`accounts.types.${value}`) }))}
        value={type}
        onChange={edited(setType)}
      />
      <Choice
        label={t('accounts.currency')}
        options={SUPPORTED_CURRENCIES.map((value) => ({ value, label: currencyLabel(value, language) }))}
        value={currency}
        onChange={edited(setCurrency)}
      />
      <Field
        label={`${t('accounts.openingBalance')} ${t('common.optional')}`}
        value={opening}
        onChangeText={edited(setOpening)}
        keyboardType="decimal-pad"
        placeholder="0.00"
        hint={t('accounts.openingHint')}
        error={errors.opening}
      />
      {create.error ? <Body tone="danger">{errorMessage(create.error)}</Body> : null}
      <Button title={t('accounts.create')} busy={create.isPending} onPress={submit} />
    </Screen>
  );
}
