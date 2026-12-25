import { TestBed } from '@angular/core/testing';
import { AiTask } from '../../api/model';
import { TaskPicture } from './task-picture';

const TASKS: readonly AiTask[] = [
  'card_check',
  'hard_rules',
  'rejection_check',
  'company_briefs',
  'rating',
  'translation',
  'cv_review',
  'cv_fit',
];

describe('TaskPicture', () => {
  function render(task: AiTask): SVGElement {
    const fixture = TestBed.createComponent(TaskPicture);
    fixture.componentRef.setInput('task', task);
    fixture.detectChanges();
    return fixture.nativeElement.querySelector('svg');
  }

  it.each(TASKS)('draws %s with the second tone, hidden from a screen reader', (task) => {
    const svg = render(task);

    expect(svg.getAttribute('aria-hidden')).toBe('true');
    expect(svg.querySelector('.f')).not.toBeNull();
  });

  it('draws each task its own picture', () => {
    expect(new Set(TASKS.map((task) => render(task).innerHTML)).size).toBe(TASKS.length);
  });
});
