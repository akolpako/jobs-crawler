import { TestBed } from '@angular/core/testing';
import { Related } from '../api/duplicate';
import { Similar, siteMarks } from './similar';
import { duplicateVacancy, relatedMember } from './test-data';

const GROUP: Related = {
  id: 'v1',
  members: [
    relatedMember(duplicateVacancy({ id: 'v1' })),
    relatedMember(duplicateVacancy({ id: 'v2' }), { mergedInto: 'v1' }),
  ],
};

describe('Similar', () => {
  function render(vacancyId: string, related: Related | null) {
    const fixture = TestBed.createComponent(Similar);
    fixture.componentRef.setInput('vacancyId', vacancyId);
    fixture.componentRef.setInput('related', related);
    fixture.detectChanges();
    return fixture;
  }

  it('shows the menu of the group of the vacancy', () => {
    const fixture = render('v1', GROUP);

    expect(fixture.nativeElement.querySelector('.rel-btn')?.textContent).toContain('1 similar');
    expect(fixture.componentInstance.open()).toBe(true);
  });

  it.each([
    ['a group read for another vacancy', 'v9', GROUP],
    ['no group yet', 'v1', null],
    ['a group of one', 'v1', { id: 'v1', members: [GROUP.members[0]] }],
  ])('shows nothing for %s', (_case, id, related) => {
    const fixture = render(id, related);

    expect(fixture.nativeElement.querySelector('button')).toBeNull();
    expect(fixture.componentInstance.open()).toBe(false);
  });
});

describe('siteMarks', () => {
  it('gives each source its badge, the id for one without an adapter', () => {
    expect(
      siteMarks([
        { id: 'jobsch', badge: { name: 'jobs.ch', letter: 'J', color: '#e30613' } },
        { id: 'careers', badge: null },
      ]),
    ).toEqual({
      jobsch: { name: 'jobs.ch', letter: 'J', color: '#e30613' },
      careers: { name: 'careers', letter: null, color: null },
    });
  });
});
