const API = "/api/v1";
const initialTheme = localStorage.getItem("pix_admin_theme") === "light" ? "light" : "dark";
document.documentElement.dataset.theme = initialTheme;
let token = sessionStorage.getItem("pix_admin_token");
let tokenExpiresAt = Number(sessionStorage.getItem("pix_admin_token_expires_at") || "0");
let operator = JSON.parse(sessionStorage.getItem("pix_admin_user") || "null");
let refreshTokenPromise = null;

function storeSession(data) {
  if (!data?.access_token) return;
  token = data.access_token;
  tokenExpiresAt = data.expires_at ? Date.parse(data.expires_at) : 0;
  sessionStorage.setItem("pix_admin_token", token);
  if (tokenExpiresAt) {
    sessionStorage.setItem("pix_admin_token_expires_at", String(tokenExpiresAt));
  }
  if (data.user) {
    operator = data.user;
    sessionStorage.setItem("pix_admin_user", JSON.stringify(operator));
  }
}

function showToast(message, tone = "info") {
  const container = document.getElementById("toast-container");
  if (!container || !message) return;
  const toast = document.createElement("div");
  toast.className = `toast ${tone}`;
  toast.innerHTML = `<span>${escapeHtml(message)}</span><button type="button" class="toast-close" aria-label="Fechar">✕</button>`;
  const dismiss = () => toast.remove();
  toast.querySelector(".toast-close").addEventListener("click", dismiss);
  container.append(toast);
  window.setTimeout(dismiss, tone === "error" ? 6000 : 4000);
}

const money = (cents) => new Intl.NumberFormat("pt-BR", { style: "currency", currency: "BRL" }).format((cents || 0) / 100);
const formatNumber = (value, maximumFractionDigits = 2) => new Intl.NumberFormat("pt-BR", { maximumFractionDigits }).format(value ?? 0);
const formatPercent = (value) => `${formatNumber(value, 1)}%`;
const dateTime = (value) => value ? new Intl.DateTimeFormat("pt-BR", { dateStyle: "short", timeStyle: "short" }).format(new Date(value)) : "-";
const dateOnly = (value) => new Intl.DateTimeFormat("pt-BR", { dateStyle: "short" }).format(new Date(`${value}T12:00:00`));
const STATUS_LABELS = {
  active: "Ativa",
  approved: "Aprovada",
  blocked: "Bloqueada",
  cancelled: "Cancelada",
  closed: "Encerrada",
  completed: "Concluída",
  dismissed: "Arquivada",
  failed: "Falhou",
  inactive: "Inativa",
  pending: "Pendente",
  processing: "Em processamento",
  refund_pending: "Estorno Pendente",
  refund_rejected: "Estorno Recusado",
  refunded: "Estornada",
  rejected: "Rejeitada",
  resolved: "Resolvida",
  suspended: "Suspensa",
  under_review: "Em análise"
};
const TRANSACTION_STATUS_GROUP_LABELS = {
  completed: "Concluídas",
  processing: "Em processamento",
  failed: "Falhas",
  cancelled: "Canceladas",
  refunded: "Estornadas"
};
const BLOCK_CATEGORY_LABELS = {
  fraud: "Suspeita de fraude",
  suspicious_activity: "Atividade suspeita / PLD",
  judicial: "Ordem judicial",
  administrative: "Medida administrativa / KYC",
  other: "Outro motivo"
};
const BLOCK_CATEGORY_EFFECTS = {
  fraud: {
    precautionary: false,
    text: "Bloqueio total antifraude: impede envios e recebimentos Pix nesta conta."
  },
  suspicious_activity: {
    precautionary: false,
    text: "Bloqueio total antifraude (PLD): impede envios e recebimentos Pix nesta conta."
  },
  judicial: {
    precautionary: true,
    text: "Bloqueio cautelar (BACEN): impede saídas Pix, mas mantém o recebimento de valores."
  },
  administrative: {
    precautionary: true,
    text: "Bloqueio administrativo: impede saídas Pix, mas mantém o recebimento de valores."
  },
  other: {
    precautionary: true,
    text: "Bloqueio cautelar: impede saídas Pix, mantendo recebimentos."
  }
};
const FRAUD_REPORT_CATEGORY_LABELS = {
  scam: "Golpe / Fraude",
  phishing: "Phishing",
  impersonation: "Falsa identidade",
  suspicious_activity: "Atividade suspeita",
  other: "Outro"
};
const blockCategoryLabel = (category) => BLOCK_CATEGORY_LABELS[category] || category || "Bloqueio";
const fraudCategoryLabel = (category) => FRAUD_REPORT_CATEGORY_LABELS[category] || category || "Outro";
const statusLabel = (status) => STATUS_LABELS[status] || status;
let loadedFraudReports = new Map();
let loadedRefundRequests = new Map();
const escapeHtml = (value) => String(value ?? "").replace(/[&<>"']/g, (character) => ({
  "&": "&amp;",
  "<": "&lt;",
  ">": "&gt;",
  '"': "&quot;",
  "'": "&#039;"
})[character]);

async function ensureFreshToken() {
  if (!token || !tokenExpiresAt) return;
  const remainingMs = tokenExpiresAt - Date.now();
  if (remainingMs > 180_000 || remainingMs <= 0) return;

  if (!refreshTokenPromise) {
    refreshTokenPromise = fetch(API + "/auth/refresh", {
      method: "POST",
      headers: {
        "Authorization": "Bearer " + token,
        "Accept": "application/json"
      }
    })
      .then(async (res) => {
        if (!res.ok) return;
        const body = await res.json();
        if (body?.data?.access_token) storeSession(body.data);
      })
      .catch(() => {})
      .finally(() => {
        refreshTokenPromise = null;
      });
  }
  await refreshTokenPromise;
}

async function api(path, options = {}) {
  if (!path.startsWith("/auth/")) await ensureFreshToken();
  let response;
  try {
    response = await fetch(API + path, {
      ...options,
      headers: {
        "Authorization": "Bearer " + token,
        "Accept": "application/json",
        ...(options.body ? { "Content-Type": "application/json" } : {})
      }
    });
  } catch (_) {
    throw new Error("Não foi possível acessar a API. Verifique se o backend está em execução.");
  }
  let body;
  try {
    body = await response.json();
  } catch (_) {
    throw new Error("O servidor respondeu em um formato inválido.");
  }
  if (response.status === 401) {
    sessionStorage.clear();
    token = null;
    location.reload();
  }
  if (!response.ok) throw new Error(body.error?.message || body.detail || body.error || "Erro ao carregar dados");
  return body.data;
}

function currentMonth() {
  const today = new Date();
  return `${today.getFullYear()}-${String(today.getMonth() + 1).padStart(2, "0")}`;
}

async function downloadFile(path, filename, contentType) {
  await ensureFreshToken();
  let response;
  try {
    response = await fetch(API + path, {
      headers: { "Authorization": "Bearer " + token, "Accept": "application/json" }
    });
  } catch (_) {
    throw new Error("Não foi possível acessar a API. Verifique se o backend está em execução.");
  }

  if (response.status === 401) {
    sessionStorage.clear();
    token = null;
    location.reload();
    return;
  }
  if (!response.ok) {
    let body;
    try {
      body = await response.json();
    } catch (_) {
      throw new Error("O servidor respondeu em um formato inválido.");
    }
    throw new Error(body.error?.message || body.detail || body.error || "Não foi possível gerar o arquivo.");
  }
  if (!response.headers.get("content-type")?.includes(contentType)) {
    throw new Error("O servidor respondeu em um formato inválido.");
  }

  const url = URL.createObjectURL(await response.blob());
  const link = document.createElement("a");
  link.href = url;
  link.download = filename;
  document.body.append(link);
  link.click();
  link.remove();
  window.setTimeout(() => URL.revokeObjectURL(url), 1000);
}

async function downloadAccountStatement(accountId, monthValue) {
  const monthMatch = /^(\d{4})-(\d{2})$/.exec(monthValue);
  if (!monthMatch) throw new Error("Selecione o mês do extrato.");

  const query = new URLSearchParams({ month: monthMatch[2], year: monthMatch[1] });
  await downloadFile(
    `/admin/accounts/${accountId}/reports/statement?${query}`,
    `extrato_conta_${accountId}_${monthValue}.pdf`,
    "application/pdf"
  );
}

document.getElementById("login-form").addEventListener("submit", async (event) => {
  event.preventDefault();
  const error = document.getElementById("login-error");
  error.textContent = "";
  try {
    const response = await fetch(API + "/auth/token", {
      method: "POST",
      headers: { "Content-Type": "application/json", "Accept": "application/json" },
      body: JSON.stringify({
        email: document.getElementById("email").value,
        password: document.getElementById("password").value,
        scopes: [ "profile:read", "profile:write", "users:admin", "accounts:admin", "reports:read", "transfers:read" ]
      })
    });
    const body = await response.json();
    if (!response.ok) throw new Error(body.error?.message || body.detail || "Não foi possível entrar");
    if (!body.data.scopes.includes("users:admin") || !body.data.scopes.includes("accounts:admin")) {
      throw new Error("Esta conta não possui acesso administrativo");
    }
    storeSession(body.data);
    showDashboard();
  } catch (err) {
    error.textContent = err.message;
  }
});

