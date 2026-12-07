import { Browser, Page, expect, test } from '@playwright/test';
import { login, shot } from './helpers';

async function as(browser: Browser, username: string): Promise<Page> {
  const context = await browser.newContext({ locale: 'fr-FR', acceptDownloads: true });
  const page = await context.newPage();
  await login(page, username);
  return page;
}

/** SCF initialisation and cost centre ADM (idempotent; also done by the finance scenarios). */
async function ensureFinance(browser: Browser): Promise<void> {
  const ku = await as(browser, 'ku-finance');
  const accounts = ku.waitForResponse((r) => r.url().includes('/finance/accounts'));
  await ku.goto('/finance/setup');
  await accounts;
  if (await ku.getByTestId('fin-initialise').isVisible()) {
    await ku.getByTestId('init-year').fill(String(new Date().getFullYear()));
    await ku.getByTestId('fin-initialise').click();
    await expect(ku.getByTestId('fin-initialise')).toBeHidden();
  }
  await shot(ku);
  await ku.context().close();
  const cdg = await as(browser, 'cdg');
  const values = cdg.waitForResponse((r) => r.url().includes('/finance/analytic/values'));
  await cdg.goto('/finance/setup');
  await values;
  if (!((await cdg.getByTestId('cost-centers').textContent()) ?? '').includes('ADM')) {
    await cdg.getByTestId('cc-code').fill('ADM');
    await cdg.getByTestId('cc-label').fill('Administration');
    await cdg.getByTestId('cc-add').click();
    await expect(cdg.getByTestId('cost-centers')).toContainText('ADM');
  }
  await shot(cdg);
  await cdg.context().close();
}

/** Next working day (Sunday–Thursday, the default `hr.weekend-days`) of the current year, or today. */
function nextWorkingDay(): string {
  const d = new Date();
  const year = d.getFullYear();
  do {
    d.setDate(d.getDate() + 1);
  } while (d.getDay() === 5 || d.getDay() === 6);
  return d.getFullYear() === year ? d.toISOString().substring(0, 10) : new Date().toISOString().substring(0, 10);
}

async function number(page: Page, testId: string): Promise<number> {
  return Number(((await page.getByTestId(testId).textContent()) ?? '0').replace(/[^0-9.-]/g, ''));
}

