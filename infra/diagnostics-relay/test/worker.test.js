import test, { beforeEach } from "node:test";
import assert from "node:assert/strict";
import crypto from "node:crypto";
import worker from "../src/worker.js";
import { resetTokenCache } from "../src/github.js";
import { resetMemoryRateLimit } from "../src/rate-limit.js";
import { samplePayload } from "../test-support/helpers.js";

const { privateKey } = crypto.generateKeyPairSync("rsa", { modulusLength: 2048 });
const privatePem = privateKey.export({ type: "pkcs8", format: "pem" });

function makeEnv(overrides = {}) {
  return {
    GITHUB_REPO: "danielbernardini-pp5ft/antennalab",
    GITHUB_APP_ID: "123",
    GITHUB_INSTALLATION_ID: "456",
    GITHUB_APP_PRIVATE_KEY: privatePem,
    ISSUE_LABELS: "diagnostics",
    RATE_LIMIT_MAX: "20",
    ...overrides,
  };
}

function mockGitHub(handlers = {}) {
  const calls = [];
  const originalFetch = globalThis.fetch;
  globalThis.fetch = async (url, init = {}) => {
    const u = String(url);
    const method = init.method || "GET";
    calls.push({ url: u, method, headers: init.headers || {}, body: init.body ? JSON.parse(init.body) : null });
    if (u.includes("/access_tokens")) {
      return jsonResponse(201, {
        token: "ghs_test_token",
        expires_at: new Date(Date.now() + 3600_000).toISOString(),
      });
    }
    if (method === "GET" && u.includes("/issues?")) {
      return jsonResponse(200, handlers.openIssues || []);
    }
    if (method === "POST" && /\/issues$/.test(u)) {
      if (handlers.createIssue) return handlers.createIssue(init);
      return jsonResponse(201, { number: 7, html_url: "https://github.com/danielbernardini-pp5ft/antennalab/issues/7" });
    }
    if (method === "POST" && /\/issues\/\d+\/comments$/.test(u)) {
      return jsonResponse(201, { id: 99 });
    }
    return jsonResponse(500, { message: "rota não simulada: " + u });
  };
  return { calls, restore: () => { globalThis.fetch = originalFetch; } };
}

function jsonResponse(status, data) {
  return new Response(JSON.stringify(data), { status, headers: { "Content-Type": "application/json" } });
}

function reportRequest(payload = samplePayload(), headers = {}) {
  return new Request("https://antennalab-diagnostics.example.workers.dev/v1/reports", {
    method: "POST",
    headers: { "Content-Type": "application/json", "CF-Connecting-IP": "203.0.113.9", ...headers },
    body: JSON.stringify(payload),
  });
}

beforeEach(() => {
  resetTokenCache();
  resetMemoryRateLimit();
});

test("GET /health responde ok e não chama o GitHub", async () => {
  const mock = mockGitHub();
  try {
    const res = await worker.fetch(new Request("https://w.example/health"), makeEnv());
    assert.equal(res.status, 200);
    const body = await res.json();
    assert.equal(body.status, "ok");
    assert.equal(body.configured, true);
    const incomplete = await (await worker.fetch(new Request("https://w.example/health"), makeEnv({ GITHUB_APP_PRIVATE_KEY: "" }))).json();
    assert.equal(incomplete.status, "ok");
    assert.equal(incomplete.configured, false);
    assert.equal(mock.calls.length, 0);
  } finally {
    mock.restore();
  }
});

test("POST /v1/reports cria issue e devolve número e endereço", async () => {
  const mock = mockGitHub();
  try {
    const res = await worker.fetch(reportRequest(), makeEnv());
    assert.equal(res.status, 200);
    const body = await res.json();
    assert.equal(body.status, "received");
    assert.equal(body.issue_number, 7);
    assert.ok(body.issue_url.includes("/issues/7"));
    const createCall = mock.calls.find((c) => c.method === "POST" && /\/issues$/.test(c.url));
    assert.ok(createCall, "deve criar issue");
    assert.equal(createCall.headers.Authorization, "Bearer ghs_test_token");
    assert.ok(createCall.body.title.includes("[diagnóstico] scan_error"));
    assert.ok(createCall.body.body.includes("antennalab-fingerprint: " + "a".repeat(64)));
    assert.deepEqual(createCall.body.labels, ["diagnostics"]);
    const tokenCall = mock.calls.find((c) => c.url.includes("/access_tokens"));
    assert.ok(tokenCall.headers.Authorization.startsWith("Bearer eyJ"), "deve usar JWT do App");
  } finally {
    mock.restore();
  }
});

test("relatório repetido comenta na issue aberta em vez de criar outra", async () => {
  const marker = "<!-- antennalab-fingerprint: " + "a".repeat(64) + " -->";
  const mock = mockGitHub({
    openIssues: [
      { number: 12, html_url: "https://github.com/danielbernardini-pp5ft/antennalab/issues/12", body: marker },
    ],
  });
  try {
    const res = await worker.fetch(reportRequest(), makeEnv());
    assert.equal(res.status, 200);
    const body = await res.json();
    assert.equal(body.status, "duplicate");
    assert.equal(body.issue_number, 12);
    assert.equal(mock.calls.filter((c) => c.method === "POST" && /\/issues$/.test(c.url)).length, 0);
    const comment = mock.calls.find((c) => /\/issues\/12\/comments$/.test(c.url));
    assert.ok(comment, "deve comentar na issue existente");
    assert.ok(comment.body.body.includes("Relatório repetido"));
  } finally {
    mock.restore();
  }
});