function showDashboard() {
  document.getElementById("login-screen").classList.add("hidden");
  document.getElementById("dashboard").classList.remove("hidden");
  document.getElementById("operator-name").textContent = operator?.name || "Operador";
  document.getElementById("operator-avatar").textContent = (operator?.name || "O").charAt(0).toUpperCase();
  loadOverview();
}

document.getElementById("logout").addEventListener("click", async () => {
  try { await api("/auth/token", { method: "DELETE" }); } catch (_) {}
  sessionStorage.clear();
  location.reload();
});

function switchView(viewName) {
  document.querySelectorAll(".nav-item").forEach((item) => {
    item.classList.toggle("active", item.dataset.view === viewName);
  });
  document.querySelectorAll(".view").forEach((view) => view.classList.add("hidden"));
  document.getElementById("view-" + viewName).classList.remove("hidden");
  const activeBtn = document.querySelector(`.nav-item[data-view="${viewName}"]`);
  document.getElementById("page-title").textContent = activeBtn ? activeBtn.childNodes[1]?.textContent?.trim() || activeBtn.textContent.trim() : "Painel";
  refreshCurrentView(viewName);
}

function refreshCurrentView(viewName = document.querySelector(".nav-item.active")?.dataset.view || "overview") {
  if (viewName === "overview") loadOverview();
  if (viewName === "analytics") loadAdminReports();
  if (viewName === "refunds") loadRefunds(document.getElementById("refund-status-filter").value);
  if (viewName === "reports") loadReports(document.getElementById("report-status-filter").value);
  if (viewName === "users") loadUsers(document.getElementById("user-search").value);
  if (viewName === "keys") loadPixKeys();
  if (viewName === "transactions") loadTransactions(document.getElementById("status-filter").value);
  if (viewName === "audit") loadAuditLogs();
}

document.querySelectorAll(".nav-item").forEach((button) => {
  button.addEventListener("click", () => switchView(button.dataset.view));
});

document.getElementById("refresh-btn").addEventListener("click", () => refreshCurrentView());
document.getElementById("change-password-btn").addEventListener("click", openChangePasswordModal);
document.getElementById("admin-report-apply").addEventListener("click", loadAdminReports);
document.getElementById("admin-report-export-csv").addEventListener("click", () => exportAdminReport("csv"));
document.getElementById("admin-report-export-pdf").addEventListener("click", () => exportAdminReport("pdf"));

function markUpdated() {
  const el = document.getElementById("last-updated");
  if (el) el.textContent = "Atualizado às " + new Intl.DateTimeFormat("pt-BR", { timeStyle: "medium" }).format(new Date());
}

function comparisonChangeLabel(metric) {
  if (metric.change_percent === null) {
    return metric.difference === 0 ? "Sem variação" : "Sem base anterior";
  }
  return `${metric.change_percent > 0 ? "+" : ""}${formatPercent(metric.change_percent)}`;
}

function comparisonCard(label, metric, formatter) {
  return `
    <article class="report-comparison-card">
      <span>${escapeHtml(label)}</span>
      <strong>${escapeHtml(comparisonChangeLabel(metric))}</strong>
      <small>Atual: ${escapeHtml(formatter(metric.current))} · anterior: ${escapeHtml(formatter(metric.previous))}</small>
    </article>`;
}

function comparisonPercentagePointCard(label, metric) {
  const difference = metric.difference_percentage_points;
  let change;
  if (difference !== null) {
    change = `${difference > 0 ? "+" : ""}${formatNumber(difference, 1)} p.p.`;
  } else {
    change = metric.previous === null ? "Sem base anterior" : "Sem dados no período atual";
  }
  const percentage = (value) => value === null ? "—" : formatPercent(value);
  return `
    <article class="report-comparison-card">
      <span>${escapeHtml(label)}</span>
      <strong>${escapeHtml(change)}</strong>
      <small>Atual: ${escapeHtml(percentage(metric.current))} · anterior: ${escapeHtml(percentage(metric.previous))}</small>
    </article>`;
}

function reportTrendLabel(bucket, granularity) {
  const start = dateOnly(bucket.start_date).slice(0, 5);
  return granularity === "day" ? start : `${start}–${dateOnly(bucket.end_date).slice(0, 5)}`;
}

function renderReportTrend(series) {
  const buckets = series.buckets || [];
  const maxAmount = buckets.reduce((maximum, bucket) =>
    Math.max(maximum, Number(bucket.amount_cents || 0), Number(bucket.comparison.amount_cents || 0)), 1
  );
  const granularityLabel = series.granularity === "day" ? "Por dia" : "Por semana";
  document.getElementById("admin-report-trend-granularity").textContent = granularityLabel;
  const chart = document.getElementById("admin-report-trend");
  chart.classList.toggle("weekly", series.granularity === "week");
  chart.setAttribute("aria-label", `Valor e quantidade de Pix concluídos agrupados ${series.granularity === "day" ? "por dia" : "por semana"}, comparados ao período anterior`);
  chart.innerHTML = buckets.length ? buckets.map((bucket) => {
    const currentAmount = Number(bucket.amount_cents || 0);
    const previousAmount = Number(bucket.comparison.amount_cents || 0);
    const currentHeight = Math.max(2, Math.round(currentAmount / maxAmount * 124));
    const previousHeight = Math.max(2, Math.round(previousAmount / maxAmount * 124));
    const currentCount = Number(bucket.completed_count || 0);
    const previousCount = Number(bucket.comparison.completed_count || 0);
    const title = `Atual (${dateOnly(bucket.start_date)}–${dateOnly(bucket.end_date)}): ${money(currentAmount)} · ${formatNumber(currentCount)} Pix. Anterior (${dateOnly(bucket.comparison.start_date)}–${dateOnly(bucket.comparison.end_date)}): ${money(previousAmount)} · ${formatNumber(previousCount)} Pix.`;
    return `
      <div class="report-trend-column" title="${escapeHtml(title)}">
        <div class="report-trend-bars">
          <span class="report-trend-bar current" style="height:${currentHeight}px"></span>
          <span class="report-trend-bar previous" style="height:${previousHeight}px"></span>
        </div>
        <small>${escapeHtml(currentCount)} / ${escapeHtml(previousCount)}</small>
        <span>${escapeHtml(reportTrendLabel(bucket, series.granularity))}</span>
      </div>`;
  }).join("") : `<p class="last-updated">Sem dados para o período selecionado.</p>`;
}

function durationLabel(hours) {
  if (hours === null) return "Sem decisões no período";
  return hours < 1 ? `${formatNumber(hours * 60, 0)} min` : `${formatNumber(hours, 1)} h`;
}

function optionalPercent(value) {
  return value === null ? "Sem decisões no período" : formatPercent(value);
}

function updateBadges(queues = {}) {
  const rBadge = document.getElementById("badge-refunds");
  const fBadge = document.getElementById("badge-reports");
  const rCount = Number(queues.pending_refund_requests || 0);
  const fCount = Number(queues.pending_fraud_reports || 0);
  rBadge.textContent = rCount;
  rBadge.classList.toggle("hidden", rCount === 0);
  fBadge.textContent = fCount;
  fBadge.classList.toggle("hidden", fCount === 0);
}

function applyTheme(theme) {
  const isLight = theme === "light";
  document.documentElement.dataset.theme = isLight ? "light" : "dark";
  localStorage.setItem("pix_admin_theme", isLight ? "light" : "dark");
  const button = document.getElementById("theme-toggle");
  button.textContent = isLight ? "☾ Tema escuro" : "☀ Tema claro";
  button.setAttribute("aria-label", isLight ? "Ativar tema escuro" : "Ativar tema claro");
  button.title = isLight ? "Ativar tema escuro" : "Ativar tema claro";
}

document.getElementById("theme-toggle").addEventListener("click", () => {
  applyTheme(document.documentElement.dataset.theme === "light" ? "dark" : "light");
});
applyTheme(initialTheme);

