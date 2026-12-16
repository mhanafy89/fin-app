import { useQuery } from '@tanstack/react-query';
import { useRouter } from 'expo-router';
import { useTranslation } from 'react-i18next';

import { Amount, Body, Button, Card, ErrorView, Label, Loading, Row, Screen } from '@/components/ui';
import { api } from '@/lib/api';
import { displayDate } from '@/lib/dates';
import { useLanguage } from '@/lib/i18n';

export default function AccountsScreen() {
  const { t } = useTranslation();
  const { language } = useLanguage();
  const router = useRouter();
  const accounts = useQuery({ queryKey: ['accounts'], queryFn: api.listAccounts });

  return (
    <Screen>
      {accounts.isPending ? <Loading /> : accounts.error ? (
        <ErrorView error={accounts.error} onRetry={() => accounts.refetch()} />
      ) : accounts.data.length === 0 ? (
        <Body tone="secondary">{t('accounts.empty')}</Body>
      ) : (
        accounts.data.map((account) => (
          <Card key={account.id}>
            <Row>
              <Label>{account.name}</Label>
              <Amount money={account.balance} />
            </Row>
            <Body tone="secondary">
              {t(`accounts.types.${account.type}`)} · {t('accounts.lastReconciled', { date: displayDate(account.lastReconciledAt, language) })}
            </Body>
            {account.stale ? <Body tone="danger">{t('accounts.stale')}</Body> : null}
            <Button
              title={t('accounts.reconcile')}
              variant="secondary"
              onPress={() => router.push({ pathname: '/accounts/[id]/reconcile', params: { id: account.id } })}
            />
          </Card>
        ))
      )}
      <Button title={t('accounts.newAccount')} onPress={() => router.push('/accounts/new')} />
    </Screen>
  );
}
