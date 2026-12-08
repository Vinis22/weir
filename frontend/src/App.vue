<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'

interface EdgeRequest {
  id: number
  tenantId: string
  status: string
  remainingTokens: number
  timestamp: string
}

const tenantId = ref('acme')
const allowedTotal = ref(0)
const blocked429Total = ref(0)
const remainingTokens = ref(10)
const capacity = 10
const loading = ref(false)
const requests = ref<EdgeRequest[]>([])

const totalReqs = computed(() => Math.max(1, allowedTotal.value + blocked429Total.value))
const allowPct = computed(() => ((allowedTotal.value / totalReqs.value) * 100).toFixed(0))

async function fetchMetrics() {
  try {
    const res = await fetch('/api/v1/edge/metrics')
    if (!res.ok) return
    const data = await res.json()
    allowedTotal.value = data.allowedTotal ?? 0
    blocked429Total.value = data.blocked429Total ?? 0
    if (typeof data.remainingTokens === 'number') {
      remainingTokens.value = data.remainingTokens
    }
    if (Array.isArray(data.requests)) {
      requests.value = data.requests
    }
  } catch {
    // Keep current state
  }
}

async function sendOne() {
  loading.value = true
  try {
    const res = await fetch(`/api/v1/edge/check?tenantId=${encodeURIComponent(tenantId.value)}`, {
      method: 'POST',
    })
    if (res.ok) {
      const data = await res.json()
      if (typeof data.remainingTokens === 'number') {
        remainingTokens.value = data.remainingTokens
      }
      await fetchMetrics()
    }
  } catch {
    // Ignore transient error
  } finally {
    loading.value = false
  }
}

async function sendBurst() {
  loading.value = true
  try {
    await Promise.all(
      Array.from({ length: 15 }, () =>
        fetch(`/api/v1/edge/check?tenantId=${encodeURIComponent(tenantId.value)}`, {
          method: 'POST',
        })
      )
    )
    await fetchMetrics()
  } catch {
    // Ignore transient error
  } finally {
    loading.value = false
  }
}

onMounted(fetchMetrics)
</script>

