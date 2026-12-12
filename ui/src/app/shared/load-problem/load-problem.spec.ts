import { TestBed } from '@angular/core/testing';
import { LoadProblem } from './load-problem';

describe('LoadProblem', () => {
  it('says the problem in one sentence and reads again on Retry', () => {
    const fixture = TestBed.createComponent(LoadProblem);
    fixture.componentRef.setInput('text', 'The server is not reachable.');
    let retried = 0;
    fixture.componentInstance.retried.subscribe(() => retried++);
    fixture.detectChanges();
    const problem: HTMLElement = fixture.nativeElement.querySelector('[role=alert]');

    problem.querySelector('button')!.click();

    expect(problem.querySelector('.text')?.textContent).toBe('The server is not reachable.');
    expect(problem.querySelector('button')?.textContent?.trim()).toBe('Retry');
    expect(retried).toBe(1);
  });
});
