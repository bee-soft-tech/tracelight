# Design: `<Tracelight/>` — cały interfejs jako reużywalny komponent React

**Data:** 2026-07-27
**Status:** zatwierdzony (brainstorming)

## Problem

Dziś `tracelight-react` (publikowana paczka npm) eksportuje wyłącznie **silnik**:
hooki (`useTracelight`, `useRouteView`, `useTraceRecorder`), komponent WebGL `TraceGraph`
oraz utile danych (`layout`, `routeView`, `waterfall`, `traceExport`, `traceRecorder`).
Cały **shell UI** — toolbar z zakładkami Graph/Traces, status połączenia, kontrolki
Record/Reset, `RouteSelect`, przełącznik motywu, `ReviewBar`, `TracesView`,
`TraceWaterfall`, `StackPanel`, logika motywu i persystencja w IndexedDB —
żyje w prywatnej aplikacji demo `tracelight-web` i **nie jest reużywalny**.

Konsument paczki dostaje więc „klocki" i musi sam złożyć całą aplikację. Cel:
udostępnić **gotowe UI** jako jeden drop-in komponent, tak by ktoś mógł osadzić
pełny Tracelight w swojej aplikacji jedną linijką.

## Decyzje (zatwierdzone z użytkownikiem)

1. **Kształt API:** jeden drop-in `<Tracelight/>` renderujący CAŁE UI (obie zakładki,
   toolbar, graf, kontrolki). Bez rozbijania na osobne panele — świadomie poza zakresem.
2. **Motyw:** tylko sterowany z zewnątrz (prop `theme`), bez wbudowanego przycisku
   ani `localStorage` w bibliotece.
3. **Persystencja nagrań:** IndexedDB wbudowane (jak dziś), z opcjonalnym `storageKey`
   do namespacowania bazy.
4. **Pole połączenia WS:** ukryte domyślnie; `url` z propa. Edytowalne pole URL + „Connect"
   włączane propem `showConnectionControls` (użyje go demo).

## Publiczne API

Nowy główny eksport, minimalny i sterowany z zewnątrz:

```tsx
import { Tracelight } from 'tracelight-react';
import 'tracelight-react/styles.css';

<Tracelight
  url="ws://localhost:8080/tracelight/ws"  // wymagane — endpoint WS
  theme={theme}                            // 'light' | 'dark' — wymagane, sterowane z zewnątrz
  showConnectionControls={false}           // domyślnie false — brak edytowalnego pola URL
  storageKey="tracelight"                  // opcjonalny — namespace bazy IndexedDB
/>
```

### Props

| Prop | Typ | Wymagane | Domyślnie | Znaczenie |
|------|-----|----------|-----------|-----------|
| `url` | `string` | tak | — | Endpoint WebSocket. Gdy `showConnectionControls` jest `false`, to jedyne źródło adresu. |
| `theme` | `'light' \| 'dark'` | tak | — | Motyw. Aplikowany na **korzeniu komponentu**, nie na `<html>`. |
| `showConnectionControls` | `boolean` | nie | `false` | Pokazuje edytowalne pole URL + przycisk „Connect" w toolbarze. Pole seeded z `url`. |
| `storageKey` | `string` | nie | `"tracelight"` | Namespace bazy IndexedDB, by uniknąć kolizji na origin hosta. |

Wszystkie dotychczasowe eksporty (`useTracelight`, `TraceGraph`, `useRouteView`,
`useTraceRecorder`, `deriveRoutes`, `waterfallLayout`, typy itd.) **pozostają bez zmian** —
`<Tracelight/>` jest gotowym złożeniem na wierzchu, nie zastępuje warstwy niższej.

## Architektura — co się przenosi

### web → biblioteka (`tracelight-web/src/` → `tracelight-react/src/`)

- Orkiestracja z `App.tsx` → nowy **`Tracelight.tsx`** (całość logiki: stan zakładek,
  wybór trace do review, recording→persist, wybór route, replay).
- `RouteSelect.tsx`, `ReviewBar.tsx`, `TracesView.tsx`, `TraceWaterfall.tsx`,
  `StackPanel.tsx` → biblioteka.
- `usePersistedTraces.ts` → biblioteka (z parametrem `storageKey`).
- Style shellu z `tracelight-web/src/index.css` → dołączone do
  `tracelight-react/src/styles.css`.

### zostaje w `tracelight-web` (demo, `private: true`)

- `main.tsx`, `demoServer.ts` (mock WebSocket), badge „Live demo", wiring `VITE_DEMO`.
- **Odchudzony `App.tsx`** — trzyma wyłącznie stan motywu + przycisk 🌙/☀️
  (zapis do `localStorage`, śledzenie OS) i renderuje:
  ```tsx
  <Tracelight url={activeUrl} theme={theme} showConnectionControls />
  ```
  Demo staje się dowodem, że komponent jest w pełni reużywalny.

## Zmiany techniczne wynikające z reużywalności

1. **Motyw scoped do korzenia.** Zamiast `document.documentElement.dataset.theme`,
   `<Tracelight/>` renderuje własny root `<div className="tl-root" data-theme={theme}>`
   i **wszystkie zmienne CSS przenoszą się z `:root`/`html` na `.tl-root`**
   (oraz `.tl-root[data-theme="dark"]`). Dzięki temu komponent nie nadpisuje motywu
   aplikacji hosta. `TraceGraph` już przyjmuje `colorMode` — podpięty pod `theme`.

2. **Rozmiar do kontenera.** Root `.tl-root` wypełnia rodzica (`height: 100%`,
   `width: 100%`), a nie viewport. Host nadaje rozmiar wrapperowi; demo owija komponent
   na pełny ekran. Wewnętrzny layout (toolbar + flexowy canvas) bez zmian.

3. **Namespace IndexedDB.** `usePersistedTraces(storageKey)` buduje nazwę bazy z
   `storageKey` (domyślnie `"tracelight"`), by dwie instancje / dwie aplikacje na tym
   samym origin się nie zderzyły.

## Testy i weryfikacja

- Testy jednostkowe (`playback`, `waterfall`, `routeView`, `spacing`, `geometry`,
  `traceExport`, `traceRecorder`) — **bez zmian**: przenosimy pliki UI, logika stała.
- `npm --workspace tracelight-react run build` + `tsc -p tsconfig.build.json` czyste;
  `dist` zawiera `Tracelight` w typach i w bundlu.
- `npm --workspace tracelight-web run build` (demo) czyste po odchudzeniu `App.tsx`.
- Weryfikacja live (Playwright na demo z `VITE_DEMO=true`): przełączanie zakładek
  Graph/Traces, nagrywanie, wejście/wyjście z review, motyw sterowany z zewnątrz
  (host toggluje → komponent się przełącza), brak wycieku motywu na `<html>`.

## Wersjonowanie

Nowe publiczne API (dodane, nic nie usunięte) → po merge wydanie **0.3.0** (minor,
semver-kompatybilne). README: dodać przykład drop-in `<Tracelight/>` na górze sekcji
użycia npm.

## Poza zakresem (świadomie)

- Rozbicie na osobne panele (`<GraphPanel/>`, `<TracesPanel/>`, `<TracelightProvider/>`).
- Zmiany w protokole WS i w silniku renderowania WebGL.
- Wbudowany przełącznik motywu w bibliotece.