async function loadOverview() {
  try {
    const data = await api("/admin/overview");
    updateBadges(data.queues);
    const pixKeys = data.pix_keys || { active: 0, suspended: 0, by_type: {} };
    const scheduled = data.scheduled_transfers || { pending: 0, pending_amount_cents: 0 };
    const insights = data.insights || {};
    const trendPct = Number(insights.today_vs_avg_pct || 0);
    const trendLabel = `${trendPct > 0 ? "+" : ""}${formatPercent(trendPct)} vs média diária dos últimos 7 dias`;
    const averageKeys = Number(insights.avg_keys_per_account || 0);
    const formattedAverageKeys = formatNumber(averageKeys);
    const averageKeysLabel = averageKeys === 1 ? "1 chave ativa por conta" : `${formattedAverageKeys} chaves ativas por conta`;
    const insightCards = [
      [ "Variação do volume concluído hoje", `${trendLabel} · média diária ${money(insights.daily_avg_cents || 0)}`, trendPct >= 0 ? "up" : "warn" ],
      [ "Maior transferência concluída", money(insights.max_transaction_cents || 0), "info" ],
      [ "Taxa de estorno (por quantidade)", `${formatPercent(insights.refund_rate)} · ${money(insights.refunded_cents || 0)} devolvidos`, (insights.refund_rate || 0) > 10 ? "warn" : "info" ],
      [ "Risco e chaves Pix", `${money(insights.blocked_balance_cents || 0)} em contas bloqueadas · ${averageKeysLabel}`, (insights.blocked_balance_cents || 0) > 0 ? "warn" : "up" ]
    ];
    document.getElementById("insights-strip").innerHTML = insightCards.map(([ title, value, tone ]) =>
      `<div class="insight-pill ${escapeHtml(tone)}"><span>${escapeHtml(title)}</span><strong>${escapeHtml(value)}</strong></div>`
    ).join("");

    const cards = [
      [ "Usuários cadastrados", data.total_users, `${data.active_users} com conta ativa`, "active" ],
      [ "Usuários com sessão válida", data.online_users, "Não indica atividade em tempo real", "info" ],
      [ "Contas ativas", data.active_accounts, `${data.blocked_accounts} com bloqueio antifraude`, data.blocked_accounts > 0 ? "warn" : "active" ],
      [ "Saldo total nas contas", money(data.total_balance_cents), `${data.total_accounts} contas cadastradas`, "info" ],
      [ "Total transferido (concluídas)", money(data.total_moved_cents), `${money(data.moved_today_cents)} concluídos hoje`, "active" ],
      [ "Valor médio por transferência", money(data.average_ticket_cents), `${formatPercent(data.success_rate ?? 100)} das finalizadas foram concluídas`, "active" ],
      [ "Chaves Pix ativas", pixKeys.active, `${pixKeys.suspended} suspensas`, pixKeys.suspended > 0 ? "warn" : "active" ],
      [ "Agendamentos pendentes", scheduled.pending, `${money(scheduled.pending_amount_cents)} em transferências agendadas`, "info" ]
    ];
    document.getElementById("stats-grid").innerHTML = cards.map(([ label, value, note, tone ]) =>
      `<article class="stat-card"><span class="stat-label">${escapeHtml(label)}</span><strong class="stat-value">${escapeHtml(value)}</strong><span class="stat-note ${escapeHtml(tone)}">${escapeHtml(note)}</span></article>`
    ).join("");

    const max = Math.max(...data.daily.map((item) => item.amount_cents), 1);
    document.getElementById("volume-chart").innerHTML = data.daily.map((item) => {
      const height = Math.max(5, Math.round(item.amount_cents / max * 140));
      const day = new Date(item.date + "T12:00:00").toLocaleDateString("pt-BR", { weekday: "short" }).replace(".", "");
      const transferLabel = item.count === 1 ? "transferência" : "transferências";
      return `<div class="bar-column" title="${escapeHtml(money(item.amount_cents))} (${escapeHtml(item.count)} ${transferLabel})"><span class="bar-count">${escapeHtml(item.count)}</span><div class="bar" style="height:${height}px"></div><span>${escapeHtml(day)}</span></div>`;
    }).join("");

    const totalStatus = Object.values(data.status_counts).reduce((sum, count) => sum + count, 0) || 1;
    document.getElementById("status-list").innerHTML = Object.entries(data.status_counts).map(([ status, count ]) =>
      `<div class="status-row"><span>${escapeHtml(TRANSACTION_STATUS_GROUP_LABELS[status] || status)}</span><div class="status-track"><div class="status-fill ${escapeHtml(status)}" style="width:${count / totalStatus * 100}%"></div></div><strong>${escapeHtml(count)}</strong></div>`
    ).join("") || `<p class="last-updated">Sem transações.</p>`;

    const keyEntries = Object.entries(pixKeys.by_type || {});
    const totalKeys = keyEntries.reduce((sum, [ , count ]) => sum + count, 0) || 1;
    const keyLabels = { cpf: "CPF", cnpj: "CNPJ", email: "E-mail", phone: "Telefone", random: "Aleatória" };
    document.getElementById("keys-list").innerHTML = keyEntries.map(([ type, count ]) =>
      `<div class="status-row"><span>${escapeHtml(keyLabels[type] || type)}</span><div class="status-track"><div class="status-fill keys" style="width:${count / totalKeys * 100}%"></div></div><strong>${escapeHtml(count)}</strong></div>`
    ).join("") || `<p class="last-updated">Nenhuma chave ativa.</p>`;

    const failures = data.top_failure_reasons || [];
    const totalFailures = failures.reduce((sum, item) => sum + item.count, 0) || 1;
    document.getElementById("failure-reasons-list").innerHTML = failures.map((item) =>
      `<div class="failure-row" title="${escapeHtml(item.reason)}"><span>${escapeHtml(item.reason)}</span><div class="status-track"><div class="status-fill failed" style="width:${item.count / totalFailures * 100}%"></div></div><strong>${escapeHtml(item.count)}</strong></div>`
    ).join("") || `<p class="last-updated">Nenhuma falha registrada.</p>`;

    const topAccounts = data.top_accounts || [];
    document.getElementById("top-accounts-rows").innerHTML = topAccounts.map((acc) =>
      `<tr><td><strong>${escapeHtml(acc.owner_name)}</strong></td><td><small>${escapeHtml(acc.account_number)}</small></td><td>${escapeHtml(acc.tx_count)}</td><td><strong>${escapeHtml(money(acc.sent_cents))}</strong></td><td>${escapeHtml(money(acc.balance_cents))}</td></tr>`
    ).join("") || `<tr><td colspan="5">Nenhuma movimentação concluída.</td></tr>`;

    document.getElementById("recent-rows").innerHTML = data.recent_transactions.map((item) =>
      `<tr><td><strong>${escapeHtml(item.source.owner_name)}</strong><br><small>${escapeHtml(item.source.account_number)}</small></td><td>${escapeHtml(item.destination.owner_name)}<br><small>${escapeHtml(item.destination.account_number)}</small></td><td><strong>${escapeHtml(money(item.amount_cents))}</strong></td><td><span class="badge ${escapeHtml(item.status)}">${escapeHtml(statusLabel(item.status))}</span></td><td>${escapeHtml(dateTime(item.created_at))}</td></tr>`
    ).join("") || `<tr><td colspan="5">Nenhuma movimentação encontrada.</td></tr>`;
    markUpdated();
  } catch (error) {
    showToast(error.message, "error");
  }
}

function reportDateValue(date) {
  const month = String(date.getMonth() + 1).padStart(2, "0");
  const day = String(date.getDate()).padStart(2, "0");
  return `${date.getFullYear()}-${month}-${day}`;
}

function adminReportDates() {
  const startField = document.getElementById("admin-report-start");
  const endField = document.getElementById("admin-report-end");
  const today = new Date();
  if (!startField.value) startField.value = reportDateValue(new Date(today.getFullYear(), today.getMonth(), 1));
  if (!endField.value) endField.value = reportDateValue(today);

  if (startField.value > endField.value) {
    throw new Error("A data inicial não pode ser posterior à data final.");
  }
  return { startDate: startField.value, endDate: endField.value };
}

function reportDetailRow(label, value) {
  return `<div class="report-detail-row"><span>${escapeHtml(label)}</span><strong>${escapeHtml(value)}</strong></div>`;
}

