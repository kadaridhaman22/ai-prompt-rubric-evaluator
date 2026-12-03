const STORAGE_KEY = 'prompt_rubric_evaluator_demo_v1';

const state = {
  prompts: [],
  cases: [],
  runs: [],
  staticMode: false
};

// =============================================================================
// Static Demo Fallback (runs in browser on GitHub Pages when Java backend is off)
// =============================================================================
function scoreLocally(evalCase, rawOutput) {
  const output = String(rawOutput ?? '').trim();
  if (!output) {
    return { score: 0, passed: false, formatValid: false, justification: 'Output is empty.' };
  }

  let formatValid = true;
  if (String(evalCase.expectedFormat).toUpperCase() === 'JSON') {
    try {
      JSON.parse(output);
      formatValid = output.startsWith('{') || output.startsWith('[');
    } catch {
      formatValid = false;
    }
  }
  const formatPoints = formatValid ? 25 : 0;

  const required = String(evalCase.requiredKeywords || '').split(',').map(s => s.trim()).filter(Boolean);
  const lower = output.toLowerCase();
  const missing = required.filter(kw => !lower.includes(kw.toLowerCase()));
  const keywordPoints = required.length === 0 ? 35 : 35 * (required.length - missing.length) / required.length;

  const forbidden = String(evalCase.forbiddenKeywords || '').split(',').map(s => s.trim()).filter(Boolean);
  const forbiddenHits = forbidden.filter(kw => lower.includes(kw.toLowerCase()));
  const forbiddenPoints = forbiddenHits.length === 0 ? 20 : 0;

  const wordCount = output.split(/\s+/).length;
  const maxWords = evalCase.maxWords || 150;
  const lengthPoints = wordCount <= maxWords ? 20 : 0;

  const total = Math.round((formatPoints + keywordPoints + forbiddenPoints + lengthPoints) * 10) / 10;
  const passed = total >= 70 && formatValid && forbiddenHits.length === 0;

  const parts = [
    `Format (${evalCase.expectedFormat}): ${formatValid ? 'valid' : 'invalid'} (+${Math.round(formatPoints)})`,
    required.length === 0
      ? 'Keywords: none required (+35)'
      : `Keywords: ${required.length - missing.length}/${required.length} (+${Math.round(keywordPoints)})${missing.length ? ` [missing: ${missing.join(', ')}]` : ''}`,
    forbiddenHits.length === 0
      ? 'Forbidden: none (+20)'
      : `Forbidden hit: ${forbiddenHits.join(', ')} (+0)`,
    `Length: ${wordCount}/${maxWords} words (+${Math.round(lengthPoints)})`
  ];
  return { score: total, passed, formatValid, justification: parts.join(' | ') };
}

function simulateLocally(prompt, evalCase) {
  const combined = `${prompt.systemPrompt} ${prompt.userPromptTemplate}`.toLowerCase();
  const input = evalCase.inputText.toLowerCase();

  const asksJsonOnly = combined.includes('only valid json') || combined.includes('raw json');
  const asksJson = combined.includes('json');
  const forbidsFiller = combined.includes('no markdown') || combined.includes('no extra text') || combined.includes('concise');
  const specifiesFields = combined.includes('category') && combined.includes('priority');

  const category = (input.includes('invoice') || input.includes('charged') || input.includes('refund')) ? 'BILLING'
    : (input.includes('password') || input.includes('login') || input.includes('2fa')) ? 'AUTH'
    : (input.includes('500') || input.includes('crash') || input.includes('timeout')) ? 'BUG'
    : 'GENERAL';

  const priority = (input.includes('500') || input.includes('charged twice') || input.includes('locked out')) ? 'HIGH'
    : (input.includes('slow') || input.includes('reset')) ? 'MEDIUM'
    : 'LOW';

  const action = (input.includes('charged twice') || input.includes('refund'))
    ? 'Verify payment gateway transaction ID and trigger refund'
    : (input.includes('500') || input.includes('timeout'))
    ? 'Inspect backend error logs and reproduce failing endpoint'
    : (input.includes('password') || input.includes('locked out'))
    ? 'Verify user identity and reset MFA/password token'
    : 'Acknowledge ticket and route to support queue';

  if (String(evalCase.expectedFormat).toUpperCase() === 'JSON') {
    if (asksJsonOnly && specifiesFields && forbidsFiller) {
      return JSON.stringify({ category, priority, nextStep: action });
    }
    if (asksJson) {
      return `Sure! Here is the ticket classification:\n\`\`\`json\n{"category": "${category}", "priority": "${priority}"}\n\`\`\``;
    }
    return `As an AI assistant, this looks like a ${category} issue. You should investigate the logs and reply to the user soon.`;
  }
  if (forbidsFiller && specifiesFields) {
    return `Category: ${category} | Priority: ${priority} | Action: ${action}`;
  }
  return `As an AI assistant, I think this ticket is about ${category} and might need attention depending on your team schedule.`;
}

