import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useRouter } from 'expo-router';
import { useMemo, useRef, useState } from 'react';
import { Alert, Modal, Pressable, StyleSheet, View } from 'react-native';
import { useTranslation } from 'react-i18next';

import { Amount, Body, Button, Card, Choice, ErrorView, Field, Label, Loading, Row, Screen, useErrorMessage } from '@/components/ui';
import { useTheme } from '@/hooks/use-theme';
import { api, ApiError, newIdempotencyKey, type BudgetPeriod, type CategoryLine } from '@/lib/api';
import { addMonths, monthLabel, monthStart, todayIso } from '@/lib/dates';
import { useLanguage } from '@/lib/i18n';
import { currencyLabel, formatMoney, isNegative, parseAmountInput } from '@/lib/money';

/** The monthly plan: available to assign plus each category's assigned, activity and available. */
export default function PlanScreen() {
  const { t } = useTranslation();
  const router = useRouter();
  const { language } = useLanguage();
  const [period, setPeriod] = useState(() => monthStart(todayIso()));
  const [selectedCurrency, setCurrency] = useState<string | null>(null);
  const [editing, setEditing] = useState<CategoryLine | null>(null);

  const accounts = useQuery({ queryKey: ['accounts'], queryFn: api.listAccounts });
  const pools = useMemo(
    () => [...new Set((accounts.data ?? []).map((a) => a.currency))],
    [accounts.data],
  );
  const currency = selectedCurrency && pools.includes(selectedCurrency) ? selectedCurrency : (pools[0] ?? null);

  const budget = useQuery({
    queryKey: ['period', period, currency],
    queryFn: () => api.getPeriod(period, currency!),
    enabled: currency !== null,
  });

  if (accounts.isPending) return <Screen><Loading /></Screen>;
  if (accounts.error) return <Screen><ErrorView error={accounts.error} onRetry={() => accounts.refetch()} /></Screen>;

  const months = t('months', { returnObjects: true }) as string[];

  return (
    <Screen>
      {pools.length === 0 ? (
        <Card>
          <Body>{t('plan.noAccounts')}</Body>
          <Button title={t('accounts.newAccount')} onPress={() => router.push('/accounts/new')} />
        </Card>
      ) : (
        <>
          <Row>
            <Pressable accessibilityRole="button" accessibilityLabel="previous month" hitSlop={12}
              onPress={() => setPeriod((p) => addMonths(p, -1))}>
              <Label>{language === 'ar' ? '›' : '‹'}</Label>
            </Pressable>
            <Label>{monthLabel(period, months)}</Label>
            <Pressable accessibilityRole="button" accessibilityLabel="next month" hitSlop={12}
              onPress={() => setPeriod((p) => addMonths(p, 1))}>
              <Label>{language === 'ar' ? '‹' : '›'}</Label>
            </Pressable>
          </Row>

          {pools.length > 1 && currency ? (
            <Choice
              options={pools.map((c) => ({ value: c, label: currencyLabel(c, language) }))}
              value={currency}
              onChange={setCurrency}
            />
          ) : null}

          {budget.isPending ? <Loading /> : budget.error ? (
            <ErrorView error={budget.error} onRetry={() => budget.refetch()} />
          ) : (
            <PlanBody period={budget.data} onEdit={setEditing} />
          )}

          <Row>
            <View style={styles.flex}>
              <Button title={t('plan.accounts')} variant="secondary" onPress={() => router.push('/accounts')} />
            </View>
            <View style={styles.flex}>
              <Button title={t('plan.addTransaction')} onPress={() => router.push('/transactions/new')} />
            </View>
          </Row>
          <Button title={t('plan.transfer')} variant="secondary" onPress={() => router.push('/transfers/new')} />
        </>
      )}
      {editing && budget.data ? (
        <AssignModal line={editing} period={budget.data} onClose={() => setEditing(null)} />
      ) : null}
    </Screen>
  );
}

function PlanBody({ period, onEdit }: { period: BudgetPeriod; onEdit: (line: CategoryLine) => void }) {
  const { t } = useTranslation();
  const colors = useTheme();
  const overAssigned = isNegative(period.availableToAssign);
  return (
    <>
      <Card>
        <Label secondary>{t('plan.availableToAssign')}</Label>
        <Amount money={period.availableToAssign} size="large" />
        {overAssigned ? <Body tone="danger">{t('plan.overAssigned')}</Body> : null}
      </Card>
      {!period.editable ? <Body tone="secondary">{t('plan.readOnly')}</Body> : null}

      {period.categories.length === 0 ? <Body tone="secondary">{t('plan.noCategories')}</Body> : null}
      {period.categories.map((line) => (
        <Pressable
          key={line.categoryId}
          accessibilityRole="button"
          disabled={!period.editable}
          onPress={() => onEdit(line)}
          style={[styles.category, { backgroundColor: colors.backgroundElement }]}>
          <Row>
            <Label>{line.name}</Label>
            <Amount money={line.available} />
          </Row>
          <Row>
            <Body tone="secondary">{t('plan.assigned')}</Body>
            <Amount money={line.assigned} />
          </Row>
          <Row>
            <Body tone="secondary">{t('plan.activity')}</Body>
            <Amount money={line.activity} />
          </Row>
        </Pressable>
      ))}
      {period.categories.length > 0 ? (
        <Row>
          <Label>{t('plan.total')} · {t('plan.available')}</Label>
          <Amount money={period.totalAvailable} />
        </Row>
      ) : null}
      {period.editable ? <AddCategory /> : null}
    </>
  );
}