async function loadAdminReports() {
  try {
    const dates = adminReportDates();
    const query = new URLSearchParams({ start_date: dates.startDate, end_date: dates.endDate });
    const data = await api(`/admin/reports?${query}`);
    const transactions = data.transactions;
    const comparison = data.comparison;
    const cards = [
      [ "Valor movimentado", money(transactions.total_moved_cents), `${transactions.completed_count} Pix concluídos`, "active" ],
      [ "Movimentações no período", transactions.total, `${transactions.failed_count} ${transactions.failed_count === 1 ? "falha" : "falhas"}`, "info" ],
      [ "Ticket médio", money(transactions.average_ticket_cents), "Somente Pix concluídos", "info" ],
      [ "Taxa de sucesso", transactions.success_rate === null ? "Sem dados no período" : formatPercent(transactions.success_rate), "Concluídas ÷ (concluídas + falhas)", "active" ],
      [ "Usuários cadastrados", data.users.total, `${data.users.active} com conta ativa · ${data.users.created_in_period} novos no período`, "info" ],
      [ "Contas ativas", data.accounts.active, `${data.accounts.closed} encerradas · ${data.accounts.fraud_blocked} bloqueadas por fraude`, data.accounts.fraud_blocked > 0 ? "warn" : "active" ],
      [ "Chaves canceladas", data.pix_keys.cancelled_in_period, `${data.pix_keys.cancelled} canceladas atualmente`, "info" ],
      [ "Estornos realizados", data.refunds.refunded_count, `${money(data.refunds.refunded_cents)} devolvidos`, "info" ]
    ];
    document.getElementById("admin-report-cards").innerHTML = cards.map(([ label, value, note, tone ]) =>
      `<article class="stat-card"><span class="stat-label">${escapeHtml(label)}</span><strong class="stat-value">${escapeHtml(value)}</strong><span class="stat-note ${escapeHtml(tone)}">${escapeHtml(note)}</span></article>`
    ).join("");

    const comparisonPeriod = comparison.period;
    document.getElementById("admin-report-comparison-period").textContent =
      `Comparado a ${dateOnly(comparisonPeriod.start_date)}–${dateOnly(comparisonPeriod.end_date)}`;
    document.getElementById("admin-report-comparison").innerHTML = [
      comparisonCard("Valor movimentado", comparison.transactions.total_moved_cents, money),
      comparisonCard("Pix concluídos", comparison.transactions.completed_count, formatNumber),
      comparisonPercentagePointCard("Taxa de sucesso", comparison.transactions.success_rate),
      comparisonCard("Denúncias recebidas", comparison.fraud.created_in_period, formatNumber),
      comparisonCard("Valor devolvido", comparison.refunds.refunded_cents, money)
    ].join("");
    renderReportTrend(data.trend);

    const statusTotal = Math.max(transactions.total, 1);
    document.getElementById("admin-report-status-list").innerHTML = Object.entries(TRANSACTION_STATUS_GROUP_LABELS).map(([ status, label ]) => {
      const count = transactions.status_counts[status] || 0;
      return `<div class="status-row"><span>${label}</span><div class="status-track"><div class="status-fill ${status}" style="width:${count / statusTotal * 100}%"></div></div><strong>${escapeHtml(count)}</strong></div>`;
    }).join("");

    document.getElementById("admin-report-keys-list").innerHTML = [
      reportDetailRow("Ativas", data.pix_keys.active),
      reportDetailRow("Suspensas", data.pix_keys.suspended),
      reportDetailRow("Canceladas no período", data.pix_keys.cancelled_in_period),
      reportDetailRow("Canceladas no total", data.pix_keys.cancelled)
    ].join("");
    document.getElementById("admin-report-fraud-list").innerHTML = [
      reportDetailRow("Recebidas no período", data.fraud.created_in_period),
      reportDetailRow("Resolvidas no período", data.fraud.resolved_in_period),
      reportDetailRow("Arquivadas no período", data.fraud.dismissed_in_period),
      reportDetailRow("Pendentes / em análise", data.fraud.open),
      reportDetailRow("Em aberto há 24h ou mais (fila atual)", data.fraud.open_over_24_hours),
      reportDetailRow("Em aberto há 72h ou mais (fila atual)", data.fraud.open_over_72_hours),
      reportDetailRow("Mediana até resolução (horas corridas)", durationLabel(data.fraud.median_resolution_hours)),
      reportDetailRow("Bloqueios no período", data.accounts.fraud_blocks_in_period)
    ].join("");
    document.getElementById("admin-report-refunds-list").innerHTML = [
      reportDetailRow("Pedidos no período", data.refunds.requested_in_period),
      reportDetailRow("Aprovados no período", data.refunds.approved_in_period),
      reportDetailRow("Rejeitados no período", data.refunds.rejected_in_period),
      reportDetailRow("Taxa de aprovação", optionalPercent(data.refunds.approval_rate)),
      reportDetailRow("Taxa de rejeição", optionalPercent(data.refunds.rejection_rate)),
      reportDetailRow("Pendentes agora", data.refunds.pending),
      reportDetailRow("Pendentes há 24h ou mais (fila atual)", data.refunds.pending_over_24_hours),
      reportDetailRow("Pendentes há 72h ou mais (fila atual)", data.refunds.pending_over_72_hours),
      reportDetailRow("Mediana até decisão (horas corridas)", durationLabel(data.refunds.median_review_hours)),
      reportDetailRow("Valor devolvido", money(data.refunds.refunded_cents))
    ].join("");

    document.getElementById("admin-report-transactions").innerHTML = data.latest_transactions.map((transaction) =>
      `<tr>
        <td><strong>${escapeHtml(dateTime(transaction.created_at))}</strong><br><small>${escapeHtml(transaction.end_to_end_id)}</small></td>
        <td>${escapeHtml(transaction.source_name)}</td>
        <td>${escapeHtml(transaction.destination_name)}</td>
        <td><strong>${escapeHtml(money(transaction.amount_cents))}</strong></td>
        <td><span class="badge ${escapeHtml(transaction.status)}">${escapeHtml(statusLabel(transaction.status))}</span></td>
      </tr>`
    ).join("") || `<tr><td colspan="5">Nenhuma movimentação encontrada neste período.</td></tr>`;
    markUpdated();
  } catch (error) {
    showToast(error.message, "error");
  }
}

async function exportAdminReport(format) {
  try {
    const dates = adminReportDates();
    const query = new URLSearchParams({
      start_date: dates.startDate,
      end_date: dates.endDate,
      format
    });
    const contentType = format === "csv" ? "text/csv" : "application/pdf";
    await downloadFile(
      `/admin/reports?${query}`,
      `relatorio_administrativo_${dates.startDate}_${dates.endDate}.${format}`,
      contentType
    );
  } catch (error) {
    showToast(error.message, "error");
  }
}

document.getElementById("refund-status-filter").addEventListener("change", (event) => loadRefunds(event.target.value));
async function loadRefunds(status = "pending") {
  try {
    const query = status ? `&status=${encodeURIComponent(status)}` : "";
    const data = await api(`/admin/refund_requests?per_page=50${query}`);
    loadedRefundRequests = new Map(data.items.map((req) => [ String(req.id), req ]));
    document.getElementById("refunds-rows").innerHTML = data.items.map((req) => {
      const tx = req.transaction;
      const actions = req.status === "pending"
        ? `<div class="btn-group">
             <button class="btn-sm success" data-action="open-refund-approve" data-id="${escapeHtml(req.id)}">Aprovar</button>
             <button class="btn-sm danger" data-action="open-refund-reject" data-id="${escapeHtml(req.id)}">Rejeitar</button>
           </div>`
        : `<small>${escapeHtml(req.decision_note || (req.reviewed_by ? `Por ${req.reviewed_by.name}` : "-"))}</small>`;
      return `<tr>
        <td><strong>#${escapeHtml(req.id)}</strong><br><small>${escapeHtml(dateTime(req.created_at))}</small></td>
        <td><strong>${escapeHtml(req.requested_by.name)}</strong><br><small>${escapeHtml(req.requested_by.email)}</small></td>
        <td>${escapeHtml(tx.source_owner)} (${escapeHtml(tx.source_account)})<br><small>→ ${escapeHtml(tx.destination_owner)} (${escapeHtml(tx.destination_account)})</small></td>
        <td><strong>${escapeHtml(money(tx.amount_cents))}</strong><br><small>Saldo dest: ${escapeHtml(money(tx.destination_balance_cents))}</small></td>
        <td class="cell-wrap"><strong>${escapeHtml(req.category)}</strong>: ${escapeHtml(req.reason)}</td>
        <td><span class="badge ${escapeHtml(req.status)}">${escapeHtml(statusLabel(req.status))}</span></td>
        <td>${actions}</td>
      </tr>`;
    }).join("") || `<tr><td colspan="7">Nenhuma solicitação de estorno encontrada.</td></tr>`;
    markUpdated();
  } catch (error) {
    showToast(error.message, "error");
  }
}

function openRefundDecisionModal(refundId, initialDecision = "approve") {
  const req = loadedRefundRequests.get(String(refundId));
  if (!req) return;
  const tx = req.transaction;
  const modal = document.getElementById("admin-modal");
  const isApprove = initialDecision === "approve";
  document.getElementById("admin-modal-title").textContent = `Analisar estorno #${req.id}`;
  document.getElementById("admin-modal-body").innerHTML = `
    <section class="modal-section">
      <h3>Dados da solicitação</h3>
      <dl class="detail-grid">
        ${detailField("Solicitante", `${req.requested_by.name} (${req.requested_by.email})`)}
        ${detailField("Valor do estorno", money(tx.amount_cents))}
        ${detailField("Origem", `${tx.source_owner} (Conta ${tx.source_account})`)}
        ${detailField("Destino", `${tx.destination_owner} (Conta ${tx.destination_account})`)}
        ${detailField("Saldo disponível no destino", money(tx.destination_balance_cents))}
        ${detailField("Motivo informado", `${req.category}: ${req.reason}`)}
      </dl>
    </section>
    <form id="refund-decision-form" class="modal-section" data-refund-id="${escapeHtml(req.id)}">
      <h3>Decisão do operador</h3>
      <label>Ação
        <select id="refund-decision-action">
          <option value="approve" ${isApprove ? "selected" : ""}>Aprovar e estornar valor ao remetente</option>
          <option value="reject" ${!isApprove ? "selected" : ""}>Rejeitar solicitação de estorno</option>
        </select>
      </label>
      <label>Parecer / observação
        <textarea id="refund-decision-note" maxlength="255" placeholder="${isApprove ? "Observação da aprovação (opcional)..." : "Informe o motivo da rejeição (obrigatório)..."}"></textarea>
      </label>
      <p id="refund-decision-feedback" class="modal-feedback" role="alert"></p>
      <div class="btn-group">
        <button type="submit" id="refund-decision-submit" class="btn-sm ${isApprove ? "success" : "danger"}" style="height:40px;padding:0 16px">${isApprove ? "Confirmar aprovação & estorno" : "Confirmar rejeição"}</button>
        <button type="button" class="btn-sm" data-close-modal style="height:40px;padding:0 16px">Cancelar</button>
      </div>
    </form>
  `;
  modal.showModal();
}

