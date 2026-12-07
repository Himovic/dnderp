import { Browser, BrowserContextOptions, Page, test } from '@playwright/test';
import { mkdirSync } from 'node:fs';
import { join } from 'node:path';
import { login } from '../tests/helpers';

/**
 * Screenshots of every screen for the manual (docs/manuel/img/ecrans): run after the E2E campaign so that the lists
 * hold documents.  npx playwright test -c docs.config.ts
 */
const OUT = process.env.DOC_SCREENS_DIR ?? join(__dirname, '..', '..', 'docs', 'manuel', 'img', 'ecrans');
const API = process.env.E2E_API_URL ?? 'http://localhost:8080';
const KEYCLOAK = process.env.E2E_KEYCLOAK_URL ?? 'http://localhost:8180';

type Step = 'first' | ((page: Page) => Promise<unknown>);
type Screen = [name: string, path: string, step?: Step];

async function snap(page: Page, name: string, fullPage = true): Promise<void> {
  await page.waitForLoadState('networkidle').catch(() => undefined);
  await page.waitForTimeout(700);
  mkdirSync(OUT, { recursive: true });
  await page.screenshot({ path: join(OUT, `${name}.jpg`), type: 'jpeg', quality: 82, fullPage });
}

/** Opens the first row of the first list of the page (detail screen or side panel). */
async function openFirst(page: Page): Promise<void> {
  const row = page.getByTestId('table-row').first();
  await row.waitFor({ timeout: 10_000 });
  const before = page.url();
  await row.click();
  await page.waitForURL((u) => u.toString() !== before, { timeout: 4_000 }).catch(() => undefined);
}

async function session(browser: Browser, user: string, options: BrowserContextOptions = {}): Promise<Page> {
  const context = await browser.newContext({ locale: 'fr-FR', viewport: { width: 1440, height: 900 }, ...options });
  const page = await context.newPage();
  await login(page, user);
  return page;
}

async function tour(browser: Browser, user: string, screens: Screen[], options: BrowserContextOptions = {}) {
  const page = await session(browser, user, options);
  const failed: string[] = [];
  for (const [name, path, step] of screens) {
    try {
      await page.goto(path);
      await page.waitForLoadState('networkidle').catch(() => undefined);
      if (step === 'first') {
        await openFirst(page);
      } else if (step) {
        await step(page);
      }
      await snap(page, name);
    } catch (e) {
      failed.push(`${name}: ${(e as Error).message.split('\n')[0]}`);
    }
  }
  await page.context().close();
  if (failed.length) {
    console.warn(`[${user}] screens not captured:\n  ${failed.join('\n  ')}`);
  }
}

test.describe.configure({ timeout: 600_000 });

test('keycloak and api', async ({ browser }) => {
  const context = await browser.newContext({ locale: 'fr-FR', viewport: { width: 1440, height: 900 } });
  const page = await context.newPage();
  await page.goto('/');
  await page.waitForURL(/openid-connect\/auth/);
  await snap(page, 'auth-01-keycloak-connexion', false);
  await page.locator('#username').fill('chef-comptable');
  await page.locator('#password').fill('DemoErp2026!');
  await page.locator('#kc-login').click();
  await page.locator('#otp').waitFor();
  await snap(page, 'auth-02-keycloak-otp', false);
  await page.goto(`${API}/swagger-ui.html`);
  await page.locator('.opblock-tag').first().waitFor({ timeout: 30_000 });
  await snap(page, 'api-01-swagger', false);
  await page.locator('.opblock-tag', { hasText: 'platform' }).first().click().catch(() => undefined);
  await page.waitForTimeout(800);
  await snap(page, 'api-02-swagger-platform', false);
  // Keycloak administration console (DEV bootstrap administrator)
  await page.goto(`${KEYCLOAK}/admin/master/console/#/dd-erp`);
  await page.locator('#username').fill('admin');
  await page.locator('#password').fill('admin');
  await page.locator('#kc-login').click();
  await page.waitForLoadState('networkidle');
  await page.waitForTimeout(2500);
  await snap(page, 'kc-01-royaume', false);
  for (const [name, hash] of [['kc-02-roles', 'roles'], ['kc-03-utilisateurs', 'users'],
    ['kc-04-flux-authentification', 'authentication'], ['kc-05-clients', 'clients'],
    ['kc-06-sessions', 'sessions'], ['kc-07-evenements', 'events']]) {
    await page.goto(`${KEYCLOAK}/admin/master/console/#/dd-erp/${hash}`);
    await page.waitForLoadState('networkidle');
    await page.waitForTimeout(2000);
    await snap(page, name, false);
  }
  await page.goto(`${KEYCLOAK}/admin/master/console/#/dd-erp/authentication`);
  await page.getByText('dd-erp browser', { exact: true }).first().click().catch(() => undefined);
  await page.waitForTimeout(2500);
  await snap(page, 'kc-08-flux-mfa-conditionnel', false);
  await page.goto(`${KEYCLOAK}/admin/master/console/#/dd-erp/realm-settings/security-defenses`);
  await page.waitForTimeout(2000);
  await page.getByText(/Brute force detection|Détection de force brute/).first().click().catch(() => undefined);
  await page.waitForTimeout(1500);
  await snap(page, 'kc-09-anti-force-brute', false);
  await page.goto(`${KEYCLOAK}/admin/master/console/#/dd-erp/authentication/policies`);
  await page.waitForTimeout(2000);
  await snap(page, 'kc-10-politique-mot-de-passe', false);
  await context.close();
});

