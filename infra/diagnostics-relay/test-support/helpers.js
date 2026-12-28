import { SCHEMA_NAME, SCHEMA_VERSION } from "../src/validation.js";

export function samplePayload(overrides = {}) {
  return {
    schema: SCHEMA_NAME,
    schema_version: SCHEMA_VERSION,
    report_id: "11111111-2222-3333-4444-555555555555",
    created_at: "2026-12-28T12:00:00.000Z",
    created_at_ms: 1798459200000,
    category: "scan_error",
    module: "device.sark100",
    description: "Tempo esgotado na varredura.",
    simulated: true,
    fingerprint: "a".repeat(64),
    app: { version_name: "0.1.0", version_code: 1, build_date: "2026-12-28T10:00:00Z" },
    device: {
      manufacturer: "Xiaomi",
      model: "Xiaomi lmi",
      android: "Android 12 (API 31)",
      android_release: "12",
      sdk_int: 31,
      abis: "arm64-v8a, armeabi-v7a",
      usb_host: "sim",
    },
    usb: { vid: "0403", pid: "6001", chip: "Ftdi" },
    install_id: "install-abc123",
    protocol: [
      { command: "scan 7000000 7200000 25000", response: "Start\r\n1.43,65,16,67", duration_ms: 120, note: "usb" },
    ],
    steps: [
      { ts: 1798459199000, type: "sweep_start", module: "application.controller", message: "Varredura solicitada.", detail: { simulado: "true" } },
    ],
    stack_trace: "java.lang.Exception: falha",
    ...overrides,
  };
}
