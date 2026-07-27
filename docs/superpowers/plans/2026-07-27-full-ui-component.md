# Full-UI `<Tracelight/>` Component — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Ship the entire Tracelight UI (toolbar, Graph + Traces tabs, review, persistence) as one drop-in React component `<Tracelight url theme />` exported from `tracelight-react`, and reduce the `tracelight-web` demo to a thin consumer of it.

**Architecture:** This is mostly a *relocation* refactor. The leaf UI modules and the app-shell orchestration move from the private `tracelight-web` app into the published `tracelight-react` library, wrapped by a new `Tracelight.tsx` composition. Theme stops being applied to `<html>` and is applied to the component's own root (`.tl-root[data-theme=…]`), driven entirely by a `theme` prop. IndexedDB persistence gains an optional `storageKey`. The demo keeps only the mock-WS server, the "Live demo" badge, and a tiny `App.tsx` that owns a theme toggle and renders `<Tracelight showConnectionControls/>`.

**Tech Stack:** React 18, TypeScript, Vite (lib mode), PixiJS (WebGL graph), elkjs (layout), idb-keyval (IndexedDB), Vitest, Playwright.

## Global Constraints

- **No AI attribution in commits.** Author/committer is only `Bosky.Tomasz <bosky.tomasz@gmail.com>`. Never add `Co-Authored-By` or "Generated with Claude" trailers.
- **Branch:** all work on `bosky/full-ui-component` (already checked out).
- **Public API is additive.** All existing exports of `tracelight-react` stay; `Tracelight` is added on top.
- **No new external CDN/network.** Library stays self-contained.
- **Existing unit tests stay green** (playback, waterfall, routeView, spacing, geometry, traceExport, traceRecorder) — logic is moved, not changed.
- **Toolchain:** Java/Gradle untouched here; JS side uses npm workspaces. Verify commands run from repo root `/home/bozo/claude-projects/tracelight`.

---

## File Structure

**Move (web → library), `tracelight-web/src/` → `tracelight-react/src/`:**
- `RouteSelect.tsx`, `ReviewBar.tsx`, `StackPanel.tsx`, `TraceWaterfall.tsx`, `TracesView.tsx`, `usePersistedTraces.ts`

**Create in library:**
- `tracelight-react/src/Tracelight.tsx` — the drop-in composition (ported from `tracelight-web/src/App.tsx`).

**Modify in library:**
- `tracelight-react/src/index.ts` — export `Tracelight` + `TracelightProps`.
- `tracelight-react/src/styles.css` — append rescoped shell styles.
- `tracelight-react/package.json` — add `idb-keyval` dependency.
- `tracelight-react/vite.config.ts` — externalize `idb-keyval`.

**Modify in demo:**
- `tracelight-web/src/App.tsx` — reduce to theme toggle + `<Tracelight/>`.
- `tracelight-web/src/index.css` — reduce to host reset + theme-toggle + demo-badge styles.
- `tracelight-web/package.json` — drop `idb-keyval` (now transitive via library).

**Delete from demo (moved):** the six files listed under "Move".

---

## Task 1: Relocate leaf UI modules into the library

Move the five presentational modules and the persistence hook into the library and fix their imports (inside the library they import from relative paths, not the `tracelight-react` package name). Add `storageKey` to the persistence hook and declare `idb-keyval` as a library dependency.

**Files:**
- Move: `tracelight-web/src/{RouteSelect,ReviewBar,StackPanel,TraceWaterfall,TracesView}.tsx` → `tracelight-react/src/`
- Move: `tracelight-web/src/usePersistedTraces.ts` → `tracelight-react/src/usePersistedTraces.ts`
- Modify: `tracelight-react/package.json`, `tracelight-web/package.json`, `tracelight-react/vite.config.ts`

**Interfaces:**
- Produces: `usePersistedTraces(storageKey?: string): PersistedTraces` and `interface StoredTrace extends RecordedTrace { key: string }`; the components `RouteSelect`, `ReviewBar`, `StackPanel`, `TraceWaterfall`, `TracesView` with their existing props (unchanged from today). Task 2 (`Tracelight.tsx`) consumes all of these via relative imports.