<template>
  <div class="edge-page">
    <header class="edge-header">
      <div class="header-inner">
        <div>
          <span class="kicker">LIMITADOR DE TRÁFEGO ATÔMICO (REDIS + LUA)</span>
          <h1>weir</h1>
          <p class="subtitle">
            Protege APIs contra rajadas e abuso por cliente (tenant). Cada cliente tem um balde de
            <strong>10 fichas</strong>: acabou a ficha, a requisição recebe <strong>HTTP 429</strong> na hora.
          </p>
        </div>
        <div class="cap-badge">
          <span class="cap-dot"></span>
          10 Fichas / Cliente
        </div>
      </div>
    </header>

    <main class="edge-main">
      <section class="guide-banner">
        <strong>Como testar em 5 segundos:</strong>
        <span>Clique em <em>Disparar Rajada (15 req)</em> — as 10 primeiras passam (200 OK) e as 5 excedentes são barradas (429).</span>
      </section>

      <section class="card bucket-card">
        <div class="bucket-top">
          <div>
            <h2>Balde de Fichas (Token Bucket)</h2>
            <p class="muted">
              Cliente <strong class="mono">{{ tenantId }}</strong> &middot;
              {{ remainingTokens }} de {{ capacity }} fichas disponíveis
            </p>
          </div>
          <div class="controls">
            <input v-model="tenantId" type="text" class="tenant-input" aria-label="Tenant ID" />
            <button type="button" class="btn-primary" :disabled="loading" @click="sendOne">
              Enviar 1 Req
            </button>
            <button type="button" class="btn-secondary" :disabled="loading" @click="sendBurst">
              Disparar Rajada (15 req)
            </button>
          </div>
        </div>

        <div class="slots-grid">
          <div
            v-for="n in capacity"
            :key="n"
            class="token-pill"
            :class="n <= remainingTokens ? 'active' : 'drained'"
          >
            <span class="slot-bar"></span>
            <span class="slot-lbl">T{{ n }}</span>
          </div>
        </div>

        <div class="split-section">
          <div class="split-row">
            <span class="stat-ok">PERMITIDAS (200 OK): {{ allowedTotal }} ({{ allowPct }}%)</span>
            <span class="stat-err">BARRADAS (429): {{ blocked429Total }}</span>
          </div>
          <div class="split-track">
            <div class="split-fill" :style="{ width: allowPct + '%' }"></div>
          </div>
        </div>
      </section>

      <section class="card">
        <div class="card-head">
          <h2>Fluxo de Requisições na Borda</h2>
          <span class="count-pill">{{ requests.length }} eventos</span>
        </div>
        <div class="table-wrap">
          <table>
            <thead>
              <tr>
                <th>ID</th>
                <th>Cliente</th>
                <th>Decisão</th>
                <th class="num">Fichas Restantes</th>
                <th>Horário</th>
              </tr>
            </thead>
            <tbody>
              <tr v-if="requests.length === 0">
                <td colspan="5" class="empty-cell">
                  Nenhuma requisição ainda. Clique em <strong>Enviar 1 Req</strong> ou <strong>Disparar Rajada (15 req)</strong> acima.
                </td>
              </tr>
              <tr v-for="req in requests" :key="req.id">
                <td class="mono muted">#{{ req.id }}</td>
                <td class="mono">{{ req.tenantId }}</td>
                <td>
                  <span class="badge" :class="req.status === 'ALLOWED' ? 'ok' : 'err'">
                    {{ req.status }}
                  </span>
                </td>
                <td class="num mono">{{ req.remainingTokens }}</td>
                <td class="mono muted">{{ req.timestamp }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>
    </main>
  </div>
</template>

<style scoped>
.edge-page {
  min-height: 100vh;
  background: #0d0f12;
  color: #f3f4f6;
  font-family: 'Geist Sans', 'SF Pro Display', -apple-system, BlinkMacSystemFont, sans-serif;
}
.edge-header {
  border-bottom: 1px solid #22262e;
  background: #12151a;
}
.header-inner {
  max-width: 1160px;
  margin: 0 auto;
  padding: 24px 32px;
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 20px;
}
.kicker {
  display: block;
  font-family: 'Geist Mono', monospace;
  font-size: 11px;
  letter-spacing: 0.08em;
  color: #9ca3af;
  margin-bottom: 4px;
}
.edge-header h1 {
  margin: 0 0 6px;
  font-size: 30px;
  font-weight: 700;
  letter-spacing: -0.03em;
}
.subtitle {
  margin: 0;
  font-size: 13px;
  color: #9ca3af;
  max-width: 620px;
  line-height: 1.5;
}
.cap-badge {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 6px 12px;
  border-radius: 999px;
  background: #181c23;
  border: 1px solid #2a303b;
  font-family: 'Geist Mono', monospace;
  font-size: 12px;
  color: #e5e7eb;
}
.cap-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: #38bdf8;
}
.edge-main {
  max-width: 1160px;
  margin: 0 auto;
  padding: 24px 32px 48px;
  display: flex;
  flex-direction: column;
  gap: 18px;
}
.guide-banner {
  background: #0c1f2e;
  border: 1px solid #0369a1;
  border-radius: 8px;
  padding: 12px 18px;
  font-size: 13px;
  color: #bae6fd;
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}
.card {
  background: #14171d;
  border: 1px solid #232832;
  border-radius: 10px;
  padding: 22px 24px;
}
.bucket-card {
  display: flex;
  flex-direction: column;
  gap: 20px;
}
.bucket-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 14px;
}
.bucket-top h2,
.card-head h2 {
  margin: 0 0 4px;
  font-size: 15px;
  font-weight: 600;
}
.muted {
  margin: 0;
  font-size: 13px;
  color: #9ca3af;
}
.controls {
  display: flex;
  align-items: center;
  gap: 8px;
}
.tenant-input {
  width: 110px;
  background: #0d0f12;
  border: 1px solid #2d3340;
  border-radius: 6px;
  padding: 8px 12px;
  color: #f3f4f6;
  font-family: 'Geist Mono', monospace;
  font-size: 13px;
}
.btn-primary {
  padding: 8px 16px;
  border-radius: 6px;
  border: none;
  background: #0284c7;
  color: #ffffff;
  font-weight: 600;
  font-size: 13px;
  cursor: pointer;
}
.btn-secondary {
  padding: 8px 16px;
  border-radius: 6px;
  border: 1px solid #2d3340;
  background: #1c2028;
  color: #e5e7eb;
  font-weight: 500;
  font-size: 13px;
  cursor: pointer;
}
.slots-grid {
  display: grid;
  grid-template-columns: repeat(10, 1fr);
  gap: 10px;
}
.token-pill {
  border-radius: 8px;
  padding: 12px 8px;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  border: 1px solid #232832;
  background: #0d0f12;
}
.token-pill.active {
  border-color: #0369a1;
  background: #0c1f2e;
}
.slot-bar {
  width: 100%;
  height: 6px;
  border-radius: 999px;
  background: #232832;
}
.token-pill.active .slot-bar {
  background: #38bdf8;
}
.slot-lbl {
  font-family: 'Geist Mono', monospace;
  font-size: 11px;
  color: #6b7280;
}
.token-pill.active .slot-lbl {
  color: #7dd3fc;
  font-weight: 600;
}
.split-section {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.split-row {
  display: flex;
  justify-content: space-between;
  font-family: 'Geist Mono', monospace;
  font-size: 12px;
}
.stat-ok {
  color: #38bdf8;
}
.stat-err {
  color: #fb7185;
}
.split-track {
  height: 8px;
  border-radius: 999px;
  background: #2b141c;
  overflow: hidden;
}
.split-fill {
  height: 100%;
  background: #0284c7;
  transition: width 0.25s ease;
}
.card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 14px;
}
.count-pill {
  font-family: 'Geist Mono', monospace;
  font-size: 12px;
  color: #9ca3af;
}
.table-wrap {
  overflow-x: auto;
}
table {
  width: 100%;
  border-collapse: collapse;
  font-size: 13px;
}
th {
  text-align: left;
  padding: 10px 12px;
  color: #9ca3af;
  font-weight: 500;
  border-bottom: 1px solid #232832;
}
td {
  padding: 12px;
  border-bottom: 1px solid #1c2028;
}
.num {
  text-align: right;
}
.mono {
  font-family: 'Geist Mono', monospace;
}
.empty-cell {
  text-align: center;
  color: #6b7280;
  padding: 28px;
}
.badge {
  display: inline-block;
  padding: 3px 8px;
  border-radius: 5px;
  font-size: 11px;
  font-weight: 600;
}
.badge.ok {
  background: #0c2638;
  color: #38bdf8;
}
.badge.err {
  background: #30131c;
  color: #fb7185;
}
@media (max-width: 850px) {
  .slots-grid {
    grid-template-columns: repeat(5, 1fr);
  }
}
</style>
