// Validação, limpeza e formatação dos relatórios do AntennaLab.
// O Worker não confia no conteúdo recebido: valida o esquema, limita tamanhos
// e aplica um segundo filtro de privacidade antes de publicar no GitHub.

export const SCHEMA_NAME = "antennalab.diagnostic_report";
export const SCHEMA_VERSION = 1;
export const MAX_BODY_BYTES = 128 * 1024;

const CATEGORY_RE = /^[a-z0-9_]{1,64}$/;
const ID_RE = /^[A-Za-z0-9_-]{6,100}$/;
const FINGERPRINT_RE = /^[0-9a-f]{64}$/;
// Categorias emitidas pelo app (DiagnosticsCategory em :feature:diagnostics).
const CATEGORIES = new Set([
  "crash",
  "usb_connect",
  "usb_permission",
  "usb_open",
  "bluetooth_connect",
  "bluetooth_permission",
  "device_not_recognized",
  "serial_error",
  "protocol_timeout",
  "protocol_response",
  "scan_error",
  "calculation_error",
  "update_error",
  "export_error",
  "diagnostics_upload",
  "history_error",
  "manual_report",
]);

export function sanitizeText(value, maxLength = 1000) {
  if (value === null || value === undefined) return "";
  let text = String(value);
  text = text.replace(/\u0000/g, "");
  // Remove caracteres de controle, mantendo quebras de linha e tabulação.
  text = text.replace(/[\u0001-\u0008\u000B\u000C\u000E-\u001F\u007F]/g, "");
  // Segredos e tokens.
  text = text.replace(/\bgh[pousr]_[A-Za-z0-9_]{20,}\b/g, "[token removido]");
  text = text.replace(/\bgithub_pat_[A-Za-z0-9_]{20,}\b/g, "[token removido]");
  text = text.replace(/\bBearer\s+[A-Za-z0-9._~+/=-]{8,}/gi, "Bearer [removido]");
  text = text.replace(/\b((?:password|passwd|senha|secret|token|api[_-]?key|authorization)\s*[:=]\s*)\S+/gi, "$1[removido]");
  // E-mails.
  text = text.replace(/[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}/g, "[email removido]");
  // Caminhos pessoais.
  text = text.replace(/\b[A-Za-z]:\\Users\\[^\\\s"'`]+/gi, "[caminho removido]");
  text = text.replace(/\/(?:home|Users)\/[^/\s"'`]+/g, "[caminho removido]");
  if (text.length > maxLength) text = text.slice(0, maxLength) + "…";
  return text;
}

function cleanInline(value, maxLength) {
  return sanitizeText(value, maxLength).replace(/[\r\n]+/g, " ").replace(/`/g, "'").trim();
}

function isObject(value) {
  return value !== null && typeof value === "object" && !Array.isArray(value);
}

function asString(value, maxLength) {
  if (typeof value !== "string") return "";
  return sanitizeText(value, maxLength);
}

function asInline(value, maxLength) {
  if (typeof value !== "string") return "";
  return cleanInline(value, maxLength);
}

/**
 * Valida o relatório recebido. Retorna { ok: true, report } com o relatório
 * normalizado e limpo, ou { ok: false, error, details }.
 */
export function validateReport(payload) {
  if (!isObject(payload)) return { ok: false, error: "invalid_report", details: "Corpo deve ser um objeto JSON." };
  if (payload.schema !== SCHEMA_NAME) return { ok: false, error: "invalid_report", details: "schema desconhecido." };
  if (payload.schema_version !== SCHEMA_VERSION) {
    return { ok: false, error: "unsupported_schema_version", details: "Versão de esquema não suportada." };
  }
  const reportId = typeof payload.report_id === "string" ? payload.report_id : "";
  if (!ID_RE.test(reportId)) return { ok: false, error: "invalid_report", details: "report_id inválido." };
  const fingerprint = typeof payload.fingerprint === "string" ? payload.fingerprint.toLowerCase() : "";
  if (!FINGERPRINT_RE.test(fingerprint)) return { ok: false, error: "invalid_report", details: "fingerprint inválido." };
  const category = typeof payload.category === "string" ? payload.category : "";
  if (!CATEGORY_RE.test(category)) return { ok: false, error: "invalid_report", details: "category inválida." };
  if (!CATEGORIES.has(category)) return { ok: false, error: "invalid_report", details: "category desconhecida." };
  const description = asString(payload.description, 5000).trim();
  if (!description) return { ok: false, error: "invalid_report", details: "description vazia." };
  const moduleName = asInline(typeof payload.module === "string" ? payload.module : "desconhecido", 100) || "desconhecido";

  const app = isObject(payload.app) ? payload.app : {};
  const device = isObject(payload.device) ? payload.device : {};
  const installId = typeof payload.install_id === "string" && ID_RE.test(payload.install_id) ? payload.install_id : "";

  const protocol = [];
  if (Array.isArray(payload.protocol)) {
    for (const item of payload.protocol.slice(-20)) {
      if (!isObject(item)) continue;
      protocol.push({
        command: asInline(item.command, 300),
        response: asString(item.response, 1000),
        durationMs: Number.isFinite(Number(item.duration_ms)) ? Math.max(0, Math.trunc(Number(item.duration_ms))) : 0,
        note: asInline(item.note, 120),
      });
    }
  }

  const steps = [];
  if (Array.isArray(payload.steps)) {
    for (const item of payload.steps.slice(-60)) {
      if (!isObject(item)) continue;
      const detail = {};
      if (isObject(item.detail)) {
        for (const [key, value] of Object.entries(item.detail).slice(0, 12)) {
          const cleanKey = String(key).replace(/[^A-Za-z0-9_.-]/g, "").slice(0, 40);
          if (!cleanKey) continue;
          detail[cleanKey] = asInline(typeof value === "string" ? value : JSON.stringify(value), 200);
        }
      }
      steps.push({
        ts: Number.isFinite(Number(item.ts)) ? Math.trunc(Number(item.ts)) : 0,
        type: asInline(item.type, 60) || "event",
        module: asInline(item.module, 80) || "desconhecido",
        message: asString(item.message, 800),
        detail,
      });
    }
  }

  const usb = {};
  if (isObject(payload.usb)) {
    for (const [key, value] of Object.entries(payload.usb).slice(0, 12)) {
      const cleanKey = String(key).replace(/[^A-Za-z0-9_.-]/g, "").slice(0, 40);
      if (!cleanKey) continue;
      usb[cleanKey] = asInline(typeof value === "string" ? value : JSON.stringify(value), 200);
    }
  }

  const createdAtMs = Number.isFinite(Number(payload.created_at_ms)) ? Math.trunc(Number(payload.created_at_ms)) : Date.now();

  const report = {
    reportId,
    fingerprint,
    installId,
    category,
    module: moduleName,
    description,
    simulated: payload.simulated === true,
    createdAtMs,
    app: {
      versionName: asInline(app.version_name, 40) || "desconhecida",
      versionCode: Number.isFinite(Number(app.version_code)) ? Math.trunc(Number(app.version_code)) : 0,
      buildDate: asInline(app.build_date, 40),
    },
    device: {
      manufacturer: asInline(device.manufacturer, 80),
      model: asInline(device.model, 120) || "desconhecido",
      android: asInline(device.android, 80) || "desconhecido",
      androidRelease: asInline(device.android_release, 40),
      sdkInt: Number.isFinite(Number(device.sdk_int)) ? Math.trunc(Number(device.sdk_int)) : 0,
      abis: asInline(device.abis, 120),
      usbHost: asInline(device.usb_host, 40),
    },
    usb,
    protocol,
    steps,
    stackTrace: asString(payload.stack_trace, 20000),
  };
  return { ok: true, report };
}

export function fingerprintMarker(fingerprint) {
  return `<!-- antennalab-fingerprint: ${fingerprint} -->`;
}

function codeFence(text) {
  return "```text\n" + String(text).replace(/```/g, "'''") + "\n```";
}

export function buildIssue(report) {
  const title = `[diagnóstico] ${report.category} · ${report.module} · v${report.app.versionName}`.slice(0, 140);
  const lines = [];
  lines.push(fingerprintMarker(report.fingerprint));
  lines.push("## Relatório automático do AntennaLab");
  lines.push("");
  lines.push("| Campo | Valor |");
  lines.push("| --- | --- |");
  lines.push(`| Categoria | \`${report.category}\` |`);
  lines.push(`| Módulo | \`${report.module}\` |`);
  lines.push(`| Versão do app | ${report.app.versionName} (código ${report.app.versionCode}) |`);
  lines.push(`| Data da compilação | ${report.app.buildDate || "não informada"} |`);
  lines.push(`| Execução | ${report.simulated ? "SIMULAÇÃO (sem hardware)" : "equipamento físico informado pelo app"} |`);
  lines.push(`| Recebido em | ${new Date(report.createdAtMs).toISOString()} |`);
  const androidText = report.device.androidRelease || report.device.sdkInt > 0
    ? `${report.device.androidRelease} (API ${report.device.sdkInt})`
    : report.device.android;
  lines.push(`| Android | ${androidText} |`);
  const deviceText = [report.device.manufacturer, report.device.model].filter(Boolean).join(" ");
  lines.push(`| Aparelho | ${deviceText || "desconhecido"} |`);
  if (report.device.abis) lines.push(`| Arquiteturas | ${report.device.abis} |`);
  if (report.device.usbHost) lines.push(`| Suporte a USB Host (OTG) | ${report.device.usbHost} |`);
  lines.push(`| ID do relatório | ${report.reportId} |`);
  lines.push(`| Instalação (aleatória) | ${report.installId || "não informada"} |`);
  const usbEntries = Object.entries(report.usb);
  if (usbEntries.length > 0) {
    lines.push(`| USB | ${usbEntries.map(([k, v]) => `${k}: ${v}`).join("; ")} |`);
  }
  lines.push("");
  lines.push("### Descrição");
  lines.push("");
  lines.push(report.description);
  if (report.steps.length > 0) {
    lines.push("");
    lines.push("### Eventos recentes");
    lines.push("");
    for (const step of report.steps) {
      const when = step.ts > 0 ? new Date(step.ts).toISOString() : "?";
      const detailText = Object.keys(step.detail).length > 0
        ? " | " + Object.entries(step.detail).map(([k, v]) => `${k}=${v}`).join(", ")
        : "";
      lines.push(`- ${when} [${step.type}] ${step.module}: ${step.message.replace(/[\r\n]+/g, " ")}${detailText}`);
    }
  }
  if (report.protocol.length > 0) {
    lines.push("");
    lines.push("### Últimas trocas de protocolo");
    lines.push("");
    const proto = report.protocol.map((p) =>
      `> ${p.command || "(vazio)"}\n< ${p.response.replace(/\r?\n/g, "\\n")} (${p.durationMs} ms)${p.note ? " [" + p.note + "]" : ""}`
    ).join("\n\n");
    lines.push(codeFence(proto));
  }
  if (report.stackTrace) {
    lines.push("");
    lines.push("### Pilha de erro");
    lines.push("");
    lines.push(codeFence(report.stackTrace.slice(0, 8000)));
  }
  lines.push("");
  lines.push("---");
  lines.push("Gerado automaticamente pelo serviço de diagnóstico do AntennaLab. Revise antes de corrigir. Testes com o simulador não comprovam o funcionamento com o MINI60S físico.");
  return {
    title,
    body: lines.join("\n"),
    labels: [],
    fingerprint: report.fingerprint,
  };
}

export function buildDuplicateComment(report) {
  return [
    fingerprintMarker(report.fingerprint),
    "### Relatório repetido",
    "",
    `O mesmo erro (fingerprint \`${report.fingerprint}\`) foi recebido novamente em ${new Date(report.createdAtMs).toISOString()}.`,
    "",
    `- Versão do app: ${report.app.versionName} (código ${report.app.versionCode})`,
    `- Execução: ${report.simulated ? "SIMULAÇÃO" : "equipamento físico informado pelo app"}`,
    `- Aparelho: ${[report.device.manufacturer, report.device.model].filter(Boolean).join(" ") || "desconhecido"} (${report.device.android})`,
    `- ID do relatório: ${report.reportId}`,
    `- Descrição: ${report.description.replace(/[\r\n]+/g, " ").slice(0, 300)}`,
  ].join("\n");
}
