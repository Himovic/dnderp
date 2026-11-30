import ar from '../../../../public/i18n/ar.json';
import en from '../../../../public/i18n/en.json';
import fr from '../../../../public/i18n/fr.json';
import { ALL_DOMAINS } from '../../features/domains';

function keys(obj: object, prefix = ''): string[] {
  return Object.entries(obj).flatMap(([k, v]) =>
    v !== null && typeof v === 'object' ? keys(v as object, `${prefix}${k}.`) : [`${prefix}${k}`],
  );
}

describe('translations', () => {
  it('FR, AR and EN expose exactly the same keys', () => {
    const reference = keys(fr).sort();
    expect(keys(ar).sort()).toEqual(reference);
    expect(keys(en).sort()).toEqual(reference);
  });

  it('every navigation domain has a label', () => {
    const domainKeys = Object.keys((fr as { domain: Record<string, string> }).domain);
    for (const d of ALL_DOMAINS) {
      expect(domainKeys).toContain(d.key);
    }
  });
});