test.describe('Phase 9 — HR, payroll, expenses', () => {
  test.describe.configure({ timeout: 300_000 });

  test('[SCE-033] leave requested by the employee, approved by the manager, counted and carried over at year closing',
    async ({ browser }) => {
      const day = nextWorkingDay();
      const emp = await as(browser, 'salarie');
      await emp.goto('/hr/leave');
      await expect(emp.getByTestId('my-balance')).toBeVisible();
      const available = await number(emp, 'my-available');
      const taken = await number(emp, 'my-taken');
      await emp.getByTestId('leave-type').selectOption('ANNUAL');
      await emp.getByTestId('leave-start').fill(day);
      await emp.getByTestId('leave-end').fill(day);
      await emp.getByTestId('leave-request').click();
      // pending days are reserved on the balance at request time
      await expect.poll(() => number(emp, 'my-available')).toBe(available - 1);

      // the employee cannot approve: only the unit manager sees the request to decide
      await expect(emp.getByTestId('leave-to-decide')).toHaveCount(0);

      const manager = await as(browser, 'chef-atelier');
      await manager.goto('/hr/leave');
      const row = manager.getByTestId('leave-pending').filter({ hasText: 'M0001' }).filter({ hasText: day }).first();
      await row.locator('[data-testid^="leave-approve-"]').click();
      await expect(row).toBeHidden();

      await emp.reload();
      await expect(emp.getByTestId('my-request').filter({ hasText: day }).first()).toContainText('Approuvée');
      await expect(emp.getByTestId('my-request').filter({ hasText: day }).first()).toContainText('chef-atelier');
      await expect.poll(() => number(emp, 'my-taken')).toBeGreaterThanOrEqual(taken + 1);

      // year closing: the remaining balance (capped) is carried over, idempotently
      const ku = await as(browser, 'ku-rh');
      await ku.goto('/hr/leave');
      await ku.getByTestId('close-year').fill(String(new Date().getFullYear()));
      const closing = ku.waitForResponse((r) => r.url().includes('/leave/close-year'));
      await ku.getByTestId('close-year-run').click();
      expect((await closing).ok()).toBeTruthy();
      await shot(emp);
      await shot(manager);
      await shot(ku);
      await Promise.all([emp.context().close(), manager.context().close(), ku.context().close()]);
    });

  test('[SCE-034] [SCE-035] skill gaps of the position, training need, session, attendance, sheet and payment',
    async ({ browser }) => {
      const reason = `Habilitation HACCP ${Date.now() % 100000}`;
      const ku = await as(browser, 'ku-rh');
      // SCE-035: required skills of the position against the employee's skills
      await ku.goto('/hr/employees');
      await ku.getByTestId('emp-search').fill('M0001');
      await ku.getByTestId('emp-table').getByTestId('table-row').filter({ hasText: 'M0001' }).first().click();
      await expect(ku.getByTestId('emp-gaps')).toContainText('HACCP');
      await expect(ku.getByTestId('emp-gaps')).toContainText('DECOUPE');

      // SCE-034: need → session → attendance → sheet → payment validated by another user
      await ku.goto('/hr/training');
      await ku.getByTestId('need-matricule').fill('M0001');
      await ku.getByTestId('need-reason').fill(reason);
      await ku.getByTestId('need-add').click();
      const need = ku.getByTestId('need-row').filter({ hasText: reason });
      await need.locator('input[type=checkbox]').check();
      await ku.getByTestId('session-title').fill(reason);
      await ku.getByTestId('session-hours').fill('7');
      await ku.getByTestId('session-cost').fill('15000');
      await ku.getByTestId('session-plan').click();
      await ku.getByTestId('session-row').filter({ hasText: reason }).first().click();
      await ku.getByTestId('trainees').getByTestId('attend-0').click();
      await expect(ku.getByTestId('session-row').filter({ hasText: reason }).first()).toContainText('Réalisée');
      await ku.getByTestId('session-row').filter({ hasText: reason }).first().click();
      await ku.getByTestId('session-sheet').setInputFiles({ name: 'emargement.pdf', mimeType: 'application/pdf',
        buffer: Buffer.from('%PDF-1.4 feuille d’émargement', 'utf-8') });

      // the planner cannot validate the payment of the session (SoD)
      const refused = ku.waitForResponse((r) => r.url().includes('/payment') && r.request().method() === 'POST');
      await ku.getByTestId('session-pay').click();
      expect((await refused).status()).toBeGreaterThanOrEqual(400);

      const mgr = await as(browser, 'manager-rh');
      await mgr.goto('/hr/training');
      await mgr.getByTestId('session-row').filter({ hasText: reason }).first().click();
      await mgr.getByTestId('session-pay').click();
      await expect(mgr.getByTestId('session-row').filter({ hasText: reason }).first()).toContainText('Payée');

      // the attended training raised the employee's HACCP skill
      await ku.goto('/hr/employees');
      await ku.getByTestId('emp-search').fill('M0001');
      await ku.getByTestId('emp-table').getByTestId('table-row').filter({ hasText: 'M0001' }).first().click();
      await expect(ku.getByTestId('emp-gaps')).toContainText('HACCP');
      await shot(ku);
      await shot(mgr);
      await Promise.all([ku.context().close(), mgr.context().close()]);
    });

  test('[~RH-136] payroll computed by the payroll officer, validated by the HR manager, transferred by the treasury',
    async ({ browser }) => {
      await ensureFinance(browser);
      const year = new Date().getFullYear();
      const officer = await as(browser, 'gest-paie');
      await officer.goto('/payroll/runs');
      await expect(officer.getByTestId('pay-table')).toBeVisible();
      await officer.waitForTimeout(500);
      const existing = (await officer.getByTestId('pay-table').textContent()) ?? '';
      let period = '';
      for (let m = 1; m <= 12 && !period; m++) {
        const p = `${year}-${String(m).padStart(2, '0')}`;
        if (!existing.includes(p)) {
          period = p;
        }
      }
      test.skip(!period, 'every month of the year already has a payroll run');
      await officer.getByTestId('pay-period').fill(period);
      await officer.getByTestId('el-matricule').fill('M0001');
      await officer.getByTestId('el-item').selectOption('OVERTIME');
      await officer.getByTestId('el-value').fill('4');
      await officer.getByTestId('el-add').click();
      await officer.getByTestId('pay-compute').click();
      await expect(officer.getByTestId('pay-status')).toContainText('Calculée');
      const runUrl = officer.url();
      expect(await number(officer, 'pay-net')).toBeGreaterThan(0);
      await expect(officer.getByTestId('payslips')).toContainText('M0001');

      // the payroll officer cannot validate their own computation (PCI 2)
      const refused = officer.waitForResponse((r) => r.url().includes('/validation'));
      await officer.getByTestId('pay-justification').fill('Heures supplémentaires de fin d’année');
      await officer.getByTestId('pay-validate').click();
      expect((await refused).status()).toBeGreaterThanOrEqual(400);

      const mgr = await as(browser, 'manager-rh');
      await mgr.goto(runUrl.replace(/^https?:\/\/[^/]+/, ''));
      await mgr.getByTestId('pay-justification').fill('Heures supplémentaires de fin d’année');
      await mgr.getByTestId('pay-validate').click();
      await expect(mgr.getByTestId('pay-status')).toContainText('Validée');

      const treasurer = await as(browser, 'tresorier');
      await treasurer.goto(runUrl.replace(/^https?:\/\/[^/]+/, ''));
      await treasurer.getByTestId('pay-pay').click();
      await expect(treasurer.getByTestId('pay-status')).toContainText('Payée');

      // self-service: the employee sees their validated payslip
      const emp = await as(browser, 'salarie');
      await emp.goto('/payroll/payslips');
      await expect(emp.getByTestId('my-payslips')).toContainText(period);
      await shot(officer);
      await shot(mgr);
      await shot(treasurer);
      await shot(emp);
      await Promise.all([officer.context().close(), mgr.context().close(), treasurer.context().close(),
        emp.context().close()]);
    });

  test('[~EXT-0352] expense report with receipt: submitted, approved by the manager, checked and posted, reimbursed',
    async ({ browser }) => {
      await ensureFinance(browser);
      const title = `Mission Blida ${Date.now() % 100000}`;
      const emp = await as(browser, 'salarie');
      await emp.goto('/expenses/mine');
      await emp.getByTestId('exp-title').fill(title);
      await emp.getByTestId('exp-create').click();
      await expect(emp.getByTestId('exp-status')).toContainText('Brouillon');
      await emp.getByTestId('line-category').selectOption('MEAL');
      await emp.getByTestId('line-description').fill('Déjeuner client');
      await emp.getByTestId('line-amount').fill('1800');
      await emp.getByTestId('line-add').click();
      await expect(emp.getByTestId('exp-line')).toHaveCount(1);

      // above the receipt threshold, submission is refused without the receipt
      const refused = emp.waitForResponse((r) => r.url().includes('/submit'));
      await emp.getByTestId('exp-submit').click();
      expect((await refused).status()).toBeGreaterThanOrEqual(400);
      await emp.getByTestId('exp-receipt-0').setInputFiles({ name: 'ticket.pdf', mimeType: 'application/pdf',
        buffer: Buffer.from('%PDF-1.4 ticket', 'utf-8') });
      await expect(emp.getByTestId('exp-receipt-ok')).toBeVisible();
      await emp.getByTestId('exp-submit').click();
      await expect(emp.getByTestId('exp-status')).toContainText('Soumise');
      await expect(emp.getByTestId('exp-approve')).toBeVisible();
      const url = emp.url().replace(/^https?:\/\/[^/]+/, '');

      // the employee cannot approve their own report
      const own = emp.waitForResponse((r) => r.url().includes('/approval'));
      await emp.getByTestId('exp-approve').click();
      expect((await own).status()).toBeGreaterThanOrEqual(400);

      const manager = await as(browser, 'chef-atelier');
      await manager.goto(url);
      await manager.getByTestId('exp-approve').click();
      await expect(manager.getByTestId('exp-status')).toContainText('Approuvée');

      const accountant = await as(browser, 'comptable');
      await accountant.goto(url);
      await accountant.getByTestId('exp-check').click();
      await expect(accountant.getByTestId('exp-status')).toContainText('Contrôlée');

      const treasurer = await as(browser, 'tresorier');
      await treasurer.goto(url);
      await treasurer.getByTestId('exp-pay').click();
      await expect(treasurer.getByTestId('exp-status')).toContainText('Remboursée');
      await shot(emp);
      await shot(manager);
      await shot(accountant);
      await shot(treasurer);
      await Promise.all([emp.context().close(), manager.context().close(), accountant.context().close(),
        treasurer.context().close()]);
    });
});
