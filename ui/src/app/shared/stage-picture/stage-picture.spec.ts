import { TestBed } from '@angular/core/testing';
import { StageKey, StagePicture } from './stage-picture';

describe('StagePicture', () => {
  function render(key: StageKey, running = false, source: unknown = null): SVGElement {
    const fixture = TestBed.createComponent(StagePicture);
    fixture.componentRef.setInput('key', key);
    fixture.componentRef.setInput('running', running);
    fixture.componentRef.setInput('source', source);
    fixture.detectChanges();
    return fixture.nativeElement.querySelector('svg');
  }

  it.each(['evaluate', 'review', 'prepare', 'applied'] as const)(
    'draws %s with the second tone, still at rest',
    (key) => {
      const svg = render(key);

      expect(svg.getAttribute('aria-hidden')).toBe('true');
      expect(svg.querySelector('.f')).not.toBeNull();
      expect(svg.classList).not.toContain('running');
    },
  );

  it('draws the Collect spider solid like the logo mark, still at rest', () => {
    const svg = render('collect');

    expect(svg.getAttribute('aria-hidden')).toBe('true');
    expect(svg.querySelectorAll('g.spider .body')).toHaveLength(2);
    expect(svg.querySelector('.f')).toBeNull();
    expect(svg.classList).not.toContain('running');
  });

  it('moves while the stage runs', () => {
    expect(render('evaluate', true).classList).toContain('running');
  });

  it('shows the letter and colour of the source the spider collects from', () => {
    const svg = render('collect', true, { letter: 'J', color: '#e30613' });

    expect(svg.querySelector('.src text')?.textContent).toBe('J');
    expect(svg.querySelector('.src rect')?.getAttribute('fill')).toBe('#e30613');
  });

  it('shows no source and no threads to it at rest', () => {
    const svg = render('collect', false, { letter: 'J', color: '#e30613' });

    expect(svg.querySelector('.src')).toBeNull();
    expect(svg.querySelectorAll('.spider .thread')).toHaveLength(1);
  });

  it('centres the legs and body of the spider in the picture', () => {
    const box = spiderBox(render('collect'));

    expect((box.left + box.right) / 2).toBeCloseTo(24, 0);
    expect(Math.abs((box.top + box.bottom) / 2 - 24)).toBeLessThanOrEqual(1);
  });

  it('runs the hanging thread from the top edge of the picture', () => {
    const svg = render('collect');
    const [, y] = coordinates(svg.querySelector('.spider .thread')!.getAttribute('d')!);

    expect(toPicture(svg, 0, y)[1]).toBe(0);
  });

  it('keeps the source badge clear of the legs and reaches a leg with its thread', () => {
    const svg = render('collect', true, { letter: 'J', color: '#e30613' });
    const badge = svg.querySelector('.src rect')!;
    const left = Number(badge.getAttribute('x'));
    const top = Number(badge.getAttribute('y'));
    const legs = legPoints(svg).map(([x, y]) => toPicture(svg, x, y));
    const silk = coordinates(svg.querySelectorAll('.spider .thread')[1].getAttribute('d')!);
    const [startX, startY] = toPicture(svg, silk[0], silk[1]);
    const [endX] = toPicture(svg, silk.at(-2)!, silk.at(-1)!);

    expect(legs.filter(([x, y]) => x + LEG_HALF_WIDTH > left && y + LEG_HALF_WIDTH > top)).toEqual(
      [],
    );
    expect(legs).toContainEqual([startX, startY]);
    expect(endX).toBe(left);
  });

  it('runs no threads to an unknown source', () => {
    const svg = render('collect', true, null);

    expect(svg.querySelector('.src')).toBeNull();
    expect(svg.querySelectorAll('.spider .thread')).toHaveLength(1);
  });
});

const LEG_HALF_WIDTH = (1.9 * 1.5) / 2;

function coordinates(d: string): number[] {
  return (d.match(/-?\d+(\.\d+)?/g) ?? []).map(Number);
}

function transformOf(svg: SVGElement): number[] {
  return coordinates(svg.querySelector('g.spider')!.getAttribute('transform')!);
}

function toPicture(svg: SVGElement, x: number, y: number): [number, number] {
  const [dx, dy, scale] = transformOf(svg);
  return [dx + x * scale, dy + y * scale];
}

function legPoints(svg: SVGElement): [number, number][] {
  return [...svg.querySelectorAll('g.spider > path:not(.thread)')].flatMap((path) => {
    const values = coordinates(path.getAttribute('d')!);
    return values.flatMap((v, i) => (i % 2 === 0 ? [[v, values[i + 1]] as [number, number]] : []));
  });
}

function spiderBox(svg: SVGElement): { left: number; right: number; top: number; bottom: number } {
  const ends = legPoints(svg).map(([x, y]) => toPicture(svg, x, y));
  const xs = ends.map(([x]) => x);
  const ys = ends.map(([, y]) => y);
  return {
    left: Math.min(...xs),
    right: Math.max(...xs),
    top: Math.min(...ys),
    bottom: Math.max(...ys),
  };
}
