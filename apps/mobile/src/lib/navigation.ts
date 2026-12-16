import type { useRouter } from 'expo-router';

/** Closes a form screen; falls back to the Plan when it was opened directly (deep link, web reload). */
export function closeScreen(router: ReturnType<typeof useRouter>): void {
  if (router.canGoBack()) router.back();
  else router.replace('/');
}
