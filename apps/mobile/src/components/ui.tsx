import type { ReactNode } from 'react';
import {
  ActivityIndicator,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  View,
  type TextInputProps,
} from 'react-native';
import { useTranslation } from 'react-i18next';

import { useTheme } from '@/hooks/use-theme';
import { ApiError } from '@/lib/api';
import { useLanguage } from '@/lib/i18n';
import { formatMoney, isNegative, type MoneyDto } from '@/lib/money';

/**
 * Scrollable screen body that applies the current layout direction (LTR or RTL).
 * The iOS 26+ stack header is transparent and overlays content, so the scroll view must take its
 * insets from the safe area (header and home indicator). The prop has no effect on Android.
 */
export function Screen({ children }: { children: ReactNode }) {
  const { isRTL } = useLanguage();
  const colors = useTheme();
  return (
    <ScrollView
      contentInsetAdjustmentBehavior="automatic"
      style={{ backgroundColor: colors.background }}
      contentContainerStyle={[styles.screen, { direction: isRTL ? 'rtl' : 'ltr' }]}
      keyboardShouldPersistTaps="handled">
      {children}
    </ScrollView>
  );
}

export function Label({ children, secondary }: { children: ReactNode; secondary?: boolean }) {
  const colors = useTheme();
  return (
    <Text style={[styles.label, { color: secondary ? colors.textSecondary : colors.text }]}>{children}</Text>
  );
}

export function Body({ children, tone }: { children: ReactNode; tone?: 'secondary' | 'danger' }) {
  const colors = useTheme();
  const color = tone === 'danger' ? colors.danger : tone === 'secondary' ? colors.textSecondary : colors.text;
  return <Text style={[styles.body, { color }]}>{children}</Text>;
}

export function Amount({ money, size = 'body' }: { money: MoneyDto; size?: 'body' | 'large' }) {
  const { language } = useLanguage();
  const colors = useTheme();
  const text = formatMoney(money, language);
  return (
    <Text
      accessibilityLabel={text}
      style={[
        size === 'large' ? styles.amountLarge : styles.amount,
        { color: isNegative(money) ? colors.danger : colors.text },
      ]}>
      {text}
    </Text>
  );
}

export function Button({
  title,
  onPress,
  variant = 'primary',
  disabled,
  busy,
}: {
  title: string;
  onPress: () => void;
  variant?: 'primary' | 'secondary';
  disabled?: boolean;
  busy?: boolean;
}) {
  const colors = useTheme();
  const primary = variant === 'primary';
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityState={{ disabled: disabled || busy }}
      disabled={disabled || busy}
      onPress={onPress}
      style={({ pressed }) => [
        styles.button,
        {
          backgroundColor: primary ? colors.accent : colors.backgroundElement,
          opacity: disabled ? 0.5 : pressed ? 0.8 : 1,
        },
      ]}>
      {busy ? (
        <ActivityIndicator color={primary ? colors.onAccent : colors.text} />
      ) : (
        <Text style={[styles.buttonText, { color: primary ? colors.onAccent : colors.text }]}>{title}</Text>
      )}
    </Pressable>
  );
}

export function Field({
  label,
  error,
  hint,
  ...input
}: TextInputProps & { label: string; error?: string | null; hint?: string }) {
  const colors = useTheme();
  const { isRTL } = useLanguage();
  return (
    <View style={styles.field}>
      <Label>{label}</Label>
      <TextInput
        accessibilityLabel={label}
        placeholderTextColor={colors.textSecondary}
        style={[
          styles.input,
          {
            color: colors.text,
            backgroundColor: colors.backgroundElement,
            borderColor: error ? colors.danger : 'transparent',
            textAlign: isRTL ? 'right' : 'left',
          },
        ]}
        {...input}
      />
      {hint ? <Body tone="secondary">{hint}</Body> : null}
      {error ? <Body tone="danger">{error}</Body> : null}
    </View>
  );
}

/** A row of mutually exclusive choices. */
export function Choice<T extends string>({
  label,
  options,
  value,
  onChange,
}: {
  label?: string;
  options: { value: T; label: string }[];
  value: T | null;
  onChange: (value: T) => void;
}) {
  const colors = useTheme();
  return (
    <View style={styles.field}>
      {label ? <Label>{label}</Label> : null}
      <View style={styles.choiceRow}>
        {options.map((option) => {
          const selected = option.value === value;
          return (
            <Pressable
              key={option.value}
              accessibilityRole="radio"
              accessibilityState={{ selected }}
              onPress={() => onChange(option.value)}
              style={[
                styles.chip,
                { backgroundColor: selected ? colors.accent : colors.backgroundElement },
              ]}>
              <Text style={{ color: selected ? colors.onAccent : colors.text }}>{option.label}</Text>
            </Pressable>
          );
        })}
      </View>
    </View>
  );
}

export function Card({ children }: { children: ReactNode }) {
  const colors = useTheme();
  return <View style={[styles.card, { backgroundColor: colors.backgroundElement }]}>{children}</View>;
}

export function Row({ children }: { children: ReactNode }) {
  return <View style={styles.row}>{children}</View>;
}

export function Loading() {
  const { t } = useTranslation();
  return <Body tone="secondary">{t('common.loading')}</Body>;
}

/** Maps an error to a translated message, preferring the server's stable error code. */
export function useErrorMessage() {
  const { t, i18n } = useTranslation();
  return (error: unknown): string => {
    if (error instanceof ApiError) {
      if (error.code === 'NETWORK') return t('errors.network');
      const key = `errors.${error.code}`;
      if (i18n.exists(key)) return t(key);
    }
    return t('errors.generic');
  };
}

export function ErrorView({ error, onRetry }: { error: unknown; onRetry?: () => void }) {
  const { t } = useTranslation();
  const message = useErrorMessage()(error);
  return (
    <Card>
      <Body tone="danger">{message}</Body>
      {onRetry ? <Button title={t('common.retry')} variant="secondary" onPress={onRetry} /> : null}
    </Card>
  );
}

const styles = StyleSheet.create({
  screen: { padding: 16, gap: 16, paddingBottom: 48 },
  label: { fontSize: 15, fontWeight: '600' },
  body: { fontSize: 15, lineHeight: 21 },
  amount: { fontSize: 15, fontVariant: ['tabular-nums'] },
  amountLarge: { fontSize: 30, fontWeight: '700', fontVariant: ['tabular-nums'] },
  button: {
    minHeight: 48,
    borderRadius: 12,
    paddingHorizontal: 16,
    alignItems: 'center',
    justifyContent: 'center',
  },
  buttonText: { fontSize: 16, fontWeight: '600' },
  field: { gap: 6 },
  input: { minHeight: 48, borderRadius: 10, paddingHorizontal: 12, fontSize: 16, borderWidth: 1 },
  choiceRow: { flexDirection: 'row', flexWrap: 'wrap', gap: 8 },
  chip: { minHeight: 40, paddingHorizontal: 14, borderRadius: 20, justifyContent: 'center' },
  card: { borderRadius: 14, padding: 16, gap: 8 },
  row: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', gap: 12 },
});
