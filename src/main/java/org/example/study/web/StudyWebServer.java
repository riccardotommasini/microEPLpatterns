package org.example.study.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.example.study.sim.EventStep;
import org.example.study.sim.InputStep;
import org.example.study.sim.SimulationTrace;
import org.example.study.visual.DotExporter;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class StudyWebServer {
    private volatile Map<String, SimulationTrace> traces;
    private final DotExporter dotExporter;
    private final int port;
    private final ReloadAction reloadAction;
    private final ObjectMapper mapper = new ObjectMapper();

    public StudyWebServer(Map<String, SimulationTrace> traces, DotExporter dotExporter, int port) {
        this(traces, dotExporter, port, null);
    }

    public StudyWebServer(Map<String, SimulationTrace> traces, DotExporter dotExporter, int port, ReloadAction reloadAction) {
        this.traces = immutableOrdered(traces);
        this.dotExporter = dotExporter;
        this.port = port;
        this.reloadAction = reloadAction;
    }

    public void start() throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/", this::handleIndex);
        server.createContext("/api/scenarios", this::handleScenarios);
        server.createContext("/api/frame", this::handleFrame);
        server.createContext("/api/automaton", this::handleAutomaton);
        server.createContext("/api/reload", this::handleReload);
        server.start();
        System.out.println("Pattern study viewer running at http://localhost:" + port);
    }

    public String indexHtml() {
        return """
            <!doctype html>
            <html>
            <head>
              <meta charset="utf-8">
              <title>EPL Pattern Study</title>
              <script src="https://cdn.jsdelivr.net/npm/@viz-js/viz@3.8.0/lib/viz-standalone.js"></script>
              <style>
                body { margin: 0; font-family: ui-monospace, SFMono-Regular, Menlo, monospace; background: #f2efe5; color: #202020; }
                header { padding: 16px 20px; background: #243447; color: white; }
                main { display: grid; grid-template-columns: 380px 1fr; gap: 16px; padding: 16px; }
                aside { background: white; border: 2px solid #243447; padding: 16px; }
                section { background: white; border: 2px solid #243447; min-height: 70vh; padding: 16px; overflow: auto; }
                .stage { display: grid; grid-template-rows: auto 1fr; gap: 16px; }
                .timeline-panel { width: min(100%, 980px); margin: 0 auto; }
                .workspace { display: grid; grid-template-columns: minmax(0, 1fr) 460px; gap: 16px; align-items: start; }
                .right-stack { display: grid; gap: 16px; align-content: start; }
                .graph-panel { border: 1px solid #d0c7aa; background: #faf7ef; padding: 12px; }
                .graph-panel h2 { margin: 0 0 10px; font-size: 16px; }
                #runtime-panel { min-height: 70vh; }
                #runtime-graph, #canonical-graph { overflow: auto; }
                #canonical-panel { position: sticky; top: 0; }
                #canonical-graph svg { width: 100%; height: auto; min-height: 220px; }
                #stream-panel .stream { margin-top: 0; max-height: 38vh; }
                button, select, input { font: inherit; margin: 4px 0; padding: 8px; width: 100%; box-sizing: border-box; }
                .stats { line-height: 1.7; background: #fff8dc; padding: 8px; margin-top: 8px; }
                .stream { margin-top: 12px; max-height: 48vh; overflow: auto; border: 1px solid #d0c7aa; }
                .stream-row { padding: 7px 8px; border-bottom: 1px solid #eee3c7; display: grid; grid-template-columns: 44px 1fr; gap: 8px; }
                .stream-row.current { background: #fff2a8; outline: 2px solid #243447; position: relative; z-index: 1; }
                .stream-row.done { color: #777; background: #f7f4eb; }
                .stream-row.future { background: #fff; }
                .stream-index { color: #7b6a44; }
                .stream-label { white-space: normal; overflow-wrap: anywhere; }
                .timeline { display: flex; align-items: end; gap: 4px; min-height: 86px; padding: 8px; margin: 12px 0; background: #eef4ff; border: 1px solid #9bb7e0; overflow-x: auto; }
                .timeline-bar { min-width: 30px; border: 1px solid #5277aa; background: #dbeafe; cursor: pointer; display: flex; align-items: end; justify-content: center; color: #243447; font-size: 11px; padding-bottom: 3px; }
                .timeline-bar.current { background: #fff2a8; border-color: #d97706; outline: 2px solid #d97706; }
                .timeline-bar:hover { background: #bfdbfe; }
                .automata-list { margin-top: 12px; border: 1px solid #d0c7aa; max-height: 20vh; overflow: auto; }
                .automata-button { width: 100%; text-align: left; border: 0; border-bottom: 1px solid #eee3c7; background: white; padding: 8px; cursor: pointer; }
                .automata-button.current { background: #fff2a8; }
                .automata-button:hover { background: #f5f8ff; }
                .details { margin-top: 12px; border: 1px solid #d0c7aa; background: #faf7ef; padding: 10px; line-height: 1.6; }
                .details pre { margin: 8px 0 0; white-space: pre-wrap; overflow-wrap: anywhere; }
                .expiry-track { margin-top: 12px; border: 1px solid #d0c7aa; background: #fff; padding: 12px; }
                .expiry-axis { position: relative; height: 74px; }
                .expiry-axis-line { position: absolute; left: 0; right: 0; top: 36px; height: 4px; background: #d8d2be; border-radius: 999px; }
                .expiry-life { position: absolute; top: 28px; height: 20px; border-radius: 999px; background: #dbeafe; border: 1px solid #5277aa; min-width: 6px; }
                .expiry-life.completed { background: #dcfce7; border-color: #2e7d32; }
                .expiry-life.expired { background: #e5e7eb; border-color: #777777; }
                .expiry-marker { position: absolute; top: 10px; bottom: 10px; width: 0; border-left: 2px solid #243447; }
                .expiry-marker.current { border-left-color: #d97706; border-left-width: 3px; }
                .expiry-marker.deadline { border-left-color: #b91c1c; }
                .expiry-marker.terminal { border-left-color: #2e7d32; }
                .expiry-label { position: absolute; top: -8px; transform: translateX(-50%); font-size: 11px; background: #fffef8; border: 1px solid #d0c7aa; padding: 1px 4px; white-space: nowrap; }
                .expiry-scale { display: flex; justify-content: space-between; gap: 8px; margin-top: 8px; color: #7b6a44; font-size: 12px; }
                .expiry-samples { display: flex; flex-wrap: wrap; gap: 6px; margin-top: 10px; }
                .expiry-sample { font-size: 11px; padding: 2px 6px; border: 1px solid #d0c7aa; background: #f8f4e8; border-radius: 999px; }
                .expiry-sample.active { background: #eef4ff; }
                .expiry-sample.completed { background: #eaf8ec; }
                .expiry-sample.expired { background: #ededed; }
                .expiry-empty { color: #666; }
                svg { max-width: 100%; height: auto; }
                @media (max-width: 1200px) {
                  .workspace { grid-template-columns: 1fr; }
                  .right-stack { grid-template-columns: 1fr; }
                  #canonical-panel { position: static; }
                }
              </style>
            </head>
            <body>
              <header><h1>EPL Pattern Study</h1></header>
              <main>
                <aside>
                  <label>Scenario</label>
                  <select id="scenario"></select>
                  <button id="reload">Reload YAML Scenarios</button>
                  <div id="reload-status" class="stats">YAML reload available from the UI.</div>
                  <button id="prev">Previous step</button>
                  <button id="next">Next step</button>
                  <div id="meta" class="stats"></div>
                  <h2>Automata</h2>
                  <div id="automata-list" class="automata-list"></div>
                  <h2>Automaton Details</h2>
                  <div id="automaton-details" class="details">Select an automaton.</div>
                  <h2>Expiration Timeline</h2>
                  <input id="expiry-automaton-id" type="text" placeholder="Enter automaton id, for example a2">
                  <button id="expiry-show">Show expiration</button>
                  <div id="expiry-summary" class="details">Select or enter an automaton id.</div>
                  <div id="expiry-timeline" class="expiry-track"></div>
                </aside>
                <section>
                  <div class="stage">
                    <div class="graph-panel timeline-panel">
                      <h2>Active Automata</h2>
                      <div id="timeline" class="timeline"></div>
                    </div>
                    <div class="workspace">
                      <div id="runtime-panel" class="graph-panel">
                        <h2>Runtime Automata</h2>
                        <div id="runtime-graph">Loading...</div>
                      </div>
                      <div class="right-stack">
                        <div id="canonical-panel" class="graph-panel">
                          <h2>Canonical Automaton</h2>
                          <div id="canonical-graph">Loading...</div>
                        </div>
                        <div id="stream-panel" class="graph-panel">
                          <h2>Input Stream</h2>
                          <div id="stream" class="stream"></div>
                        </div>
                      </div>
                    </div>
                  </div>
                </section>
              </main>
              <script>
                let scenarios = [];
                let frameIndex = 0;
                let selectedAutomatonId = null;
                let expiryAutomatonId = null;
                let currentFrameData = null;
                let viz;
                async function init() {
                  viz = await Viz.instance();
                  const select = document.getElementById('scenario');
                  await loadScenarios();
                  select.onchange = () => {
                    frameIndex = 0;
                    selectedAutomatonId = null;
                    expiryAutomatonId = null;
                    currentFrameData = null;
                    render();
                  };
                  document.getElementById('reload').onclick = reloadScenarios;
                  document.getElementById('prev').onclick = () => { frameIndex = Math.max(0, frameIndex - 1); render(); };
                  document.getElementById('next').onclick = () => { frameIndex++; render(); };
                  const expiryInput = document.getElementById('expiry-automaton-id');
                  document.getElementById('expiry-show').onclick = () => {
                    expiryAutomatonId = (expiryInput.value || '').trim() || null;
                    renderExpirationTimeline(currentFrameData);
                  };
                  expiryInput.addEventListener('keydown', event => {
                    if (event.key === 'Enter') {
                      expiryAutomatonId = (expiryInput.value || '').trim() || null;
                      renderExpirationTimeline(currentFrameData);
                    }
                  });
                  render();
                }
                async function loadScenarios(preferredId = null) {
                  scenarios = await fetch('/api/scenarios').then(r => r.json());
                  const select = document.getElementById('scenario');
                  const previous = preferredId || select.value;
                  select.innerHTML = '';
                  scenarios.forEach(s => {
                    const option = document.createElement('option');
                    option.value = s.id;
                    option.textContent = s.name;
                    select.appendChild(option);
                  });
                  const selected = scenarios.some(s => s.id === previous) ? previous : (scenarios[0] ? scenarios[0].id : '');
                  if (selected) {
                    select.value = selected;
                  }
                }
                async function reloadScenarios() {
                  const currentScenarioId = document.getElementById('scenario').value;
                  const response = await fetch('/api/reload', { method: 'POST' });
                  const payload = await response.json();
                  const status = document.getElementById('reload-status');
                  status.textContent = payload.message || 'Reload finished.';
                  if (!response.ok || payload.success === false) {
                    status.style.background = '#fde8e8';
                    status.style.border = '1px solid #c53030';
                    return;
                  }
                  status.style.background = '#ecfdf3';
                  status.style.border = '1px solid #2f855a';
                  frameIndex = 0;
                  selectedAutomatonId = null;
                  expiryAutomatonId = null;
                  currentFrameData = null;
                  await loadScenarios(currentScenarioId);
                  render();
                }
                async function render() {
                  const id = document.getElementById('scenario').value;
                  if (!id) {
                    document.getElementById('runtime-graph').textContent = 'No scenarios loaded.';
                    document.getElementById('canonical-graph').textContent = 'No scenarios loaded.';
                    document.getElementById('stream').innerHTML = '';
                    document.getElementById('meta').textContent = 'No scenarios loaded.';
                    return;
                  }
                  const response = await fetch(`/api/frame?id=${encodeURIComponent(id)}&index=${frameIndex}`);
                  const frame = await response.json();
                  currentFrameData = frame;
                  frameIndex = frame.index;
                  document.getElementById('meta').innerHTML =
                    `<b>${frame.scenarioName}</b><br>${frame.patternDebug}<br>` +
                    `step ${frame.index}: ${frame.step}<br>` +
                    `input ${frame.currentInputIndex} / ${frame.totalInputEvents}, left=${frame.eventsLeft}<br>` +
                    `active=${frame.activeCount}, completed=${frame.completedCount}, expired=${frame.expiredCount}, total=${frame.totalHistoricalCount}<br>` +
                    `matches=${frame.matches}`;
                  syncSelection(frame);
                  renderTimeline(frame);
                  renderAutomataList(frame);
                  renderAutomatonDetails(frame);
                  await renderExpirationTimeline(frame);
                  renderStream(frame);
                  const runtimeSvg = viz.renderSVGElement(frame.runtimeDot);
                  attachAutomatonSelection(runtimeSvg, frame);
                  document.getElementById('runtime-graph').replaceChildren(runtimeSvg);
                  const canonicalSvg = viz.renderSVGElement(frame.canonicalDot);
                  document.getElementById('canonical-graph').replaceChildren(canonicalSvg);
                }
                function syncSelection(frame) {
                  if (selectedAutomatonId && frame.automata.some(item => item.id === selectedAutomatonId)) {
                    if (!expiryAutomatonId) {
                      expiryAutomatonId = selectedAutomatonId;
                    }
                    return;
                  }
                  const preferred = frame.automata.find(item => item.status === 'ACTIVE') || frame.automata[0] || null;
                  selectedAutomatonId = preferred ? preferred.id : null;
                  if (!expiryAutomatonId && selectedAutomatonId) {
                    expiryAutomatonId = selectedAutomatonId;
                  }
                }
                function renderTimeline(frame) {
                  const timeline = document.getElementById('timeline');
                  timeline.innerHTML = '';
                  const maxActive = Math.max(1, ...frame.timeline.map(item => item.activeCount));
                  frame.timeline.forEach(item => {
                    const bar = document.createElement('button');
                    bar.className = `timeline-bar ${item.index === frame.index ? 'current' : ''}`;
                    bar.style.height = `${24 + Math.round((item.activeCount / maxActive) * 52)}px`;
                    bar.title = `step ${item.index}: active=${item.activeCount}, completed=${item.completedCount}, expired=${item.expiredCount}`;
                    bar.textContent = item.activeCount;
                    bar.onclick = () => { frameIndex = item.index; render(); };
                    timeline.appendChild(bar);
                    if (item.index === frame.index) {
                      bar.scrollIntoView({ inline: 'center', block: 'nearest' });
                    }
                  });
                }
                function renderAutomataList(frame) {
                  const list = document.getElementById('automata-list');
                  list.innerHTML = '';
                  frame.automata.forEach(item => {
                    const button = document.createElement('button');
                    button.className = `automata-button ${item.id === selectedAutomatonId ? 'current' : ''}`;
                    button.innerHTML = `<b>${escapeHtml(item.id)}</b> [${escapeHtml(item.status)}] - ${escapeHtml(item.currentStateLabel)}`;
                    button.onclick = () => {
                      selectedAutomatonId = item.id;
                      expiryAutomatonId = item.id;
                      document.getElementById('expiry-automaton-id').value = item.id;
                      renderAutomataList(frame);
                      renderAutomatonDetails(frame);
                      renderExpirationTimeline(frame);
                      highlightAutomatonInGraph(item.id);
                    };
                    list.appendChild(button);
                  });
                }
                function renderAutomatonDetails(frame) {
                  const details = document.getElementById('automaton-details');
                  const item = frame.automata.find(entry => entry.id === selectedAutomatonId);
                  if (!item) {
                    details.textContent = 'Select an automaton.';
                    return;
                  }
                  const lines = [];
                  lines.push(`id: ${item.id}`);
                  lines.push(`status: ${item.status}`);
                  lines.push(`currentState: ${item.currentStateId} (${item.currentStateLabel})`);
                  if (item.parentId) lines.push(`parentId: ${item.parentId}`);
                  if (item.spawnParentStateId) lines.push(`spawnParentStateId: ${item.spawnParentStateId}`);
                  if (item.deadlineMillis !== null) lines.push(`deadline: ${item.deadlineMillis}`);
                  if (item.triggerLabel) lines.push(`trigger: ${item.triggerLabel}`);
                  if (item.bindings && Object.keys(item.bindings).length > 0) lines.push(`bindings: ${Object.keys(item.bindings).join(', ')}`);
                  details.innerHTML =
                    `<b>${escapeHtml(item.id)}</b><br>` +
                    `<pre>${escapeHtml(lines.join('\\n'))}</pre>` +
                    `<b>History</b><pre>${escapeHtml((item.history || []).join('\\n'))}</pre>`;
                }
                function renderStream(frame) {
                  const stream = document.getElementById('stream');
                  stream.innerHTML = '';
                  frame.inputStream.forEach(item => {
                    const row = document.createElement('div');
                    const state = item.index < frame.currentInputIndex ? 'done' : item.index === frame.currentInputIndex ? 'current' : 'future';
                    row.className = `stream-row ${state}`;
                    row.innerHTML = `<div class="stream-index">#${item.index}</div><div class="stream-label">${escapeHtml(item.label)}</div>`;
                    stream.appendChild(row);
                    if (state === 'current') {
                      row.scrollIntoView({ block: 'nearest' });
                    }
                  });
                }
                function attachAutomatonSelection(svg, frame) {
                  svg.querySelectorAll('g.cluster, g.node').forEach(group => {
                    const title = group.querySelector('title');
                    if (!title) return;
                    const raw = title.textContent || '';
                    let automatonId = null;
                    if (raw.startsWith('cluster_a')) {
                      automatonId = raw.replace('cluster_', '');
                    } else if (/^a\\d+_/.test(raw)) {
                      automatonId = raw.split('_')[0];
                    }
                    if (!automatonId) return;
                    group.style.cursor = 'pointer';
                    group.addEventListener('click', event => {
                      event.stopPropagation();
                      selectedAutomatonId = automatonId;
                      expiryAutomatonId = automatonId;
                      document.getElementById('expiry-automaton-id').value = automatonId;
                      renderAutomataList(frame);
                      renderAutomatonDetails(frame);
                      renderExpirationTimeline(frame);
                      highlightAutomatonInGraph(automatonId);
                    });
                  });
                  highlightAutomatonInGraph(selectedAutomatonId);
                }
                async function renderExpirationTimeline(frame) {
                  const summary = document.getElementById('expiry-summary');
                  const host = document.getElementById('expiry-timeline');
                  const input = document.getElementById('expiry-automaton-id');
                  const scenarioId = document.getElementById('scenario').value;
                  if (!frame) {
                    summary.textContent = 'Loading automaton timeline...';
                    host.innerHTML = '';
                    return;
                  }
                  const requestedId = (expiryAutomatonId || input.value || '').trim();
                  if (!requestedId) {
                    summary.textContent = 'Select or enter an automaton id.';
                    host.innerHTML = '<div class="expiry-empty">No automaton selected.</div>';
                    return;
                  }
                  input.value = requestedId;
                  const response = await fetch(`/api/automaton?id=${encodeURIComponent(scenarioId)}&automatonId=${encodeURIComponent(requestedId)}`);
                  const payload = await response.json();
                  const latestRequestedId = (expiryAutomatonId || input.value || '').trim();
                  if (scenarioId !== document.getElementById('scenario').value || requestedId !== latestRequestedId) {
                    return;
                  }
                  if (!payload.found) {
                    summary.innerHTML = `<b>${escapeHtml(requestedId)}</b><br>Automaton id not found in this scenario.`;
                    host.innerHTML = '<div class="expiry-empty">Try an id visible in the automata list, for example a1 or a2.</div>';
                    return;
                  }
                  const sampleAtFrame = [...payload.samples].reverse().find(item => item.frameIndex <= frame.index) || null;
                  const deadline = payload.deadlineMillis;
                  const remaining = deadline === null ? null : deadline - frame.currentTimeMillis;
                  const lines = [];
                  lines.push(`id: ${payload.automatonId}`);
                  lines.push(`status at step ${frame.index}: ${sampleAtFrame ? sampleAtFrame.status + ' (' + sampleAtFrame.currentStateLabel + ')' : 'not created yet'}`);
                  lines.push(`start: ${payload.startTimeMillis}`);
                  lines.push(`deadline: ${deadline === null ? 'none' : deadline}`);
                  if (remaining !== null) {
                    lines.push(`time to expiry: ${remaining >= 0 ? remaining + ' ms left' : Math.abs(remaining) + ' ms overdue'}`);
                  } else {
                    lines.push('time to expiry: unbounded');
                  }
                  if (payload.terminalStatus) {
                    lines.push(`observed terminal: ${payload.terminalStatus} at ${payload.terminalObservedTimeMillis}`);
                  }
                  summary.innerHTML = `<pre>${escapeHtml(lines.join('\\n'))}</pre>`;
                  host.innerHTML = buildExpiryTimeline(frame, payload);
                }
                function buildExpiryTimeline(frame, payload) {
                  const rangeStart = payload.rangeStartTimeMillis;
                  const rangeEnd = payload.rangeEndTimeMillis;
                  const effectiveEnd = payload.terminalObservedTimeMillis ?? payload.lastSampleTimeMillis ?? frame.currentTimeMillis;
                  const spanClass = payload.terminalStatus ? payload.terminalStatus.toLowerCase() : 'active';
                  const lifeStart = percent(payload.startTimeMillis, rangeStart, rangeEnd);
                  const lifeEnd = percent(effectiveEnd, rangeStart, rangeEnd);
                  return `
                    <div class="expiry-axis">
                      <div class="expiry-axis-line"></div>
                      <div class="expiry-life ${spanClass}" style="left:${lifeStart}%; width:${Math.max(2, lifeEnd - lifeStart)}%;"></div>
                      ${timelineMarker('start', payload.startTimeMillis, rangeStart, rangeEnd, '')}
                      ${payload.deadlineMillis === null ? '' : timelineMarker('deadline', payload.deadlineMillis, rangeStart, rangeEnd, 'deadline')}
                      ${timelineMarker('current', frame.currentTimeMillis, rangeStart, rangeEnd, 'now')}
                      ${payload.terminalObservedTimeMillis === null ? '' : timelineMarker('terminal', payload.terminalObservedTimeMillis, rangeStart, rangeEnd, payload.terminalStatus.toLowerCase())}
                    </div>
                    <div class="expiry-scale">
                      <span>${rangeStart}</span>
                      <span>${rangeEnd}</span>
                    </div>
                    <div class="expiry-samples">
                      ${payload.samples.map(sample => `<span class="expiry-sample ${sample.status.toLowerCase()}">#${sample.frameIndex} ${escapeHtml(sample.status)} @ ${sample.timeMillis}</span>`).join('')}
                    </div>
                  `;
                }
                function timelineMarker(kind, timeMillis, rangeStart, rangeEnd, label) {
                  return `<div class="expiry-marker ${kind}" style="left:${percent(timeMillis, rangeStart, rangeEnd)}%;"><span class="expiry-label">${escapeHtml(label)} ${timeMillis}</span></div>`;
                }
                function percent(value, start, end) {
                  if (end <= start) return 0;
                  return Math.max(0, Math.min(100, ((value - start) / (end - start)) * 100));
                }
                function highlightAutomatonInGraph(automatonId) {
                  document.querySelectorAll('#runtime-graph svg g.cluster').forEach(group => {
                    const title = group.querySelector('title');
                    const selected = title && title.textContent === `cluster_${automatonId}`;
                    const polygon = group.querySelector('polygon');
                    const path = group.querySelector('path');
                    [polygon, path].filter(Boolean).forEach(shape => {
                      shape.style.strokeWidth = selected ? '4px' : '';
                      shape.style.stroke = selected ? '#d97706' : '';
                    });
                  });
                }
                function escapeHtml(value) {
                  return String(value).replace(/[&<>"']/g, ch => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[ch]));
                }
                init();
              </script>
            </body>
            </html>
            """;
    }

    private void handleIndex(HttpExchange exchange) throws IOException {
        respond(exchange, "text/html", indexHtml());
    }

    private void handleScenarios(HttpExchange exchange) throws IOException {
        List<Map<String, Object>> payload = scenariosPayload();
        respond(exchange, "application/json", mapper.writeValueAsString(payload));
    }

    private void handleFrame(HttpExchange exchange) throws IOException {
        Map<String, String> query = parseQuery(exchange.getRequestURI().getRawQuery());
        Map<String, SimulationTrace> current = traces;
        if (current.isEmpty()) {
            respond(exchange, "application/json", mapper.writeValueAsString(Map.of("error", "No scenarios loaded")));
            return;
        }
        String id = query.getOrDefault("id", current.keySet().iterator().next());
        SimulationTrace trace = current.get(id);
        if (trace == null) {
            exchange.sendResponseHeaders(404, 0);
            exchange.close();
            return;
        }
        int requested = Integer.parseInt(query.getOrDefault("index", "0"));
        respond(exchange, "application/json", mapper.writeValueAsString(framePayload(trace, requested)));
    }

    private void handleAutomaton(HttpExchange exchange) throws IOException {
        Map<String, String> query = parseQuery(exchange.getRequestURI().getRawQuery());
        Map<String, SimulationTrace> current = traces;
        if (current.isEmpty()) {
            respond(exchange, "application/json", mapper.writeValueAsString(Map.of("found", false, "message", "No scenarios loaded")));
            return;
        }
        String id = query.getOrDefault("id", current.keySet().iterator().next());
        SimulationTrace trace = current.get(id);
        if (trace == null) {
            exchange.sendResponseHeaders(404, 0);
            exchange.close();
            return;
        }
        String automatonId = query.getOrDefault("automatonId", "");
        respond(exchange, "application/json", mapper.writeValueAsString(automatonPayload(trace, automatonId)));
    }

    private void handleReload(HttpExchange exchange) throws IOException {
        Map<String, Object> payload = reload();
        int status = Boolean.TRUE.equals(payload.get("success")) ? 200 : 500;
        byte[] bytes = mapper.writeValueAsBytes(payload);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }

    public synchronized Map<String, Object> reload() {
        Map<String, Object> payload = new LinkedHashMap<>();
        if (reloadAction == null) {
            payload.put("success", false);
            payload.put("message", "Reload is not configured for this viewer.");
            payload.put("scenarios", scenariosPayload());
            return payload;
        }
        try {
            ReloadResult result = reloadAction.reload();
            this.traces = immutableOrdered(result.traces());
            payload.put("success", true);
            payload.put("message", result.message());
            payload.put("scenarios", scenariosPayload());
            return payload;
        } catch (Exception e) {
            payload.put("success", false);
            payload.put("message", "Reload failed: " + e.getMessage());
            payload.put("scenarios", scenariosPayload());
            return payload;
        }
    }

    public List<Map<String, Object>> scenariosPayload() {
        return traces.values().stream()
            .map(trace -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", trace.scenarioId());
                item.put("name", trace.scenarioName());
                item.put("patternDebug", trace.patternDebug());
                item.put("frames", trace.frames().size());
                return item;
            })
            .toList();
    }

    public Map<String, Object> framePayload(SimulationTrace trace, int requested) {
        int index = Math.max(0, Math.min(requested, trace.frames().size() - 1));
        var frame = trace.frames().get(index);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("scenarioName", trace.scenarioName());
        payload.put("patternDebug", trace.patternDebug());
        payload.put("index", frame.index());
        payload.put("step", frame.step().label());
        payload.put("currentTimeMillis", frame.step().timeMillis());
        payload.put("inputStream", inputStream(trace));
        payload.put("timeline", timeline(trace));
        payload.put("currentInputIndex", Math.max(0, frame.index()));
        payload.put("totalInputEvents", Math.max(0, trace.frames().size() - 1));
        payload.put("eventsLeft", Math.max(0, trace.frames().size() - 1 - frame.index()));
        payload.put("activeCount", frame.activeCount());
        payload.put("completedCount", frame.completedCount());
        payload.put("expiredCount", frame.expiredCount());
        payload.put("totalHistoricalCount", frame.totalHistoricalCount());
        payload.put("matches", frame.matches().size());
        payload.put("automata", automata(frame));
        payload.put("canonicalDot", dotExporter.toCanonicalDot(frame, trace));
        payload.put("runtimeDot", dotExporter.toRuntimeDot(frame, trace));
        payload.put("dot", dotExporter.toDot(frame, trace));
        return payload;
    }

    public Map<String, Object> automatonPayload(SimulationTrace trace, String automatonId) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("scenarioName", trace.scenarioName());
        payload.put("automatonId", automatonId);
        payload.put("rangeStartTimeMillis", trace.frames().getFirst().step().timeMillis());
        payload.put("rangeEndTimeMillis", trace.frames().getLast().step().timeMillis());
        if (automatonId == null || automatonId.isBlank()) {
            payload.put("found", false);
            payload.put("samples", List.of());
            return payload;
        }

        List<Map<String, Object>> samples = new ArrayList<>();
        Long deadlineMillis = null;
        Long startTimeMillis = null;
        Integer firstSeenFrameIndex = null;
        Long firstSeenTimeMillis = null;
        String terminalStatus = null;
        Integer terminalObservedFrameIndex = null;
        Long terminalObservedTimeMillis = null;
        Long lastSampleTimeMillis = null;

        for (var frame : trace.frames()) {
            var snapshot = frame.automata().stream()
                .filter(item -> automatonId.equals(item.id()))
                .findFirst()
                .orElse(null);
            if (snapshot == null) {
                continue;
            }
            if (startTimeMillis == null) {
                startTimeMillis = snapshot.startTimeMillis();
                firstSeenFrameIndex = frame.index();
                firstSeenTimeMillis = frame.step().timeMillis();
            }
            if (deadlineMillis == null && snapshot.deadlineMillis() != null) {
                deadlineMillis = snapshot.deadlineMillis();
            }
            lastSampleTimeMillis = frame.step().timeMillis();
            if (terminalStatus == null && snapshot.status() != org.example.study.sim.AutomatonStatus.ACTIVE) {
                terminalStatus = snapshot.status().name();
                terminalObservedFrameIndex = frame.index();
                terminalObservedTimeMillis = frame.step().timeMillis();
            }

            Map<String, Object> sample = new LinkedHashMap<>();
            sample.put("frameIndex", frame.index());
            sample.put("timeMillis", frame.step().timeMillis());
            sample.put("status", snapshot.status().name());
            sample.put("currentStateId", snapshot.currentStateId());
            sample.put("currentStateLabel", snapshot.currentStateLabel());
            sample.put("changedInFrame", snapshot.changedInFrame());
            samples.add(sample);
        }

        if (samples.isEmpty()) {
            payload.put("found", false);
            payload.put("samples", List.of());
            return payload;
        }

        long rangeStart = Math.min(trace.frames().getFirst().step().timeMillis(), startTimeMillis == null ? trace.frames().getFirst().step().timeMillis() : startTimeMillis);
        long rangeEnd = trace.frames().getLast().step().timeMillis();
        if (deadlineMillis != null) {
            rangeEnd = Math.max(rangeEnd, deadlineMillis);
        }
        if (terminalObservedTimeMillis != null) {
            rangeEnd = Math.max(rangeEnd, terminalObservedTimeMillis);
        }

        payload.put("found", true);
        payload.put("startTimeMillis", startTimeMillis);
        payload.put("deadlineMillis", deadlineMillis);
        payload.put("firstSeenFrameIndex", firstSeenFrameIndex);
        payload.put("firstSeenTimeMillis", firstSeenTimeMillis);
        payload.put("terminalStatus", terminalStatus);
        payload.put("terminalObservedFrameIndex", terminalObservedFrameIndex);
        payload.put("terminalObservedTimeMillis", terminalObservedTimeMillis);
        payload.put("lastSampleTimeMillis", lastSampleTimeMillis);
        payload.put("rangeStartTimeMillis", rangeStart);
        payload.put("rangeEndTimeMillis", rangeEnd);
        payload.put("samples", samples);
        return payload;
    }

    private List<Map<String, Object>> inputStream(SimulationTrace trace) {
        return trace.frames().stream()
            .filter(frame -> frame.index() > 0)
            .map(frame -> {
                InputStep step = frame.step();
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("index", frame.index());
                item.put("time", step.timeMillis());
                item.put("label", step.label());
                item.put("kind", step instanceof EventStep ? "event" : "time");
                if (step instanceof EventStep eventStep) {
                    item.put("type", eventStep.event().type());
                    item.put("fields", eventStep.event().fields());
                }
                return item;
            })
            .toList();
    }

    private List<Map<String, Object>> automata(org.example.study.sim.TraceFrame frame) {
        return frame.automata().stream()
            .map(item -> {
                Map<String, Object> automaton = new LinkedHashMap<>();
                automaton.put("id", item.id());
                automaton.put("parentId", item.parentId());
                automaton.put("spawnParentStateId", item.spawnParentStateId());
                automaton.put("status", item.status().name());
                automaton.put("currentStateId", item.currentStateId());
                automaton.put("currentStateLabel", item.currentStateLabel());
                automaton.put("bindings", item.bindings());
                automaton.put("deadlineMillis", item.deadlineMillis());
                automaton.put("triggerLabel", item.triggerLabel());
                automaton.put("history", item.history());
                automaton.put("changedInFrame", item.changedInFrame());
                return automaton;
            })
            .toList();
    }

    private List<Map<String, Object>> timeline(SimulationTrace trace) {
        return trace.frames().stream()
            .map(frame -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("index", frame.index());
                item.put("timeMillis", frame.step().timeMillis());
                item.put("activeCount", frame.activeCount());
                item.put("completedCount", frame.completedCount());
                item.put("expiredCount", frame.expiredCount());
                item.put("matches", frame.matches().size());
                item.put("step", frame.step().label());
                return item;
            })
            .toList();
    }

    private Map<String, String> parseQuery(String rawQuery) {
        Map<String, String> query = new LinkedHashMap<>();
        if (rawQuery == null || rawQuery.isBlank()) {
            return query;
        }
        for (String part : rawQuery.split("&")) {
            String[] pair = part.split("=", 2);
            query.put(pair[0], pair.length == 2 ? pair[1] : "");
        }
        return query;
    }

    private void respond(HttpExchange exchange, String contentType, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", contentType + "; charset=utf-8");
        exchange.sendResponseHeaders(200, bytes.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }

    private static Map<String, SimulationTrace> immutableOrdered(Map<String, SimulationTrace> traces) {
        return Collections.unmodifiableMap(new LinkedHashMap<>(traces));
    }

    @FunctionalInterface
    public interface ReloadAction {
        ReloadResult reload() throws Exception;
    }

    public record ReloadResult(Map<String, SimulationTrace> traces, String message) {
    }
}
