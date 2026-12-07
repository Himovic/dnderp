import { Browser, Page, expect, test } from '@playwright/test';
import { login, shot } from './helpers';

async function as(browser: Browser, username: string): Promise<Page> {
  const context = await browser.newContext({ locale: 'fr-FR' });
  const page = await context.newPage();
  await login(page, username);
  return page;
}

/** SCF initialisation and cost centre ADM (idempotent; also done by the D07 scenario). */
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

/** Requisition of carton CRT-5KG created and submitted by the production planner; returns its URL and number. */
async function requisition(browser: Browser, qty: string, price: string): Promise<{ url: string; number: string }> {
  const planner = await as(browser, 'planificateur');
  await planner.goto('/purchasing/requisitions/new');
  await planner.getByTestId('req-cc').fill('ADM');
  await planner.getByTestId('req-description').fill('Cartons 5 kg pour la découpe');
  await planner.getByTestId('req-justification').fill('Stock de cartons insuffisant pour le plan de découpe du mois');
  await planner.getByTestId('req-item-0').fill('CRT-5KG');
  await planner.getByTestId('req-specs-0').fill('Carton double cannelure, alimentaire');
  await planner.getByTestId('req-qty-0').fill(qty);
  await planner.getByTestId('req-price-0').fill(price);
  await planner.getByTestId('req-save').click();
  await expect(planner.getByTestId('req-status')).toHaveText('Brouillon');
  await planner.getByTestId('req-submit').click();
  await expect(planner.getByTestId('req-status')).toHaveText('En approbation');
  const number = ((await planner.getByTestId('req-number').textContent()) ?? '').split(' — ')[0].trim();
  const url = planner.url();
  await shot(planner);
  await planner.context().close();
  return { url, number };
}

/** N+1 approval from the inbox of the management controller. */
async function approveFromInbox(browser: Browser, number: string): Promise<void> {
  const cdg = await as(browser, 'cdg');
  await cdg.goto('/inbox');
  const item = cdg.getByTestId('inbox-item').filter({ hasText: number });
  await item.getByTestId('inbox-comment').fill('Besoin confirmé');
  await item.getByTestId('inbox-approve').click();
  await expect(cdg.getByTestId('inbox-item').filter({ hasText: number })).toHaveCount(0);
  await shot(cdg);
  await cdg.context().close();
}