function buildLocalRun(store, promptId) {
  const prompt = store.prompts.find(p => p.id === promptId);
  if (!prompt) throw new Error(`Prompt template ${promptId} not found.`);
  const cases = store.cases.filter(c => c.taskName === prompt.taskName);
  if (!cases.length) throw new Error(`Add at least one test case for task '${prompt.taskName}' first.`);

  let passedCases = 0;
  let totalScore = 0;
  const results = cases.map((c, idx) => {
    const modelOutput = simulateLocally(prompt, c);
    const scored = scoreLocally(c, modelOutput);
    if (scored.passed) passedCases++;
    totalScore += scored.score;
    return {
      id: Date.now() + idx,
      caseId: c.id,
      caseTitle: c.title,
      inputText: c.inputText,
      expectedFormat: c.expectedFormat,
      modelOutput,
      score: scored.score,
      passed: scored.passed,
      formatValid: scored.formatValid,
      latencyMs: 14,
      justification: scored.justification
    };
  });

  const avg = Math.round((totalScore / cases.length) * 10) / 10;
  const runId = store.nextId++;
  const run = {
    id: runId,
    promptTemplateId: prompt.id,
    taskName: prompt.taskName,
    versionLabel: prompt.versionLabel,
    executionMode: 'BROWSER_DEMO_SIMULATOR',
    totalCases: cases.length,
    passedCases,
    passRate: Math.round((passedCases * 1000 / cases.length)) / 10,
    averageScore: avg,
    executedAt: new Date().toISOString(),
    results
  };
  store.runs.unshift(run);
  return run;
}

function getDemoStore() {
  const saved = localStorage.getItem(STORAGE_KEY);
  if (saved) return JSON.parse(saved);

  const store = {
    nextId: 100,
    prompts: [
      {
        id: 1,
        taskName: 'ticket-triage',
        versionLabel: 'v1',
        systemPrompt: 'You are a helpful support assistant. Read the user message and explain what happened.',
        userPromptTemplate: 'Classify this support ticket: {{input}}',
        changeNote: 'Initial unstructured prompt'
      },
      {
        id: 2,
        taskName: 'ticket-triage',
        versionLabel: 'v2',
        systemPrompt: 'Return ONLY valid JSON with no markdown and no extra text. Required keys: category, priority, nextStep.',
        userPromptTemplate: 'Classify this ticket concisely into category, priority, and nextStep: {{input}}',
        changeNote: 'Enforced strict raw JSON schema and removed filler'
      }
    ],
    cases: [
      {
        id: 1,
        taskName: 'ticket-triage',
        title: 'Double charge complaint',
        inputText: 'My card was charged twice for invoice #4021 and I need a refund.',
        expectedFormat: 'JSON',
        requiredKeywords: 'BILLING, HIGH, refund',
        forbiddenKeywords: 'As an AI, ```',
        maxWords: 45
      },
      {
        id: 2,
        taskName: 'ticket-triage',
        title: 'Production 500 error',
        inputText: 'Checkout API keeps returning HTTP 500 timeout since this morning.',
        expectedFormat: 'JSON',
        requiredKeywords: 'BUG, HIGH, logs',
        forbiddenKeywords: 'As an AI, ```',
        maxWords: 45
      },
      {
        id: 3,
        taskName: 'ticket-triage',
        title: 'Account locked out',
        inputText: 'User is locked out after 2FA reset and cannot log in.',
        expectedFormat: 'JSON',
        requiredKeywords: 'AUTH, HIGH, reset',
        forbiddenKeywords: 'As an AI, ```',
        maxWords: 45
      },
      {
        id: 4,
        taskName: 'ticket-triage',
        title: 'Slow report export',
        inputText: 'Monthly CSV export is slow when downloading older records.',
        expectedFormat: 'JSON',
        requiredKeywords: 'GENERAL, MEDIUM',
        forbiddenKeywords: 'As an AI, ```',
        maxWords: 45
      }
    ],
    runs: []
  };

  buildLocalRun(store, 1);
  buildLocalRun(store, 2);
  localStorage.setItem(STORAGE_KEY, JSON.stringify(store));
  return store;
}