function AddCategory() {
  const { t } = useTranslation();
  const errorMessage = useErrorMessage();
  const queryClient = useQueryClient();
  const [name, setName] = useState('');
  const key = useRef(newIdempotencyKey());
  const create = useMutation({
    mutationFn: (value: string) => api.createCategory(key.current, value),
    onSuccess: () => {
      key.current = newIdempotencyKey();
      setName('');
      void queryClient.invalidateQueries({ queryKey: ['period'] });
      void queryClient.invalidateQueries({ queryKey: ['categories'] });
    },
  });
  return (
    <View style={styles.addCategory}>
      <Field
        label={t('plan.addCategory')}
        value={name}
        onChangeText={(v) => { setName(v); key.current = newIdempotencyKey(); }}
        error={create.error ? errorMessage(create.error) : null}
        returnKeyType="done"
      />
      <Button title={t('plan.add')} variant="secondary" disabled={name.trim() === ''}
        busy={create.isPending} onPress={() => create.mutate(name.trim())} />
    </View>
  );
}

function AssignModal({ line, period, onClose }: { line: CategoryLine; period: BudgetPeriod; onClose: () => void }) {
  const { t } = useTranslation();
  const { language, isRTL } = useLanguage();
  const colors = useTheme();
  const errorMessage = useErrorMessage();
  const queryClient = useQueryClient();
  const [input, setInput] = useState(line.assigned.amount);
  const [error, setError] = useState<string | null>(null);

  const assign = useMutation({
    mutationFn: ({ amount, confirm }: { amount: string; confirm: boolean }) =>
      api.assign(period.periodStart, line.categoryId, { amount, currency: period.currency }, confirm),
    onSuccess: (data) => {
      queryClient.setQueryData(['period', period.periodStart, period.currency], data);
      void queryClient.invalidateQueries({ queryKey: ['period'] });
      onClose();
    },
  });

  const submit = (confirm: boolean) => {
    const parsed = parseAmountInput(input, period.currency);
    if (!parsed.ok) {
      setError(t(`errors.${parsed.error}`));
      return;
    }
    setError(null);
    assign.mutate({ amount: parsed.amount, confirm }, {
      onError: (e) => {
        if (e instanceof ApiError && e.code === 'OVER_ASSIGN') {
          const available = formatMoney(
            { amount: String(e.details.availableToAssign ?? '0'), currency: period.currency }, language);
          Alert.alert(t('plan.overAssignTitle'), t('plan.overAssignBody', { available }), [
            { text: t('common.cancel'), style: 'cancel' },
            { text: t('plan.assignAnyway'), style: 'destructive', onPress: () => submit(true) },
          ]);
        } else {
          setError(errorMessage(e));
        }
      },
    });
  };

  return (
    <Modal transparent animationType="fade" onRequestClose={onClose}>
      <View style={styles.backdrop}>
        <View style={[styles.sheet, { backgroundColor: colors.background, direction: isRTL ? 'rtl' : 'ltr' }]}>
          <Label>{t('plan.assignTitle', { name: line.name })}</Label>
          <Field
            label={`${t('plan.assigned')} (${currencyLabel(period.currency, language)})`}
            value={input}
            onChangeText={setInput}
            keyboardType="decimal-pad"
            autoFocus
            selectTextOnFocus
            error={error}
          />
          <Row>
            <View style={styles.flex}>
              <Button title={t('common.cancel')} variant="secondary" onPress={onClose} />
            </View>
            <View style={styles.flex}>
              <Button title={t('common.save')} busy={assign.isPending} onPress={() => submit(false)} />
            </View>
          </Row>
        </View>
      </View>
    </Modal>
  );
}

const styles = StyleSheet.create({
  flex: { flex: 1 },
  category: { borderRadius: 14, padding: 14, gap: 6 },
  addCategory: { gap: 8 },
  backdrop: { flex: 1, backgroundColor: 'rgba(0,0,0,0.4)', justifyContent: 'center', padding: 24 },
  sheet: { borderRadius: 16, padding: 20, gap: 16 },
});
