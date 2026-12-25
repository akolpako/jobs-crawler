import { TestBed } from '@angular/core/testing';
import { StageWorker } from '../../api/model';
import { textOf } from './plan-testing';
import { StageWorkerSwitch } from './stage-worker';

describe('StageWorkerSwitch', () => {
  function render(worker: StageWorker) {
    const fixture = TestBed.createComponent(StageWorkerSwitch);
    fixture.componentRef.setInput('stage', 'prepare');
    fixture.componentRef.setInput('worker', worker);
    const picked: StageWorker[] = [];
    fixture.componentInstance.picked.subscribe((each) => picked.push(each));
    fixture.detectChanges();
    const element: HTMLElement = fixture.nativeElement;
    return { element, picked, buttons: [...element.querySelectorAll('button')] };
  }

  it('names the stage and marks who does it', () => {
    const { element, buttons } = render('api');

    expect(element.querySelector('[role=group]')!.getAttribute('aria-label')).toBe(
      'Prepare works with',
    );
    expect(buttons.map((button) => button.getAttribute('aria-pressed'))).toEqual(['true', 'false']);
    expect(element.querySelector('p')).toBeNull();
  });

  it('says the command of a stage left to the skill', () => {
    expect(textOf(render('agent').element.querySelector('p'))).toBe(
      'Run /jobs prepare in Claude Code',
    );
  });

  it('tells of a change only', () => {
    const { buttons, picked } = render('api');

    buttons[0].click();
    buttons[1].click();

    expect(picked).toEqual(['agent']);
  });
});
