import test from "node:test";
import assert from "node:assert/strict";
import { spawnSync } from "node:child_process";
import { mkdtempSync, rmSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join, resolve } from "node:path";
import { parseSource } from "../src/extractor.js";
import { PARSER_SCHEMA_VERSION, SUPPORTED_EXTENSIONS } from "../src/types.js";

test("extracts ES module imports (default, named, namespace, side-effect, type-only) with locations", () => {
  const source = [
    `import React from "react";`,
    `import { createUser, verifyEmail } from "./userHelper";`,
    `import * as validator from "../utils/validator";`,
    `import "./styles.css";`,
    `import type { User } from "./types";`,
    `import { type Role, type Permission } from "./rbac";`,
  ].join("\n");

  const result = parseSource("src/service.ts", ".ts", source);
  assert.equal(result.parseStatus, "PARSED");
  assert.equal(result.lineCount, 6);
  assert.equal(result.issues.length, 0);
  assert.deepEqual(
    result.imports.map((i) => ({ specifier: i.specifier, kind: i.kind, isTypeOnly: i.isTypeOnly, line: i.line, column: i.column })),
    [
      { specifier: "react", kind: "ES_DEFAULT", isTypeOnly: false, line: 1, column: 0 },
      { specifier: "./userHelper", kind: "ES_NAMED", isTypeOnly: false, line: 2, column: 0 },
      { specifier: "../utils/validator", kind: "ES_NAMESPACE", isTypeOnly: false, line: 3, column: 0 },
      { specifier: "./styles.css", kind: "ES_SIDE_EFFECT", isTypeOnly: false, line: 4, column: 0 },
      { specifier: "./types", kind: "ES_TYPE_ONLY", isTypeOnly: true, line: 5, column: 0 },
      { specifier: "./rbac", kind: "ES_TYPE_ONLY", isTypeOnly: true, line: 6, column: 0 },
    ],
  );
});

test("extracts re-exports, export-all, default exports, and named declarations", () => {
  const source = [
    `export { foo, bar as baz } from "./helpers";`,
    `export * from "./shared";`,
    `export * as utils from "./utils";`,
    `export type { Order } from "./orderTypes";`,
    `export interface Config { debug: boolean }`,
    `export const { host, port } = { host: "localhost", port: 8080 };`,
    `export function run() { return true; }`,
    `export default class App {}`,
  ].join("\n");

  const result = parseSource("src/index.ts", ".ts", source);
  assert.equal(result.parseStatus, "PARSED");
  assert.deepEqual(
    result.imports.map((i) => ({ specifier: i.specifier, kind: i.kind, isTypeOnly: i.isTypeOnly })),
    [
      { specifier: "./helpers", kind: "RE_EXPORT_NAMED", isTypeOnly: false },
      { specifier: "./shared", kind: "RE_EXPORT_ALL", isTypeOnly: false },
      { specifier: "./utils", kind: "RE_EXPORT_ALL", isTypeOnly: false },
      { specifier: "./orderTypes", kind: "RE_EXPORT_NAMED", isTypeOnly: true },
    ],
  );
  assert.deepEqual(
    result.exports.map((e) => `${e.kind}:${e.name}`),
    [
      "RE_EXPORT:foo",
      "RE_EXPORT:baz",
      "RE_EXPORT:*",
      "NAMESPACE:utils",
      "RE_EXPORT:Order",
      "NAMED:Config",
      "NAMED:host",
      "NAMED:port",
      "NAMED:run",
      "DEFAULT:default",
    ],
  );
});

test("distinguishes static and computed dynamic imports and CommonJS require()", () => {
  const source = [
    `const path = require("node:path");`,
    `const mod = require("./local");`,
    `const dyn = require(dynamicName);`,
    `async function load(name: string) {`,
    `  await import("./lazyChunk");`,
    `  await import(\`./staticTemplate\`);`,
    `  await import(name);`,
    `  await import(\`./dynamic/\${name}\`);`,
    `}`,
  ].join("\n");

  const result = parseSource("src/loader.ts", ".ts", source);
  assert.equal(result.parseStatus, "PARSED_WITH_WARNINGS");
  assert.deepEqual(
    result.imports.map((i) => ({ specifier: i.specifier, kind: i.kind, isStatic: i.isStatic, isDynamic: i.isDynamic })),
    [
      { specifier: "node:path", kind: "REQUIRE_STATIC", isStatic: true, isDynamic: false },
      { specifier: "./local", kind: "REQUIRE_STATIC", isStatic: true, isDynamic: false },
      { specifier: null, kind: "REQUIRE_COMPUTED", isStatic: false, isDynamic: true },
      { specifier: "./lazyChunk", kind: "DYNAMIC_STATIC", isStatic: true, isDynamic: true },
      { specifier: "./staticTemplate", kind: "DYNAMIC_STATIC", isStatic: true, isDynamic: true },
      { specifier: null, kind: "DYNAMIC_COMPUTED", isStatic: false, isDynamic: true },
      { specifier: null, kind: "DYNAMIC_COMPUTED", isStatic: false, isDynamic: true },
    ],
  );
  assert.equal(result.issues.length, 3);
  assert.deepEqual(
    result.issues.map((i) => i.type),
    ["COMPUTED_REQUIRE", "COMPUTED_DYNAMIC_IMPORT", "COMPUTED_DYNAMIC_IMPORT"],
  );
});

