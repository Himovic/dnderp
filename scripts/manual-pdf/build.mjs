// Consolidated PDF of the detailed manual (docs/manuel): cover, contents, technical chapters, functional chapters,
// illustrated demonstrations and annexes, with the mermaid diagrams rendered and every screenshot embedded.
//
//   cd scripts/manual-pdf && npm ci && npm run build      ->  docs/manuel/build/DD-ERP-manuel.pdf
//
// Chromium comes from Playwright (`npx playwright install chromium` if it is not installed yet).
import { mkdirSync, readFileSync, readdirSync, writeFileSync } from 'node:fs';
import { basename, dirname, join, relative, resolve } from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';
import { chromium } from '@playwright/test';
import { Marked } from 'marked';

const here = dirname(fileURLToPath(import.meta.url));
const manual = resolve(here, '../../docs/manuel');
const out = join(manual, 'build');
const parts = [
  ['', 'Présentation', ['README.md']],
  ['technique', 'Partie I — Documentation technique', null],
  ['fonctionnel', 'Partie II — Documentation fonctionnelle', null],
  ['demonstrations', 'Partie III — Démonstrations illustrées', null],
  ['annexes', 'Partie IV — Annexes de référence', null],
];

const chapterId = (file) => 'ch-' + relative(manual, file).replace(/\.md$/, '').replace(/[^A-Za-z0-9]+/g, '-');
const slug = (text) => text.trim().toLowerCase().replace(/<[^>]+>/g, '').replace(/[^\p{L}\p{N}_\- ]/gu, '')
  .replace(/ /g, '-');
const escape = (s) => s.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
const byNumber = (a, b) => a.localeCompare(b, 'fr', { numeric: true });

function files(dir, names) {
  const d = join(manual, dir);
  return (names ?? readdirSync(d).filter((f) => f.endsWith('.md')).sort(byNumber)).map((f) => join(d, f));
}

function frontMatter(text) {
  const m = /^---\n([\s\S]*?)\n---\n/.exec(text);
  const meta = {};
  if (m) {
    for (const line of m[1].split('\n')) {
      const i = line.indexOf(':');
      meta[line.slice(0, i).trim()] = line.slice(i + 1).trim();
    }
  }
  return { meta, body: m ? text.slice(m[0].length) : text };
}

/** Rewrites links between chapters to anchors of the single document, and images to absolute file URLs. */
function target(from, href) {
  if (/^[a-z]+:/i.test(href)) {
    return { href };
  }
  if (href.startsWith('#')) {
    return { href: `#${chapterId(from)}-${href.slice(1)}` };
  }
  const [path, frag] = href.split('#');
  const file = resolve(dirname(from), decodeURI(path));
  if (!file.startsWith(manual + '/') || file.startsWith(out)) {
    return { text: relative(resolve(manual, '../..'), file) };
  }
  if (!file.endsWith('.md')) {
    return { href: pathToFileURL(file).href, file: true };
  }
  return { href: '#' + chapterId(file) + (frag ? '-' + frag : '') };
}

function render(file) {
  const { meta, body } = frontMatter(readFileSync(file, 'utf8'));
  const id = chapterId(file);
  const marked = new Marked({ gfm: true });
  marked.use({
    renderer: {
      heading({ tokens, depth }) {
        const text = this.parser.parseInline(tokens);
        const anchor = depth === 1 ? id : `${id}-${slug(text)}`;
        return `<h${depth} id="${anchor}">${text}</h${depth}>\n`;
      },
      link({ href, tokens }) {
        const t = target(file, href);
        const text = this.parser.parseInline(tokens);
        return t.href ? `<a href="${t.href}">${text}</a>` : `<span class="ext" title="${escape(t.text)}">${text}</span>`;
      },
      image({ href, text }) {
        const t = target(file, href);
        return `<img src="${t.href}" alt="${escape(text)}" loading="eager" />`;
      },
      code({ text, lang }) {
        return lang === 'mermaid' ? `<pre class="mermaid">${escape(text)}</pre>\n`
          : `<pre><code>${escape(text)}</code></pre>\n`;
      },
      html({ text }) {
        return text.replace(/src="([^"]+)"/g, (_, src) => `src="${target(file, src).href}"`);
      },
    },
  });
  const version = meta.version ? `<p class="meta">Version ${escape(meta.version)} — propriétaire : ${escape(meta.owner ?? '')}
    — relu par ${escape(meta.reviewer ?? '')} le ${escape(meta.reviewed ?? '')}</p>` : '';
  const html = marked.parse(body).replace(/(<h1 [^>]*>.*?<\/h1>)/, `$1\n${version}`);
  return { id, title: meta.title ?? basename(file), html };
}

const chapters = [];
let body = '';
for (const [dir, title, names] of parts) {
  const list = files(dir, names).map(render);
  if (dir) {
    body += `<section class="part"><h1 class="part-title">${title}</h1><ol>${list
      .map((c) => `<li><a href="#${c.id}">${escape(c.title)}</a></li>`).join('')}</ol></section>`;
  }
  chapters.push([title, list]);
  body += list.map((c) => `<section class="chapter">${c.html}</section>`).join('\n');
}
const contents = chapters.map(([title, list]) => `<h3>${title}</h3><ul>${list
  .map((c) => `<li><a href="#${c.id}">${escape(c.title)}</a></li>`).join('')}</ul>`).join('');
