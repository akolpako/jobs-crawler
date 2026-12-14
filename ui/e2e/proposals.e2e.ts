import { type APIRequestContext, type Page } from '@playwright/test';
import { expect, expectAccessible, expectBubble, SERVER, test } from './fixtures';

/** Settings → Proposals with the three waiting proposals of `E2eProposals`, on the example preset. */
function card(page: Page, title: string) {
  return page.locator(`app-proposal-card section[aria-label="${title}"]`);
}

async function stored(request: APIRequestContext, status: string) {
  const proposals = await (
    await request.get(`${SERVER}/api/rule-proposals?status=${status}`)
  ).json();
  return proposals as {
    change: { target: string };
    reason: string | null;
    appliedTo: number | null;
  }[];
}

test.describe('Settings, proposals', () => {
  test.beforeEach(async ({ page, request }) => {
    expect((await request.post(`${SERVER}/e2e/proposals`)).status()).toBe(204);
    await page.goto('/settings/proposals');
    await expect(page.getByRole('heading', { name: 'Proposals' })).toBeVisible();
  });

  test('lists what waits, counted on the navigation and the rail', async ({ page }) => {
    await expect(page.getByRole('group', { name: 'Status' })).toContainText('Waiting 3');
    await expect(page.locator('app-proposal-card h3')).toHaveText([
      'Remove “fullstack” from the pass words',
      'Change the hard rule Language',
      'Change the minus Commute',
    ]);
    await expect(card(page, 'Remove “fullstack” from the pass words')).toContainText(
      'with 9 titles and rejected here: Too few evaluated yet, ask again later',
    );
    const nav = page.getByRole('navigation', { name: 'Settings' });
    await expect(nav.getByRole('button', { name: /Proposals/ })).toContainText('3');
    await expectBubble(
      page.locator('app-rail a[href="/settings"]'),
      'Settings: 6 wait for you: 3 places, 3 proposals',
    );
    await expectAccessible(page, 'app-proposals-page');
  });

  test.describe('in the dark theme', () => {
    test.use({ colorScheme: 'dark' });

    test('passes the accessibility checks', async ({ page }) => {
      await expect(page.locator('app-proposal-card h3')).toHaveCount(3);
      await expectAccessible(page, 'app-proposals-page');
    });
  });

  test('accepts a change of the criteria after the question with the count', async ({
    page,
    request,
  }) => {
    const language = card(page, 'Change the hard rule Language');
    await expect(language).toContainText('Accepting saves criteria version 2:');
    await language.getByRole('button', { name: 'Accept' }).click();

    const question = page.getByRole('alertdialog', {
      name: 'Accept: change the hard rule Language?',
    });
    await expect(question).toContainText('Criteria version 2 is saved with this change.');
    await question.getByRole('button', { name: 'Accept and evaluate again' }).click();

    await expect(language.getByRole('status')).toContainText(
      'Accepted. Criteria version 2 is saved.',
    );
    await expect(language).toContainText('saved as criteria version 2.');
    await expect(page.getByRole('group', { name: 'Status' })).toContainText('Waiting 2');
    expect((await stored(request, 'accepted')).map((p) => p.appliedTo)).toEqual([2]);
    await expectAccessible(page, 'app-proposals-page');
  });

  test('sends one answer for a double click, and none for a second click alone', async ({
    page,
  }) => {
    const sent: string[] = [];
    page.on('request', (one) => {
      if (one.url().endsWith('/decision')) sent.push(one.url());
    });
    const commute = card(page, 'Change the minus Commute');
    const accept = commute.getByRole('button', { name: 'Accept' });

    await accept.dispatchEvent('click', { detail: 2 });
    await expect(accept).not.toHaveAttribute('aria-busy');
    await accept.dblclick();

    await expect(commute.getByRole('status')).toBeVisible();
    expect(sent).toHaveLength(1);
  });

  test('rejects with the reason typed, word for word', async ({ page, request }) => {
    const fullstack = card(page, 'Remove “fullstack” from the pass words');
    await fullstack.getByRole('button', { name: 'Reject…' }).click();
    const reject = fullstack.getByRole('button', { name: 'Reject', exact: true });
    await expect(reject).toBeDisabled();
    await fullstack.getByRole('textbox').fill('Nicht jetzt: erst die nächsten 20 Titel');
    await reject.click();

    await expect(fullstack.getByRole('status')).toHaveText(
      'Rejected. The agent proposes it again only when the evidence has doubled.',
    );
    await expect(fullstack).toContainText('Rejected here on');
    const rejected = await stored(request, 'rejected');
    expect(rejected.map((p) => p.reason)).toContain('Nicht jetzt: erst die nächsten 20 Titel');
  });

  test('finds a rule changed since the proposal outdated and applies nothing', async ({
    page,
    request,
  }) => {
    const commute = card(page, 'Change the minus Commute');
    await expect(commute).toContainText('Only a weight or a label changes');
    await commute.getByRole('button', { name: 'Accept' }).click();

    await expect(page.getByRole('alertdialog')).toHaveCount(0);
    await expect(commute.getByRole('status')).toHaveText(
      'Not applied: the minus changed since the proposal. Make the change in Criteria if you still want it.',
    );
    await expect(commute.locator('app-pill')).toHaveText('Outdated');
    expect(await stored(request, 'outdated')).toHaveLength(1);
    const criteria = await (await request.get(`${SERVER}/api/criteria`)).json();
    expect(criteria.version).toBe(1);
  });
});
