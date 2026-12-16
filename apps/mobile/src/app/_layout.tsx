import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { DarkTheme, DefaultTheme, Stack, ThemeProvider } from 'expo-router';
import { useState } from 'react';
import { Pressable, Text, useColorScheme } from 'react-native';
import { useTranslation } from 'react-i18next';

import { useTheme } from '@/hooks/use-theme';
import { LanguageProvider, useLanguage } from '@/lib/i18n';

function LanguageToggle() {
  const { t } = useTranslation();
  const { toggleLanguage } = useLanguage();
  const colors = useTheme();
  return (
    <Pressable accessibilityRole="button" onPress={toggleLanguage} hitSlop={12}>
      <Text style={{ color: colors.accent, fontSize: 16, fontWeight: '600' }}>{t('common.language')}</Text>
    </Pressable>
  );
}

function AppStack() {
  const { t } = useTranslation();
  return (
    <Stack screenOptions={{ headerRight: () => <LanguageToggle /> }}>
      <Stack.Screen name="index" options={{ title: t('plan.title') }} />
      <Stack.Screen name="accounts/index" options={{ title: t('accounts.title') }} />
      <Stack.Screen name="accounts/new" options={{ title: t('accounts.newAccount'), presentation: 'modal' }} />
      <Stack.Screen name="transactions/new" options={{ title: t('transaction.title'), presentation: 'modal' }} />
      <Stack.Screen name="accounts/[id]/reconcile" options={{ title: t('reconcile.title'), presentation: 'modal' }} />
      <Stack.Screen name="transfers/new" options={{ title: t('transfer.title'), presentation: 'modal' }} />
    </Stack>
  );
}

export default function RootLayout() {
  const scheme = useColorScheme();
  const [queryClient] = useState(
    () => new QueryClient({ defaultOptions: { queries: { retry: 1 }, mutations: { retry: 0 } } }),
  );
  return (
    <QueryClientProvider client={queryClient}>
      <LanguageProvider>
        <ThemeProvider value={scheme === 'dark' ? DarkTheme : DefaultTheme}>
          <AppStack />
        </ThemeProvider>
      </LanguageProvider>
    </QueryClientProvider>
  );
}