const today = new Date().toISOString().slice(0, 10);

const page = `<!DOCTYPE html><html lang="fr"><head><meta charset="utf-8"><title>D&amp;D ERP — Manuel</title><style>
  @page { size: A4; margin: 16mm 14mm 18mm 14mm; }
  body { font-family: 'Segoe UI', Roboto, 'Noto Sans', 'DejaVu Sans', Arial, sans-serif; font-size: 9.5pt;
    line-height: 1.45; color: #1d2330; }
  h1 { font-size: 20pt; color: #0b4f8a; border-bottom: 2px solid #0b4f8a; padding-bottom: 4px; margin-top: 0; }
  h2 { font-size: 14pt; color: #0b4f8a; margin-top: 18px; break-after: avoid; }
  h3 { font-size: 11.5pt; margin-top: 14px; break-after: avoid; }
  h4 { font-size: 10pt; break-after: avoid; }
  .chapter, .part { break-before: page; }
  .part { text-align: center; padding-top: 70mm; }
  .part-title { border: none; font-size: 26pt; }
  .part ol { display: inline-block; text-align: left; font-size: 11pt; }
  .meta { color: #5b6475; font-size: 8.5pt; margin-top: -6px; }
  table { border-collapse: collapse; width: 100%; margin: 8px 0; font-size: 8.5pt; break-inside: auto; }
  tr { break-inside: avoid; }
  th, td { border: 1px solid #c9d1de; padding: 3px 5px; vertical-align: top; text-align: left; }
  th { background: #eef3fa; }
  td img { margin: 0; }
  img { max-width: 100%; max-height: 235mm; display: block; margin: 6px auto; border: 1px solid #d5dbe5;
    break-inside: avoid; }
  code { font-family: 'DejaVu Sans Mono', Consolas, monospace; font-size: 8.3pt; background: #f2f4f8; padding: 0 2px;
    overflow-wrap: anywhere; }
  pre { background: #f5f7fa; border: 1px solid #dde3ec; padding: 6px 8px; white-space: pre-wrap; font-size: 8pt;
    break-inside: avoid; }
  pre code { background: none; padding: 0; }
  pre.mermaid { background: none; border: none; text-align: center; }
  blockquote { border-left: 3px solid #0b4f8a; margin: 8px 0; padding: 2px 10px; color: #3c4658; background: #f6f9fd; }
  a { color: #0b4f8a; text-decoration: none; }
  .cover { height: 250mm; display: flex; flex-direction: column; justify-content: center; text-align: center; }
  .cover h1 { border: none; font-size: 34pt; margin-bottom: 4mm; }
  .cover .sub { font-size: 15pt; color: #3c4658; }
  .toc { break-before: page; } .toc ul { columns: 1; } .toc li { margin: 1px 0; }
</style></head><body>
<section class="cover"><h1>D&amp;D ERP</h1>
  <p class="sub">Manuel technique et fonctionnel détaillé<br>avec démonstrations illustrées</p>
  <p>Déploiement initial : INALCA Algérie (données de démonstration fictives)</p>
  <p>D&amp;D | Data&amp;Development — édition du ${today}</p></section>
<section class="toc"><h1>Sommaire</h1>${contents}</section>
${body}
</body></html>`;

mkdirSync(out, { recursive: true });
const htmlFile = join(out, 'DD-ERP-manuel.html');
writeFileSync(htmlFile, page);

const browser = await chromium.launch();
const tab = await browser.newPage();
await tab.goto(pathToFileURL(htmlFile).href, { waitUntil: 'load', timeout: 300_000 });
await tab.addScriptTag({ path: join(here, 'node_modules/mermaid/dist/mermaid.min.js') });
await tab.evaluate(async () => {
  // eslint-disable-next-line no-undef
  mermaid.initialize({ startOnLoad: false, theme: 'neutral', flowchart: { htmlLabels: true }, securityLevel: 'loose' });
  // eslint-disable-next-line no-undef
  await mermaid.run({ querySelector: 'pre.mermaid' });
});
const missing = await tab.evaluate(() => [...document.images].filter((i) => !i.complete || i.naturalWidth === 0)
  .map((i) => i.getAttribute('src')));
if (missing.length) {
  throw new Error('images not loaded: ' + missing.join(', '));
}
const pdf = join(out, 'DD-ERP-manuel.pdf');
await tab.pdf({
  path: pdf, format: 'A4', printBackground: true, displayHeaderFooter: true, outline: true, tagged: true,
  headerTemplate: '<div style="font-size:7pt;color:#7a8394;width:100%;padding:0 14mm;text-align:right">D&amp;D ERP — '
    + 'manuel technique et fonctionnel</div>',
  footerTemplate: '<div style="font-size:7pt;color:#7a8394;width:100%;padding:0 14mm;text-align:center">'
    + '<span class="pageNumber"></span> / <span class="totalPages"></span></div>',
  margin: { top: '16mm', bottom: '18mm', left: '14mm', right: '14mm' },
});
await browser.close();
console.log(`${chapters.reduce((n, [, l]) => n + l.length, 0)} chapters -> ${relative(process.cwd(), pdf)}`);
