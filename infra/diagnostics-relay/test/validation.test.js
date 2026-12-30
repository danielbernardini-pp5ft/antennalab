import test from "node:test";
import assert from "node:assert/strict";
import crypto from "node:crypto";
import {
  buildDuplicateComment,
  buildIssue,
  fingerprintMarker,
  sanitizeText,
  validateReport,
} from "../src/validation.js";
import { createAppJwt } from "../src/github.js";
import { samplePayload } from "../test-support/helpers.js";

test("sanitizeText remove tokens, e-mails e caminhos pessoais", () => {
  const dirty = "erro em C:\\Users\\Daniel\\Documents\\x.kt com ghp_abcdefghijklmnopqrstuvwxyz012345 e daniel@example.com Bearer abcdef123456 password=segredo123";
  const clean = sanitizeText(dirty, 5000);
  assert.ok(!clean.includes("Daniel"));
  assert.ok(!clean.includes("ghp_"));
  assert.ok(!clean.includes("daniel@example.com"));
  assert.ok(!clean.includes("segredo123"));
  assert.ok(clean.includes("[token removido]"));
  assert.ok(clean.includes("[email removido]"));
  assert.ok(clean.includes("[caminho removido]"));
});

test("validateReport aceita relatório válido e normaliza campos", () => {
  const result = validateReport(samplePayload());
  assert.equal(result.ok, true);
  assert.equal(result.report.reportId, "11111111-2222-3333-4444-555555555555");
  assert.equal(result.report.category, "scan_error");
  assert.equal(result.report.simulated, true);
  assert.equal(result.report.installId, "install-abc123");
  assert.equal(result.report.protocol.length, 1);
  assert.equal(result.report.steps.length, 1);
});

test("validateReport rejeita esquema, categoria e campos inválidos", () => {
  assert.equal(validateReport(null).ok, false);
  assert.equal(validateReport(samplePayload({ schema: "outro" })).ok, false);
  assert.equal(validateReport(samplePayload({ schema_version: 2 })).error, "unsupported_schema_version");
  assert.equal(validateReport(samplePayload({ category: "hack" })).ok, false);
  assert.equal(validateReport(samplePayload({ report_id: "../etc" })).ok, false);
  assert.equal(validateReport(samplePayload({ fingerprint: "xyz" })).ok, false);
  assert.equal(validateReport(samplePayload({ description: "   " })).ok, false);
  assert.equal(validateReport(samplePayload({ category: "historico_error" })).ok, false);
});

test("validateReport aceita todas as categorias emitidas pelo app", () => {
  const categories = [
    "crash", "usb_connect", "usb_permission", "usb_open", "bluetooth_connect", "bluetooth_permission",
    "device_not_recognized",
    "serial_error", "protocol_timeout", "protocol_response", "scan_error",
    "calculation_error", "update_error", "export_error", "diagnostics_upload",
    "history_error", "manual_report",
  ];
  for (const category of categories) {
    assert.equal(validateReport(samplePayload({ category })).ok, true, category);
  }
});

test("validateReport preserva dados do aparelho Android e USB Host", () => {
  const result = validateReport(samplePayload());
  assert.equal(result.ok, true);
  assert.equal(result.report.device.manufacturer, "Xiaomi");
  assert.equal(result.report.device.androidRelease, "12");
  assert.equal(result.report.device.sdkInt, 31);
  assert.equal(result.report.device.abis, "arm64-v8a, armeabi-v7a");
  assert.equal(result.report.device.usbHost, "sim");
});

test("validateReport limita tamanhos e quantidades", () => {
  const many = Array.from({ length: 200 }, (_, i) => ({ ts: i, type: "e", module: "m", message: "x".repeat(2000), detail: {} }));
  const protocol = Array.from({ length: 100 }, () => ({ command: "c".repeat(1000), response: "r".repeat(5000), duration_ms: 1 }));
  const result = validateReport(samplePayload({ steps: many, protocol, stack_trace: "s".repeat(100000) }));
  assert.equal(result.ok, true);
  assert.equal(result.report.steps.length, 60);
  assert.equal(result.report.protocol.length, 20);
  assert.ok(result.report.stackTrace.length <= 20001);
  assert.ok(result.report.protocol[0].command.length <= 301);
});

test("buildIssue inclui marcador de fingerprint, dados e limites", () => {
  const { report } = validateReport(samplePayload());
  const issue = buildIssue(report);
  assert.ok(issue.title.includes("[diagnóstico] scan_error"));
  assert.ok(issue.title.includes("device.sark100"));
  assert.ok(issue.body.startsWith(fingerprintMarker(report.fingerprint)));
  assert.ok(issue.body.includes("SIMULAÇÃO"));
  assert.ok(issue.body.includes("Eventos recentes"));
  assert.ok(issue.body.includes("Últimas trocas de protocolo"));
  assert.ok(issue.body.includes("Xiaomi Xiaomi lmi"));
  assert.ok(issue.body.includes("12 (API 31)"));
  assert.ok(issue.body.includes("arm64-v8a, armeabi-v7a"));
  assert.ok(issue.body.includes("Suporte a USB Host (OTG) | sim"));
  assert.ok(issue.body.includes("não comprovam o funcionamento com o MINI60S físico"));
  assert.equal(issue.fingerprint, report.fingerprint);
});

test("buildIssue não contém segredo nem caminho pessoal do relatório", () => {
  const payload = samplePayload({
    description: "falha com token ghp_abcdefghijklmnopqrstuvwxyz012345 em C:\\Users\\Daniel\\projeto e email a@b.com",
    stack_trace: "x".repeat(100000),
  });
  const { report } = validateReport(payload);
  const issue = buildIssue(report);
  assert.ok(!issue.body.includes("ghp_"));
  assert.ok(!issue.body.includes("Daniel"));
  assert.ok(!issue.body.includes("a@b.com"));
});

test("buildDuplicateComment menciona relatório repetido", () => {
  const { report } = validateReport(samplePayload());
  const comment = buildDuplicateComment(report);
  assert.ok(comment.includes("Relatório repetido"));
  assert.ok(comment.includes(report.fingerprint));
});

test("createAppJwt gera JWT RS256 verificável", async () => {
  const { publicKey, privateKey } = crypto.generateKeyPairSync("rsa", { modulusLength: 2048 });
  const pem = privateKey.export({ type: "pkcs8", format: "pem" });
  const jwt = await createAppJwt("12345", pem, 1798459200);
  const parts = jwt.split(".");
  assert.equal(parts.length, 3);
  const header = JSON.parse(Buffer.from(parts[0], "base64url").toString("utf8"));
  const payload = JSON.parse(Buffer.from(parts[1], "base64url").toString("utf8"));
  assert.equal(header.alg, "RS256");
  assert.equal(payload.iss, "12345");
  assert.ok(payload.exp > payload.iat);
  const valid = crypto.verify("RSA-SHA256", Buffer.from(`${parts[0]}.${parts[1]}`), publicKey, Buffer.from(parts[2], "base64url"));
  assert.equal(valid, true);
});
