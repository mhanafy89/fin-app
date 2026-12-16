/** Light and dark palettes. Colors meet WCAG AA contrast for body text on their backgrounds. */
export const Colors = {
  light: {
    text: '#11181C',
    textSecondary: '#5B6168',
    background: '#FFFFFF',
    backgroundElement: '#F1F3F5',
    accent: '#0B6E4F',
    onAccent: '#FFFFFF',
    danger: '#B42318',
    warningBackground: '#FEF3F2',
  },
  dark: {
    text: '#ECEDEE',
    textSecondary: '#A6ADB4',
    background: '#0B0D0E',
    backgroundElement: '#1C1F21',
    accent: '#3FB68B',
    onAccent: '#06130E',
    danger: '#F97066',
    warningBackground: '#2A1513',
  },
} as const;
