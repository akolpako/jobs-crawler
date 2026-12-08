import { TestBed } from '@angular/core/testing';
import { Spider, SpiderPose } from './spider';

describe('Spider', () => {
  afterEach(() => vi.useRealTimers());

  function render(pose: SpiderPose, motion = true) {
    const fixture = TestBed.createComponent(Spider);
    const done: SpiderPose[] = [];
    fixture.componentInstance.done.subscribe((ended) => done.push(ended));
    fixture.componentRef.setInput('pose', pose);
    fixture.componentRef.setInput('motion', motion);
    fixture.componentRef.setInput('thread', 150);
    fixture.detectChanges();
    const svg: SVGElement = fixture.nativeElement.querySelector('svg');
    return { fixture, done, svg };
  }

  it('is a picture hidden from screen readers, eight legs on a thread as long as asked', () => {
    const { svg } = render('idle');

    expect(svg.getAttribute('aria-hidden')).toBe('true');
    expect(svg.getAttribute('focusable')).toBe('false');
    expect(svg.querySelectorAll('.sp-leg')).toHaveLength(8);
    expect(svg.getAttribute('viewBox')).toBe('0 -150 64 222');
    expect(svg.querySelector('.sp-thread')?.getAttribute('y1')).toBe('-150');
  });

  it('says nothing while it hangs', () => {
    vi.useFakeTimers();
    const { done } = render('idle');

    vi.advanceTimersByTime(5000);

    expect(done).toEqual([]);
  });

  it.each([
    ['leave-up', true, 700],
    ['leave-up', false, 400],
    ['peek', true, 2400],
    ['peek', false, 0],
  ] as const)('ends %s with motion %s after %d ms', (pose, motion, ms) => {
    vi.useFakeTimers();
    const { done, svg } = render(pose, motion);

    expect(svg.getAttribute('data-pose')).toBe(pose);
    vi.advanceTimersByTime(Math.max(ms - 1, 0));
    expect(done).toEqual(ms === 0 ? [pose] : []);
    vi.advanceTimersByTime(1);
    expect(done).toEqual([pose]);
  });
});