test("parses all 8 supported extensions including JSX and TSX generics", () => {
  const snippets: Record<(typeof SUPPORTED_EXTENSIONS)[number], string> = {
    ".js": `import a from "./a"; export default a;`,
    ".jsx": `import React from "react"; export function Box() { return <div className="x">hi</div>; }`,
    ".mjs": `import { x } from "./x.mjs"; export { x };`,
    ".cjs": `const fs = require("node:fs"); module.exports = fs;`,
    ".ts": `import type { Id } from "./id"; export const fn = (id: Id): string => id;`,
    ".tsx": `import React from "react"; export const List = <T,>(props: { items: T[] }) => <ul>{props.items.length}</ul>;`,
    ".mts": `import { run } from "./runner.mts"; export const ok: boolean = run();`,
    ".cts": `const cfg = require("./cfg.cts"); export = cfg;`,
  };

  for (const ext of SUPPORTED_EXTENSIONS) {
    const result = parseSource(`src/sample${ext}`, ext, snippets[ext]);
    assert.equal(result.parseStatus, "PARSED", `Expected clean parse for ${ext}, got issues: ${JSON.stringify(result.issues)}`);
    assert.equal(result.imports.length, 1, `Expected 1 import for ${ext}`);
  }
});

test("recovers partial imports and reports syntax errors for malformed source", () => {
  // Recoverable error in @babel/parser (redeclared block-scoped identifier)
  const recoverable = [
    `import { ok } from "./ok";`,
    `const x = ok;`,
    `const x = 2;`,
    `export { x };`,
  ].join("\n");

  const recovered = parseSource("src/recoverable.ts", ".ts", recoverable, { errorRecovery: true });
  assert.equal(recovered.parseStatus, "PARSED_WITH_WARNINGS");
  assert.ok(recovered.issues.some((i) => i.type === "SYNTAX_ERROR" && i.severity === "WARNING"));
  assert.ok(recovered.imports.some((i) => i.specifier === "./ok"));

  // Unrecoverable token syntax error always reports FAILED cleanly.
  const unrecoverable = [
    `import { ok } from "./ok";`,
    `export function broken( {`,
    `  return ok;`,
  ].join("\n");

  const failed = parseSource("src/broken.ts", ".ts", unrecoverable, { errorRecovery: true });
  assert.equal(failed.parseStatus, "FAILED");
  assert.equal(failed.imports.length, 0);
  assert.ok(failed.issues.some((i) => i.type === "SYNTAX_ERROR" && i.severity === "ERROR"));
});

test("CLI processes batch JSON over stdin/stdout and reports missing files per-entry", () => {
  const dir = mkdtempSync(join(tmpdir(), "codeatlas-parser-test-"));
  try {
    const validFile = join(dir, "app.ts");
    writeFileSync(validFile, `import { helper } from "./helper";\nexport const v = helper();\n`, "utf8");
    const missingFile = join(dir, "does-not-exist.ts");

    const cliPath = resolve(process.cwd(), "dist/src/cli.js");
    const payload = JSON.stringify({
      schemaVersion: PARSER_SCHEMA_VERSION,
      files: [
        { relativePath: "src/app.ts", absolutePath: validFile, extension: ".ts" },
        { relativePath: "src/missing.ts", absolutePath: missingFile, extension: ".ts" },
      ],
      options: { errorRecovery: true, includeExports: true },
    });

    const proc = spawnSync(process.execPath, [cliPath], { input: payload, encoding: "utf8" });
    assert.equal(proc.status, 0, `Unexpected stderr: ${proc.stderr}`);
    const response = JSON.parse(proc.stdout);
    assert.equal(response.schemaVersion, "1.0");
    assert.equal(response.results.length, 2);
    assert.equal(response.results[0].parseStatus, "PARSED");
    assert.equal(response.results[0].imports[0].specifier, "./helper");
    assert.equal(response.results[1].parseStatus, "FAILED");
    assert.equal(response.results[1].issues[0].type, "FILE_READ_ERROR");

    // Malformed batch request exits non-zero.
    const badProc = spawnSync(process.execPath, [cliPath], { input: "{not json", encoding: "utf8" });
    assert.notEqual(badProc.status, 0);
  } finally {
    rmSync(dir, { recursive: true, force: true });
  }
});