function saveDemoStore(store) {
  localStorage.setItem(STORAGE_KEY, JSON.stringify(store));
}

function handleStaticApi(path, options = {}) {
  const store = getDemoStore();
  const method = (options.method || 'GET').toUpperCase();
  const body = options.body ? JSON.parse(options.body) : null;

  if (path === '/api/health') return { status: 'UP', geminiConfigured: false };
  if (path === '/api/prompts' && method === 'GET') return store.prompts;
  if (path === '/api/prompts' && method === 'POST') {
    const exists = store.prompts.some(p => p.taskName === body.taskName.trim() && p.versionLabel === body.versionLabel.trim());
    if (exists) throw new Error(`Version '${body.versionLabel}' already exists for task '${body.taskName}'.`);
    const created = { id: store.nextId++, ...body };
    store.prompts.push(created);
    saveDemoStore(store);
    return created;
  }
  if (path.startsWith('/api/cases') && method === 'GET') return store.cases;
  if (path === '/api/cases' && method === 'POST') {
    const created = { id: store.nextId++, ...body };
    store.cases.push(created);
    saveDemoStore(store);
    return created;
  }
  if (path.startsWith('/api/cases/') && method === 'DELETE') {
    const id = Number(path.split('/').pop());
    store.cases = store.cases.filter(c => c.id !== id);
    saveDemoStore(store);
    return null;
  }
  if (path === '/api/runs' && method === 'GET') return store.runs;
  if (path === '/api/runs' && method === 'POST') {
    const run = buildLocalRun(store, Number(body.promptTemplateId));
    saveDemoStore(store);
    return run;
  }
  if (path.startsWith('/api/runs/compare')) {
    const query = new URLSearchParams(path.split('?')[1]);
    const base = store.runs.find(r => r.id === Number(query.get('baselineRunId')));
    const cand = store.runs.find(r => r.id === Number(query.get('candidateRunId')));
    if (!base || !cand) throw new Error('Run not found.');
    if (base.taskName !== cand.taskName) throw new Error('Both runs must belong to the same task to compare.');
    const candMap = new Map(cand.results.map(r => [r.caseId, r]));
    let improvedCount = 0;
    let regressedCount = 0;
    const caseDiffs = [];
    for (const br of base.results) {
      const cr = candMap.get(br.caseId);
      if (!cr) continue;
      const delta = Math.round((cr.score - br.score) * 10) / 10;
      let changeStatus = 'UNCHANGED_FAIL';
      if (delta > 0 || (!br.passed && cr.passed)) {
        changeStatus = 'IMPROVED';
        improvedCount++;
      } else if (delta < 0 || (br.passed && !cr.passed)) {
        changeStatus = 'REGRESSED';
        regressedCount++;
      } else if (cr.passed) {
        changeStatus = 'UNCHANGED_PASS';
      }
      caseDiffs.push({
        caseId: br.caseId,
        caseTitle: br.caseTitle,
        baselineScore: br.score,
        candidateScore: cr.score,
        scoreDelta: delta,
        baselinePassed: br.passed,
        candidatePassed: cr.passed,
        changeStatus
      });
    }
    return {
      baselineRunId: base.id,
      baselineVersion: base.versionLabel,
      candidateRunId: cand.id,
      candidateVersion: cand.versionLabel,
      taskName: base.taskName,
      baselineAverageScore: base.averageScore,
      candidateAverageScore: cand.averageScore,
      averageScoreDelta: Math.round((cand.averageScore - base.averageScore) * 10) / 10,
      baselinePassRate: base.passRate,
      candidatePassRate: cand.passRate,
      improvedCount,
      regressedCount,
      caseDiffs
    };
  }
  if (path === '/api/score' && method === 'POST') {
    const evalCase = store.cases.find(c => c.id === Number(body.evalCaseId));
    if (!evalCase) throw new Error('Eval case not found.');
    return scoreLocally(evalCase, body.modelOutput);
  }
  throw new Error('Unsupported offline action');
}

