import { Location } from '@angular/common';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { injectCompareRoute } from './compare-route';

describe('injectCompareRoute', () => {
  function setUp() {
    TestBed.configureTestingModule({ providers: [provideRouter([])] });
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    const back = vi.spyOn(TestBed.inject(Location), 'back').mockImplementation(() => undefined);
    const route = TestBed.runInInjectionContext(() => injectCompareRoute());
    return { route, navigate, back };
  }

  it('puts the other vacancy in the query and goes back on close', () => {
    const { route, navigate, back } = setUp();

    route.open('v2');
    route.close();

    expect(navigate).toHaveBeenCalledWith([], {
      queryParams: { compare: 'v2' },
      queryParamsHandling: 'merge',
    });
    expect(back).toHaveBeenCalledTimes(1);
  });

  it('drops the parameter in place when the page did not open it', () => {
    const { route, navigate, back } = setUp();

    route.close();

    expect(back).not.toHaveBeenCalled();
    expect(navigate).toHaveBeenCalledWith([], {
      queryParams: { compare: null },
      queryParamsHandling: 'merge',
      replaceUrl: true,
    });
  });
});
