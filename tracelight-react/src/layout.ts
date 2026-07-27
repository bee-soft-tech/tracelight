import ELK from 'elkjs/lib/elk-api';
// Run the elk layout engine in a Web Worker so a relayout never blocks the UI thread.
// (The previous elk.bundled.js ran synchronously on the main thread — 20–70 ms per
// layout on a ~20-node graph, i.e. multiple dropped frames each time.)
//
// The worker is inlined (`?worker&inline`) so the published bundle is self-contained. A plain
// `?worker` import compiles to `new Worker("/assets/<hash>.js")` — an absolute URL on the
// consumer's server that their bundler never learns about, so the request falls through to the
// host app (typically its SPA fallback serving HTML) and the layout silently never runs.
// Inlining constructs the worker from a blob: URL instead, which resolves under any bundler and
// any deployment. Hosts whose Content-Security-Policy forbids blob workers (no
// `worker-src blob:`) make the constructor throw — we then fall back to running elk
// synchronously on the main thread, trading a few dropped frames per relayout for a working
// graph.
import ElkWorker from 'elkjs/lib/elk-worker.min.js?worker&inline';
import type { TLEdge, TLNode } from './types';
import { NODE_MIN_DIST } from './gl/constants';

type Elk = InstanceType<typeof ELK>;

let elkPromise: Promise<Elk> | null = null;

async function mainThreadElk(): Promise<Elk> {
  const { default: BundledElk } = await import('elkjs/lib/elk.bundled.js');
  return new BundledElk();
}

async function createElk(): Promise<Elk> {
  if (typeof Worker === 'undefined') return mainThreadElk();
  try {
    return new ELK({ workerFactory: () => new ElkWorker() });
  } catch {
    return mainThreadElk();
  }
}

function getElk(): Promise<Elk> {
  elkPromise ??= createElk();
  return elkPromise;
}

export interface LayoutOptions {
  /** Minimum node width; a node grows past it to fit a long label + counter. */
  nodeWidth: number;
  nodeHeight: number;
}

export interface NodePosition {
  x: number;
  y: number;
  /** Computed node width (≥ the minimum), so renderers and edges match the layout exactly. */
  width: number;
}

// Inner spacing used when sizing a node to its content (must mirror the renderers' layout).
const LABEL_START = 24; // left padding + status LED
const LABEL_GAP = 10; // gap between label and counter
const COUNTER_RESERVE = 56; // room for the counter pill (stable, so counter growth never relayouts)
const RIGHT_PAD = 12;
const LABEL_FONT = '600 13px ui-sans-serif, system-ui, sans-serif';

let measureCtx: CanvasRenderingContext2D | null = null;

function measureLabel(text: string): number {
  if (!measureCtx) {
    measureCtx = document.createElement('canvas').getContext('2d');
    if (measureCtx) measureCtx.font = LABEL_FONT;
  }
  return measureCtx ? measureCtx.measureText(text).width : text.length * 7.5;
}

/** Width a node needs to fit {@code label} plus its counter, clamped to at least {@code min}. */
export function nodeWidthFor(label: string, min: number): number {
  const content = LABEL_START + Math.ceil(measureLabel(label)) + LABEL_GAP + COUNTER_RESERVE + RIGHT_PAD;
  return Math.max(min, content);
}

/**
 * Lays the graph out left→right with elkjs' layered algorithm. Each node is sized to its own
 * label + counter (so long names don't overlap the count), and the chosen width is returned in
 * the position so renderers and edge endpoints line up with the layout.
 */
export async function layoutGraph(
  nodes: TLNode[],
  edges: TLEdge[],
  options: LayoutOptions,
): Promise<Map<string, NodePosition>> {
  const positions = new Map<string, NodePosition>();
  if (nodes.length === 0) return positions;

  const widths = new Map(nodes.map((n) => [n.id, nodeWidthFor(n.label, options.nodeWidth)]));

  const graph = {
    id: 'root',
    layoutOptions: {
      'elk.algorithm': 'layered',
      'elk.direction': 'RIGHT',
      'elk.layered.spacing.nodeNodeBetweenLayers': '90',
      // Same-layer gap derived from the radial minimum-distance constraint: vertical
      // neighbors sit nodeHeight + gap apart center-to-center, so fresh layouts already
      // satisfy NODE_MIN_DIST and the scene's load-time relaxation is a near-no-op.
      'elk.spacing.nodeNode': String(NODE_MIN_DIST - options.nodeHeight),
      'elk.layered.nodePlacement.strategy': 'NETWORK_SIMPLEX',
    },
    children: nodes.map((n) => ({
      id: n.id,
      width: widths.get(n.id) ?? options.nodeWidth,
      height: options.nodeHeight,
    })),
    edges: edges.map((e) => ({
      id: e.id,
      sources: [e.from],
      targets: [e.to],
    })),
  };

  const elk = await getElk();
  const result = await elk.layout(graph);
  result.children?.forEach((child) => {
    positions.set(child.id, {
      x: child.x ?? 0,
      y: child.y ?? 0,
      width: widths.get(child.id) ?? options.nodeWidth,
    });
  });
  return positions;
}
