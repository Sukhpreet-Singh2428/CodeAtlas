import { parseAst } from "./astParser.js";
import type {
  DependencyKind,
  ExtractedExport,
  ExtractedImport,
  FileParseResult,
  ParseBatchOptions,
  ParseIssue,
  ParseStatus,
} from "./types.js";

type AstNode = Record<string, unknown>;

interface SourceLocation {
  start?: {
    line?: number;
    column?: number;
  };
}

function getLocation(node: AstNode): { line: number; column: number } {
  const loc = node.loc as SourceLocation | undefined;
  return {
    line: typeof loc?.start?.line === "number" ? loc.start.line : 0,
    column: typeof loc?.start?.column === "number" ? loc.start.column : 0,
  };
}

function countLines(source: string): number {
  if (source.length === 0) {
    return 0;
  }
  return source.split(/\r\n|\r|\n/).length;
}

function extractStaticStringValue(arg: AstNode | undefined): string | null {
  if (!arg) {
    return null;
  }
  if (arg.type === "StringLiteral" && typeof arg.value === "string") {
    return arg.value;
  }
  if (arg.type === "TemplateLiteral") {
    const expressions = arg.expressions as unknown[] | undefined;
    const quasis = arg.quasis as AstNode[] | undefined;
    if (Array.isArray(expressions) && expressions.length === 0 && Array.isArray(quasis) && quasis.length === 1) {
      const value = quasis[0].value as { cooked?: string | null; raw?: string } | undefined;
      if (typeof value?.cooked === "string") {
        return value.cooked;
      }
      if (typeof value?.raw === "string") {
        return value.raw;
      }
    }
  }
  return null;
}

function classifyImportDeclaration(node: AstNode): { kind: DependencyKind; isTypeOnly: boolean } {
  const specifiers = (node.specifiers as AstNode[] | undefined) ?? [];
  const declarationIsType = node.importKind === "type";
  if (declarationIsType) {
    return { kind: "ES_TYPE_ONLY", isTypeOnly: true };
  }
  if (specifiers.length === 0) {
    return { kind: "ES_SIDE_EFFECT", isTypeOnly: false };
  }

  const allSpecifiersTypeOnly = specifiers.every((spec) => spec.importKind === "type");
  if (allSpecifiersTypeOnly) {
    return { kind: "ES_TYPE_ONLY", isTypeOnly: true };
  }

  if (specifiers.some((spec) => spec.type === "ImportNamespaceSpecifier")) {
    return { kind: "ES_NAMESPACE", isTypeOnly: false };
  }
  if (specifiers.some((spec) => spec.type === "ImportDefaultSpecifier")) {
    return { kind: "ES_DEFAULT", isTypeOnly: false };
  }
  return { kind: "ES_NAMED", isTypeOnly: false };
}

function collectPatternNames(pattern: AstNode | undefined, out: string[]): void {
  if (!pattern) {
    return;
  }
  switch (pattern.type) {
    case "Identifier":
      if (typeof pattern.name === "string") {
        out.push(pattern.name);
      }
      break;
    case "ObjectPattern": {
      const props = (pattern.properties as AstNode[] | undefined) ?? [];
      for (const prop of props) {
        if (prop.type === "ObjectProperty") {
          collectPatternNames(prop.value as AstNode | undefined, out);
        } else if (prop.type === "RestElement") {
          collectPatternNames(prop.argument as AstNode | undefined, out);
        }
      }
      break;
    }
    case "ArrayPattern": {
      const elements = (pattern.elements as Array<AstNode | null> | undefined) ?? [];
      for (const el of elements) {
        if (el) {
          collectPatternNames(el, out);
        }
      }
      break;
    }
    case "AssignmentPattern":
      collectPatternNames(pattern.left as AstNode | undefined, out);
      break;
    case "RestElement":
      collectPatternNames(pattern.argument as AstNode | undefined, out);
      break;
    default:
      break;
  }
}

function extractDeclarationExportNames(declaration: AstNode): string[] {
  const names: string[] = [];
  if (declaration.type === "VariableDeclaration") {
    const declarations = (declaration.declarations as AstNode[] | undefined) ?? [];
    for (const declarator of declarations) {
      collectPatternNames(declarator.id as AstNode | undefined, names);
    }
  } else {
    const id = declaration.id as AstNode | undefined;
    if (id?.type === "Identifier" && typeof id.name === "string") {
      names.push(id.name);
    }
  }
  return names;
}