test('administration and platform', async ({ browser }) => {
  await tour(browser, 'admin', [
    ['acc-01-accueil-admin', '/'],
    ['adm-01-utilisateurs', '/admin/users'],
    ['adm-02-utilisateur-detail', '/admin/users/comptable'],
    ['adm-03-roles', '/admin/roles'],
    ['adm-04-sod', '/admin/sod'],
    ['adm-05-audit', '/admin/audit'],
    ['adm-06-securite', '/admin/security'],
    ['adm-07-exploitation', '/admin/operations'],
    ['adm-08-imports', '/admin/imports'],
    ['adm-09-console', '/admin/console'],
    ['plt-02-assistance', '/helpdesk'],
    ['int-01-supervision', '/integration/monitoring'],
    ['int-02-interfaces', '/integration/interfaces'],
    ['int-03-interface-detail', '/integration/interfaces', 'first'],
    ['int-04-messages', '/integration/messages'],
    ['int-05-message-detail', '/integration/messages', 'first'],
    ['int-06-incidents', '/integration/incidents'],
    ['int-07-clients-api', '/integration/api-clients'],
    ['int-08-client-api-detail', '/integration/api-clients', 'first'],
  ]);
});

test('segregation of duties conflict', async ({ browser }) => {
  await tour(browser, 'secadmin', [
    ['adm-10-conflit-sod-bloquant', '/admin/users/acheteur', async (page) => {
      await page.getByTestId('assign-role').click();
      await page.getByRole('option', { name: /STOREKEEPER/ }).click();
      await page.getByTestId('sod-conflict').first().waitFor();
    }],
  ]);
});

test('document register', async ({ browser }) => {
  await tour(browser, 'resp-qualite', [
    ['plt-01-ged', '/dms'],
    ['plt-03-ged-detail', '/dms', 'first'],
  ]);
});

test('home, inbox, search and languages', async ({ browser }) => {
  await tour(browser, 'cdg', [
    ['acc-02-accueil-cdg', '/'],
    ['acc-03-a-valider', '/inbox'],
    ['acc-04-recherche', '/', async (p) => {
      const search = p.getByTestId('global-search');
      await search.click();
      await p.keyboard.type('CRT');
      await p.waitForTimeout(1500);
    }],
    ['acc-06-theme-sombre', '/', async (p) => {
      await p.getByTestId('theme-toggle').click();
      await p.waitForTimeout(800);
    }],
    ['acc-10-menu-langue', '/', async (p) => {
      await p.getByTestId('theme-toggle').click();
      await p.getByTestId('language-menu').click();
      await p.waitForTimeout(600);
    }],
  ]);
  const arabic = async (p: Page) => {
    await p.getByTestId('language-menu').click();
    await p.getByTestId('lang-ar').click();
    await p.waitForTimeout(800);
  };
  await tour(browser, 'commercial', [
    ['acc-07-arabe-ventes', '/sales/orders', arabic],
    ['acc-11-arabe-accueil', '/'],
  ]);
  await tour(browser, 'magasinier', [['acc-08-accueil-magasinier', '/']]);
  await tour(browser, 'direction', [['acc-09-accueil-direction', '/']]);
});

test('master data', async ({ browser }) => {
  await tour(browser, 'ku-stocks', [
    ['md-01-articles', '/masterdata/items'],
    ['md-02-article-nouveau', '/masterdata/items/new'],
    ['md-03-article-detail', '/masterdata/items', 'first'],
    ['md-04-tiers', '/masterdata/partners'],
    ['md-05-tiers-nouveau', '/masterdata/partners/new'],
    ['md-06-tiers-detail', '/masterdata/partners', 'first'],
    ['md-07-organisation-logistique', '/masterdata/logistics'],
    ['md-08-gouvernance', '/masterdata/governance'],
  ]);
});

