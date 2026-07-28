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
            disabled={!graph.recordable}
            title={
              graph.recordable
                ? 'Record incoming requests (leaves review)'
                : 'Recording needs immediate mode — set tracelight.flush-interval-ms: 0 on the server. In batched mode there is no per-request data to record.'
            }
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