async function detectBackend() {
  try {
    const res = await fetch('./api/health');
    if (res.ok) {
      const contentType = res.headers.get('content-type') || '';
      if (contentType.includes('application/json')) {
        state.staticMode = false;
        return await res.json();
      }
    }
  } catch {
    // Fall back to static browser demo mode
  }
  state.staticMode = true;
  return { status: 'UP', geminiConfigured: false };
}

async function api(path, options = {}) {
  if (state.staticMode) {
    return handleStaticApi(path, options);
  }
  const normalizedPath = path.startsWith('/') ? `.${path}` : path;
  const res = await fetch(normalizedPath, options);
  const text = await res.text();
  const data = text ? JSON.parse(text) : null;
  if (!res.ok) {
    throw new Error(data?.error || 'Request failed');
  }
  return data;
}

function showAlert(msg, isError = false) {
  const box = document.getElementById('alertBox');
  box.textContent = msg;
  box.className = isError ? 'alert error' : 'alert';
  box.classList.remove('hidden');
}

function clearAlert() {
  document.getElementById('alertBox').classList.add('hidden');
}

function escapeHtml(str) {
  return String(str ?? '')
    .replaceAll('&', '&amp;')
    .replaceAll('<', '&lt;')
    .replaceAll('>', '&gt;')
    .replaceAll('"', '&quot;');
}

function setupTabs() {
  document.querySelectorAll('.tab').forEach(btn => {
    btn.addEventListener('click', () => {
      document.querySelectorAll('.tab').forEach(b => b.classList.remove('active'));
      document.querySelectorAll('main > section').forEach(s => s.classList.add('hidden'));
      btn.classList.add('active');
      document.getElementById(`tab-${btn.dataset.tab}`).classList.remove('hidden');
      clearAlert();
    });
  });
}

async function loadAll() {
  try {
    const health = await detectBackend();
    const [prompts, cases, runs] = await Promise.all([
      api('/api/prompts'),
      api('/api/cases'),
      api('/api/runs')
    ]);
    state.prompts = prompts;
    state.cases = cases;
    state.runs = runs;

    const badge = document.getElementById('modeBadge');
    badge.textContent = state.staticMode
      ? 'Static Demo Mode (GitHub Pages)'
      : health.geminiConfigured
        ? 'Java Backend · Gemini Ready'
        : 'Java Backend · Offline Simulator';

    renderPrompts();
    renderCases();
    renderRuns();
    populateSelectors();
    if (runs.length >= 2) {
      await runComparison();
    }
  } catch (err) {
    showAlert(err.message, true);
  }
}

function populateSelectors() {
  const baselineSelect = document.getElementById('baselineSelect');
  const candidateSelect = document.getElementById('candidateSelect');
  const options = state.runs.map(r =>
    `<option value="${r.id}">#${r.id} · ${escapeHtml(r.taskName)} (${escapeHtml(r.versionLabel)}) — ${r.averageScore} pts</option>`
  ).join('');
  baselineSelect.innerHTML = options;
  candidateSelect.innerHTML = options;
  if (state.runs.length >= 2) {
    baselineSelect.value = state.runs[state.runs.length - 1].id;
    candidateSelect.value = state.runs[0].id;
  }

  const sandboxSelect = document.getElementById('sandboxCaseSelect');
  sandboxSelect.innerHTML = state.cases.map(c =>
    `<option value="${c.id}">${escapeHtml(c.taskName)} · ${escapeHtml(c.title)} (${escapeHtml(c.expectedFormat)})</option>`
  ).join('');
}