document.getElementById("report-status-filter").addEventListener("change", (event) => loadReports(event.target.value));
async function loadReports(status = "pending") {
  try {
    const query = status ? `&status=${encodeURIComponent(status)}` : "";
    const data = await api(`/admin/fraud_reports?per_page=50${query}`);
    loadedFraudReports = new Map(data.items.map((rep) => [ String(rep.id), rep ]));
    document.getElementById("reports-rows").innerHTML = data.items.map((rep) => {
      const acc = rep.reported_account;
      const actions = [ "pending", "under_review" ].includes(rep.status)
        ? `<button class="btn-sm" data-action="open-resolve-report" data-id="${escapeHtml(rep.id)}">Analisar / Resolver</button>`
        : `<small>${escapeHtml(rep.resolution_note || "-")}</small>`;
      return `<tr>
        <td><strong>#${escapeHtml(rep.id)}</strong><br><small>${escapeHtml(dateTime(rep.created_at))}</small></td>
        <td><strong>${escapeHtml(rep.reporter.name)}</strong><br><small>${escapeHtml(rep.reporter.email)}</small></td>
        <td><strong>${escapeHtml(acc.owner_name)}</strong><br><small>Conta ${escapeHtml(acc.account_number)} · Saldo ${escapeHtml(money(acc.balance_cents))}</small></td>
        <td class="cell-wrap"><strong>${escapeHtml(fraudCategoryLabel(rep.category))}</strong>: ${escapeHtml(rep.description)}</td>
        <td><strong>${escapeHtml(acc.total_reports_count)} reports</strong><br>${acc.fraud_blocked ? '<span class="badge failed">Bloqueada (Fraude)</span>' : (acc.status === "blocked" ? '<span class="badge blocked">Bloqueada</span>' : '<span class="badge active">Ativa</span>')}</td>
        <td><span class="badge ${escapeHtml(rep.status)}">${escapeHtml(statusLabel(rep.status))}</span></td>
        <td>${actions}</td>
      </tr>`;
    }).join("") || `<tr><td colspan="7">Nenhuma denúncia encontrada.</td></tr>`;
    markUpdated();
  } catch (error) {
    showToast(error.message, "error");
  }
}

function openResolveReportModal(reportId) {
  const rep = loadedFraudReports.get(String(reportId));
  if (!rep) return;
  const acc = rep.reported_account;
  const modal = document.getElementById("admin-modal");
  document.getElementById("admin-modal-title").textContent = `Analisar denúncia #${rep.id}`;
  document.getElementById("admin-modal-body").innerHTML = `
    <section class="modal-section">
      <h3>Resumo da denúncia</h3>
      <dl class="detail-grid">
        ${detailField("Denunciante", `${rep.reporter.name} (${rep.reporter.email})`)}
        ${detailField("Conta denunciada", `${acc.owner_name} · Conta ${acc.account_number}`)}
        ${detailField("Categoria", fraudCategoryLabel(rep.category))}
        ${detailField("Total de denúncias", `${acc.total_reports_count} report(s)`)}
        ${detailField("Descrição", rep.description)}
        ${detailField("Situação atual da conta", acc.fraud_blocked ? "Bloqueio antifraude ativo" : statusLabel(acc.status))}
      </dl>
    </section>
    <form id="resolve-report-form" class="modal-section" data-report-id="${escapeHtml(rep.id)}">
      <h3>Decisão do operador</h3>
      <label>Novo status da denúncia
        <select id="resolve-report-status">
          <option value="resolved">Resolver denúncia</option>
          <option value="under_review">Manter em análise</option>
          <option value="dismissed">Arquivar (sem indícios)</option>
        </select>
      </label>
      <label>Parecer / nota de resolução
        <textarea id="resolve-report-note" maxlength="255" placeholder="Descreva a análise realizada e a justificativa da decisão..." required></textarea>
      </label>
      ${acc.fraud_blocked
        ? `<p class="last-updated">Esta conta já possui bloqueio antifraude ativo.</p>`
        : `<label class="checkbox-row"><input id="resolve-report-block" type="checkbox"> Aplicar bloqueio antifraude na conta denunciada</label>`}
      <p id="resolve-report-feedback" class="modal-feedback" role="alert"></p>
      <div class="btn-group">
        <button type="submit" class="btn-sm success" style="height:40px;padding:0 16px">Confirmar decisão</button>
        <button type="button" class="btn-sm" data-close-modal style="height:40px;padding:0 16px">Cancelar</button>
      </div>
    </form>
  `;
  modal.showModal();
}

function openChangePasswordModal() {
  if (!operator?.id) return;
  const modal = document.getElementById("admin-modal");
  document.getElementById("admin-modal-title").textContent = "Alterar senha do operador";
  document.getElementById("admin-modal-body").innerHTML = `
    <form id="change-password-form" class="modal-section">
      <h3>Segurança da conta (${escapeHtml(operator.email)})</h3>
      <p class="last-updated">A nova senha deve ter entre 12 e 128 caracteres. Alterar a senha revoga sessões em outros dispositivos.</p>
      <label>Senha atual
        <input id="cp-current" type="password" autocomplete="current-password" required>
      </label>
      <label>Nova senha (mínimo 12 caracteres)
        <input id="cp-new" type="password" autocomplete="new-password" minlength="12" maxlength="128" required>
      </label>
      <label>Confirmar nova senha
        <input id="cp-confirm" type="password" autocomplete="new-password" minlength="12" maxlength="128" required>
      </label>
      <p id="cp-feedback" class="modal-feedback" role="alert"></p>
      <div class="btn-group">
        <button type="submit" class="btn-sm success" style="height:40px;padding:0 16px">Atualizar senha</button>
        <button type="button" class="btn-sm" data-close-modal style="height:40px;padding:0 16px">Cancelar</button>
      </div>
    </form>
  `;
  modal.showModal();
}

let userSearchTimer;
document.getElementById("user-search").addEventListener("input", (event) => {
  clearTimeout(userSearchTimer);
  userSearchTimer = setTimeout(() => loadUsers(event.target.value), 300);
});

async function loadUsers(search = "") {
  try {
    const data = await api("/admin/users?per_page=50" + (search ? "&search=" + encodeURIComponent(search) : ""));
    document.getElementById("users-rows").innerHTML = data.items.map((user) =>
      `<tr>
        <td><div class="person"><div class="mini-avatar">${escapeHtml(user.name.charAt(0).toUpperCase())}</div><div><strong>${escapeHtml(user.name)}</strong><span>${escapeHtml(user.email)}</span></div></div></td>
        <td>${user.role === "operator" ? "Operador" : "Cliente"}</td>
        <td><span class="badge ${escapeHtml(user.status)}">${user.status === "active" ? "Ativo" : "Inativo"}</span>${user.online ? ' <span class="badge active">Sessão válida</span>' : ""}</td>
        <td>${escapeHtml(user.accounts_count)}</td>
        <td><strong>${escapeHtml(money(user.balance_cents))}</strong></td>
        <td>${escapeHtml(dateTime(user.last_active_at))}</td>
        <td><button class="btn-sm" data-action="manage-user" data-id="${escapeHtml(user.id)}">Gerenciar</button></td>
      </tr>`
    ).join("") || `<tr><td colspan="7">Nenhum usuário encontrado.</td></tr>`;
    markUpdated();
  } catch (error) {
    showToast(error.message, "error");
  }
}

let keySearchTimer;
document.getElementById("key-search").addEventListener("input", () => {
  clearTimeout(keySearchTimer);
  keySearchTimer = setTimeout(() => loadPixKeys(), 300);
});
document.getElementById("key-status-filter").addEventListener("change", () => loadPixKeys());

