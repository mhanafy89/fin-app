import { useColorScheme } from 'react-native';

import { Colors } from '@/constants/theme';

export type Palette = { [K in keyof (typeof Colors)['light']]: string };

export function useTheme(): Palette {
  return Colors[useColorScheme() === 'dark' ? 'dark' : 'light'];
}