async function runComparison() {
  const baseId = document.getElementById('baselineSelect').value;
  const candId = document.getElementById('candidateSelect').value;
  if (!baseId || !candId) return;

  try {
    const cmp = await api(`/api/runs/compare?baselineRunId=${baseId}&candidateRunId=${candId}`);
    const deltaPrefix = cmp.averageScoreDelta > 0 ? '+' : '';
    document.getElementById('compareSummary').innerHTML = `
      <div class="stat-card"><small>Baseline (${escapeHtml(cmp.baselineVersion)})</small><strong>${cmp.baselineAverageScore} pts (${cmp.baselinePassRate}% pass)</strong></div>
      <div class="stat-card"><small>Candidate (${escapeHtml(cmp.candidateVersion)})</small><strong>${cmp.candidateAverageScore} pts (${cmp.candidatePassRate}% pass)</strong></div>
      <div class="stat-card"><small>Score Delta</small><strong>${deltaPrefix}${cmp.averageScoreDelta} pts</strong></div>
      <div class="stat-card"><small>Case Outcomes</small><strong>${cmp.improvedCount} improved / ${cmp.regressedCount} regressed</strong></div>
    `;

    const rows = cmp.caseDiffs.map(d => {
      const cls = d.changeStatus === 'IMPROVED' ? 'improved'
        : d.changeStatus === 'REGRESSED' ? 'regressed' : 'neutral';
      const sign = d.scoreDelta > 0 ? '+' : '';
      return `<tr>
        <td>${escapeHtml(d.caseTitle)}</td>
        <td>${d.baselineScore} (${d.baselinePassed ? 'PASS' : 'FAIL'})</td>
        <td>${d.candidateScore} (${d.candidatePassed ? 'PASS' : 'FAIL'})</td>
        <td>${sign}${d.scoreDelta}</td>
        <td><span class="pill ${cls}">${escapeHtml(d.changeStatus)}</span></td>
      </tr>`;
    }).join('');

    document.getElementById('compareTableWrap').innerHTML = `
      <table>
        <thead><tr><th>Test Case</th><th>Baseline</th><th>Candidate</th><th>Delta</th><th>Status</th></tr></thead>
        <tbody>${rows}</tbody>
      </table>
    `;
  } catch (err) {
    showAlert(err.message, true);
  }
}

function renderRuns() {
  const wrap = document.getElementById('runsList');
  wrap.innerHTML = state.runs.map(run => {
    const casesHtml = run.results.map(r => `
      <tr>
        <td><b>${escapeHtml(r.caseTitle)}</b></td>
        <td><pre class="code">${escapeHtml(r.modelOutput)}</pre></td>
        <td><span class="pill ${r.passed ? 'pass' : 'fail'}">${r.score} · ${r.passed ? 'PASS' : 'FAIL'}</span></td>
        <td class="meta">${escapeHtml(r.justification)}</td>
      </tr>
    `).join('');

    return `
      <div class="card">
        <div class="item-head">
          <div>
            <strong>Run #${run.id} · ${escapeHtml(run.taskName)} (${escapeHtml(run.versionLabel)})</strong>
            <div class="meta">${escapeHtml(run.executionMode)} · ${run.passedCases}/${run.totalCases} passed (${run.passRate}%) · Avg ${run.averageScore} pts</div>
          </div>
        </div>
        <table>
          <thead><tr><th>Case</th><th>Output</th><th>Score</th><th>Rubric Justification</th></tr></thead>
          <tbody>${casesHtml}</tbody>
        </table>
      </div>
    `;
  }).join('');
}

function renderPrompts() {
  const wrap = document.getElementById('promptsList');
  wrap.innerHTML = state.prompts.map(p => `
    <div class="card">
      <div class="item-head">
        <div>
          <strong>${escapeHtml(p.taskName)} · ${escapeHtml(p.versionLabel)}</strong>
          <div class="meta">${escapeHtml(p.changeNote || 'No change note')}</div>
        </div>
        <button class="btn primary small" onclick="executePrompt(${p.id})">Run Evaluation</button>
      </div>
      <div class="meta">System:</div>
      <pre class="code">${escapeHtml(p.systemPrompt)}</pre>
      <div class="meta">User Template:</div>
      <pre class="code">${escapeHtml(p.userPromptTemplate)}</pre>
    </div>
  `).join('');
}