test("issue aberta com outro fingerprint não impede nova issue", async () => {
  const mock = mockGitHub({
    openIssues: [{ number: 5, html_url: "u", body: "<!-- antennalab-fingerprint: " + "b".repeat(64) + " -->" }],
  });
  try {
    const res = await worker.fetch(reportRequest(), makeEnv());
    const body = await res.json();
    assert.equal(body.status, "received");
    assert.ok(mock.calls.some((c) => c.url.includes("state=open")));
    assert.equal(mock.calls.filter((c) => c.method === "POST" && /\/issues$/.test(c.url)).length, 1);
  } finally {
    mock.restore();
  }
});

test("relatório inválido retorna 400 sem chamar o GitHub", async () => {
  const mock = mockGitHub();
  try {
    const res = await worker.fetch(reportRequest({ schema: "outro" }), makeEnv());
    assert.equal(res.status, 400);
    const body = await res.json();
    assert.equal(body.error, "invalid_report");
    assert.equal(mock.calls.length, 0);
  } finally {
    mock.restore();
  }
});

test("JSON inválido retorna 400", async () => {
  const mock = mockGitHub();
  try {
    const req = new Request("https://w.example/v1/reports", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: "{ quebrado",
    });
    const res = await worker.fetch(req, makeEnv());
    assert.equal(res.status, 400);
    assert.equal((await res.json()).error, "invalid_json");
  } finally {
    mock.restore();
  }
});

test("relatório grande demais retorna 413", async () => {
  const mock = mockGitHub();
  try {
    const big = samplePayload({ description: "x".repeat(200 * 1024) });
    const res = await worker.fetch(reportRequest(big), makeEnv());
    assert.equal(res.status, 413);
    assert.equal((await res.json()).error, "payload_too_large");
  } finally {
    mock.restore();
  }
});

test("limite de taxa por instalação retorna 429 com Retry-After", async () => {
  const mock = mockGitHub();
  const env = makeEnv({ RATE_LIMIT_MAX: "1" });
  try {
    const first = await worker.fetch(reportRequest(samplePayload({ report_id: "report_id_0001" })), env);
    assert.equal(first.status, 200);
    const second = await worker.fetch(reportRequest(samplePayload({ report_id: "report_id_0002" })), env);
    assert.equal(second.status, 429);
    assert.ok(Number(second.headers.get("Retry-After")) > 0);
    assert.equal((await second.json()).error, "rate_limited");
    assert.equal(mock.calls.filter((c) => c.method === "POST" && /\/issues$/.test(c.url)).length, 1);
  } finally {
    mock.restore();
  }
});

test("falha do GitHub retorna 502 para o app tentar de novo", async () => {
  const mock = mockGitHub({ createIssue: () => jsonResponse(500, { message: "erro" }) });
  try {
    const res = await worker.fetch(reportRequest(), makeEnv());
    assert.equal(res.status, 502);
    const body = await res.json();
    assert.equal(body.error, "github_error");
    assert.ok(!JSON.stringify(body).includes("ghs_test_token"));
  } finally {
    mock.restore();
  }
});

test("configuração ausente retorna 503", async () => {
  const mock = mockGitHub();
  try {
    const res = await worker.fetch(reportRequest(), makeEnv({ GITHUB_APP_PRIVATE_KEY: "" }));
    assert.equal(res.status, 503);
    assert.equal((await res.json()).error, "service_not_configured");
    assert.equal(mock.calls.length, 0);
  } finally {
    mock.restore();
  }
});

test("método e rota inválidos retornam 405, 415 e 404", async () => {
  const mock = mockGitHub();
  try {
    const env = makeEnv();
    const get = await worker.fetch(new Request("https://w.example/v1/reports"), env);
    assert.equal(get.status, 405);
    const notJson = await worker.fetch(
      new Request("https://w.example/v1/reports", {
        method: "POST",
        headers: { "Content-Type": "text/plain" },
        body: "oi",
      }),
      env,
    );
    assert.equal(notJson.status, 415);
    const notFound = await worker.fetch(new Request("https://w.example/outra"), env);
    assert.equal(notFound.status, 404);
  } finally {
    mock.restore();
  }
});

test("rótulo inexistente (422) refaz a criação sem rótulos", async () => {
  let attempts = 0;
  const mock = mockGitHub({
    createIssue: () => {
      attempts++;
      if (attempts === 1) return jsonResponse(422, { message: "Validation Failed" });
      return jsonResponse(201, { number: 8, html_url: "https://github.com/danielbernardini-pp5ft/antennalab/issues/8" });
    },
  });
  try {
    const res = await worker.fetch(reportRequest(), makeEnv());
    assert.equal(res.status, 200);
    const body = await res.json();
    assert.equal(body.issue_number, 8);
    const creates = mock.calls.filter((c) => c.method === "POST" && /\/issues$/.test(c.url));
    assert.equal(creates.length, 2);
    assert.deepEqual(creates[1].body.labels, []);
  } finally {
    mock.restore();
  }
});