test.describe('Phase 3 — procure-to-pay', () => {
  test.describe.configure({ timeout: 240_000 });

  test('[D01] [SCE-001] [SCE-003] [SCE-004] requisition, approval, order, partial receipts, invoice exception and BAP',
    async ({ browser }) => {
      await ensureFinance(browser);
      const da = await requisition(browser, '500', '40');
      await approveFromInbox(browser, da.number);

      // Buyer: the approved requisition becomes a purchase order (below the consultation threshold)
      const buyer = await as(browser, 'acheteur');
      await buyer.goto(da.url);
      await expect(buyer.getByTestId('req-status')).toHaveText('Approuvée');
      await buyer.getByTestId('order-supplier').fill('F-EMB-001');
      await buyer.getByTestId('order-create').click();
      await expect(buyer.getByTestId('po-status')).toHaveText('Émise');
      const poUrl = buyer.url();
      const poNumber = ((await buyer.getByTestId('po-number').textContent()) ?? '').split(' — ')[0].trim();
      await shot(buyer);
      await buyer.context().close();

      // Storekeeper: partial receipt, the back-order stays open, then the balance
      const store = await as(browser, 'magasinier');
      await store.goto(poUrl);
      await store.getByTestId('entry-qty-0').fill('300');
      await store.getByTestId('entry-lot-0').fill('LOT-CRT-1');
      await store.getByTestId('receipt-note').fill('BL-0001');
      await store.getByTestId('receipt-save').click();
      await expect(store.getByTestId('po-status')).toHaveText('Reçue partiellement');
      await expect(store.getByTestId('remaining-0')).toHaveText('200');
      await store.getByTestId('entry-qty-0').fill('200');
      await store.getByTestId('entry-lot-0').fill('LOT-CRT-2');
      await store.getByTestId('receipt-save').click();
      await expect(store.getByTestId('po-status')).toHaveText('Reçue');
      await shot(store);
      await store.context().close();

      // Accountant: invoice 2 % above the order price -> three-way match exception
      const acc = await as(browser, 'comptable');
      await acc.goto(poUrl);
      await acc.getByTestId('entry-qty-0').fill('500');
      await acc.getByTestId('entry-price-0').fill('40.80');
      await acc.getByTestId('invoice-number').fill(`FAC-${Date.now()}`);
      await acc.getByTestId('invoice-save').click();
      await expect(acc.getByTestId('invoice-match')).toHaveText('Écart');
      await expect(acc.getByTestId('match-details')).toContainText('écart de prix');
      const invoiceUrl = acc.url();
      await shot(acc);
      await acc.context().close();

      // Finance key user: the BAP is refused until the deviation is accepted with a reason
      const ku = await as(browser, 'ku-finance');
      await ku.goto(invoiceUrl);
      await ku.getByTestId('invoice-approve').click();
      await expect(ku.locator('.mat-mdc-snack-bar-label').last()).toContainText('PCI 5');
      await expect(ku.getByTestId('invoice-status')).toHaveText('Saisie, à valider');
      await ku.getByTestId('exception-reason').fill('Hausse du prix du carton notifiée par le fournisseur');
      await ku.getByTestId('exception-accept').click();
      await expect(ku.getByTestId('exception-accepted')).toContainText('ku-finance');
      await ku.getByTestId('invoice-approve').click();
      await expect(ku.getByTestId('invoice-status')).toHaveText('Approuvée');
      await expect(ku.getByTestId('invoice-entry')).not.toBeEmpty();
      await shot(ku);
      await ku.context().close();

      // Supplier portal: the supplier sees its order and the approved invoice awaiting payment
      const supplier = await as(browser, 'fournisseur-emb');
      await supplier.goto('/supplierportal');
      await expect(supplier.getByTestId('portal-partner')).toContainText('Emballages Sahel');
      await expect(supplier.getByTestId('portal-order').filter({ hasText: poNumber })).toHaveCount(1);
      await expect(supplier.getByTestId('portal-invoices')).toContainText('APPROVED_UNPAID');
      await shot(supplier);
      await supplier.context().close();
    });

  test('[SCE-002] consultation with three quotes, comparison and motivated award', async ({ browser }) => {
    await ensureFinance(browser);
    // 3 000 x 40 = 120 000 DA: three quotes are required (PCI 2)
    const da = await requisition(browser, '3000', '40');
    await approveFromInbox(browser, da.number);
    const buyer = await as(browser, 'acheteur');
    await buyer.goto(da.url);
    await buyer.getByTestId('order-supplier').fill('F-EMB-001');
    await buyer.getByTestId('order-create').click();
    await expect(buyer.locator('.mat-mdc-snack-bar-label').last()).toContainText('PCI 2');
    await buyer.getByTestId('req-rfq').click();
    await expect(buyer.getByTestId('rfq-status')).toHaveText('OPEN');
    const offers: [string, string][] = [['F-EMB-001', '39'], ['F-TRANS-001', '38.5'], ['E-ALI-001', '41']];
    for (const [i, [supplier, price]] of offers.entries()) {
      await buyer.getByTestId('quote-supplier').fill(supplier);
      await buyer.getByTestId('quote-price-0').fill(price);
      await buyer.getByTestId('quote-no-conflict').click();
      await buyer.getByTestId('quote-add').click();
      await expect(buyer.getByTestId('quote-row')).toHaveCount(i + 1);
    }
    // cheapest first
    await expect(buyer.getByTestId('quote-row').first()).toContainText('115500');
    await buyer.getByTestId('quote-select-0').click();
    await buyer.getByTestId('award-reason').fill('Moins-disant, qualité conforme à la fiche technique');
    await buyer.getByTestId('award').click();
    await expect(buyer.getByTestId('rfq-status')).toHaveText('AWARDED');
    await buyer.goto(da.url);
    await buyer.getByTestId('order-supplier').fill('F-TRANS-001');
    await buyer.getByTestId('order-create').click();
    await expect(buyer.getByTestId('po-status')).toHaveText('Émise');
    await shot(buyer);
    await buyer.context().close();
  });
});
