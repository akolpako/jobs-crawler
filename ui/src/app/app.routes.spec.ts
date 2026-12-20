import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { screens } from './app.routes';
import { EVALUATE_VIEWS } from './evaluate/evaluate-views';

@Component({ template: '' })
class Blank {}

describe('screens', () => {
  const address = screens.find((route) => route.path === 'evaluate/:view')!;

  async function open(url: string): Promise<Router> {
    TestBed.configureTestingModule({
      providers: [provideRouter([{ path: 'evaluate', component: Blank }, address])],
    });
    const router = TestBed.inject(Router);
    await router.navigateByUrl(url);
    return router;
  }

  describe('/evaluate/<view>', () => {
    for (const view of EVALUATE_VIEWS) {
      it(`opens ${view} and keeps the row and the key`, async () => {
        const router = await open(`/evaluate/${view}?id=row-1&key=language`);

        expect(router.url).toBe(`/evaluate?id=row-1&key=language&view=${view}`);
      });
    }

    it('names the view of the path before one of the query', async () => {
      const router = await open('/evaluate/runs?view=rated');

      expect(router.url).toBe('/evaluate?view=runs');
    });

    it('opens an unknown name on Evaluate without a view, keeping the rest', async () => {
      const router = await open('/evaluate/nothing?id=row-1');

      expect(router.url).toBe('/evaluate?id=row-1');
    });
  });
});