function getExportedName(specifier: AstNode): string | null {
  const exported = specifier.exported as AstNode | undefined;
  if (!exported) {
    return null;
  }
  if (exported.type === "Identifier" && typeof exported.name === "string") {
    return exported.name;
  }
  if (exported.type === "StringLiteral" && typeof exported.value === "string") {
    return exported.value;
  }
  return null;
}

/**
 * Parses a single JavaScript/TypeScript source string with @babel/parser and extracts
 * normalized import/export declarations and syntax diagnostics.
 *
 * Intentionally contains ZERO graph construction, resolution, or traversal logic.
 */
export function parseSource(
  relativePath: string,
  extension: string,
  source: string,
  options: ParseBatchOptions = {},
): FileParseResult {
  const errorRecovery = options.errorRecovery ?? true;
  const includeExports = options.includeExports ?? true;
  const lineCount = countLines(source);
  const imports: ExtractedImport[] = [];
  const exports: ExtractedExport[] = [];
  const issues: ParseIssue[] = [];

  let ast: unknown;
  try {
    ast = parseAst(source, extension, errorRecovery);
  } catch (err) {
    const syntaxErr = err as { message?: string; loc?: { line?: number; column?: number } };
    issues.push({
      type: "SYNTAX_ERROR",
      severity: "ERROR",
      line: syntaxErr.loc?.line ?? 0,
      column: syntaxErr.loc?.column ?? 0,
      message: syntaxErr.message ?? "Failed to parse source file.",
    });
    return {
      relativePath,
      parseStatus: "FAILED",
      lineCount,
      exports: [],
      imports: [],
      issues,
    };
  }

  const fileAst = ast as AstNode;
  const recoveredErrors = (fileAst.errors as Array<{ message?: string; loc?: { line?: number; column?: number } }> | undefined) ?? [];
  for (const err of recoveredErrors) {
    issues.push({
      type: "SYNTAX_ERROR",
      severity: "WARNING",
      line: err.loc?.line ?? 0,
      column: err.loc?.column ?? 0,
      message: err.message ?? "Recoverable syntax error during parsing.",
    });
  }

  const visited = new Set<object>();
  const stack: AstNode[] = [fileAst];

  while (stack.length > 0) {
    const node = stack.pop()!;
    if (visited.has(node)) {
      continue;
    }
    visited.add(node);

    const nodeType = node.type;
    if (typeof nodeType === "string") {
      switch (nodeType) {
        case "ImportDeclaration": {
          const sourceLiteral = node.source as AstNode | undefined;
          if (sourceLiteral && typeof sourceLiteral.value === "string") {
            const { kind, isTypeOnly } = classifyImportDeclaration(node);
            const loc = getLocation(node);
            imports.push({
              specifier: sourceLiteral.value,
              kind,
              isTypeOnly,
              isDynamic: false,
              isStatic: true,
              line: loc.line,
              column: loc.column,
            });
          }
          break;
        }
        case "ExportNamedDeclaration": {
          const loc = getLocation(node);
          const sourceLiteral = node.source as AstNode | undefined;
          const specifiers = (node.specifiers as AstNode[] | undefined) ?? [];
          const isNamespaceReExport = specifiers.some((spec) => spec.type === "ExportNamespaceSpecifier");
          if (sourceLiteral && typeof sourceLiteral.value === "string") {
            const isTypeOnly = node.exportKind === "type";
            imports.push({
              specifier: sourceLiteral.value,
              kind: isNamespaceReExport ? "RE_EXPORT_ALL" : "RE_EXPORT_NAMED",
              isTypeOnly,
              isDynamic: false,
              isStatic: true,
              line: loc.line,
              column: loc.column,
            });
          }
          if (includeExports) {
            const declaration = node.declaration as AstNode | undefined;
            if (declaration) {
              for (const name of extractDeclarationExportNames(declaration)) {
                exports.push({ name, kind: "NAMED", line: loc.line, column: loc.column });
              }
            }
            for (const spec of specifiers) {
              const exportedName = getExportedName(spec);
              if (exportedName) {
                exports.push({
                  name: exportedName,
                  kind: spec.type === "ExportNamespaceSpecifier"
                    ? "NAMESPACE"
                    : sourceLiteral ? "RE_EXPORT" : "NAMED",
                  line: loc.line,
                  column: loc.column,
                });
              }
            }
          }
          break;
        }
        case "ExportAllDeclaration": {
          const loc = getLocation(node);
          const sourceLiteral = node.source as AstNode | undefined;
          if (sourceLiteral && typeof sourceLiteral.value === "string") {
            imports.push({
              specifier: sourceLiteral.value,
              kind: "RE_EXPORT_ALL",
              isTypeOnly: node.exportKind === "type",
              isDynamic: false,
              isStatic: true,
              line: loc.line,
              column: loc.column,
            });
          }
          if (includeExports) {
            const exported = node.exported as AstNode | undefined;
            if (exported?.type === "Identifier" && typeof exported.name === "string") {
              exports.push({ name: exported.name, kind: "NAMESPACE", line: loc.line, column: loc.column });
            } else {
              exports.push({ name: "*", kind: "RE_EXPORT", line: loc.line, column: loc.column });
            }
          }
          break;
        }
        case "ExportDefaultDeclaration": {
          if (includeExports) {
            const loc = getLocation(node);
            exports.push({ name: "default", kind: "DEFAULT", line: loc.line, column: loc.column });
          }
          break;
        }
        case "ImportExpression": {
          const loc = getLocation(node);
          const specifier = extractStaticStringValue(node.source as AstNode | undefined);
          if (specifier !== null) {
            imports.push({
              specifier,
              kind: "DYNAMIC_STATIC",
              isTypeOnly: false,
              isDynamic: true,
              isStatic: true,
              line: loc.line,
              column: loc.column,
            });
          } else {
            imports.push({
              specifier: null,
              kind: "DYNAMIC_COMPUTED",
              isTypeOnly: false,
              isDynamic: true,
              isStatic: false,
              line: loc.line,
              column: loc.column,
            });
            issues.push({
              type: "COMPUTED_DYNAMIC_IMPORT",
              severity: "WARNING",
              line: loc.line,
              column: loc.column,
              message: "Dynamic import specifier is not a string literal and cannot be statically resolved.",
            });
          }
          break;
        }
        case "CallExpression": {
          const callee = node.callee as AstNode | undefined;
          const args = (node.arguments as AstNode[] | undefined) ?? [];
          if (callee?.type === "Import") {
            const loc = getLocation(node);
            const specifier = extractStaticStringValue(args[0]);
            if (specifier !== null) {
              imports.push({
                specifier,
                kind: "DYNAMIC_STATIC",
                isTypeOnly: false,
                isDynamic: true,
                isStatic: true,
                line: loc.line,
                column: loc.column,
              });
            } else {
              imports.push({
                specifier: null,
                kind: "DYNAMIC_COMPUTED",
                isTypeOnly: false,
                isDynamic: true,
                isStatic: false,
                line: loc.line,
                column: loc.column,
              });
              issues.push({
                type: "COMPUTED_DYNAMIC_IMPORT",
                severity: "WARNING",
                line: loc.line,
                column: loc.column,
                message: "Dynamic import specifier is not a string literal and cannot be statically resolved.",
              });
            }
          } else if (callee?.type === "Identifier" && callee.name === "require" && args.length >= 1) {
            const loc = getLocation(node);
            const specifier = extractStaticStringValue(args[0]);
            if (specifier !== null) {
              imports.push({
                specifier,
                kind: "REQUIRE_STATIC",
                isTypeOnly: false,
                isDynamic: false,
                isStatic: true,
                line: loc.line,
                column: loc.column,
              });
            } else {
              imports.push({
                specifier: null,
                kind: "REQUIRE_COMPUTED",
                isTypeOnly: false,
                isDynamic: true,
                isStatic: false,
                line: loc.line,
                column: loc.column,
              });
              issues.push({
                type: "COMPUTED_REQUIRE",
                severity: "WARNING",
                line: loc.line,
                column: loc.column,
                message: "CommonJS require() argument is not a string literal and cannot be statically resolved.",
              });
            }
          }
          break;
        }
        default:
          break;
      }
    }

    // Push child nodes in reverse order so DFS traverses top-to-bottom in source order.
    const keys = Object.keys(node);
    for (let i = keys.length - 1; i >= 0; i--) {
      const key = keys[i];
      if (key === "loc" || key === "errors" || key === "comments" || key === "tokens") {
        continue;
      }
      const value = node[key];
      if (Array.isArray(value)) {
        for (let j = value.length - 1; j >= 0; j--) {
          const item = value[j];
          if (item && typeof item === "object" && "type" in item) {
            stack.push(item as AstNode);
          }
        }
      } else if (value && typeof value === "object" && "type" in value) {
        stack.push(value as AstNode);
      }
    }
  }

  // Keep extracted entries deterministic in source order.
  imports.sort((a, b) => a.line - b.line || a.column - b.column);
  exports.sort((a, b) => a.line - b.line || a.column - b.column);

  const parseStatus: ParseStatus = issues.length > 0 ? "PARSED_WITH_WARNINGS" : "PARSED";
  return {
    relativePath,
    parseStatus,
    lineCount,
    exports,
    imports,
    issues,
  };
}