test('finance', async ({ browser }) => {
  await tour(browser, 'ku-finance', [
    ['fin-01-ecritures', '/finance/entries'],
    ['fin-02-ecriture-nouvelle', '/finance/entries/new'],
    ['fin-03-ecriture-detail', '/finance/entries', 'first'],
    ['fin-04-etats', '/finance/reports'],
    ['fin-05-cloture', '/finance/closing'],
    ['fin-06-parametrage', '/finance/setup'],
    ['fin-07-fiscalite', '/tax'],
    ['fin-08-immobilisations', '/assets'],
    ['fin-09-budget', '/budget'],
    ['fin-10-consolidation', '/consolidation'],
  ]);
  await tour(browser, 'tresorier', [
    ['tre-01-comptes', '/treasury/accounts'],
    ['tre-02-paiements', '/treasury/payments'],
    ['tre-03-paiement-detail', '/treasury/payments', 'first'],
    ['tre-04-rapprochement', '/treasury/reconciliation'],
    ['tre-05-previsions', '/treasury/forecast'],
  ]);
});

test('purchasing and import', async ({ browser }) => {
  await tour(browser, 'acheteur', [
    ['ach-01-demandes', '/purchasing/requisitions'],
    ['ach-02-demande-nouvelle', '/purchasing/requisitions/new'],
    ['ach-03-demande-detail', '/purchasing/requisitions', 'first'],
    ['ach-04-commandes', '/purchasing/orders'],
    ['ach-05-commande-detail', '/purchasing/orders', 'first'],
    ['ach-06-factures', '/purchasing/invoices'],
    ['ach-07-facture-detail', '/purchasing/invoices', 'first'],
    ['ach-08-alertes', '/purchasing/alerts'],
    ['imp-01-dossiers-import', '/importtransit'],
    ['imp-02-dossier-detail', '/importtransit', 'first'],
  ]);
  await tour(browser, 'fournisseur-emb', [['ach-09-portail-fournisseur', '/supplierportal']]);
});

test('inventory and warehouse', async ({ browser }) => {
  await tour(browser, 'cdg', [
    ['stk-01-stock', '/inventory/stock'],
    ['stk-02-lots', '/inventory/lots'],
    ['stk-03-lot-detail', '/inventory/lots', 'first'],
    ['stk-04-peremption', '/inventory/expiry'],
    ['stk-05-transferts', '/inventory/transfers'],
    ['stk-06-inventaires', '/inventory/counts'],
    ['stk-07-inventaire-detail', '/inventory/counts', 'first'],
    ['stk-08-valorisation', '/inventory/valuation'],
    ['stk-09-reevaluations', '/inventory/revaluations'],
  ]);
  await tour(browser, 'chef-entrepot', [
    ['wms-01-taches', '/warehouse/tasks'],
    ['wms-02-preparations', '/warehouse/picking'],
    ['wms-03-preparation-detail', '/warehouse/picking', 'first'],
    ['wms-04-etiquettes', '/warehouse/labels'],
  ]);
  await tour(browser, 'magasinier', [['wms-05-mobile', '/warehouse/mobile']],
    { viewport: { width: 412, height: 915 }, isMobile: true, hasTouch: true });
});

test('sales, crm, shops, logistics and portal', async ({ browser }) => {
  await tour(browser, 'commercial', [
    ['ven-01-commandes', '/sales/orders'],
    ['ven-02-commande-nouvelle', '/sales/orders/new'],
    ['ven-03-commande-detail', '/sales/orders', 'first'],
    ['ven-04-factures', '/sales/invoices'],
    ['ven-05-facture-detail', '/sales/invoices', 'first'],
    ['ven-06-recouvrement', '/sales/collections'],
    ['ven-07-tarifs', '/sales/pricing'],
    ['crm-01-opportunites', '/crm'],
    ['crm-02-opportunite-detail', '/crm', 'first'],
    ['pos-01-caisses', '/pos'],
    ['pos-02-session', '/pos', 'first'],
  ]);
  await tour(browser, 'ku-commercial', [
    ['log-01-tournees', '/logistics'],
    ['log-02-tournee-detail', '/logistics', 'first'],
  ]);
  await tour(browser, 'client-gros', [['ven-08-portail-client', '/customerportal']]);
});

