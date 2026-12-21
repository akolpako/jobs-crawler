// Refuses text of the interface written into a template instead of taken from the catalogs of src/app/i18n:
// a text node, or a static aria-label, title, placeholder or alt, with letters outside {{ }}. The words and the
// folders not translated yet are listed in i18n-allow.json. Strings in TypeScript code are not checked here.
// It also refuses a <kbd> inside a button or a link without aria-hidden: a key hint is not part of the accessible name.
import { readFileSync, readdirSync } from 'node:fs';
import { dirname, join, relative, sep } from 'node:path';
import { fileURLToPath } from 'node:url';
import ts from 'typescript';
import {
  parseTemplate,
  TmplAstBoundText,
  TmplAstElement,
  TmplAstText,
  TmplAstTextAttribute,
} from '@angular/compiler';

const ui = join(dirname(fileURLToPath(import.meta.url)), '..');
const allow = JSON.parse(readFileSync(join(ui, 'scripts', 'i18n-allow.json'), 'utf8'));
const TEXT_ATTRIBUTES = new Set(['aria-label', 'title', 'placeholder', 'alt']);
const LETTER = /\p{L}/u;

/** Longest first, so a short word (`o`) does not eat into a longer one (`other`). */
const WORDS = [...allow.words].sort((a, b) => b.length - a.length);

/** Whether the text has a letter once the allowed words are taken out. */
function hasWords(text) {
  let rest = text;
  for (const word of WORDS) rest = rest.split(word).join(' ');
  return LETTER.test(rest);
}

function* files(folder) {
  for (const entry of readdirSync(folder, { withFileTypes: true })) {
    const path = join(folder, entry.name);
    if (entry.isDirectory()) yield* files(path);
    else if (entry.name.endsWith('.ts') && !entry.name.endsWith('.spec.ts')) yield path;
  }
}

function allowed(path) {
  const name = relative(ui, path).split(sep).join('/');
  return allow.folders.some(
    (folder) => name === folder || name.startsWith(folder.replace(/\/?$/, '/')),
  );
}

/** The templates of the components of a file: inline ones and those of templateUrl, with where they lie. */
function templates(path) {
  const source = ts.createSourceFile(
    path,
    readFileSync(path, 'utf8'),
    ts.ScriptTarget.Latest,
    true,
  );
  const found = [];
  const visit = (node) => {
    if (ts.isDecorator(node) && ts.isCallExpression(node.expression)) {
      const call = node.expression;
      const argument = call.arguments[0];
      if (
        call.expression.getText() === 'Component' &&
        argument &&
        ts.isObjectLiteralExpression(argument)
      ) {
        for (const property of argument.properties) {
          if (!ts.isPropertyAssignment(property)) continue;
          const key = property.name.getText();
          const value = property.initializer;
          if (!ts.isStringLiteralLike(value)) continue;
          if (key === 'template') {
            const line = source.getLineAndCharacterOfPosition(value.getStart()).line;
            found.push({ file: path, text: value.text, offset: line });
          } else if (key === 'templateUrl') {
            const file = join(dirname(path), value.text);
            if (!allowed(file)) found.push({ file, text: readFileSync(file, 'utf8'), offset: 0 });
          }
        }
      }
    }
    ts.forEachChild(node, visit);
  };
  visit(source);
  return found;
}

function* nodesOf(nodes) {
  for (const node of nodes) {
    yield node;
    for (const key of ['attributes', 'children'])
      if (Array.isArray(node[key])) yield* nodesOf(node[key]);
    for (const key of ['branches', 'cases'])
      if (Array.isArray(node[key])) yield* nodesOf(node[key]);
    for (const key of ['placeholder', 'loading', 'error'])
      if (node[key]) yield* nodesOf([node[key]]);
    if (node.empty) yield* nodesOf([node.empty]);
  }
}

/** The parts of a bound text outside {{ }}. */
function literalParts(node) {
  const ast = node.value?.ast ?? node.value;
  return Array.isArray(ast?.strings) ? ast.strings.join(' ') : '';
}

const CONTROLS = new Set(['button', 'a']);

/** The <kbd> elements inside a control that do not hide themselves from the accessible name. */
function* exposedKeyHints(nodes, inControl = false) {
  for (const node of nodes) {
    const isElement = node instanceof TmplAstElement;
    if (isElement && node.name === 'kbd' && inControl) {
      if (!node.attributes.some((a) => a.name === 'aria-hidden' && a.value === 'true')) yield node;
    }
    const control = inControl || (isElement && CONTROLS.has(node.name));
    for (const key of ['children', 'branches', 'cases'])
      if (Array.isArray(node[key])) yield* exposedKeyHints(node[key], control);
    for (const key of ['placeholder', 'loading', 'error', 'empty'])
      if (node[key]) yield* exposedKeyHints([node[key]], control);
  }
}

const problems = [];
for (const path of files(join(ui, 'src', 'app'))) {
  if (allowed(path)) continue;
  for (const template of templates(path)) {
    const parsed = parseTemplate(template.text, template.file, { preserveWhitespaces: false });
    for (const error of parsed.errors ?? [])
      problems.push(`${relative(ui, template.file)}: ${error.msg}`);
    for (const node of exposedKeyHints(parsed.nodes)) {
      const line = (node.sourceSpan?.start.line ?? 0) + template.offset + 1;
      problems.push(
        `${relative(ui, template.file)}:${line}: <kbd> in a button or a link needs aria-hidden="true"`,
      );
    }
    for (const node of nodesOf(parsed.nodes)) {
      let text = null;
      if (node instanceof TmplAstText) text = node.value;
      else if (node instanceof TmplAstBoundText) text = literalParts(node);
      else if (node instanceof TmplAstTextAttribute && TEXT_ATTRIBUTES.has(node.name))
        text = node.value;
      if (text === null || !hasWords(text)) continue;
      const line = (node.sourceSpan?.start.line ?? 0) + template.offset + 1;
      problems.push(
        `${relative(ui, template.file)}:${line}: "${text.trim()}" is not from a catalog of src/app/i18n`,
      );
    }
  }
}

if (problems.length > 0) {
  console.error(problems.join('\n'));
  console.error(
    `\n${problems.length} problem(s): take texts from I18n (src/app/i18n), or add a word that is the same in every ` +
      'language to scripts/i18n-allow.json; mark a key hint in a button or a link aria-hidden="true".',
  );
  process.exit(1);
}