- [ ] **Step 1: Move the files with git**

```bash
cd /home/bozo/claude-projects/tracelight
git mv tracelight-web/src/RouteSelect.tsx    tracelight-react/src/RouteSelect.tsx
git mv tracelight-web/src/ReviewBar.tsx      tracelight-react/src/ReviewBar.tsx
git mv tracelight-web/src/StackPanel.tsx     tracelight-react/src/StackPanel.tsx
git mv tracelight-web/src/TraceWaterfall.tsx tracelight-react/src/TraceWaterfall.tsx
git mv tracelight-web/src/TracesView.tsx     tracelight-react/src/TracesView.tsx
git mv tracelight-web/src/usePersistedTraces.ts tracelight-react/src/usePersistedTraces.ts
```

- [ ] **Step 2: Rewrite imports in the moved files to relative paths**

Each moved file currently imports types/utilities from the package `'tracelight-react'`. Inside the library that must become a relative import. Change, in every moved file that has it:

- `import { … , type TLNode } from 'tracelight-react';` → import from the specific relative modules. Concretely:
  - `RouteSelect.tsx`: `import type { RouteInfo } from 'tracelight-react';` → `import type { RouteInfo } from './routeView';`
  - `TraceWaterfall.tsx`: any `from 'tracelight-react'` (e.g. `waterfallLayout`, `WaterfallLayout`, `RecordedTrace`) → `waterfallLayout`/`WaterfallLayout` from `'./waterfall'`, `RecordedTrace` from `'./types'`.
  - `StackPanel.tsx`: `import type { TLNode } from 'tracelight-react';` → `from './types'`.
  - `TracesView.tsx`: `TraceGraph`/`TraceGraphProps` → `'./TraceGraph'`; `Subgraph`/`RouteInfo` → `'./routeView'`; `RecordedTrace` → `'./types'`; `WaterfallLayout` (if used) → `'./waterfall'`; local `./TraceWaterfall`, `./StackPanel` imports stay relative (same folder now).
  - `usePersistedTraces.ts`: `import { parseTraceExport, serializeTraces, type RecordedTrace } from 'tracelight-react';` → `from './traceExport'` for `parseTraceExport`/`serializeTraces` and `from './types'` for `RecordedTrace`.

Find every remaining package self-import to fix:

```bash
grep -rn "from 'tracelight-react'" tracelight-react/src
```
Expected after edits: **no matches** (a library must not import itself by package name).

- [ ] **Step 3: Add `storageKey` to `usePersistedTraces`**

In `tracelight-react/src/usePersistedTraces.ts`, replace the module-level constant store with a per-hook store derived from `storageKey` so two apps on one origin don't collide. Change:

```ts
// A dedicated IndexedDB store so we never collide with anything else on the page.
const store = createStore('tracelight', 'traces');
const KEY = 'saved';
```
to:
```ts
const KEY = 'saved';
```
and update the signature + store creation:
```ts
export function usePersistedTraces(storageKey = 'tracelight'): PersistedTraces {
  // A dedicated IndexedDB database per storageKey so two apps on one origin don't collide.
  const store = useMemo(() => createStore(`${storageKey}-db`, 'traces'), [storageKey]);
```
Add `useMemo` to the React import at the top of the file:
```ts
import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
```
The `store` is now referenced inside the existing `useEffect`/`useCallback`s — add `store` to their dependency arrays (`[store]` for the load effect; `[write, store]` / `[store]` where each already lists its deps). Keep behavior otherwise identical.

- [ ] **Step 4: Move the `idb-keyval` dependency to the library**

In `tracelight-react/package.json`, add to `dependencies` (keep alphabetical-ish with existing `elkjs`, `pixi.js`):
```json
    "idb-keyval": "^6.2.1",
```
In `tracelight-web/package.json`, remove the `"idb-keyval": "^6.2.1",` line from `dependencies` (it becomes transitive through the library).