async function loadPixKeys() {
  try {
    const search = document.getElementById("key-search").value.trim();
    const status = document.getElementById("key-status-filter").value;
    const params = new URLSearchParams({ per_page: "50" });
    if (search) params.set("search", search);
    if (status) params.set("status", status);

    const data = await api(`/admin/pix_keys?${params.toString()}`);
    document.getElementById("keys-rows").innerHTML = data.items.map((k) => {
      const actions = [];
      if (k.status === "suspended") actions.push(`<button class="btn-sm success" data-action="unblock-key" data-id="${escapeHtml(k.id)}">Desbloquear</button>`);
      if (k.status === "active") actions.push(`<button class="btn-sm warn" data-action="suspend-key" data-id="${escapeHtml(k.id)}">Suspender</button>`);
      if (k.status !== "cancelled") actions.push(`<button class="btn-sm danger" data-action="cancel-key" data-id="${escapeHtml(k.id)}">Cancelar</button>`);

      return `<tr>
        <td><strong>${escapeHtml(k.key_type.toUpperCase())}</strong></td>
        <td>${escapeHtml(k.key_value)}</td>
        <td><strong>${escapeHtml(k.owner_name)}</strong><br><small>Conta ${escapeHtml(k.account_number)}</small></td>
        <td><span class="badge ${escapeHtml(k.status)}">${escapeHtml(statusLabel(k.status))}</span></td>
        <td>${escapeHtml(dateTime(k.created_at))}</td>
        <td><div class="btn-group">${actions.join("") || "-"}</div></td>
      </tr>`;
    }).join("") || `<tr><td colspan="6">Nenhuma chave PIX encontrada.</td></tr>`;
    markUpdated();
  } catch (error) {
    showToast(error.message, "error");
  }
}

document.getElementById("status-filter").addEventListener("change", (event) => loadTransactions(event.target.value));
async function loadTransactions(status = "") {
  try {
    const data = await api("/admin/transactions?per_page=50" + (status ? "&status=" + encodeURIComponent(status) : ""));
    document.getElementById("transactions-rows").innerHTML = data.items.map((item) => {
      const note = item.refund && item.refund.decision_note
        ? `<br><small style="color:var(--muted);font-style:italic">Nota: ${escapeHtml(item.refund.decision_note)}</small>`
        : "";
      return `<tr class="transaction-row" data-transaction-id="${escapeHtml(item.id)}" tabindex="0" aria-label="Detalhes da movimentação ${escapeHtml(item.end_to_end_id || item.id)}">
        <td><small>${escapeHtml(item.end_to_end_id || item.id)}</small></td>
        <td>${escapeHtml(item.source.owner_name)}<br><small>${escapeHtml(item.source.account_number)}</small></td>
        <td>${escapeHtml(item.destination.owner_name)}<br><small>${escapeHtml(item.destination.account_number)}</small></td>
        <td><strong>${escapeHtml(money(item.amount_cents))}</strong></td>
        <td><span class="badge ${escapeHtml(item.status)}">${escapeHtml(statusLabel(item.status))}</span>${note}</td>
        <td>${escapeHtml(dateTime(item.created_at))}</td>
        <td><button class="btn-sm" data-action="transaction-details" data-id="${escapeHtml(item.id)}">Ver detalhes</button></td>
      </tr>`;
    }).join("") || `<tr><td colspan="7">Nenhuma movimentação encontrada.</td></tr>`;
    markUpdated();
  } catch (error) {
    showToast(error.message, "error");
  }
}

document.getElementById("transactions-rows").addEventListener("click", (event) => {
  if (event.target.closest("button")) return;
  const row = event.target.closest("tr[data-transaction-id]");
  if (row) openTransactionModal(row.dataset.transactionId);
});

document.getElementById("transactions-rows").addEventListener("keydown", (event) => {
  if (!["Enter", " "].includes(event.key)) return;
  const row = event.target.closest("tr[data-transaction-id]");
  if (!row) return;
  event.preventDefault();
  openTransactionModal(row.dataset.transactionId);
});

function detailField(label, value) {
  return `<div class="detail-item"><dt>${escapeHtml(label)}</dt><dd>${escapeHtml(value ?? "-")}</dd></div>`;
}

function renderTransactionAccount(title, account) {
  const blockSummary = account.fraud_blocked || account.status === "blocked"
    ? `${blockCategoryLabel(account.block_category || (account.fraud_blocked ? "fraud" : null))}${account.block_reason || account.fraud_block_reason ? ` — ${account.block_reason || account.fraud_block_reason}` : ""}`
    : "Não";
  return `
    <section class="modal-section">
      <h3>${escapeHtml(title)}</h3>
      <dl class="detail-grid">
        ${detailField("Titular", account.owner_name)}
        ${detailField("E-mail", account.owner_email)}
        ${detailField("Agência", account.agency_number)}
        ${detailField("Conta", account.account_number)}
        ${detailField("Situação", statusLabel(account.status))}
        ${detailField("Saldo atual", money(account.balance_cents))}
        ${detailField("Bloqueio", blockSummary)}
      </dl>
    </section>`;
}

async function openTransactionModal(transactionId) {
  try {
    const transaction = await api(`/admin/transactions/${transactionId}`);
    const modal = document.getElementById("admin-modal");
    const location = transaction.latitude && transaction.longitude
      ? `${transaction.latitude}, ${transaction.longitude}`
      : "Não informada";
    const events = transaction.events.map((event) => `
      <tr>
        <td>${escapeHtml(dateTime(event.created_at))}</td>
        <td>${escapeHtml(event.previous_status ? statusLabel(event.previous_status) : "-")} → ${escapeHtml(statusLabel(event.current_status))}</td>
        <td>${escapeHtml(event.reason || "-")}</td>
        <td>${escapeHtml(money(event.amount_cents))}</td>
        <td>${escapeHtml(event.latitude && event.longitude ? `${event.latitude}, ${event.longitude}` : "-")}</td>
      </tr>`).join("") || `<tr><td colspan="5">Nenhuma alteração de status registrada.</td></tr>`;
    const refundRequests = transaction.refund_requests.map((request) => `
      <tr>
        <td>#${escapeHtml(request.id)}</td>
        <td>${escapeHtml(statusLabel(request.status))}</td>
        <td>${escapeHtml(request.category)}</td>
        <td>${escapeHtml(request.reason)}</td>
        <td>${escapeHtml(request.decision_note || "-")}</td>
        <td>${escapeHtml(request.requested_by)}</td>
        <td>${escapeHtml(request.reviewed_by || "-")}</td>
        <td>${escapeHtml(dateTime(request.created_at))}</td>
      </tr>`).join("") || `<tr><td colspan="8">Nenhuma solicitação de estorno vinculada.</td></tr>`;
    const fraudReports = transaction.fraud_reports.map((report) => `
      <tr>
        <td>#${escapeHtml(report.id)}</td>
        <td>${escapeHtml(statusLabel(report.status))}</td>
        <td>${escapeHtml(report.category)}</td>
        <td>${escapeHtml(report.description)}</td>
        <td>${escapeHtml(report.resolution_note || "-")}</td>
        <td>${escapeHtml(report.reporter)}</td>
        <td>${escapeHtml(dateTime(report.created_at))}</td>
      </tr>`).join("") || `<tr><td colspan="7">Nenhuma denúncia vinculada.</td></tr>`;

    document.getElementById("admin-modal-title").textContent = `Movimentação #${transaction.id}`;
    document.getElementById("admin-modal-body").innerHTML = `
      <section class="modal-section">
        <h3>Dados da movimentação</h3>
        <dl class="detail-grid">
          ${detailField("End-to-end ID", transaction.end_to_end_id)}
          ${detailField("Status", statusLabel(transaction.status))}
          ${detailField("Valor", money(transaction.amount_cents))}
          ${detailField("Chave Pix utilizada", transaction.pix_key_used)}
          ${detailField("Descrição", transaction.description)}
          ${detailField("Motivo da falha", transaction.failure_reason)}
          ${detailField("Criada em", dateTime(transaction.created_at))}
          ${detailField("Atualizada em", dateTime(transaction.updated_at))}
          ${detailField("Cancelada em", dateTime(transaction.cancelled_at))}
          ${detailField("Estornada em", dateTime(transaction.refunded_at))}
          ${detailField("Localização", location)}
        </dl>
      </section>
      <div class="details-grid">
        ${renderTransactionAccount("Origem", transaction.source)}
        ${renderTransactionAccount("Destino", transaction.destination)}
      </div>
      <section class="modal-section">
        <h3>Histórico de status</h3>
        <div class="table-wrap"><table><thead><tr><th>Data</th><th>Transição</th><th>Motivo</th><th>Valor</th><th>Localização</th></tr></thead><tbody>${events}</tbody></table></div>
      </section>
      <section class="modal-section">
        <h3>Solicitações de estorno</h3>
        <div class="table-wrap"><table><thead><tr><th>ID</th><th>Status</th><th>Categoria</th><th>Motivo</th><th>Decisão</th><th>Solicitante</th><th>Revisor</th><th>Data</th></tr></thead><tbody>${refundRequests}</tbody></table></div>
      </section>
      <section class="modal-section">
        <h3>Denúncias vinculadas</h3>
        <div class="table-wrap"><table><thead><tr><th>ID</th><th>Status</th><th>Categoria</th><th>Descrição</th><th>Resolução</th><th>Denunciante</th><th>Data</th></tr></thead><tbody>${fraudReports}</tbody></table></div>
      </section>
    `;
    modal.showModal();
  } catch (error) {
    showToast(error.message, "error");
  }
}

