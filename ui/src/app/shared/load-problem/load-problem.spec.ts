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

  it('names its button after another fix and says a state found on opening without alerting', () => {
    const fixture = TestBed.createComponent(LoadProblem);
    fixture.componentRef.setInput('text', 'No text read: the pages are pictures.');
    fixture.componentRef.setInput('fix', 'Upload a text PDF');
    fixture.componentRef.setInput('kind', 'warn');
    fixture.componentRef.setInput('quiet', true);
    fixture.detectChanges();
    const element: HTMLElement = fixture.nativeElement;

    expect(element.querySelector('[role=alert]')).toBeNull();
    expect(element.querySelector('button')?.textContent?.trim()).toBe('Upload a text PDF');
  });
});
