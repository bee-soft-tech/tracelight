import { useEffect, useState } from 'react';
import { Tracelight } from 'tracelight-react';
import 'tracelight-react/styles.css';

const DEFAULT_WS = `ws://${window.location.hostname || 'localhost'}:8080/tracelight/ws`;

type Theme = 'light' | 'dark';
const THEME_KEY = 'tl-theme';

function systemTheme(): Theme {
  return window.matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light';
}

/** Theme defaults to the browser preference; a toggle overrides it and persists the choice. */
function useTheme(): [Theme, () => void] {
  const [theme, setTheme] = useState<Theme>(() => {
    const stored = localStorage.getItem(THEME_KEY);
    return stored === 'light' || stored === 'dark' ? stored : systemTheme();
  });

  useEffect(() => {
    if (localStorage.getItem(THEME_KEY)) return;
    const mq = window.matchMedia('(prefers-color-scheme: dark)');
    const onChange = () => setTheme(mq.matches ? 'dark' : 'light');
    mq.addEventListener('change', onChange);
    return () => mq.removeEventListener('change', onChange);
  }, []);

  const toggle = () =>
    setTheme((t) => {
      const next: Theme = t === 'dark' ? 'light' : 'dark';
      localStorage.setItem(THEME_KEY, next);
      return next;
    });

  return [theme, toggle];
}

/**
 * Demo host for the Tracelight component. It owns nothing but the theme (the library component is
 * theme-controlled) and a fullscreen wrapper; everything else is `<Tracelight/>`. This doubles as
 * proof that the whole UI is reusable from the published package.
 */
export default function App() {
  const [theme, toggleTheme] = useTheme();

  // Mirror onto <html> so the page background outside the component matches while the browser paints.
  useEffect(() => {
    document.documentElement.dataset.theme = theme;
  }, [theme]);

  return (
    <div className="demo-shell" data-theme={theme}>
      <button
        className="demo-theme-toggle"
        onClick={toggleTheme}
        title={theme === 'dark' ? 'Switch to light mode' : 'Switch to dark mode'}
        aria-label="Toggle dark mode"
      >
        {theme === 'dark' ? '☀️' : '🌙'}
      </button>
      <Tracelight url={DEFAULT_WS} theme={theme} showConnectionControls />
    </div>
  );
}