async function loadAuditLogs() {
  try {
    const data = await api("/admin/audit_logs?per_page=50");
    document.getElementById("audit-rows").innerHTML = data.items.map((log) =>
      `<tr>
        <td>${escapeHtml(dateTime(log.created_at))}</td>
        <td><strong>${escapeHtml(log.operator_name)}</strong><br><small>${escapeHtml(log.operator_email)}</small></td>
        <td><span class="badge processing">${escapeHtml(log.action)}</span></td>
        <td>${escapeHtml(log.target_type)} #${escapeHtml(log.target_id)}</td>
        <td class="cell-wrap"><small>${escapeHtml(JSON.stringify(log.details || {}))}</small></td>
        <td><small>${escapeHtml(log.ip_address || "-")}</small></td>
      </tr>`
    ).join("") || `<tr><td colspan="6">Nenhum registro de auditoria.</td></tr>`;
    markUpdated();
  } catch (error) {
    showToast(error.message, "error");
  }
}

async function openUserModal(userId) {
  try {
    const u = await api(`/admin/users/${userId}`);
    const modal = document.getElementById("admin-modal");
    document.getElementById("admin-modal-title").textContent = `Gerenciar: ${u.name}`;
    document.getElementById("admin-modal-body").innerHTML = `
      <form id="edit-user-form" class="modal-section" data-user-id="${escapeHtml(u.id)}">
        <h3>Dados do Usuário (${escapeHtml(u.fraud_reports_count)} denúncias · ${escapeHtml(u.active_sessions_count)} sessões ativas)</h3>
        <div class="form-row">
          <label>Nome<input id="edit-user-name" type="text" value="${escapeHtml(u.name)}" required></label>
          <label>Telefone<input id="edit-user-phone" type="text" value="${escapeHtml(u.phone || "")}"></label>
        </div>
        <div class="form-row">
          <label>Papel (Role)
            <select id="edit-user-role">
              <option value="customer" ${u.role === "customer" ? "selected" : ""}>Cliente (customer)</option>
              <option value="operator" ${u.role === "operator" ? "selected" : ""}>Operador (operator)</option>
            </select>
          </label>
          <div style="display:flex;align-items:flex-end;gap:8px;margin-bottom:16px">
            <button type="submit" class="btn-sm success" style="height:44px;flex:1">Salvar usuário</button>
            <button type="button" class="btn-sm warn" id="revoke-sessions-btn" data-id="${escapeHtml(u.id)}" style="height:44px">Revogar sessões</button>
          </div>
        </div>
      </form>
      <div class="modal-section">
        <h3>Contas Vinculadas (${u.accounts.length})</h3>
        ${u.accounts.map((acc) => {
          const isBlocked = Boolean(acc.fraud_blocked || acc.status === "blocked");
          const blockCat = acc.block_category || (acc.fraud_blocked ? "fraud" : (acc.status === "blocked" ? "administrative" : null));
          const blockReasonText = acc.block_reason || acc.fraud_block_reason || "";
          const isPrecautionary = isBlocked && !acc.fraud_blocked;
          return `
          <div class="account-box">
            <div class="account-head">
              <div>
                <strong>Conta ${escapeHtml(acc.account_number)}</strong> (Ag ${escapeHtml(acc.agency_number)}) ·
                <strong>${escapeHtml(money(acc.balance_cents))}</strong> ·
                <small>Limite diário: R$ ${escapeHtml(acc.daily_limit)}</small>
              </div>
              <div class="btn-group">
                <span class="badge ${escapeHtml(acc.status)}">${escapeHtml(statusLabel(acc.status))}</span>
                ${isBlocked ? `<span class="badge failed">${escapeHtml(blockCategoryLabel(blockCat))}</span>` : ""}
              </div>
            </div>
            ${isBlocked ? `
              <div class="block-alert ${isPrecautionary ? "precautionary" : ""}">
                <strong>${isPrecautionary ? "Bloqueio cautelar ativo" : "Bloqueio total antifraude ativo"} · ${escapeHtml(blockCategoryLabel(blockCat))}</strong>
                ${blockReasonText ? `<span>Motivo: ${escapeHtml(blockReasonText)}</span>` : ""}
                ${acc.blocked_at ? `<small>Aplicado em ${escapeHtml(dateTime(acc.blocked_at))}</small>` : ""}
              </div>
            ` : ""}
            <div class="statement-export">
              <label for="statement-month-${escapeHtml(acc.id)}">Mês do extrato
                <input id="statement-month-${escapeHtml(acc.id)}" type="month" value="${currentMonth()}" required>
              </label>
              <button type="button" class="btn-sm" data-action="download-statement" data-id="${escapeHtml(acc.id)}">Baixar extrato PDF</button>
            </div>
            <div class="btn-group">
              ${isBlocked
                ? `<button type="button" class="btn-sm success" data-action="unblock-account" data-id="${escapeHtml(acc.id)}" data-user-id="${escapeHtml(u.id)}">Desbloquear conta</button>`
                : (acc.status !== "closed"
                  ? `<button type="button" class="btn-sm danger" data-action="toggle-block-form" data-id="${escapeHtml(acc.id)}">Bloquear conta</button>`
                  : "")}
              <button type="button" class="btn-sm" data-action="toggle-limit-form" data-id="${escapeHtml(acc.id)}">Alterar Limite</button>
              ${acc.status === "closed"
                ? `<button type="button" class="btn-sm success" data-action="reopen-account" data-id="${escapeHtml(acc.id)}" data-user-id="${escapeHtml(u.id)}">Reativar Conta</button>`
                : `<button type="button" class="btn-sm warn" data-action="close-account" data-id="${escapeHtml(acc.id)}" data-user-id="${escapeHtml(u.id)}">Desativar Conta</button>`}
            </div>
            <form class="inline-action-panel hidden account-limit-form" id="limit-form-${escapeHtml(acc.id)}" data-account-id="${escapeHtml(acc.id)}" data-user-id="${escapeHtml(u.id)}">
              <label>Novo limite diário Pix (R$)
                <input type="number" name="daily_limit" step="0.01" min="0.01" value="${escapeHtml(acc.daily_limit)}" required>
              </label>
              <div class="btn-group">
                <button type="submit" class="btn-sm success" style="height:36px;padding:0 14px">Salvar limite</button>
                <button type="button" class="btn-sm" data-action="toggle-limit-form" data-id="${escapeHtml(acc.id)}" style="height:36px;padding:0 14px">Cancelar</button>
              </div>
            </form>
            ${!isBlocked && acc.status !== "closed" ? `
              <form class="inline-action-panel hidden account-block-form" id="block-form-${escapeHtml(acc.id)}" data-account-id="${escapeHtml(acc.id)}" data-user-id="${escapeHtml(u.id)}">
                <label>Motivo / categoria do bloqueio
                  <select class="block-category-select" name="category" data-account-id="${escapeHtml(acc.id)}">
                    <option value="fraud">Suspeita de fraude / golpe</option>
                    <option value="suspicious_activity">Atividade suspeita / PLD</option>
                    <option value="judicial">Ordem judicial / cautelar</option>
                    <option value="administrative">Medida administrativa / KYC</option>
                    <option value="other">Outro motivo</option>
                  </select>
                </label>
                <div class="block-effect-hint" id="block-hint-${escapeHtml(acc.id)}">${escapeHtml(BLOCK_CATEGORY_EFFECTS.fraud.text)}</div>
                <label>Justificativa detalhada
                  <textarea name="reason" maxlength="255" placeholder="Descreva o motivo do bloqueio (obrigatório)..." required></textarea>
                </label>
                <div class="btn-group">
                  <button type="submit" class="btn-sm danger" style="height:36px;padding:0 14px">Confirmar bloqueio</button>
                  <button type="button" class="btn-sm" data-action="toggle-block-form" data-id="${escapeHtml(acc.id)}" style="height:36px;padding:0 14px">Cancelar</button>
                </div>
              </form>
            ` : ""}
          </div>
        `;
        }).join("") || "<p>Nenhuma conta cadastrada.</p>"}
      </div>
    `;
    modal.showModal();
  } catch (error) {
    showToast(error.message, "error");
  }
}

document.addEventListener("change", (event) => {
  if (event.target.id === "refund-decision-action") {
    const isApprove = event.target.value === "approve";
    const note = document.getElementById("refund-decision-note");
    const submitBtn = document.getElementById("refund-decision-submit");
    if (note) {
      note.placeholder = isApprove
        ? "Observação da aprovação (opcional)..."
        : "Informe o motivo da rejeição (obrigatório)...";
    }
    if (submitBtn) {
      submitBtn.className = `btn-sm ${isApprove ? "success" : "danger"}`;
      submitBtn.textContent = isApprove ? "Confirmar aprovação & estorno" : "Confirmar rejeição";
    }
    return;
  }

  const select = event.target.closest(".block-category-select");
  if (!select) return;
  const effect = BLOCK_CATEGORY_EFFECTS[select.value] || BLOCK_CATEGORY_EFFECTS.other;
  const hint = document.getElementById(`block-hint-${select.dataset.accountId}`);
  if (hint) {
    hint.textContent = effect.text;
    hint.classList.toggle("precautionary", Boolean(effect.precautionary));
  }
});