In `tracelight-react/vite.config.ts`, add `'idb-keyval'` to the Rollup `external` array so it is not bundled into the library:
```ts
external: ['react', 'react-dom', 'react/jsx-runtime', 'pixi.js', 'idb-keyval'],
```

- [ ] **Step 5: Reinstall so the workspace lockfile reflects the moved dependency**

```bash
cd /home/bozo/claude-projects/tracelight && npm install
```
Expected: completes without error; `idb-keyval` now resolved under `tracelight-react`.

- [ ] **Step 6: Typecheck the library (declaration build)**

```bash
npm --workspace tracelight-react exec tsc -p tsconfig.build.json --noEmit
```
Expected: PASS (no errors). This proves the moved files resolve their relative imports. (`Tracelight.tsx` doesn't exist yet; the moved components are not yet referenced anywhere, which is fine.)

- [ ] **Step 7: Run the library unit tests (unchanged logic must stay green)**

```bash
npm --workspace tracelight-react run test
```
Expected: all existing suites PASS (playback 16, plus waterfall/routeView/spacing/geometry/traceExport/traceRecorder).

- [ ] **Step 8: Commit**

```bash
git add -A
git commit -m "refactor: move Traces UI modules into tracelight-react library"
```

---

## Task 2: Compose `Tracelight.tsx` and move the shell CSS

Port the orchestration from the demo's `App.tsx` into a library component that takes `url`/`theme`/`showConnectionControls`/`storageKey` props, renders on its own `.tl-root` (theme scoped there, not on `<html>`), and drop the internal theme toggle. Move the shell CSS into the library, rescoping the app theme variables to `.tl-root`.

**Files:**
- Create: `tracelight-react/src/Tracelight.tsx`
- Modify: `tracelight-react/src/styles.css`

**Interfaces:**
- Consumes (from Task 1 + existing library): `usePersistedTraces`, `StoredTrace`, `RouteSelect`, `ReviewBar`, `StackPanel`, `TracesView`, and existing `useTracelight`, `useRouteView`, `useTraceRecorder`, `deriveRoutes`, `TraceGraph`, `TLNode`.
- Produces: `export function Tracelight(props: TracelightProps)` and `export interface TracelightProps { url: string; theme: 'light' | 'dark'; showConnectionControls?: boolean; storageKey?: string }`. Task 3 exports these; Task 4's demo consumes them.

- [ ] **Step 1: Create `tracelight-react/src/Tracelight.tsx`**

Full file (ported from `App.tsx`: removes `useTheme`/`DEFAULT_WS`, applies `data-theme` on the root div, gates the URL field behind `showConnectionControls`, passes `storageKey` to persistence, drops the theme-toggle button):

```tsx
import { useEffect, useMemo, useRef, useState } from 'react';
import { TraceGraph } from './TraceGraph';
import { useTracelight } from './useTracelight';
import { useRouteView } from './useRouteView';
import { useTraceRecorder } from './useTraceRecorder';
import { deriveRoutes } from './routeView';
import type { TLNode } from './types';
import { StackPanel } from './StackPanel';
import { RouteSelect } from './RouteSelect';
import { ReviewBar } from './ReviewBar';
import { TracesView } from './TracesView';
import { usePersistedTraces } from './usePersistedTraces';

export interface TracelightProps {
  /** WebSocket endpoint to stream from. When `showConnectionControls` is false this is the only source of the URL. */
  url: string;
  /** Color theme, applied to the component's own root (never to <html>). Controlled by the host. */
  theme: 'light' | 'dark';
  /** Show an editable URL field + Connect button in the toolbar. Off by default for embedding. */
  showConnectionControls?: boolean;
  /** Namespace for the IndexedDB database that stores recorded requests. */
  storageKey?: string;
}

/**
 * The complete Tracelight UI as one drop-in component: toolbar, Graph + Traces tabs, live monitoring,
 * recording, and single-request review. Theme is controlled by the host via the `theme` prop and is
 * scoped to this component's root, so it never overrides the host application's own theme.
 */
export function Tracelight({
  url,
  theme,
  showConnectionControls = false,
  storageKey = 'tracelight',
}: TracelightProps) {
  const [activeUrl, setActiveUrl] = useState(url);
  const [draftUrl, setDraftUrl] = useState(url);
  const [showTimings, setShowTimings] = useState(false);
  const [selectedError, setSelectedError] = useState<TLNode | null>(null);
  const [selectedRoute, setSelectedRoute] = useState<string | null>(null);
  const [tab, setTab] = useState<'graph' | 'traces'>('graph');

  // A controlled `url` prop drives the live connection; reconnect (and reseed the draft field) if it changes.
  useEffect(() => {
    setActiveUrl(url);
    setDraftUrl(url);
  }, [url]);

  const persisted = usePersistedTraces(storageKey);
  const [selectedKey, setSelectedKey] = useState<string | null>(null);
  const [playing, setPlaying] = useState(false);
  const [speed, setSpeed] = useState(0.25);

  const currentTrace = useMemo(
    () => persisted.stored.find((t) => t.key === selectedKey) ?? null,
    [persisted.stored, selectedKey],
  );
  const reviewing = currentTrace != null;

  const graph = useTracelight(activeUrl, reviewing);
  const recorder = useTraceRecorder(graph);

  const lastPersistedId = useRef(-1);
  const wasRecording = useRef(false);
  useEffect(() => {
    if (recorder.recording && !wasRecording.current) lastPersistedId.current = -1;
    wasRecording.current = recorder.recording;
    if (!recorder.recording) return;
    for (const t of recorder.traces) {
      if (t.id > lastPersistedId.current) {
        persisted.persist(t);
        lastPersistedId.current = t.id;
      }
    }
  }, [recorder.recording, recorder.traces, persisted]);

  const routes = useMemo(() => deriveRoutes(graph.nodes), [graph.nodes]);

  useEffect(() => {
    if (routes.length === 0) return;
    if (selectedRoute == null || !routes.some((r) => r.id === selectedRoute)) {
      setSelectedRoute(routes[0].id);
    }
  }, [routes, selectedRoute]);

  useEffect(() => {
    if (currentTrace) setSelectedRoute(currentTrace.entry);
  }, [currentTrace]);

  const backToLive = () => {
    setSelectedKey(null);
    setPlaying(false);
  };

  const selectTrace = (key: string | null) => {
    setSelectedKey(key);
    if (key) setPlaying(true);
  };

  const startRecording = () => {
    setSelectedKey(null);
    recorder.startRecording();
  };

  const stopRecordingAndReview = () => {
    recorder.stopRecording();
    const last = persisted.stored[persisted.stored.length - 1];
    if (last) selectTrace(last.key);
  };

  const clearStored = () => {
    setSelectedKey(null);
    persisted.clearStored();
  };

  useEffect(() => {
    if (!reviewing) return;
    const onKey = (e: KeyboardEvent) => e.key === 'Escape' && backToLive();
    document.addEventListener('keydown', onKey);
    return () => document.removeEventListener('keydown', onKey);
  }, [reviewing]);

  const view = useRouteView(graph, selectedRoute);

  return (
    <div className="tl-root" data-theme={theme}>
      <header className="toolbar">
        <span className="brand">⚡ Tracelight</span>

        <span className="tabs" role="tablist">
          <button
            className={`tab ${tab === 'graph' ? 'is-active' : ''}`}
            onClick={() => setTab('graph')}
          >
            Graph
          </button>
          <button
            className={`tab ${tab === 'traces' ? 'is-active' : ''}`}
            onClick={() => setTab('traces')}
          >
            Traces{persisted.stored.length > 0 ? ` (${persisted.stored.length})` : ''}
          </button>
        </span>

        <span className={`status ${graph.connected ? 'status--on' : 'status--off'}`}>
          <span className="status__dot" />
          {graph.connected ? 'connected' : 'disconnected'}
        </span>

        {showConnectionControls && (
          <>
            <input
              className="url"
              value={draftUrl}
              onChange={(e) => setDraftUrl(e.target.value)}
              spellCheck={false}
            />
            <button onClick={() => setActiveUrl(draftUrl)}>Connect</button>
          </>
        )}
        <button onClick={graph.reset}>Reset counters</button>

        {recorder.recording ? (
          <button className="rec rec--on" onClick={stopRecordingAndReview} title="Stop recording">
            ■ Stop ({recorder.traces.length})
          </button>
        ) : (
          <button
            className="rec"
            onClick={startRecording}
            title="Record incoming requests (leaves review)"
          >
            ● Record
          </button>
        )}

        <RouteSelect
          routes={routes}
          value={selectedRoute}
          onChange={setSelectedRoute}
          disabled={reviewing}
        />

        <span className="muted">
          {view.nodes.length} nodes · {view.edges.length} edges
        </span>

        <button
          className={`icon-btn ${showTimings ? '' : 'icon-btn--off'}`}
          onClick={() => setShowTimings((v) => !v)}
          title={showTimings ? 'Hide edge times' : 'Show edge times'}
          aria-label="Toggle edge times"
        >
          ⏱
        </button>
      </header>

      {tab === 'graph' && reviewing && (
        <ReviewBar
          traces={persisted.stored}
          selected={Math.max(0, persisted.stored.findIndex((t) => t.key === selectedKey))}
          onSelect={(i) => selectTrace(persisted.stored[i]?.key ?? null)}
          playing={playing}
          onTogglePlay={() => setPlaying((p) => !p)}
          speed={speed}
          onSpeed={setSpeed}
          onBackToLive={backToLive}
        />
      )}

      {tab === 'graph' ? (
        <main className="canvas">
          <TraceGraph
            graph={view}
            colorMode={theme}
            showTimings={showTimings}
            showCounts={!reviewing}
            frozen={reviewing}
            replayTrace={playing ? currentTrace : null}
            replaySpeed={speed}
            onErrorSelect={setSelectedError}
          />
          {selectedError && (
            <StackPanel node={selectedError} onClose={() => setSelectedError(null)} />
          )}
        </main>
      ) : (
        <TracesView
          traces={persisted.stored}
          selectedKey={selectedKey}
          onSelect={selectTrace}
          onImport={persisted.importFile}
          onExport={persisted.exportFile}
          onClear={clearStored}
          graph={view}
          colorMode={theme}
          replaySpeed={speed}
        />
      )}
    </div>
  );
}
```

- [ ] **Step 2: Move shell CSS into the library, rescoped to `.tl-root`**

Append to `tracelight-react/src/styles.css` (after the existing graph styles) the entire contents of `tracelight-web/src/index.css` **with these transformations**:

1. Drop the global reset/host rules — do NOT copy `* { box-sizing }`, `html, body, #root {…}`, or `body {…}`. Those belong to the host page and stay in the demo.
2. Move the app theme variables off `:root`/`[data-theme='dark']` and onto the component root. Replace the top var blocks with:

```css
/* --- Full-UI shell (.tl-root) theme variables --- */
.tl-root {
  --app-bg: #f1f5f9;
  --app-text: #0f172a;
  --bar-bg: #ffffff;
  --bar-border: #e2e8f0;
  --ctl-bg: #f8fafc;
  --ctl-bg-hover: #eef2f7;
  --ctl-border: #cbd5e1;
  --muted: #64748b;

  box-sizing: border-box;
  display: flex;
  flex-direction: column;
  width: 100%;
  height: 100%;
  font-family: ui-sans-serif, system-ui, sans-serif;
  color: var(--app-text);
  background: var(--app-bg);
}

.tl-root *,
.tl-root *::before,
.tl-root *::after {
  box-sizing: border-box;
}

.tl-root[data-theme='dark'] {
  --app-bg: #0b1220;
  --app-text: #e2e8f0;
  --bar-bg: #111827;
  --bar-border: #334155;
  --ctl-bg: #1e293b;
  --ctl-bg-hover: #334155;
  --ctl-border: #475569;
  --muted: #94a3b8;
}
```

3. Delete the old `.app { display:flex; flex-direction:column; height:100% }` rule — its role is now on `.tl-root` above.
4. Copy **verbatim** every remaining rule from `tracelight-web/src/index.css` (from `.toolbar` onward: `.toolbar`, `.brand`, `.status*`, `.url`, `.toolbar button`, `.icon-btn*`, `.theme-toggle`, `.muted`, `.route-select*`, `.rec*`, `@keyframes rec-pulse`, `.reviewbar*`, `.canvas`, `.stack-panel*`, `.tabs`, `.tab.is-active`, `.traces*`, `.trace-groups`, `.trace-group*`, `.trace-list*`, `.waterfall-pane*`, `.trace-detail*`, `.waterfall*`). These class names are only ever rendered inside `.tl-root`, so they need no renaming.

Note: the existing graph variables (`--tl-*`) already respond to a `[data-theme='dark']` attribute selector, so they resolve correctly now that `data-theme` sits on `.tl-root`.

- [ ] **Step 3: Typecheck with the new component in place**

```bash
npm --workspace tracelight-react exec tsc -p tsconfig.build.json --noEmit
```
Expected: PASS.

- [ ] **Step 4: Commit**

```bash
git add -A
git commit -m "feat: add drop-in <Tracelight/> component with scoped theme"
```

---

## Task 3: Export `Tracelight` and build the library

Add the public exports and produce a clean library build whose `dist` contains the component and its type.

**Files:**
- Modify: `tracelight-react/src/index.ts`

**Interfaces:**
- Consumes: `Tracelight`, `TracelightProps` from Task 2.
- Produces: package-level exports `Tracelight` (value) and `TracelightProps` (type).

- [ ] **Step 1: Add exports to `tracelight-react/src/index.ts`**

Add near the top of the export list (after the existing `TraceGraph` export line):
```ts
export { Tracelight } from './Tracelight';
export type { TracelightProps } from './Tracelight';
```

- [ ] **Step 2: Build the library**

```bash
npm --workspace tracelight-react run build
```
Expected: Vite build + `tsc` declarations + styles copy all succeed, no errors.

- [ ] **Step 3: Verify `dist` exposes the component and its type**

```bash
cd /home/bozo/claude-projects/tracelight
grep -q "Tracelight" tracelight-react/dist/index.d.ts && echo "TYPE_OK"
grep -Eq "tl-root" tracelight-react/dist/styles.css && echo "CSS_OK"
node -e "const s=require('fs').readFileSync('tracelight-react/dist/tracelight-react.js','utf8'); process.exit(s.includes('tl-root')?0:1)" && echo "BUNDLE_OK"
```
Expected: prints `TYPE_OK`, `CSS_OK`, `BUNDLE_OK`.

- [ ] **Step 4: Commit**

```bash
git add -A
git commit -m "feat: export Tracelight from the package entry point"
```

---

## Task 4: Reduce the demo to a thin `<Tracelight/>` consumer

Rewrite the demo's `App.tsx` to own only the theme (toggle + persistence + OS-follow) and render `<Tracelight showConnectionControls/>`. Trim the demo CSS to the host reset plus the small set of styles the demo still owns (theme toggle button, demo badge). Drop the now-transitive `idb-keyval` dep from the demo.

**Files:**
- Modify: `tracelight-web/src/App.tsx`, `tracelight-web/src/index.css`

**Interfaces:**
- Consumes: `Tracelight`, `TracelightProps` (Task 3).

- [ ] **Step 1: Rewrite `tracelight-web/src/App.tsx`**

Full replacement (keeps the theme hook that used to live here, drops everything now inside the library):

```tsx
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
```

- [ ] **Step 2: Trim `tracelight-web/src/index.css` to host-only styles**

Replace the entire file with the host reset (kept from before) plus the two demo-owned pieces (fullscreen wrapper + floating theme toggle). All shell/component styles now live in the library:

```css
:root {
  --demo-bg: #f1f5f9;
}

@media (prefers-color-scheme: dark) {
  :root:not([data-theme='light']) {
    --demo-bg: #0b1220;
  }
}

:root[data-theme='dark'] {
  --demo-bg: #0b1220;
}

* {
  box-sizing: border-box;
}

html,
body,
#root {
  height: 100%;
  margin: 0;
}

body {
  font-family: ui-sans-serif, system-ui, sans-serif;
  background: var(--demo-bg);
}

.demo-shell {
  position: relative;
  height: 100%;
}

/* Floating theme toggle the demo host owns (the library component is theme-controlled). */
.demo-theme-toggle {
  position: absolute;
  top: 10px;
  right: 16px;
  z-index: 30;
  padding: 6px 10px;
  border: 1px solid #cbd5e1;
  border-radius: 8px;
  background: #ffffff;
  cursor: pointer;
  font-size: 14px;
  line-height: 1;
}

:root[data-theme='dark'] .demo-theme-toggle {
  background: #1e293b;
  border-color: #475569;
}
```

Note: the demo badge injected by `demoServer.ts` styles itself inline (see that file); no CSS needed here for it. If a grep shows otherwise, keep those specific rules.

- [ ] **Step 3: Confirm no dangling references to moved modules**

```bash
cd /home/bozo/claude-projects/tracelight
grep -rnE "\./(RouteSelect|ReviewBar|StackPanel|TraceWaterfall|TracesView|usePersistedTraces)" tracelight-web/src
```
Expected: **no matches** (the demo no longer imports them directly).

- [ ] **Step 4: Build the demo**

```bash
npm --workspace tracelight-web run build
```
Expected: `tsc` + Vite build succeed with no errors.

- [ ] **Step 5: Commit**

```bash
git add -A
git commit -m "refactor: demo consumes <Tracelight/>, keeping only theme + badge"
```

---

## Task 5: Verify end-to-end (unit + live) and finalize

Prove the whole suite is green and the demo behaves identically to before, driving the moved UI through the published component. Uses the demo's mock-WS mode so it needs no backend.

**Files:** none (verification + final commit if fixes were needed).

- [ ] **Step 1: Full library unit suite**

```bash
npm --workspace tracelight-react run test
```
Expected: all suites PASS (same count as before the refactor).

- [ ] **Step 2: Build both packages clean**

```bash
npm --workspace tracelight-react run build && npm --workspace tracelight-web run build
```
Expected: both succeed.

- [ ] **Step 3: Serve the demo in mock mode**

```bash
cd /home/bozo/claude-projects/tracelight
VITE_DEMO=true npm --workspace tracelight-web run dev -- --port 5199 --strictPort
```
Run in background; wait for "Local: http://localhost:5199/".

- [ ] **Step 4: Live smoke test with Playwright**

Navigate to `http://localhost:5199/` and verify:
1. Toolbar renders inside the component (brand "⚡ Tracelight", Graph/Traces tabs, status shows "connected" under the mock server).
2. Simulated traffic animates on the Graph tab (dots moving).
3. Click **● Record**, wait ~2 s, click **■ Stop** — the Traces tab count increments and review opens (ReviewBar visible).
4. Traces tab shows requests grouped by route; selecting one shows the waterfall stacked over the flow graph.
5. Toggle the demo theme button (top-right) — the component switches light/dark, and the graph re-colors.
6. In the browser console, evaluate `document.querySelector('.tl-root')?.getAttribute('data-theme')` and confirm it matches the toggled theme, proving theme is scoped to the component root.

Fix any defect found, re-running the relevant build/test steps, before proceeding.

- [ ] **Step 5: Stop the dev server**

```bash
pkill -f "vite.*5199" || true
```

- [ ] **Step 6: Final commit (only if Step 4 required fixes)**

```bash
git add -A
git commit -m "fix: address <Tracelight/> integration issues found in live smoke"
```

- [ ] **Step 7: Push the branch**

```bash
git push -u origin bosky/full-ui-component
```

---

## Post-plan (out of this plan's scope, done with the user)

- Open/az PR for `bosky/full-ui-component`, review, merge to `main`.
- After merge, README: add the `<Tracelight/>` drop-in example atop the npm usage section.
- Cut release **v0.3.0** (user clicks "Create a new release"); the release workflows publish npm + Maven Central.
