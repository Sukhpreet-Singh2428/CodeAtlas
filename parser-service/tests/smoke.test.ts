import test from "node:test";
import assert from "node:assert/strict";
import { getParserModuleInfo, PARSER_SCHEMA_VERSION, SUPPORTED_EXTENSIONS } from "../src/cli.js";

test("exposes parser schema metadata and all supported JS/TS extensions", () => {
  const info = getParserModuleInfo();
  assert.equal(info.name, "codeatlas-parser-service");
  assert.equal(info.schemaVersion, PARSER_SCHEMA_VERSION);
  assert.deepEqual(info.supportedExtensions, SUPPORTED_EXTENSIONS);
  assert.equal(info.supportedExtensions.length, 8);
});