function renderCases() {
  const wrap = document.getElementById('casesList');
  wrap.innerHTML = state.cases.map(c => `
    <div class="card">
      <div class="item-head">
        <div>
          <strong>${escapeHtml(c.title)}</strong>
          <div class="meta">${escapeHtml(c.taskName)} · Format: ${escapeHtml(c.expectedFormat)} · Max words: ${c.maxWords}</div>
        </div>
        <button class="btn danger small" onclick="removeCase(${c.id})">Delete</button>
      </div>
      <pre class="code">${escapeHtml(c.inputText)}</pre>
      <div class="meta">Required: ${escapeHtml(c.requiredKeywords || 'None')} | Forbidden: ${escapeHtml(c.forbiddenKeywords || 'None')}</div>
    </div>
  `).join('');
}

window.executePrompt = async (promptTemplateId) => {
  clearAlert();
  try {
    const useLiveGemini = document.getElementById('useLiveGemini').checked;
    const run = await api('/api/runs', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ promptTemplateId, useLiveGemini })
    });
    showAlert(`Run #${run.id} completed (${run.passedCases}/${run.totalCases} passed, avg ${run.averageScore} pts).`);
    await loadAll();
  } catch (err) {
    showAlert(err.message, true);
  }
};

window.removeCase = async (id) => {
  clearAlert();
  try {
    await api(`/api/cases/${id}`, { method: 'DELETE' });
    showAlert(`Deleted test case #${id}.`);
    await loadAll();
  } catch (err) {
    showAlert(err.message, true);
  }
};

document.getElementById('compareBtn').addEventListener('click', runComparison);

document.getElementById('promptForm').addEventListener('submit', async (e) => {
  e.preventDefault();
  clearAlert();
  const f = e.target;
  try {
    await api('/api/prompts', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        taskName: f.taskName.value,
        versionLabel: f.versionLabel.value,
        systemPrompt: f.systemPrompt.value,
        userPromptTemplate: f.userPromptTemplate.value,
        changeNote: f.changeNote.value
      })
    });
    f.versionLabel.value = '';
    f.changeNote.value = '';
    showAlert('Prompt version saved.');
    await loadAll();
  } catch (err) {
    showAlert(err.message, true);
  }
});

document.getElementById('caseForm').addEventListener('submit', async (e) => {
  e.preventDefault();
  clearAlert();
  const f = e.target;
  try {
    await api('/api/cases', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        taskName: f.taskName.value,
        title: f.title.value,
        inputText: f.inputText.value,
        expectedFormat: f.expectedFormat.value,
        requiredKeywords: f.requiredKeywords.value,
        forbiddenKeywords: f.forbiddenKeywords.value,
        maxWords: Number(f.maxWords.value)
      })
    });
    f.title.value = '';
    f.inputText.value = '';
    showAlert('Test case added.');
    await loadAll();
  } catch (err) {
    showAlert(err.message, true);
  }
});

document.getElementById('scoreForm').addEventListener('submit', async (e) => {
  e.preventDefault();
  clearAlert();
  try {
    const outcome = await api('/api/score', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        evalCaseId: Number(document.getElementById('sandboxCaseSelect').value),
        modelOutput: document.getElementById('sandboxOutput').value
      })
    });
    const resultBox = document.getElementById('sandboxResult');
    resultBox.innerHTML = `
      <div class="item-head">
        <strong>Rubric Score: ${outcome.score} / 100</strong>
        <span class="pill ${outcome.passed ? 'pass' : 'fail'}">${outcome.passed ? 'PASS' : 'FAIL'}</span>
      </div>
      <p class="meta">${escapeHtml(outcome.justification)}</p>
    `;
    resultBox.classList.remove('hidden');
  } catch (err) {
    showAlert(err.message, true);
  }
});

setupTabs();
loadAll();