test('production, planning, livestock', async ({ browser }) => {
  await tour(browser, 'planificateur', [
    ['pro-01-ordres', '/production/orders'],
    ['pro-02-ordre-detail', '/production/orders', 'first'],
    ['pro-03-nomenclatures', '/production/boms'],
    ['pro-04-rendements', '/production/yields'],
    ['pro-05-balances', '/production/scales'],
    ['pla-01-planification', '/planning'],
  ]);
  await tour(browser, 'cdg', [['elv-01-elevage', '/livestock']]);
});

test('quality and cold chain', async ({ browser }) => {
  await tour(browser, 'resp-qualite', [
    ['qua-01-tableau-de-bord', '/quality/dashboard'],
    ['qua-02-controles', '/quality/inspections'],
    ['qua-03-controle-detail', '/quality/inspections', 'first'],
    ['qua-04-non-conformites', '/quality/nonconformities'],
    ['qua-05-nc-detail', '/quality/nonconformities', 'first'],
    ['qua-06-capa', '/quality/capas'],
    ['qua-07-capa-detail', '/quality/capas', 'first'],
    ['qua-08-audits', '/quality/audits'],
    ['qua-09-audit-detail', '/quality/audits', 'first'],
    ['qua-10-haccp', '/quality/haccp'],
    ['qua-11-plans-controle', '/quality/plans'],
    ['qua-12-documents', '/quality/documents'],
    ['frd-01-capteurs', '/coldchain/sensors'],
    ['frd-02-excursions', '/coldchain/excursions'],
    ['frd-03-excursion-detail', '/coldchain/excursions', 'first'],
  ]);
});

test('maintenance', async ({ browser }) => {
  await tour(browser, 'resp-maintenance', [
    ['mnt-01-tableau-de-bord', '/maintenance/dashboard'],
    ['mnt-02-demandes', '/maintenance/requests'],
    ['mnt-03-ordres-travail', '/maintenance/workorders'],
    ['mnt-04-ordre-detail', '/maintenance/workorders', 'first'],
    ['mnt-05-equipements', '/maintenance/equipment'],
    ['mnt-06-plans-preventifs', '/maintenance/plans'],
    ['mnt-07-contrats', '/maintenance/contracts'],
    ['mnt-08-arrets', '/maintenance/stops'],
  ]);
});

test('hr, payroll, expenses', async ({ browser }) => {
  await tour(browser, 'ku-rh', [
    ['rh-01-vue-ensemble', '/hr/overview'],
    ['rh-02-salaries', '/hr/employees'],
    ['rh-03-salarie-detail', '/hr/employees', 'first'],
    ['rh-04-recrutement', '/hr/hiring'],
    ['rh-05-conges', '/hr/leave'],
    ['rh-06-formation', '/hr/training'],
    ['rh-07-evaluations', '/hr/appraisals'],
  ]);
  await tour(browser, 'gest-paie', [
    ['pai-01-campagnes', '/payroll/runs'],
    ['pai-02-campagne-detail', '/payroll/runs', 'first'],
    ['pai-03-bulletins', '/payroll/payslips'],
  ]);
  await tour(browser, 'salarie', [
    ['ndf-01-mes-notes', '/expenses/mine'],
    ['rh-08-libre-service-conges', '/hr/leave'],
    ['pai-04-mes-bulletins', '/payroll/payslips'],
  ]);
  await tour(browser, 'comptable', [
    ['ndf-02-toutes-notes', '/expenses/all'],
    ['ndf-03-note-detail', '/expenses/all', 'first'],
  ]);
});

test('bi and ai', async ({ browser }) => {
  const dashboards = ['DG', 'FINANCE', 'SALES', 'PURCHASING', 'WMS', 'PRODUCTION', 'QUALITY', 'MAINTENANCE', 'HR', 'DSI'];
  await tour(browser, 'direction', [
    ['bi-01-tableaux-de-bord', '/bi/dashboards'],
    ...dashboards.map((d, i): Screen => [`bi-${String(i + 2).padStart(2, '0')}-tdb-${d.toLowerCase()}`,
      `/bi/dashboards/${d}`]),
    ['bi-12-kpi-detail', '/bi/kpi/SAL_REVENUE'],
    ['bi-13-alertes', '/bi/alerts'],
    ['bi-14-parametres', '/bi/settings'],
    ['bi-15-exports', '/bi/exports'],
  ]);
  await tour(browser, 'cdg', [
    ['ia-01-assistant', '/ai/assistant'],
    ['ia-02-suggestions', '/ai/suggestions'],
    ['ia-03-suggestion-detail', '/ai/suggestions', 'first'],
  ]);
});