document.addEventListener("submit", async (event) => {
  if (event.target.id === "edit-user-form") {
    event.preventDefault();
    const userId = event.target.dataset.userId;
    try {
      await api(`/admin/users/${userId}`, {
        method: "PATCH",
        body: JSON.stringify({
          name: document.getElementById("edit-user-name").value,
          phone: document.getElementById("edit-user-phone").value,
          role: document.getElementById("edit-user-role").value
        })
      });
      showToast("Usuário atualizado com sucesso!", "success");
      openUserModal(userId);
      loadUsers(document.getElementById("user-search").value);
    } catch (error) {
      showToast(error.message, "error");
    }
    return;
  }

  if (event.target.classList.contains("account-limit-form")) {
    event.preventDefault();
    const form = event.target;
    const accountId = form.dataset.accountId;
    const userId = form.dataset.userId;
    const daily_limit = form.querySelector('[name="daily_limit"]').value;
    if (!daily_limit) return;
    try {
      await api(`/admin/accounts/${accountId}/limit`, {
        method: "PATCH",
        body: JSON.stringify({ daily_limit })
      });
      showToast("Limite diário atualizado com sucesso!", "success");
      openUserModal(userId);
    } catch (error) {
      showToast(error.message, "error");
    }
    return;
  }

  if (event.target.classList.contains("account-block-form")) {
    event.preventDefault();
    const form = event.target;
    const accountId = form.dataset.accountId;
    const userId = form.dataset.userId;
    const category = form.querySelector('[name="category"]').value;
    const reason = form.querySelector('[name="reason"]').value.trim();
    if (!reason) return;
    try {
      await api(`/admin/accounts/${accountId}/block`, {
        method: "PUT",
        body: JSON.stringify({ category, reason })
      });
      showToast("Bloqueio aplicado na conta.", "success");
      openUserModal(userId);
      loadOverview();
    } catch (error) {
      showToast(error.message, "error");
    }
    return;
  }

  if (event.target.id === "refund-decision-form") {
    event.preventDefault();
    const refundId = event.target.dataset.refundId;
    const action = document.getElementById("refund-decision-action").value;
    const note = document.getElementById("refund-decision-note").value.trim();
    const feedback = document.getElementById("refund-decision-feedback");
    feedback.textContent = "";
    feedback.className = "modal-feedback";

    if (action === "reject" && !note) {
      feedback.textContent = "Informe o motivo da rejeição do estorno.";
      feedback.classList.add("error");
      return;
    }

    try {
      await api(`/admin/refund_requests/${refundId}/${action}`, {
        method: "POST",
        body: JSON.stringify({ decision_note: note })
      });
      document.getElementById("admin-modal").close();
      showToast(action === "approve" ? "Estorno aprovado e processado!" : "Solicitação de estorno rejeitada.", "success");
      loadRefunds(document.getElementById("refund-status-filter").value);
      loadOverview();
    } catch (error) {
      feedback.textContent = error.message;
      feedback.classList.add("error");
    }
    return;
  }

  if (event.target.id === "resolve-report-form") {
    event.preventDefault();
    const reportId = event.target.dataset.reportId;
    const status = document.getElementById("resolve-report-status").value;
    const note = document.getElementById("resolve-report-note").value.trim();
    const blockCheckbox = document.getElementById("resolve-report-block");
    const feedback = document.getElementById("resolve-report-feedback");
    feedback.textContent = "";
    feedback.className = "modal-feedback";
    try {
      await api(`/admin/fraud_reports/${reportId}/resolve`, {
        method: "PATCH",
        body: JSON.stringify({
          status,
          resolution_note: note,
          block_account: Boolean(blockCheckbox?.checked)
        })
      });
      document.getElementById("admin-modal").close();
      showToast("Denúncia atualizada com sucesso!", "success");
      loadReports(document.getElementById("report-status-filter").value);
      loadOverview();
    } catch (error) {
      feedback.textContent = error.message;
      feedback.classList.add("error");
    }
    return;
  }

  if (event.target.id === "change-password-form") {
    event.preventDefault();
    const currentPassword = document.getElementById("cp-current").value;
    const newPassword = document.getElementById("cp-new").value;
    const confirmPassword = document.getElementById("cp-confirm").value;
    const feedback = document.getElementById("cp-feedback");
    feedback.textContent = "";
    feedback.className = "modal-feedback";

    if (newPassword.length < 12) {
      feedback.textContent = "A nova senha deve ter pelo menos 12 caracteres.";
      feedback.classList.add("error");
      return;
    }
    if (newPassword !== confirmPassword) {
      feedback.textContent = "A confirmação da nova senha não confere.";
      feedback.classList.add("error");
      return;
    }

    try {
      const res = await api(`/users/${operator.id}/password`, {
        method: "PATCH",
        body: JSON.stringify({
          current_password: currentPassword,
          new_password: newPassword,
          new_password_confirmation: confirmPassword
        })
      });
      if (res?.access_token) storeSession(res);
      feedback.textContent = "Senha alterada com sucesso! Outras sessões foram encerradas.";
      feedback.classList.add("success");
      showToast("Senha atualizada com sucesso!", "success");
      event.target.reset();
    } catch (error) {
      feedback.textContent = error.message;
      feedback.classList.add("error");
    }
  }
});

document.addEventListener("click", async (event) => {
  if (event.target.closest("[data-close-modal]")) {
    document.getElementById("admin-modal").close();
    return;
  }

  const btn = event.target.closest("button");
  if (btn?.id === "revoke-sessions-btn") {
    const userId = btn.dataset.id;
    if (!confirm("Revogar todas as sessões ativas deste usuário?")) return;
    try {
      const res = await api(`/admin/users/${userId}/revoke_sessions`, { method: "POST" });
      showToast(`${res.revoked_count} sessão(ões) revogada(s).`, "success");
      openUserModal(userId);
      loadUsers(document.getElementById("user-search").value);
    } catch (error) { showToast(error.message, "error"); }
    return;
  }

  const actionTarget = event.target.closest("[data-action]");
  const action = actionTarget?.dataset.action;
  const id = actionTarget?.dataset.id;
  if (!action || !id) return;

  try {
    if (action === "transaction-details") {
      await openTransactionModal(id);
    } else if (action === "open-refund-approve") {
      openRefundDecisionModal(id, "approve");
    } else if (action === "open-refund-reject") {
      openRefundDecisionModal(id, "reject");
    } else if (action === "open-resolve-report") {
      openResolveReportModal(id);
    } else if (action === "manage-user") {
      openUserModal(id);
    } else if (action === "download-statement") {
      await downloadAccountStatement(id, document.getElementById(`statement-month-${id}`).value);
    } else if (action === "toggle-block-form") {
      const form = document.getElementById(`block-form-${id}`);
      const limitForm = document.getElementById(`limit-form-${id}`);
      if (limitForm) limitForm.classList.add("hidden");
      if (form) form.classList.toggle("hidden");
    } else if (action === "toggle-limit-form") {
      const form = document.getElementById(`limit-form-${id}`);
      const blockForm = document.getElementById(`block-form-${id}`);
      if (blockForm) blockForm.classList.add("hidden");
      if (form) form.classList.toggle("hidden");
    } else if (action === "unblock-account") {
      if (!confirm("Remover o bloqueio ativo desta conta?")) return;
      await api(`/admin/accounts/${id}/block`, { method: "DELETE" });
      showToast("Conta desbloqueada com sucesso!", "success");
      openUserModal(actionTarget.dataset.userId);
      loadOverview();
    } else if (action === "close-account") {
      if (!confirm("Desativar/encerrar esta conta? (Apenas contas com saldo R$ 0,00 podem ser encerradas)")) return;
      await api(`/admin/accounts/${id}/close`, { method: "PATCH" });
      showToast("Conta encerrada.", "success");
      openUserModal(actionTarget.dataset.userId);
    } else if (action === "reopen-account") {
      if (!confirm("Reativar esta conta?")) return;
      await api(`/admin/accounts/${id}/reopen`, { method: "PATCH" });
      showToast("Conta reativada!", "success");
      openUserModal(actionTarget.dataset.userId);
    } else if (action === "unblock-key") {
      await api(`/admin/pix_keys/${id}/unblock`, { method: "PATCH" });
      showToast("Chave Pix desbloqueada!", "success");
      loadPixKeys();
    } else if (action === "suspend-key") {
      await api(`/admin/pix_keys/${id}/suspend`, { method: "PATCH" });
      showToast("Chave Pix suspensa.", "success");
      loadPixKeys();
    } else if (action === "cancel-key") {
      if (!confirm("Cancelar esta chave PIX permanentemente?")) return;
      await api(`/admin/pix_keys/${id}`, { method: "DELETE" });
      showToast("Chave Pix cancelada.", "success");
      loadPixKeys();
    }
  } catch (error) {
    showToast(error.message, "error");
  }
});

if (token) showDashboard();
